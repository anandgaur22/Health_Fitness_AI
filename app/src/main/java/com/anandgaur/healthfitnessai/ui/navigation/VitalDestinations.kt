package com.anandgaur.healthfitnessai.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FitnessCenter
import androidx.compose.material.icons.filled.Insights
import androidx.compose.material.icons.filled.Restaurant
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.ui.graphics.vector.ImageVector

/** Bottom-navigation destinations: Dashboard | Workout | Food | Insights. */
enum class VitalDestination(
    val route: String,
    val label: String,
    val icon: ImageVector,
) {
    DASHBOARD("dashboard", "Dashboard", Icons.Filled.Dashboard),
    WORKOUT("workout", "Workout", Icons.Filled.FitnessCenter),
    FOOD("food", "Food", Icons.Filled.Restaurant),
    INSIGHTS("insights", "Insights", Icons.Filled.Insights);

    companion object {
        const val SETTINGS_ROUTE = "settings"
        val bottomNav = listOf(DASHBOARD, WORKOUT, FOOD, INSIGHTS)
    }
}
