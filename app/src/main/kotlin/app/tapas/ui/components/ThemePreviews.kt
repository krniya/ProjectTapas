package app.tapas.ui.components

import android.content.res.Configuration
import androidx.compose.ui.tooling.preview.Preview

/** Light, dark and 200% font scale: every component and screen is previewed in all three. */
@Preview(name = "Light", showBackground = true, backgroundColor = 0xFFEDEFF3)
@Preview(
    name = "Dark",
    showBackground = true,
    backgroundColor = 0xFF0F1426,
    uiMode = Configuration.UI_MODE_NIGHT_YES or Configuration.UI_MODE_TYPE_NORMAL,
)
@Preview(name = "Large font", showBackground = true, backgroundColor = 0xFFEDEFF3, fontScale = 2f)
annotation class ThemePreviews
