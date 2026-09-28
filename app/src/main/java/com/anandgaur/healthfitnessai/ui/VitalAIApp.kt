package com.anandgaur.healthfitnessai.ui

import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.anandgaur.healthfitnessai.feature.dashboard.DashboardScreen
import com.anandgaur.healthfitnessai.feature.food.FoodScreen
import com.anandgaur.healthfitnessai.feature.insights.InsightsScreen
import com.anandgaur.healthfitnessai.feature.pose.WorkoutScreen
import com.anandgaur.healthfitnessai.feature.settings.SettingsScreen
import com.anandgaur.healthfitnessai.ui.navigation.VitalDestination
import com.anandgaur.healthfitnessai.ui.theme.AppBackground
import com.anandgaur.healthfitnessai.ui.theme.Hairline
import com.anandgaur.healthfitnessai.ui.theme.InkMuted
import com.anandgaur.healthfitnessai.ui.theme.InkStrong
import com.anandgaur.healthfitnessai.ui.theme.Orange
import com.anandgaur.healthfitnessai.ui.theme.Primary
import com.anandgaur.healthfitnessai.ui.theme.PrimarySoft
import com.anandgaur.healthfitnessai.ui.theme.SurfaceWhite
import com.anandgaur.healthfitnessai.ui.theme.VitalGradients

/**
 * Top-level app shell: a clean branded top bar and a floating pill bottom-navigation across the
 * four features, plus a settings entry (privacy controls + AI kill switch).
 */
@Composable
fun VitalAIApp() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination
    val currentRoute = destination?.route
    val onSettings = currentRoute == VitalDestination.SETTINGS_ROUTE

    val title = when (currentRoute) {
        VitalDestination.SETTINGS_ROUTE -> "Privacy & AI"
        else -> VitalDestination.bottomNav.firstOrNull { it.route == currentRoute }?.label ?: "VitalAI"
    }
    val subtitle = when (currentRoute) {
        VitalDestination.DASHBOARD.route -> "Your health at a glance"
        VitalDestination.WORKOUT.route -> "Real-time form coaching"
        VitalDestination.FOOD.route -> "Snap it, track it"
        VitalDestination.INSIGHTS.route -> "AI health coach"
        VitalDestination.SETTINGS_ROUTE -> "You're in control"
        else -> null
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(AppBackground),
    ) {
        Column(Modifier.fillMaxSize()) {
            VitalTopBar(
                title = title,
                subtitle = subtitle,
                showSettings = !onSettings,
                onSettingsClick = { navController.navigate(VitalDestination.SETTINGS_ROUTE) },
            )
            Box(Modifier.weight(1f)) {
                NavHost(
                    navController = navController,
                    startDestination = VitalDestination.DASHBOARD.route,
                    enterTransition = { fadeIn(animationSpec = tween(200)) },
                    exitTransition = { fadeOut(animationSpec = tween(160)) },
                    popEnterTransition = { fadeIn(animationSpec = tween(200)) },
                    popExitTransition = { fadeOut(animationSpec = tween(160)) },
                ) {
                    composable(VitalDestination.DASHBOARD.route) { DashboardScreen() }
                    composable(VitalDestination.WORKOUT.route) { WorkoutScreen() }
                    composable(VitalDestination.FOOD.route) { FoodScreen() }
                    composable(VitalDestination.INSIGHTS.route) { InsightsScreen() }
                    composable(VitalDestination.SETTINGS_ROUTE) { SettingsScreen() }
                }
            }
        }

        VitalBottomBar(
            destination = destination,
            modifier = Modifier.align(Alignment.BottomCenter),
            onSelect = { item ->
                navController.navigate(item.route) {
                    popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            },
        )
    }
}

@Composable
private fun VitalTopBar(
    title: String,
    subtitle: String?,
    showSettings: Boolean,
    onSettingsClick: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Brand mark
        Box(
            Modifier
                .size(38.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(VitalGradients.brand),
            contentAlignment = Alignment.Center,
        ) {
            Text("V", color = Color.White, fontWeight = FontWeight.ExtraBold, style = MaterialTheme.typography.titleMedium)
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold, color = InkStrong)
            if (subtitle != null) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = InkMuted)
            }
        }
        if (showSettings) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(SurfaceWhite)
                    .clickable(onClick = onSettingsClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.Settings, contentDescription = "Privacy & AI settings", tint = InkStrong)
            }
        }
    }
}

@Composable
private fun VitalBottomBar(
    destination: androidx.navigation.NavDestination?,
    onSelect: (VitalDestination) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .padding(horizontal = 20.dp)
            .navigationBarsPadding()
            .padding(bottom = 12.dp)
            .fillMaxWidth()
            .shadow(20.dp, RoundedCornerShape(28.dp), spotColor = Color(0x33000000))
            .clip(RoundedCornerShape(28.dp))
            .background(SurfaceWhite)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VitalDestination.bottomNav.forEach { item ->
            val selected = destination?.hierarchy?.any { it.route == item.route } == true
            NavPill(
                item = item,
                selected = selected,
                modifier = Modifier.weight(1f),
                onClick = { onSelect(item) },
            )
        }
    }
}

@Composable
private fun NavPill(
    item: VitalDestination,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = if (selected) Primary else InkMuted
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(if (selected) PrimarySoft else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Icon(
            item.icon,
            contentDescription = item.label,
            tint = color,
            modifier = Modifier.size(22.dp),
        )
        Text(
            item.label,
            color = color,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}
