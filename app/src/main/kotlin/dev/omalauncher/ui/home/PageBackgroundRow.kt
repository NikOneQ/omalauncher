package dev.omalauncher.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.omalauncher.R
import dev.omalauncher.Runtime
import dev.omalauncher.theme.Palette
import dev.omalauncher.ui.DialogFrame
import dev.omalauncher.ui.Mono
import dev.omalauncher.ui.TextSize
import dev.omalauncher.ui.frame
import dev.omalauncher.ui.settings.Still
import dev.omalauncher.ui.settings.Thumbnail
import dev.omalauncher.widgets.Screen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun PageBackgroundThumbnail(
    runtime: Runtime,
    screen: Screen,
    page: Int,
    modifier: Modifier = Modifier,
) {
    val name = runtime.widgets.home.background(screen, page)
    val theme = runtime.themes.current
    val common = runtime.themes.background
    val wallpaper = name?.let { n -> runtime.widgets.wallpapers().firstOrNull { it.file.name == n } }
    if (wallpaper != null) {
        Box(modifier.width(40.dp).height(25.dp).frame(2.dp, Color.Transparent, Palette.surface, radius = 12.dp)) {
            Still(runtime, wallpaper, Modifier.fillMaxSize())
        }
        return
    }
    val file by produceState<File?>(common, name, theme, common) {
        value = withContext(Dispatchers.IO) { runtime.themes.pageImage(name) } ?: common
    }
    file?.let { Thumbnail(it, selected = false, modifier = modifier.width(40.dp).height(25.dp), onClick = null) }
        ?: Box(modifier.width(40.dp).height(25.dp))
}

@Composable
internal fun PageBackgroundDialog(
    runtime: Runtime,
    screen: Screen,
    page: Int,
    onDismiss: () -> Unit,
) {
    DialogFrame(onDismiss) {
        BasicText(stringResource(R.string.page_background_title), Modifier.fillMaxWidth(), style = Mono.copy(fontSize = TextSize.Title))
        PageBackgroundStrip(runtime, screen, page)
    }
}
