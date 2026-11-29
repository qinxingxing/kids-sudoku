package com.example.kidssudoku.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeOff
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.EditNote
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SentimentVerySatisfied
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.kidssudoku.engine.GridConfig
import com.example.kidssudoku.viewmodel.SudokuUiState
import com.example.kidssudoku.viewmodel.SudokuViewModel
import kotlin.math.sin
import kotlin.random.Random

private object SudokuPalette {
    val Background = Color(0xFFFAF6EE)
    val BoardSurface = Color(0xFFFFFDF9)
    val TextFixed = Color(0xFF2E2B27)
    val TextUser = Color(0xFF3A7CA5)
    val TextNote = Color(0xFF7B746B)
    val TextConflict = Color(0xFFC84B4B)
    val CellSelected = Color(0xFFD6E6F2)
    val CellRelated = Color(0xFFEFEAE0)
    val CellSameNumber = Color(0xFFF4E3B2)
    val CellConflict = Color(0xFFFCE8E8)
    val CellHintPulse = Color(0xFFD7ECD9)
    val LineThin = Color(0xFFD8D0C5)
    val LineThick = Color(0xFF6E655A)
    val AccentChip = Color(0xFF5C8D89)
    val ChipIdle = Color(0xFFEDE6DA)
    val KeyButtonBg = Color(0xFFFFFFFF)
    val KeyNoteBg = Color(0xFFF0ECE4)
}

@Composable
fun SudokuScreen(viewModel: SudokuViewModel) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(SudokuPalette.Background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            TopControlBar(
                selectedSize = uiState.config.size,
                isSoundEnabled = uiState.isSoundEnabled,
                onSelectSize = { size -> viewModel.startNewGame(size) },
                onToggleSound = { viewModel.toggleSound() },
                onNewGame = { viewModel.startNewGame(uiState.config.size) }
            )

            Spacer(modifier = Modifier.height(6.dp))

            StatsStrip(
                size = uiState.config.size,
                currentLevel = uiState.currentLevel,
                totalWins = uiState.totalWins,
                totalScore = uiState.totalScore
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                if (uiState.isLoading) {
                    CircularProgressIndicator(
                        color = SudokuPalette.AccentChip,
                        strokeWidth = 3.dp
                    )
                } else {
                    SudokuBoard(
                        uiState = uiState,
                        onCellClick = { index -> viewModel.selectCell(index) }
                    )
                }
            }

            ActionToolBar(
                canUndo = uiState.canUndo && !uiState.isLoading && !uiState.isSolved,
                canErase = uiState.selectedIndex != null && !uiState.isLoading && !uiState.isSolved,
                isNoteMode = uiState.isNoteMode,
                enabled = !uiState.isLoading && !uiState.isSolved,
                onUndo = { viewModel.undo() },
                onErase = { viewModel.eraseSelectedCell() },
                onToggleNote = { viewModel.toggleNoteMode() },
                onHint = { viewModel.requestHint() }
            )

            Spacer(modifier = Modifier.height(10.dp))

            NumberPad(
                size = uiState.config.size,
                isNoteMode = uiState.isNoteMode,
                enabled = !uiState.isLoading && !uiState.isSolved,
                onNumberClick = { num -> viewModel.onNumberInput(num) }
            )
        }

        AnimatedVisibility(
            visible = uiState.isSolved,
            enter = fadeIn(tween(300)) + scaleIn(initialScale = 0.9f),
            exit = fadeOut(tween(200))
        ) {
            VictoryOverlay(
                earnedScore = uiState.config.size * 10,
                totalScore = uiState.totalScore,
                totalWins = uiState.totalWins,
                onPlayAgain = { viewModel.startNewGame(uiState.config.size) }
            )
        }
    }
}

@Composable
private fun StatsStrip(
    size: Int,
    currentLevel: Int,
    totalWins: Int,
    totalScore: Int
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(SudokuPalette.ChipIdle.copy(alpha = 0.65f))
            .padding(horizontal = 14.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = "${size}×${size} 第 $currentLevel 关",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = SudokuPalette.TextFixed
        )
        Text(
            text = "已赢 $totalWins 关",
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            color = SudokuPalette.TextNote
        )
        Text(
            text = "总分 $totalScore",
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = SudokuPalette.AccentChip
        )
    }
}

@Composable
private fun TopControlBar(
    selectedSize: Int,
    isSoundEnabled: Boolean,
    onSelectSize: (Int) -> Unit,
    onToggleSound: () -> Unit,
    onNewGame: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            GridConfig.ALL_SIZES.forEach { size ->
                val selected = size == selectedSize
                Box(
                    modifier = Modifier
                        .size(width = 35.dp, height = 34.dp)
                        .clip(RoundedCornerShape(17.dp))
                        .background(
                            if (selected) SudokuPalette.AccentChip else SudokuPalette.ChipIdle
                        )
                        .clickable { if (!selected) onSelectSize(size) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "$size",
                        fontSize = 15.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color.White else SudokuPalette.TextFixed
                    )
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            IconButton(
                onClick = onToggleSound,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = SudokuPalette.ChipIdle,
                    contentColor = SudokuPalette.TextFixed
                ),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (isSoundEnabled) {
                        Icons.AutoMirrored.Rounded.VolumeUp
                    } else {
                        Icons.AutoMirrored.Rounded.VolumeOff
                    },
                    contentDescription = if (isSoundEnabled) "关闭音效" else "开启音效",
                    modifier = Modifier.size(19.dp)
                )
            }

            IconButton(
                onClick = onNewGame,
                colors = IconButtonDefaults.iconButtonColors(
                    containerColor = SudokuPalette.ChipIdle,
                    contentColor = SudokuPalette.TextFixed
                ),
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = "新游戏",
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@Composable
private fun SudokuBoard(
    uiState: SudokuUiState,
    onCellClick: (Int) -> Unit
) {
    val config = uiState.config
    val n = config.size
    val selectedIdx = uiState.selectedIndex
    val selectedVal = selectedIdx?.let { uiState.cells.getOrNull(it)?.value } ?: 0
    val selectedRow = selectedIdx?.div(n) ?: -1
    val selectedCol = selectedIdx?.rem(n) ?: -1
    val selectedBox = if (selectedIdx != null && config.hasBoxes) {
        config.boxIndex(selectedRow, selectedCol)
    } else {
        -1
    }

    val hintPulseTransition = rememberInfiniteTransition(label = "hint_pulse")
    val hintPulseAlpha by hintPulseTransition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(420, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hint_alpha"
    )

    val boardShape = RoundedCornerShape(12.dp)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(boardShape)
            .background(SudokuPalette.BoardSurface)
    ) {
        val cellDp = maxWidth / n
        val cellFontSize = (cellDp.value * 0.48f).sp

        Column(modifier = Modifier.fillMaxSize()) {
            for (r in 0 until n) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                ) {
                    for (c in 0 until n) {
                        val idx = r * n + c
                        val cell = uiState.cells.getOrNull(idx)
                        val value = cell?.value ?: 0
                        val isFixed = cell?.isFixed ?: false
                        val notes = cell?.notes ?: emptySet()

                        val isHinted = idx == uiState.hintedIndex
                        val isSelected = idx == selectedIdx
                        val isConflict = idx in uiState.conflictIndices
                        val isSameNumber = selectedVal != 0 && value == selectedVal && !isSelected
                        val isRelated = selectedIdx != null && (
                            r == selectedRow ||
                                c == selectedCol ||
                                (config.hasBoxes && config.boxIndex(r, c) == selectedBox)
                            )

                        val bgColor = when {
                            isHinted -> SudokuPalette.CellHintPulse.copy(alpha = hintPulseAlpha)
                            isSelected -> SudokuPalette.CellSelected
                            isConflict -> SudokuPalette.CellConflict
                            isSameNumber -> SudokuPalette.CellSameNumber
                            isRelated -> SudokuPalette.CellRelated
                            else -> Color.Transparent
                        }

                        val textColor = when {
                            isFixed -> SudokuPalette.TextFixed
                            isConflict -> SudokuPalette.TextConflict
                            else -> SudokuPalette.TextUser
                        }

                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .fillMaxSize()
                                .background(bgColor)
                                .clickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null
                                ) { onCellClick(idx) },
                            contentAlignment = Alignment.Center
                        ) {
                            if (value != 0) {
                                Text(
                                    text = value.toString(),
                                    fontSize = cellFontSize,
                                    fontWeight = if (isFixed) FontWeight.Bold else FontWeight.SemiBold,
                                    color = textColor
                                )
                            } else if (notes.isNotEmpty()) {
                                CellNotesGrid(
                                    boardSize = n,
                                    cellSize = cellDp,
                                    notes = notes
                                )
                            }
                        }
                    }
                }
            }
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cellW = w / n
            val cellH = h / n
            val thinPx = 0.9.dp.toPx()
            val thickPx = 2.2.dp.toPx()

            for (c in 1 until n) {
                val x = c * cellW
                val isBoxBoundary = config.hasBoxes && (c % config.boxCols == 0)
                drawLine(
                    color = if (isBoxBoundary) SudokuPalette.LineThick else SudokuPalette.LineThin,
                    start = Offset(x, 0f),
                    end = Offset(x, h),
                    strokeWidth = if (isBoxBoundary) thickPx else thinPx
                )
            }

            for (r in 1 until n) {
                val y = r * cellH
                val isBoxBoundary = config.hasBoxes && (r % config.boxRows == 0)
                drawLine(
                    color = if (isBoxBoundary) SudokuPalette.LineThick else SudokuPalette.LineThin,
                    start = Offset(0f, y),
                    end = Offset(w, y),
                    strokeWidth = if (isBoxBoundary) thickPx else thinPx
                )
            }
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .border(2.2.dp, SudokuPalette.LineThick, boardShape)
        )
    }
}

@Composable
private fun CellNotesGrid(
    boardSize: Int,
    cellSize: Dp,
    notes: Set<Int>
) {
    val (rows, cols) = when (boardSize) {
        4 -> 2 to 2
        5, 6 -> 2 to 3
        else -> 3 to 3
    }

    val innerPadding = 2.dp
    val usableDp = (cellSize.value - innerPadding.value * 2).coerceAtLeast(12f)
    val slotDp = usableDp / maxOf(rows, cols)
    val noteFontSize = (slotDp * 0.72f).coerceIn(7.5f, 14f).sp

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(innerPadding)
    ) {
        for (r in 0 until rows) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                for (c in 0 until cols) {
                    val num = r * cols + c + 1
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.Center
                    ) {
                        if (num <= boardSize && num in notes) {
                            Text(
                                text = num.toString(),
                                fontSize = noteFontSize,
                                lineHeight = noteFontSize,
                                fontWeight = FontWeight.Medium,
                                color = SudokuPalette.TextNote,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ActionToolBar(
    canUndo: Boolean,
    canErase: Boolean,
    isNoteMode: Boolean,
    enabled: Boolean,
    onUndo: () -> Unit,
    onErase: () -> Unit,
    onToggleNote: () -> Unit,
    onHint: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        ToolActionButton(
            modifier = Modifier.weight(1f),
            icon = Icons.AutoMirrored.Rounded.Undo,
            label = "撤销",
            isActive = false,
            enabled = canUndo,
            onClick = onUndo
        )
        ToolActionButton(
            modifier = Modifier.weight(1f),
            icon = Icons.AutoMirrored.Rounded.Backspace,
            label = "擦除",
            isActive = false,
            enabled = canErase,
            onClick = onErase
        )
        ToolActionButton(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.EditNote,
            label = "笔记",
            isActive = isNoteMode,
            enabled = enabled,
            onClick = onToggleNote
        )
        ToolActionButton(
            modifier = Modifier.weight(1f),
            icon = Icons.Rounded.Lightbulb,
            label = "提示",
            isActive = false,
            enabled = enabled,
            onClick = onHint
        )
    }
}

@Composable
private fun ToolActionButton(
    modifier: Modifier,
    icon: ImageVector,
    label: String,
    isActive: Boolean,
    enabled: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = when {
            isActive -> SudokuPalette.AccentChip
            enabled -> SudokuPalette.ChipIdle
            else -> SudokuPalette.ChipIdle.copy(alpha = 0.5f)
        },
        label = "tool_bg"
    )
    val contentColor = when {
        isActive -> Color.White
        enabled -> SudokuPalette.TextFixed
        else -> SudokuPalette.TextFixed.copy(alpha = 0.35f)
    }

    Surface(
        modifier = modifier.height(50.dp),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        enabled = enabled,
        onClick = onClick
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = contentColor,
                modifier = Modifier.size(20.dp)
            )
            Text(
                text = label,
                fontSize = 11.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium,
                color = contentColor
            )
        }
    }
}

@Composable
private fun NumberPad(
    size: Int,
    isNoteMode: Boolean,
    enabled: Boolean,
    onNumberClick: (Int) -> Unit
) {
    val numbers = (1..size).toList()
    val rows = if (size <= 5) {
        listOf(numbers)
    } else {
        val split = (size + 1) / 2
        listOf(numbers.take(split), numbers.drop(split))
    }

    val buttonBg = if (isNoteMode) SudokuPalette.KeyNoteBg else SudokuPalette.KeyButtonBg
    val numberColor = if (isNoteMode) SudokuPalette.TextNote else SudokuPalette.TextUser
    val border = if (isNoteMode) BorderStroke(1.2.dp, SudokuPalette.AccentChip.copy(alpha = 0.55f)) else null

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 4.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        rows.forEach { rowNums ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                rowNums.forEach { num ->
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp),
                        shape = RoundedCornerShape(16.dp),
                        color = if (enabled) buttonBg else buttonBg.copy(alpha = 0.6f),
                        border = border,
                        shadowElevation = if (isNoteMode) 0.dp else 1.dp,
                        enabled = enabled,
                        onClick = { onNumberClick(num) }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = num.toString(),
                                fontSize = if (isNoteMode) 18.sp else 22.sp,
                                fontWeight = if (isNoteMode) FontWeight.Medium else FontWeight.Bold,
                                color = numberColor
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VictoryOverlay(
    earnedScore: Int,
    totalScore: Int,
    totalWins: Int,
    onPlayAgain: () -> Unit
) {
    val confettiColors = remember {
        listOf(
            Color(0xFF7FB3D5),
            Color(0xFFF7DC6F),
            Color(0xFF82E0AA),
            Color(0xFFF1948A),
            Color(0xFFD2B4DE)
        )
    }
    val particles = remember {
        List(28) {
            Triple(
                Random.nextFloat(),
                Random.nextFloat(),
                Random.nextInt(confettiColors.size)
            )
        }
    }
    val transition = rememberInfiniteTransition(label = "confetti")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "confetti_y"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x662E2B27)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            particles.forEachIndexed { idx, (xRatio, yOffset, colorIdx) ->
                val y = ((progress + yOffset) % 1f) * size.height
                val x = xRatio * size.width + sin(progress * 6.28f + idx) * 18f
                drawCircle(
                    color = confettiColors[colorIdx],
                    radius = 7.dp.toPx(),
                    center = Offset(x, y)
                )
            }
        }

        Surface(
            shape = RoundedCornerShape(24.dp),
            color = SudokuPalette.BoardSurface,
            shadowElevation = 6.dp,
            modifier = Modifier.padding(horizontal = 36.dp)
        ) {
            Column(
                modifier = Modifier.padding(horizontal = 32.dp, vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(Color(0xFFF4E3B2)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SentimentVerySatisfied,
                        contentDescription = null,
                        tint = SudokuPalette.TextFixed,
                        modifier = Modifier.size(40.dp)
                    )
                }

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    text = "太棒啦！全部答对",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = SudokuPalette.TextFixed
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = "本局 +$earnedScore 分 · 已赢 $totalWins 关 · 总分 $totalScore",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = SudokuPalette.TextNote
                )

                Spacer(modifier = Modifier.height(20.dp))

                Button(
                    onClick = onPlayAgain,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SudokuPalette.AccentChip,
                        contentColor = Color.White
                    ),
                    contentPadding = PaddingValues(horizontal = 28.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = "再来一局",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
