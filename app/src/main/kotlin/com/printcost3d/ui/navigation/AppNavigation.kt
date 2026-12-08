package com.printcost3d.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.printcost3d.R
import com.printcost3d.importer.PendingImport
import com.printcost3d.ui.screens.editor.EditorScreen
import com.printcost3d.ui.screens.library.LibraryScreen
import com.printcost3d.ui.screens.projects.ProjectsScreen
import com.printcost3d.ui.screens.settings.SettingsScreen
import com.printcost3d.ui.theme.LocalHolo

private data class TopDest(val route: String, val label: Int, val icon: ImageVector)

private val TOP = listOf(
    TopDest("quick", R.string.nav_quick, Icons.Filled.Calculate),
    TopDest("projects", R.string.nav_projects, Icons.Filled.Folder),
    TopDest("library", R.string.nav_library, Icons.Filled.Inventory2),
    TopDest("settings", R.string.nav_settings, Icons.Filled.Settings)
)

@Composable
fun AppNavigation(pendingImport: PendingImport) {
    val nav = rememberNavController()
    val holo = LocalHolo.current
    val backStack by nav.currentBackStackEntryAsState()
    val current = backStack?.destination
    val pending by pendingImport.uri.collectAsState()

    // Un fichier ouvert depuis une autre app ramène sur l'écran de calcul rapide.
    LaunchedEffect(pending) {
        if (pending != null && current?.route != "quick") {
            nav.navigate("quick") {
                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                launchSingleTop = true
            }
        }
    }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            NavigationBar(containerColor = holo.glassFillStrong) {
                TOP.forEach { dest ->
                    val selected = current?.hierarchy?.any { it.route == dest.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            nav.navigate(dest.route) {
                                popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = { Icon(dest.icon, contentDescription = null) },
                        label = { Text(stringResource(dest.label)) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = holo.accent,
                            selectedTextColor = holo.accent,
                            indicatorColor = holo.accent.copy(alpha = 0.16f),
                            unselectedIconColor = holo.textMuted,
                            unselectedTextColor = holo.textMuted
                        )
                    )
                }
            }
        }
    ) { padding ->
        NavHost(
            nav,
            startDestination = "quick",
            modifier = Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding(),
            // Changement d'onglet instantané : plus réactif et sans état intermédiaire.
            enterTransition = { EnterTransition.None },
            exitTransition = { ExitTransition.None },
            popEnterTransition = { EnterTransition.None },
            popExitTransition = { ExitTransition.None }
        ) {
            composable("quick") {
                EditorScreen(onBack = null, onSavedNavigate = null)
            }
            composable("projects") {
                ProjectsScreen(onOpen = { id -> nav.navigate("project/$id") }, onNew = { nav.navigate("project/0") })
            }
            composable("library") { LibraryScreen() }
            composable("settings") { SettingsScreen() }
            composable("project/{id}", arguments = listOf(navArgument("id") { type = NavType.StringType })) {
                EditorScreen(onBack = { nav.popBackStack() })
            }
        }
    }
}
