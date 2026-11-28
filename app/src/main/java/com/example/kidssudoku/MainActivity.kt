package com.example.kidssudoku

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kidssudoku.ui.SudokuScreen
import com.example.kidssudoku.viewmodel.SudokuViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val sudokuViewModel: SudokuViewModel = viewModel()
            SudokuScreen(viewModel = sudokuViewModel)
        }
    }
}
