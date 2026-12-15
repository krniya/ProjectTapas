package app.tapas.ui.components

import androidx.annotation.StringRes
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.tapas.R
import app.tapas.ui.theme.TapasTheme

enum class TopLevelDestination(@param:StringRes val label: Int, val icon: ImageVector) {
    Today(R.string.nav_today, TapasIcons.Today),
    History(R.string.nav_history, TapasIcons.History),
    Train(R.string.nav_train, TapasIcons.Train),
    Food(R.string.nav_food, TapasIcons.Food),
    Insights(R.string.nav_insights, TapasIcons.Insights),
}

/** Bottom bar on the ground colour (no lifted container) with an indigo-mist pill indicator. */
@Composable
fun TapasNavigationBar(
    selected: TopLevelDestination,
    onSelect: (TopLevelDestination) -> Unit,
    modifier: Modifier = Modifier,
    destinations: List<TopLevelDestination> = TopLevelDestination.entries,
) {
    val scheme = MaterialTheme.colorScheme
    NavigationBar(modifier = modifier, containerColor = TapasTheme.colors.ground, tonalElevation = 0.dp) {
        destinations.forEach { dest ->
            NavigationBarItem(
                selected = dest == selected,
                onClick = { onSelect(dest) },
                icon = { Icon(dest.icon, contentDescription = null) },
                label = { Text(stringResource(dest.label), style = MaterialTheme.typography.labelMedium) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = scheme.onPrimaryContainer,
                    selectedTextColor = scheme.onSurface,
                    indicatorColor = scheme.primaryContainer,
                    unselectedIconColor = scheme.onSurfaceVariant,
                    unselectedTextColor = scheme.onSurfaceVariant,
                ),
            )
        }
    }
}

@ThemePreviews
@Composable
private fun NavBarPreview() = TapasTheme {
    TapasNavigationBar(TopLevelDestination.Today, {})
}
