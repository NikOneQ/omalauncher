package dev.omalauncher.widgets.outside

import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.omalauncher.App
import dev.omalauncher.R
import dev.omalauncher.system.AppLanguage
import dev.omalauncher.ui.BracketAction
import dev.omalauncher.ui.DialogFrame
import dev.omalauncher.ui.KeyIndicated
import dev.omalauncher.ui.LauncherDirection
import dev.omalauncher.ui.Mono
import dev.omalauncher.theme.Palette
import dev.omalauncher.ui.TextSize
import dev.omalauncher.widgets.WidgetEngine

/** Which of the user's widgets an "omalauncher widget" in another launcher shows: as it's added, and on a tap later. */
class OutsideWidgetPicker : ComponentActivity() {
    /** In the language picked in settings. */
    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase)
        AppLanguage.applyTo(this)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val result = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        setResult(Activity.RESULT_CANCELED, result)
        val app = application as? App
        if (app == null || id == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        app.runtime.start()
        val chosen = OutsideWidgets.fileOf(this, id)
        setContent {
            KeyIndicated {
                LauncherDirection {
                    Picker(
                        engine = app.runtime.widgets,
                        chosen = chosen,
                        onPick = { file ->
                            OutsideWidgets.choose(this, id, file)
                            setResult(Activity.RESULT_OK, result)
                            finish()
                        },
                        onDismiss = ::finish,
                    )
                }
            }
        }
    }
}

@Composable
private fun Picker(
    engine: WidgetEngine,
    chosen: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val widgets = engine.specs.filter { engine.onHome(it) && !it.isFace && it.program != null }.sortedBy { it.name.lowercase() }
    DialogFrame(onDismiss) {
        BasicText(stringResource(R.string.outside_widget_pick_title), style = Mono.copy(fontSize = TextSize.Title))
        when {
            !engine.loaded -> BasicText(stringResource(R.string.outside_widget_loading), style = Mono.copy(color = Palette.muted))
            widgets.isEmpty() -> BasicText(stringResource(R.string.outside_widget_none), style = Mono.copy(color = Palette.muted))
            else ->
                Column(Modifier.fillMaxWidth().heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    widgets.forEach { spec ->
                        BasicText(
                            spec.name,
                            style = Mono.copy(fontSize = TextSize.Large, color = if (spec.file.name == chosen) Palette.accent else Palette.foreground),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().clickable { onPick(spec.file.name) }.padding(vertical = 10.dp),
                        )
                    }
                }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            BracketAction(stringResource(R.string.store_cancel), Palette.muted, onClick = onDismiss)
        }
    }
}
