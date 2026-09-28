package com.anandgaur.healthfitnessai

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.anandgaur.healthfitnessai.ui.VitalAIApp
import com.anandgaur.healthfitnessai.ui.theme.HealthFitnessAITheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            HealthFitnessAITheme {
                VitalAIApp()
            }
        }
    }
}
