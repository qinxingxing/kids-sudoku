package com.example.kidssudoku.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.kidssudoku.audio.SoundEffects
import com.example.kidssudoku.engine.GridConfig
import com.example.kidssudoku.engine.SudokuCell
import com.example.kidssudoku.engine.SudokuEngine
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

private data class HistorySnapshot(
    val cells: List<SudokuCell>,
    val selectedIndex: Int?
)

data class SudokuUiState(
    val config: GridConfig = GridConfig.of(4),
    val cells: List<SudokuCell> = emptyList(),
    val solution: List<Int> = emptyList(),
    val selectedIndex: Int? = null,
    val hintedIndex: Int? = null,
    val isNoteMode: Boolean = false,
    val conflictIndices: Set<Int> = emptySet(),
    val canUndo: Boolean = false,
    val isLoading: Boolean = true,
    val isSolved: Boolean = false,
    val isSoundEnabled: Boolean = true,
    val currentLevel: Int = 1,
    val totalWins: Int = 0,
    val totalScore: Int = 0
)

class SudokuViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = application.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val soundEffects = SoundEffects().apply {
        enabled = prefs.getBoolean(KEY_SOUND_ENABLED, true)
    }

    private val _uiState = MutableStateFlow(SudokuUiState(isSoundEnabled = soundEffects.enabled))
    val uiState: StateFlow<SudokuUiState> = _uiState.asStateFlow()

    private val undoStack = mutableListOf<HistorySnapshot>()
    private var generationJob: Job? = null
    private var hintAnimJob: Job? = null

    init {
        if (!restoreSavedGame()) {
            startNewGame(4)
        }
    }

    /**
     * 切换尺寸或开始新游戏
     */
    fun startNewGame(size: Int = _uiState.value.config.size) {
        soundEffects.playTap()
        generationJob?.cancel()
        hintAnimJob?.cancel()
        undoStack.clear()

        val targetConfig = GridConfig.of(size)
        val winsForSize = getWinCount(size)
        _uiState.update {
            it.copy(
                config = targetConfig,
                selectedIndex = null,
                hintedIndex = null,
                isNoteMode = false,
                conflictIndices = emptySet(),
                canUndo = false,
                isLoading = true,
                isSolved = false,
                currentLevel = winsForSize + 1,
                totalWins = getTotalWins(),
                totalScore = getTotalScore()
            )
        }

        generationJob = viewModelScope.launch {
            val targetHoles = (targetConfig.holesToDig + winsForSize).coerceAtMost(targetConfig.maxHolesToDig)
            val puzzle = SudokuEngine.generatePuzzle(size, targetHoles)
            _uiState.value = SudokuUiState(
                config = puzzle.config,
                cells = puzzle.cells,
                solution = puzzle.solution,
                selectedIndex = null,
                hintedIndex = null,
                isNoteMode = false,
                conflictIndices = emptySet(),
                canUndo = false,
                isLoading = false,
                isSolved = false,
                isSoundEnabled = soundEffects.enabled,
                currentLevel = winsForSize + 1,
                totalWins = getTotalWins(),
                totalScore = getTotalScore()
            )
            saveCurrentGame()
        }
    }

    fun selectCell(index: Int) {
        val state = _uiState.value
        if (state.isLoading || state.isSolved) return
        soundEffects.playTap()
        _uiState.update { it.copy(selectedIndex = index) }
    }

    fun toggleNoteMode() {
        val state = _uiState.value
        if (state.isLoading || state.isSolved) return
        soundEffects.playTap()
        _uiState.update { it.copy(isNoteMode = !it.isNoteMode) }
    }

    fun toggleSound() {
        val next = !soundEffects.enabled
        soundEffects.enabled = next
        prefs.edit().putBoolean(KEY_SOUND_ENABLED, next).apply()
        _uiState.update { it.copy(isSoundEnabled = next) }
        if (next) soundEffects.playTap()
    }

    /**
     * 点击数字键盘 1..N（根据当前是否处于笔记模式分流）
     */
    fun onNumberInput(number: Int) {
        val state = _uiState.value
        val idx = state.selectedIndex ?: return
        if (state.isLoading || state.isSolved) return
        if (idx !in state.cells.indices) return

        val targetCell = state.cells[idx]
        if (targetCell.isFixed) return

        if (state.isNoteMode) {
            if (targetCell.value != 0) return

            soundEffects.playNote()
            pushUndoSnapshot(state)
            val newNotes = targetCell.notes.toMutableSet().apply {
                if (contains(number)) remove(number) else add(number)
            }
            val newCells = state.cells.toMutableList().apply {
                this[idx] = targetCell.copy(notes = newNotes)
            }
            _uiState.update {
                it.copy(
                    cells = newCells,
                    canUndo = undoStack.isNotEmpty()
                )
            }
            saveCurrentGame()
        } else {
            if (targetCell.value == number) return

            pushUndoSnapshot(state)
            val newCells = applyFormalValueWithNoteCleanup(
                config = state.config,
                cells = state.cells,
                targetIndex = idx,
                number = number,
                lockCell = false
            )
            val conflicts = SudokuEngine.findConflicts(state.config, newCells)
            val solved = SudokuEngine.isSolved(state.config, newCells)
            if (solved && !state.isSolved) {
                recordWin(state.config.size)
                soundEffects.playVictory()
            } else {
                soundEffects.playInput()
            }

            _uiState.update {
                it.copy(
                    cells = newCells,
                    conflictIndices = conflicts,
                    canUndo = undoStack.isNotEmpty(),
                    isSolved = solved,
                    totalWins = getTotalWins(),
                    totalScore = getTotalScore()
                )
            }
            saveCurrentGame()
        }
    }

    /**
     * 擦除当前选中格（可擦除用户填入的正式数字，或清空该格全部笔记）
     */
    fun eraseSelectedCell() {
        val state = _uiState.value
        val idx = state.selectedIndex ?: return
        if (state.isLoading || state.isSolved) return
        if (idx !in state.cells.indices) return

        val cell = state.cells[idx]
        if (cell.isFixed) return
        if (cell.value == 0 && cell.notes.isEmpty()) return

        soundEffects.playErase()
        pushUndoSnapshot(state)
        val newCells = state.cells.toMutableList().apply {
            this[idx] = cell.copy(value = 0, notes = emptySet())
        }
        val conflicts = SudokuEngine.findConflicts(state.config, newCells)

        _uiState.update {
            it.copy(
                cells = newCells,
                conflictIndices = conflicts,
                canUndo = undoStack.isNotEmpty()
            )
        }
        saveCurrentGame()
    }

    /**
     * 温和提示：无次数限制
     */
    fun requestHint() {
        val state = _uiState.value
        if (state.isLoading || state.isSolved) return
        if (state.solution.size != state.cells.size) return

        val selected = state.selectedIndex
        val targetIndex: Int? = when {
            selected != null &&
                !state.cells[selected].isFixed &&
                state.cells[selected].value != state.solution[selected] -> selected

            else -> state.cells.indexOfFirst { it.value == 0 }.takeIf { it != -1 }
                ?: state.cells.indices.firstOrNull { i ->
                    !state.cells[i].isFixed && state.cells[i].value != state.solution[i]
                }
        }

        if (targetIndex == null) return

        val answer = state.solution[targetIndex]
        val newCells = applyFormalValueWithNoteCleanup(
            config = state.config,
            cells = state.cells,
            targetIndex = targetIndex,
            number = answer,
            lockCell = true
        )
        val conflicts = SudokuEngine.findConflicts(state.config, newCells)
        val solved = SudokuEngine.isSolved(state.config, newCells)
        if (solved && !state.isSolved) {
            recordWin(state.config.size)
            soundEffects.playVictory()
        } else {
            soundEffects.playHint()
        }

        _uiState.update {
            it.copy(
                cells = newCells,
                selectedIndex = targetIndex,
                hintedIndex = targetIndex,
                conflictIndices = conflicts,
                isSolved = solved,
                totalWins = getTotalWins(),
                totalScore = getTotalScore()
            )
        }
        saveCurrentGame()

        hintAnimJob?.cancel()
        hintAnimJob = viewModelScope.launch {
            delay(1400)
            _uiState.update { stateNow ->
                if (stateNow.hintedIndex == targetIndex) stateNow.copy(hintedIndex = null) else stateNow
            }
        }
    }

    /**
     * 撤销上一步（支持正式填数、擦除与笔记操作，并恢复被智能清理的笔记）
     */
    fun undo() {
        val state = _uiState.value
        if (state.isLoading || state.isSolved || undoStack.isEmpty()) return

        soundEffects.playErase()
        val snapshot = undoStack.removeAt(undoStack.lastIndex)
        val conflicts = SudokuEngine.findConflicts(state.config, snapshot.cells)

        _uiState.update {
            it.copy(
                cells = snapshot.cells,
                selectedIndex = snapshot.selectedIndex,
                conflictIndices = conflicts,
                canUndo = undoStack.isNotEmpty(),
                isSolved = false
            )
        }
        saveCurrentGame()
    }

    private fun applyFormalValueWithNoteCleanup(
        config: GridConfig,
        cells: List<SudokuCell>,
        targetIndex: Int,
        number: Int,
        lockCell: Boolean
    ): List<SudokuCell> {
        return cells.mapIndexed { idx, cell ->
            when {
                idx == targetIndex -> cell.copy(
                    value = number,
                    isFixed = lockCell || cell.isFixed,
                    notes = emptySet()
                )
                config.isPeer(targetIndex, idx) && number in cell.notes -> cell.copy(
                    notes = cell.notes - number
                )
                else -> cell
            }
        }
    }

    private fun pushUndoSnapshot(state: SudokuUiState) {
        if (undoStack.size >= MAX_UNDO_HISTORY) {
            undoStack.removeAt(0)
        }
        undoStack.add(HistorySnapshot(cells = state.cells, selectedIndex = state.selectedIndex))
    }

    private fun saveCurrentGame() {
        val state = _uiState.value
        if (state.cells.isEmpty()) return

        val cellsJson = JSONArray()
        state.cells.forEach { cell ->
            cellsJson.put(JSONObject().apply {
                put("v", cell.value)
                put("f", cell.isFixed)
                put("n", JSONArray(cell.notes.sorted()))
            })
        }

        val json = JSONObject().apply {
            put("size", state.config.size)
            put("cells", cellsJson)
            put("solution", JSONArray(state.solution))
            put("isSolved", state.isSolved)
            put("level", state.currentLevel)
        }
        prefs.edit().putString(KEY_SAVED_STATE, json.toString()).apply()
    }

    private fun restoreSavedGame(): Boolean {
        val raw = prefs.getString(KEY_SAVED_STATE, null) ?: return false
        return try {
            val json = JSONObject(raw)
            val size = json.getInt("size")
            if (size !in GridConfig.ALL_SIZES) return false

            val config = GridConfig.of(size)
            val cellsJson = json.getJSONArray("cells")
            val solutionJson = json.getJSONArray("solution")
            val total = size * size
            if (cellsJson.length() != total || solutionJson.length() != total) return false

            val restoredCells = List(total) { i ->
                val obj = cellsJson.getJSONObject(i)
                val notesArr = obj.optJSONArray("n")
                val notes = buildSet {
                    if (notesArr != null) {
                        for (k in 0 until notesArr.length()) add(notesArr.getInt(k))
                    }
                }
                SudokuCell(
                    value = obj.getInt("v"),
                    isFixed = obj.getBoolean("f"),
                    notes = notes
                )
            }
            val restoredSolution = List(total) { i -> solutionJson.getInt(i) }
            val conflicts = SudokuEngine.findConflicts(config, restoredCells)
            val solved = json.optBoolean("isSolved", false) &&
                SudokuEngine.isSolved(config, restoredCells)

            val level = json.optInt("level", getWinCount(size) + 1)

            _uiState.value = SudokuUiState(
                config = config,
                cells = restoredCells,
                solution = restoredSolution,
                selectedIndex = null,
                hintedIndex = null,
                isNoteMode = false,
                conflictIndices = conflicts,
                canUndo = false,
                isLoading = false,
                isSolved = solved,
                isSoundEnabled = soundEffects.enabled,
                currentLevel = level,
                totalWins = getTotalWins(),
                totalScore = getTotalScore()
            )
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun getWinCount(size: Int): Int =
        prefs.getInt("$KEY_WIN_COUNT_PREFIX$size", 0)

    private fun getTotalWins(): Int =
        prefs.getInt(KEY_TOTAL_WINS, 0)

    private fun getTotalScore(): Int =
        prefs.getInt(KEY_TOTAL_SCORE, 0)

    private fun recordWin(size: Int) {
        val nextSizeWins = getWinCount(size) + 1
        val nextTotalWins = getTotalWins() + 1
        val nextTotalScore = getTotalScore() + size * 10
        prefs.edit()
            .putInt("$KEY_WIN_COUNT_PREFIX$size", nextSizeWins)
            .putInt(KEY_TOTAL_WINS, nextTotalWins)
            .putInt(KEY_TOTAL_SCORE, nextTotalScore)
            .apply()
    }

    override fun onCleared() {
        super.onCleared()
        soundEffects.release()
    }

    companion object {
        private const val PREFS_NAME = "kids_sudoku_prefs"
        private const val KEY_SAVED_STATE = "saved_game_v2"
        private const val KEY_WIN_COUNT_PREFIX = "win_count_"
        private const val KEY_TOTAL_WINS = "total_wins"
        private const val KEY_TOTAL_SCORE = "total_score"
        private const val KEY_SOUND_ENABLED = "sound_enabled"
        private const val MAX_UNDO_HISTORY = 120
    }
}
