package com.example.kidssudoku.engine

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext

/**
 * 单个格子的状态模型
 */
data class SudokuCell(
    val value: Int = 0,
    val isFixed: Boolean = false,
    val notes: Set<Int> = emptySet()
)

/**
 * 4×4 ~ 9×9 棋盘规则配置
 */
data class GridConfig(
    val size: Int,
    val boxRows: Int,
    val boxCols: Int,
    val hasBoxes: Boolean,
    val holesToDig: Int,
    val maxHolesToDig: Int
) {
    companion object {
        val ALL_SIZES = listOf(4, 5, 6, 7, 8, 9)

        fun of(size: Int): GridConfig = when (size) {
            4 -> GridConfig(size = 4, boxRows = 2, boxCols = 2, hasBoxes = true, holesToDig = 5, maxHolesToDig = 10)
            5 -> GridConfig(size = 5, boxRows = 0, boxCols = 0, hasBoxes = false, holesToDig = 9, maxHolesToDig = 15)
            6 -> GridConfig(size = 6, boxRows = 2, boxCols = 3, hasBoxes = true, holesToDig = 14, maxHolesToDig = 22)
            7 -> GridConfig(size = 7, boxRows = 0, boxCols = 0, hasBoxes = false, holesToDig = 19, maxHolesToDig = 29)
            8 -> GridConfig(size = 8, boxRows = 2, boxCols = 4, hasBoxes = true, holesToDig = 25, maxHolesToDig = 37)
            9 -> GridConfig(size = 9, boxRows = 3, boxCols = 3, hasBoxes = true, holesToDig = 32, maxHolesToDig = 48)
            else -> throw IllegalArgumentException("不支持的棋盘尺寸: $size")
        }
    }

    /** 计算 (row, col) 所属子宫格索引；5×5、7×7 拉丁方阵返回 -1 */
    fun boxIndex(row: Int, col: Int): Int {
        if (!hasBoxes) return -1
        val boxesPerRow = size / boxCols
        return (row / boxRows) * boxesPerRow + (col / boxCols)
    }

    /** 判断两个格子是否处于同行、同列或同宫格（自身除外） */
    fun isPeer(idxA: Int, idxB: Int): Boolean {
        if (idxA == idxB) return false
        val r1 = idxA / size
        val c1 = idxA % size
        val r2 = idxB / size
        val c2 = idxB % size
        if (r1 == r2 || c1 == c2) return true
        return hasBoxes && boxIndex(r1, c1) == boxIndex(r2, c2)
    }
}

data class SudokuPuzzle(
    val config: GridConfig,
    val cells: List<SudokuCell>,
    val solution: List<Int>
)

object SudokuEngine {

    /**
     * 在 Dispatchers.Default 中异步生成唯一解题目并保留完整终盘答案
     *
     * @param targetHoles 目标挖空数（用于无感渐进难度，默认取基础难度）
     */
    suspend fun generatePuzzle(
        size: Int,
        targetHoles: Int = GridConfig.of(size).holesToDig
    ): SudokuPuzzle = withContext(Dispatchers.Default) {
        val config = GridConfig.of(size)
        val clampedHoles = targetHoles.coerceIn(config.holesToDig, config.maxHolesToDig)
        val total = size * size
        val solution = IntArray(total)

        fillBoardRandomly(config, solution)

        val puzzle = solution.copyOf()
        val positions = (0 until total).shuffled()
        var dugCount = 0

        for (pos in positions) {
            coroutineContext.ensureActive()
            if (dugCount >= clampedHoles) break

            val backup = puzzle[pos]
            puzzle[pos] = 0

            if (countSolutions(config, puzzle, limit = 2) == 1) {
                dugCount++
            } else {
                puzzle[pos] = backup
            }
        }

        val cells = puzzle.map { v ->
            SudokuCell(value = v, isFixed = v != 0, notes = emptySet())
        }

        SudokuPuzzle(
            config = config,
            cells = cells,
            solution = solution.toList()
        )
    }

    private fun fillBoardRandomly(config: GridConfig, board: IntArray): Boolean {
        val n = config.size
        val rowMask = IntArray(n)
        val colMask = IntArray(n)
        val boxMask = if (config.hasBoxes) IntArray(n) else IntArray(0)
        val fullMask = (1 shl n) - 1

        fun solve(): Boolean {
            var bestIdx = -1
            var bestCandidates = 0
            var minCount = n + 1

            for (i in board.indices) {
                if (board[i] != 0) continue
                val r = i / n
                val c = i % n
                val b = config.boxIndex(r, c)
                var used = rowMask[r] or colMask[c]
                if (config.hasBoxes) used = used or boxMask[b]
                val candidates = fullMask and used.inv()
                val count = Integer.bitCount(candidates)
                if (count == 0) return false
                if (count < minCount) {
                    minCount = count
                    bestIdx = i
                    bestCandidates = candidates
                    if (count == 1) break
                }
            }

            if (bestIdx == -1) return true

            val r = bestIdx / n
            val c = bestIdx % n
            val b = config.boxIndex(r, c)

            val nums = mutableListOf<Int>()
            for (v in 1..n) {
                if ((bestCandidates and (1 shl (v - 1))) != 0) nums.add(v)
            }
            nums.shuffle()

            for (v in nums) {
                val bit = 1 shl (v - 1)
                board[bestIdx] = v
                rowMask[r] = rowMask[r] or bit
                colMask[c] = colMask[c] or bit
                if (config.hasBoxes) boxMask[b] = boxMask[b] or bit

                if (solve()) return true

                board[bestIdx] = 0
                rowMask[r] = rowMask[r] xor bit
                colMask[c] = colMask[c] xor bit
                if (config.hasBoxes) boxMask[b] = boxMask[b] xor bit
            }
            return false
        }

        return solve()
    }

    /**
     * 统计解的数量，达到 limit（通常为 2）立即剪枝返回
     */
    fun countSolutions(config: GridConfig, sourceBoard: IntArray, limit: Int = 2): Int {
        val n = config.size
        val board = sourceBoard.copyOf()
        val rowMask = IntArray(n)
        val colMask = IntArray(n)
        val boxMask = if (config.hasBoxes) IntArray(n) else IntArray(0)
        val fullMask = (1 shl n) - 1

        for (i in board.indices) {
            val v = board[i]
            if (v == 0) continue
            val r = i / n
            val c = i % n
            val b = config.boxIndex(r, c)
            val bit = 1 shl (v - 1)
            if ((rowMask[r] and bit) != 0 || (colMask[c] and bit) != 0) return 0
            if (config.hasBoxes && (boxMask[b] and bit) != 0) return 0
            rowMask[r] = rowMask[r] or bit
            colMask[c] = colMask[c] or bit
            if (config.hasBoxes) boxMask[b] = boxMask[b] or bit
        }

        var count = 0

        fun dfs() {
            if (count >= limit) return

            var bestIdx = -1
            var bestCandidates = 0
            var minCount = n + 1

            for (i in board.indices) {
                if (board[i] != 0) continue
                val r = i / n
                val c = i % n
                val b = config.boxIndex(r, c)
                var used = rowMask[r] or colMask[c]
                if (config.hasBoxes) used = used or boxMask[b]
                val candidates = fullMask and used.inv()
                val cCount = Integer.bitCount(candidates)
                if (cCount == 0) return
                if (cCount < minCount) {
                    minCount = cCount
                    bestIdx = i
                    bestCandidates = candidates
                    if (cCount == 1) break
                }
            }

            if (bestIdx == -1) {
                count++
                return
            }

            val r = bestIdx / n
            val c = bestIdx % n
            val b = config.boxIndex(r, c)

            var mask = bestCandidates
            while (mask != 0) {
                val bit = mask and -mask
                mask = mask xor bit
                val v = Integer.numberOfTrailingZeros(bit) + 1

                board[bestIdx] = v
                rowMask[r] = rowMask[r] or bit
                colMask[c] = colMask[c] or bit
                if (config.hasBoxes) boxMask[b] = boxMask[b] or bit

                dfs()

                board[bestIdx] = 0
                rowMask[r] = rowMask[r] xor bit
                colMask[c] = colMask[c] xor bit
                if (config.hasBoxes) boxMask[b] = boxMask[b] xor bit

                if (count >= limit) return
            }
        }

        dfs()
        return count
    }

    /**
     * 检测所有相互冲突的格子索引（同行、同列、同宫格存在相同非零正式数字）
     */
    fun findConflicts(config: GridConfig, cells: List<SudokuCell>): Set<Int> {
        val conflicts = mutableSetOf<Int>()
        for (i in cells.indices) {
            val v = cells[i].value
            if (v == 0) continue
            for (j in (i + 1) until cells.size) {
                if (cells[j].value == v && config.isPeer(i, j)) {
                    conflicts.add(i)
                    conflicts.add(j)
                }
            }
        }
        return conflicts
    }

    /**
     * 判断是否全部填满且无冲突
     */
    fun isSolved(config: GridConfig, cells: List<SudokuCell>): Boolean {
        if (cells.size != config.size * config.size) return false
        if (cells.any { it.value == 0 }) return false
        return findConflicts(config, cells).isEmpty()
    }
}
