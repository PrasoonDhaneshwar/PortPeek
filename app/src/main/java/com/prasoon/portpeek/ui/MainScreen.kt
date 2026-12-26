package com.prasoon.portpeek.ui

import android.os.Build
import androidx.annotation.StringRes
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.prasoon.portpeek.R
import com.prasoon.portpeek.data.PortState
import com.prasoon.portpeek.data.SetupStep

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(
    state: PortState,
    @StringRes unlockInstructions: Int,
    onOpen: (screen: String) -> Unit,
    onRetry: () -> Unit,
    onAddWidget: () -> Unit,
) = PortPeekTheme {
    val context = LocalContext.current
    Scaffold(topBar = { TopAppBar(title = { Text(stringResource(R.string.app_name)) }) }) { insets ->
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(insets)
                .padding(24.dp)
        ) {
            Text(state.smallText(context), color = MaterialTheme.colorScheme.onSurfaceVariant)
            SelectionContainer {
                Text(state.bigText(context), style = MaterialTheme.typography.displayMedium)
            }
            Spacer(Modifier.height(16.dp))

            if (state.step == SetupStep.DONE) Connect(state, onOpen, onRetry)
            else Step(state.step, unlockInstructions, onOpen)
            SecondaryButton(R.string.add_widget, onAddWidget)

            // The on/off button is no use before Developer options is on
            if (state.step != SetupStep.DEVELOPER_OPTIONS) {
                Spacer(Modifier.height(32.dp))
                PowerButtonSetup(state.canToggle)
            }
        }
    }
}

/** Only the next thing to do. Coming back from Settings refreshes the state, so it moves on by itself. */
@Composable
private fun Step(step: SetupStep, unlockInstructions: Int, onOpen: (String) -> Unit) {
    val (text, label, screen) = when (step) {
        SetupStep.DEVELOPER_OPTIONS ->
            Triple(unlockInstructions, R.string.open_about, OpenSettingsActivity.ABOUT)
        SetupStep.WIFI ->
            Triple(R.string.step_wifi, R.string.open_wifi, OpenSettingsActivity.WIFI)
        else ->
            Triple(R.string.step_wireless, R.string.open_wireless, OpenSettingsActivity.WIRELESS)
    }
    Section(stringResource(R.string.step_title, step.ordinal + 1, SetupStep.DONE.ordinal)) {
        Body(text)
    }
    Spacer(Modifier.height(16.dp))
    Button(onClick = { onOpen(screen) }, Modifier.fillMaxWidth()) { Text(stringResource(label)) }
}

@Composable
private fun Connect(state: PortState, onOpen: (String) -> Unit, onRetry: () -> Unit) {
    if (state.endpoint != null) {
        Section(stringResource(R.string.connect_title)) {
            Body(R.string.connect_run)
            Command(stringResource(R.string.connect_command, state.endpoint.toString()))
        }
        Spacer(Modifier.height(24.dp))
        PairingHelp(state.endpoint.ip)
        Spacer(Modifier.height(16.dp))
    } else if (!state.searching) { // Until the search ends, there's no telling whether this applies
        Section(stringResource(R.string.connect_title)) { Body(R.string.connect_not_found) }
        Spacer(Modifier.height(16.dp))
        Button(onRetry, Modifier.fillMaxWidth()) { Text(stringResource(R.string.retry)) }
    }
    SecondaryButton(R.string.open_wireless) { onOpen(OpenSettingsActivity.WIRELESS) }
}

/** Always shown with a port: the phone can't tell whether the PC is paired, or that connecting failed. */
@Composable
private fun PairingHelp(ip: String) = Section(stringResource(R.string.pair_title)) {
    Body(R.string.pair_why)
    Body(R.string.pair_open)
    Body(R.string.pair_run)
    Command(stringResource(R.string.pair_command, ip))
    Body(R.string.pair_reconnect)
}

@Composable
private fun PowerButtonSetup(ready: Boolean) = Section(stringResource(R.string.toggle_title)) {
    Body(if (ready) R.string.toggle_ready else R.string.toggle_setup)
    if (!ready) Command(stringResource(R.string.grant_command))
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        content()
    }

@Composable
private fun Body(@StringRes text: Int) = Text(
    stringResource(text),
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    style = MaterialTheme.typography.bodyMedium,
)

@Composable
private fun Command(text: String) = SelectionContainer {
    Text(text, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun SecondaryButton(@StringRes label: Int, onClick: () -> Unit) =
    OutlinedButton(onClick, Modifier.fillMaxWidth()) { Text(stringResource(label)) }

/** Wallpaper colours where Android has them, like the widget. */
@Composable
private fun PortPeekTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val colors = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colors, content = content)
}
