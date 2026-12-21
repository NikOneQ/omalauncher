package dev.omalauncher.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import dev.omalauncher.Runtime
import dev.omalauncher.graphics.decodeForScreen
import dev.omalauncher.graphics.drawWallpaper
import dev.omalauncher.theme.LauncherStyle
import dev.omalauncher.theme.WallpaperPick
import dev.omalauncher.theme.WallpaperPlace
import dev.omalauncher.theme.wallpaperOn
import dev.omalauncher.ui.GlassBackdrop
import dev.omalauncher.ui.GlassBackdropHost
import dev.omalauncher.theme.Palette
import dev.omalauncher.widgets.WidgetEngine
import dev.omalauncher.widgets.render.WallpaperContent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun GlassWallpaper(
    runtime: Runtime,
    backdrop: GlassBackdrop,
    offset: () -> Float,
) {
    GlassBackdropHost(backdrop, Modifier.background(Palette.background)) {
        when (val pick = LauncherStyle.style.wallpaperOn(WallpaperPlace.Home)) {
            is WallpaperPick.Animated -> AnimatedGlassWallpaper(runtime, pick.file)
            else -> ImageGlassWallpaper(runtime, offset)
        }
    }
}

@Composable
private fun AnimatedGlassWallpaper(
    runtime: Runtime,
    file: String,
) {
    var paper by remember(file) { mutableStateOf<WidgetEngine.Wallpaper?>(null) }
    LaunchedEffect(file) {
        runtime.widgets.wallpaperEdits().collect {
            runtime.widgets.newWallpaper(file, paper) { runtime.widgets.visible }?.let { made ->
                paper?.instance?.stop()?.invoke()
                paper = made
            }
        }
    }
    DisposableEffect(file) { onDispose { paper?.instance?.stop()?.invoke() } }
    paper?.let { key(it) { WallpaperContent(it.instance) } }
}

@Composable
private fun ImageGlassWallpaper(
    runtime: Runtime,
    offset: () -> Float,
) {
    val context = LocalContext.current
    val file = runtime.themes.imageOn(WallpaperPlace.Home)
    val decoded by produceState<ImageBitmap?>(null, file) {
        value = file?.let { withContext(Dispatchers.IO) { decodeForScreen(it, context)?.asImageBitmap() } }
    }
    val image = runtime.themes.wallpaper ?: decoded ?: return
    Canvas(Modifier.fillMaxSize()) { drawWallpaper(image, offset()) }
}
