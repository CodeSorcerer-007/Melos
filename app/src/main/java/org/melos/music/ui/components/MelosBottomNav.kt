package org.melos.music.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import org.melos.music.ui.theme.MelosCyan

sealed class MelosDestination(val route: String, val title: String, val icon: ImageVector) {
    data object Home : MelosDestination("home", "Home", Icons.Default.Home)
    data object Search : MelosDestination("search", "Search", Icons.Default.Search)
    data object Library : MelosDestination("library", "Library", Icons.Default.LibraryMusic)
    data object Radio : MelosDestination("radio", "Radio", Icons.Default.Radio)
    data object Settings : MelosDestination("settings", "Settings", Icons.Default.Settings)
}

@Composable
fun MelosBottomNav(
    currentRoute: String,
    onNavigate: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        MelosDestination.Home,
        MelosDestination.Search,
        MelosDestination.Library,
        MelosDestination.Radio,
        MelosDestination.Settings
    )

    Column(modifier = modifier.fillMaxWidth()) {
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
            thickness = 0.5.dp
        )
        NavigationBar(
            containerColor = MaterialTheme.colorScheme.surface,
            tonalElevation = 0.dp
        ) {
            items.forEach { dest ->
                val isSelected = currentRoute == dest.route
                NavigationBarItem(
                    selected = isSelected,
                    onClick = { onNavigate(dest.route) },
                    icon = {
                        Icon(
                            imageVector = dest.icon,
                            contentDescription = dest.title
                        )
                    },
                    label = {
                        Text(
                            text = dest.title,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            softWrap = false
                        )
                    },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = MelosCyan,
                        selectedTextColor = MelosCyan,
                        indicatorColor = MaterialTheme.colorScheme.surfaceVariant,
                        unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                )
            }
        }
    }
}
