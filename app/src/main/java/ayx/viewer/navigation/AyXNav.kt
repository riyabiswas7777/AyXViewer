package ayx.viewer.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.ui.graphics.vector.ImageVector

enum class AyXTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    HOME("home", "Home", Icons.Filled.Home, Icons.Outlined.Home),
    SOURCES("sources", "Sources", Icons.Filled.Home, Icons.Outlined.Home),
    SETTINGS("settings", "Settings", Icons.Filled.Settings, Icons.Outlined.Settings);

    companion object {
        /** Bottom navigation bar shows only Home & Settings (Sources lives in top-left header button). */
        val bottomBarTabs: List<AyXTab> = listOf(HOME, SETTINGS)
    }
}
