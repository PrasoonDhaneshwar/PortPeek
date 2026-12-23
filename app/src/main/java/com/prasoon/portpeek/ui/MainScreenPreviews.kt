package com.prasoon.portpeek.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.PreviewLightDark
import com.prasoon.portpeek.R
import com.prasoon.portpeek.data.Endpoint
import com.prasoon.portpeek.data.PortState
import com.prasoon.portpeek.data.SetupStep

/** One preview for each state the screen can be in. Open this file in Split or Design view. */
@Composable
private fun Preview(state: PortState) =
    MainScreen(state, R.string.step_developer, onOpen = {}, onRetry = {}, onAddWidget = {})

private val endpoint = Endpoint("192.168.1.20", 39341)

@PreviewLightDark
@Composable
fun DeveloperOptionsPreview() = Preview(PortState(SetupStep.DEVELOPER_OPTIONS, false))

@PreviewLightDark
@Composable
fun WifiPreview() = Preview(PortState(SetupStep.WIFI, false))

@PreviewLightDark
@Composable
fun WirelessDebuggingPreview() = Preview(PortState(SetupStep.WIRELESS_DEBUGGING, false))

@PreviewLightDark
@Composable
fun SearchingPreview() = Preview(PortState(SetupStep.DONE, true, searching = true))

@PreviewLightDark
@Composable
fun FoundPreview() = Preview(PortState(SetupStep.DONE, true, endpoint))

@PreviewLightDark
@Composable
fun FoundCanTogglePreview() = Preview(PortState(SetupStep.DONE, true, endpoint, canToggle = true))

@PreviewLightDark
@Composable
fun NotFoundPreview() = Preview(PortState(SetupStep.DONE, true))
