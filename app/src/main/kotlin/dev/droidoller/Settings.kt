package dev.droidoller

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.droidoller.core.Axis
import dev.droidoller.core.Button
import dev.droidoller.core.Dsu
import dev.droidoller.core.HapticStyle
import dev.droidoller.core.MotionConfig
import dev.droidoller.core.MotionMode
import dev.droidoller.core.PadState
import dev.droidoller.core.RumblePlayback
import dev.droidoller.core.ServerState
import dev.droidoller.core.ServerStats
import dev.droidoller.core.Settings
import dev.droidoller.core.StickCue
import dev.droidoller.core.StickFeedbackSettings
import dev.droidoller.core.StickFeel
import dev.droidoller.core.Vec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

internal enum class SettingsSection(val label: String) {
    NETWORK("Network"), CONTROLLER("Controller"), FEEDBACK("Feedback"), ABOUT("About"),
}

@Composable
internal fun SettingsScreen(
    activity: MainActivity, stats: ServerStats, addresses: List<String>, wide: Boolean,
    section: SettingsSection, onSectionChange: (SettingsSection) -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.widthIn(max = 1000.dp).fillMaxSize().padding(horizontal = 12.dp)) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (item in SettingsSection.entries) {
                    SelectionChip(item.label, section == item) {
                        activity.calibrating(false)
                        onSectionChange(item)
                    }
                }
            }
            key(section) {
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 12.dp),
                ) {
                    when (section) {
                        SettingsSection.NETWORK -> NetworkSettings(activity, stats, addresses, wide)
                        SettingsSection.CONTROLLER -> ControllerSettings(activity, wide)
                        SettingsSection.FEEDBACK -> FeedbackSettings(activity, wide)
                        SettingsSection.ABOUT -> SettingsColumns(wide, leading = {
                            PanelGroup("${stringResource(R.string.app_name)} 1.4.5") {
                                Hint("An open-source Android touchscreen controller for full-input DSU emulators.")
                                Hint("Android 8.0 and later · DSU protocol 1001 · MIT License")
                                Hint("Runs on your local network. DSU packets are unauthenticated and unencrypted.")
                            }
                        }, trailing = {
                            PanelGroup("Libraries and references") {
                                Hint("AndroidX, Jetpack Compose, Material 3 and Kotlin use Apache 2.0 licenses. The project README lists the protocol references and third-party notices.")
                            }
                        })
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsColumns(
    wide: Boolean,
    trailingFirstOnCompact: Boolean = false,
    leading: @Composable ColumnScope.() -> Unit,
    trailing: @Composable ColumnScope.() -> Unit,
) {
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(.38f), verticalArrangement = Arrangement.spacedBy(10.dp), content = leading)
            Column(Modifier.weight(.62f), verticalArrangement = Arrangement.spacedBy(10.dp), content = trailing)
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (trailingFirstOnCompact) {
                trailing()
                leading()
            } else {
                leading()
                trailing()
            }
        }
    }
}

@Composable
private fun NetworkSettings(activity: MainActivity, stats: ServerStats, addresses: List<String>, wide: Boolean) {
    TransportPicker(activity)
    Spacer(Modifier.height(8.dp))
    val settings = activity.settings
    PanelGroup("Gameplay timing") {
        Toggle("Show touch-to-send timing", settings.showInputTiming) {
            activity.applySettings(settings.copy(showInputTiming = it))
        }
        if (settings.showInputTiming) {
            Hint("Updates once a second. Measures the phone’s input-to-send time before the game receives it.")
        }
    }
    Spacer(Modifier.height(8.dp))
    if (activity.bluetoothMode) {
        BluetoothConnection(activity)
        return
    }
    var port by remember(settings.port) { mutableStateOf(settings.port.toString()) }
    val portNumber = port.toIntOrNull()
    SettingsColumns(wide, leading = {
        Connection(activity, stats, addresses)
    }, trailing = {
        PanelGroup("Network and DSU") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    port, { port = it.filter(Char::isDigit).take(5) }, modifier = Modifier.weight(1f),
                    label = { Text("UDP port") }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = portNumber !in 1..65535,
                )
                TextButton(
                    onClick = { portNumber?.let { activity.applySettings(settings.copy(port = it)) } },
                    enabled = portNumber in 1..65535 && portNumber != settings.port,
                ) { Text("Apply") }
            }
            if (stats.state == ServerState.RUNNING) {
                TextButton(onClick = activity::startServer) { Text("Restart server") }
            }
        }
        PanelGroup("Transmission") {
            Choice("Packet frequency", settings.rate, Dsu.RATES, { "$it Hz" }) {
                activity.applySettings(settings.copy(rate = it))
            }
            Hint("125 Hz is the default. Higher rates can increase battery use.")
        }
    })
}

@Composable
private fun ControllerSettings(activity: MainActivity, wide: Boolean) {
    val profile = activity.profile
    val motion = profile.motion
    fun set(value: MotionConfig) { activity.updateProfile(activity.profile.copy(motion = value)) }
    SettingsColumns(wide, trailingFirstOnCompact = true, leading = {
        PanelGroup("Active profile") {
            Text(profile.name, style = MaterialTheme.typography.titleMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                TextButton(onClick = { activity.show(Screen.PROFILES) }) { Text("Change profile") }
                TextButton(onClick = { activity.show(Screen.EDITOR) }) { Text("Edit layout") }
            }
        }
    }, trailing = {
        PanelGroup("Motion and tilt steering") {
            Choice("Motion mode", motion.mode, MotionMode.entries, {
                when (it) {
                    MotionMode.DISABLED -> "Disabled"
                    MotionMode.NATIVE -> "Native DSU"
                    MotionMode.TILT -> "Tilt steering"
                    MotionMode.BOTH -> "Native and tilt"
                }
            }) { set(motion.copy(mode = it)) }
            if (motion.mode.native && !activity.motion.fullMotion) {
                Hint("Full native motion requires an accelerometer and gyroscope.")
            }
            if (motion.mode.tilt) {
                if (!activity.motion.tiltAvailable) Hint("This phone does not provide a rotation-vector or gravity sensor.")
                Choice("Tilt axis", motion.axis, Axis.entries, ::axisName) { set(motion.copy(axis = it)) }
                Toggle("Invert steering", motion.inverted) { set(motion.copy(inverted = it)) }
                Meter("Tilt range", motion.degrees, 10f..85f, "${motion.degrees.toInt()}°",
                    { set(motion.copy(degrees = it)) })
                Meter("Sensitivity", motion.sensitivity, .25f..3f, factor(motion.sensitivity),
                    { set(motion.copy(sensitivity = it)) })
                Meter("Deadzone", motion.deadzone, 0f.. .6f, percent(motion.deadzone),
                    { set(motion.copy(deadzone = it)) })
                Meter("Smoothing", motion.smoothing, 0f.. .9f, percent(motion.smoothing),
                    { set(motion.copy(smoothing = it)) })
                Hint("Hold the phone upright in your natural playing position before saving neutral.")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (!activity.calibrationOpen) {
                        TextButton(onClick = { activity.calibrating(true) }, enabled = activity.motion.tiltAvailable) {
                            Text("Start calibration")
                        }
                    } else {
                        TextButton(onClick = activity::calibrate) { Text("Save neutral") }
                        TextButton(onClick = { activity.calibrating(false) }) { Text("Done") }
                    }
                    TextButton(onClick = { activity.motion.reset(); activity.inform("Tilt neutral reset.") }) {
                        Text("Reset neutral")
                    }
                }
            }
        }
    })
}

@Composable
private fun FeedbackSettings(activity: MainActivity, wide: Boolean) {
    val settings = activity.settings
    SettingsColumns(wide, trailingFirstOnCompact = true, leading = {
        PanelGroup("Volume button mappings") {
            val options = listOf(null) + Button.entries
            val label: (Button?) -> String = { it?.let { buttonName(it, activity.profile.labels) } ?: "System volume" }
            Choice("Volume up", settings.volumeUp, options, label) { activity.applySettings(settings.copy(volumeUp = it)) }
            Choice("Volume down", settings.volumeDown, options, label) { activity.applySettings(settings.copy(volumeDown = it)) }
            Hint("Volume mappings apply only while playing.")
        }
    }, trailing = {
        PanelGroup("Stick feedback") {
            val feedback = settings.stickFeedback
            fun set(value: StickFeedbackSettings) = activity.applySettings(settings.copy(stickFeedback = value))
            Toggle("Stick haptics", feedback.enabled) { set(feedback.copy(enabled = it)) }
            if (feedback.enabled) {
                if (!settings.haptics) Hint("Turn on Touch haptics to feel the stick cues.")
                Choice("Stick feel", feedback.feel, StickFeel.entries, { it.label }) { set(feedback.copy(feel = it)) }
                Meter("Stick intensity", feedback.strength, .05f..1f, percent(feedback.strength),
                    { set(feedback.copy(strength = it)) })
                Toggle("Floating pickup", feedback.pickup) { set(feedback.copy(pickup = it)) }
                Toggle("Return to center", feedback.center) { set(feedback.copy(center = it)) }
                Toggle("Full analog output", feedback.edge) { set(feedback.copy(edge = it)) }
                Toggle("Straight steering in combined mode", feedback.straight) { set(feedback.copy(straight = it)) }
                if (activity.canVibrate && settings.haptics) FlowRow {
                    for (cue in StickCue.entries) {
                        TextButton(onClick = { activity.stickHaptic(cue, preview = true) }) { Text("Test ${cue.label.lowercase()}") }
                    }
                }
            }
            Toggle("Visual center flash", feedback.visualCenter) { set(feedback.copy(visualCenter = it)) }
        }
        PanelGroup("Haptics and appearance") {
            Toggle("Touch haptics", settings.haptics) { activity.applySettings(settings.copy(haptics = it)) }
            if (settings.haptics) {
                Meter("Haptic intensity", settings.hapticStrength, .05f..1f, percent(settings.hapticStrength),
                    { activity.applySettings(settings.copy(hapticStrength = it)) })
                if (activity.canVibrate) {
                    SectionTitle("Test touch haptics")
                    FlowRow {
                        for (button in listOf(Button.EAST, Button.SOUTH, Button.NORTH, Button.WEST, Button.R, Button.ZR, Button.UP)) {
                            TextButton(onClick = { activity.haptic(HapticStyle.forButton(button)) }) {
                                Text(if (button == Button.UP) "D-pad" else button.label(activity.profile.labels))
                            }
                        }
                    }
                }
            }
            Toggle("Press animations", settings.animations) { activity.applySettings(settings.copy(animations = it)) }
            Meter("Gameplay brightness", settings.brightness, 0f..1f,
                if (settings.brightness == 0f) "System" else percent(settings.brightness),
                { activity.applySettings(settings.copy(brightness = if (it < .02f) 0f else it)) })
        }
        PanelGroup("Game rumble") {
            if (activity.canVibrate) {
                val bluetooth = activity.bluetoothMode
                Toggle(if (bluetooth) "Bluetooth rumble" else "DSU rumble", activity.gameRumbleEnabled) {
                    activity.applySettings(if (bluetooth) settings.copy(bluetoothRumble = it) else settings.copy(gameRumble = it))
                }
                if (activity.gameRumbleEnabled) {
                    Choice("Rumble playback", settings.rumblePlayback, RumblePlayback.entries,
                        { if (it == RumblePlayback.IMMERSIVE) "Immersive" else "Direct" }) {
                        activity.applySettings(settings.copy(rumblePlayback = it))
                    }
                    Hint(if (settings.rumblePlayback == RumblePlayback.IMMERSIVE)
                        "Keeps quiet and sustained effects smooth. In Bluetooth mode it mixes both motors."
                        else "Follows the strongest incoming motor signal.")
                    Meter("Rumble intensity", settings.rumbleStrength, .05f..1f, percent(settings.rumbleStrength),
                        { activity.applySettings(settings.copy(rumbleStrength = it)) })
                    TextButton(onClick = activity::testGameRumble) { Text("Test vibration") }
                }
                Hint(if (bluetooth) "The Bluetooth host must send Switch-compatible rumble reports."
                    else "The emulator must send DSU rumble commands.")
            } else {
                Hint("This device has no vibration motor.")
            }
        }
        TextButton(onClick = { activity.applySettings(Settings()); activity.inform("App settings restored.") }) {
            Text("Reset app settings")
        }
    })
}

@Composable
internal fun Diagnostics(activity: MainActivity, stats: ServerStats, addresses: List<String>, wide: Boolean) {
    var input by remember { mutableStateOf(activity.input.snapshot) }
    var physical by remember { mutableStateOf(emptyMap<String, Vec>()) }
    var combined by remember { mutableStateOf(Vec()) }
    var owner by remember { mutableStateOf<String?>(null) }
    var bluetoothCommands by remember { mutableLongStateOf(0L) }
    var bluetoothNonzero by remember { mutableLongStateOf(0L) }
    var bluetoothRumbleLevel by remember { mutableIntStateOf(0) }
    LaunchedEffect(activity) {
        while (true) {
            input = activity.input.snapshot
            physical = activity.input.physicalPositions()
            combined = activity.input.combinedOutput
            owner = activity.input.combinedOwner
            if (activity.bluetoothMode) {
                bluetoothCommands = activity.bluetoothRumbleCommands
                bluetoothNonzero = activity.bluetoothNonzeroRumbleCommands
                bluetoothRumbleLevel = activity.bluetoothLastRumbleLevel
            }
            delay(66)
        }
    }
    @Composable fun Network(modifier: Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (activity.bluetoothMode) {
                val status = activity.bluetoothStatus
                PanelGroup("Bluetooth HID") {
                    DiagnosticRow("State", status.state.display())
                    DiagnosticRow("Host", status.host ?: "None")
                    DiagnosticRow("Bluetooth rumble commands", bluetoothCommands.toString())
                    DiagnosticRow("Nonzero rumble reports", bluetoothNonzero.toString())
                    DiagnosticRow("Last nonzero level", if (bluetoothNonzero == 0L) "—" else "$bluetoothRumbleLevel / 255")
                    status.error?.let { Text(it, color = Notice, fontSize = 12.sp) }
                    Hint("A host can accept controller input without sending rumble.")
                }
                BluetoothEventLog(activity)
                return@Column
            }
            PanelGroup("DSU network") {
                val seconds = ((System.nanoTime() - stats.lastClientNanos) / 1_000_000_000.0).coerceAtLeast(0.0)
                DiagnosticRow("Local IPv4", addresses.joinToString(" / ").ifEmpty { "Unavailable" })
                DiagnosticRow("UDP port / protocol / slot", "${activity.settings.port} / ${Dsu.VERSION} / ${Dsu.SLOT}")
                DiagnosticRow("Server", stats.state.display())
                DiagnosticRow("Subscriptions", stats.clients.toString())
                DiagnosticRow("Last subscription", if (stats.lastClientNanos == 0L) "None" else "${number(seconds)} s ago")
                DiagnosticRow("Configured cadence", "${activity.settings.rate} Hz")
                DiagnosticRow("Actual stream cadence", "${number(stats.actualHz)} Hz")
                DiagnosticRow("Skipped send ticks", stats.skippedTicks.toString())
                DiagnosticRow("Longest send gap", if (stats.longestSendGapNanos > 0)
                    "${number(stats.longestSendGapNanos / 1_000_000.0)} ms" else "—")
                DiagnosticRow("Sent / received", "${stats.transmitted} / ${stats.received}")
                DiagnosticRow("Invalid / failed TX", "${stats.invalid} / ${stats.failures}")
                DiagnosticRow("Rate limits reached", stats.limited.toString())
                if (activity.settings.gameRumble) {
                    DiagnosticRow("DSU rumble commands", stats.rumbleCommands.toString())
                    DiagnosticRow("Nonzero rumble reports", stats.nonzeroRumbleCommands.toString())
                    DiagnosticRow("Last nonzero level", if (stats.nonzeroRumbleCommands == 0L) "—"
                        else "${stats.lastNonzeroRumbleLevel} / 255")
                }
                stats.error?.let { Text(it, color = Notice, fontSize = 12.sp) }
                Hint("Cadence measures successful UDP send ticks. For network jitter and counter gaps, use the Python client.")
            }
            if (activity.bluetoothAvailable) BluetoothEventLog(activity)
        }
    }
    @Composable fun Inputs(modifier: Modifier) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            PanelGroup("Live controller input") {
                Hint("Touch the layout to inspect the logical state sent to clients.")
                ControllerSurface(activity.profile, Modifier.fillMaxWidth().height(125.dp).background(Ink, RoundedCornerShape(8.dp)),
                    activity, SurfaceMode.GAME)
                InputVisuals(input, activity)
                val motion = input.motion
                DiagnosticRow("Acceleration X / Y / Z (g)", "${number(motion.ax)} / ${number(motion.ay)} / ${number(motion.az)}")
                DiagnosticRow("Pitch / yaw / roll (°/s)", "${number(motion.pitch)} / ${number(motion.yaw)} / ${number(motion.roll)}")
                DiagnosticRow("Combined output", "${number(combined.x)}, ${number(combined.y)}")
                DiagnosticRow("Combined owner", activity.profile.controls.firstOrNull { it.id == owner }
                    ?.let { it.label.ifBlank { it.id } } ?: "None")
                for ((id, position) in physical) {
                    val label = activity.profile.controls.firstOrNull { it.id == id }?.label?.ifBlank { id } ?: id
                    DiagnosticRow(label, "${number(position.x)}, ${number(position.y)}")
                }
            }
        }
    }
    if (wide) Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Network(Modifier.weight(.43f).fillMaxHeight().verticalScroll(rememberScrollState()))
        Inputs(Modifier.weight(.57f).fillMaxHeight().verticalScroll(rememberScrollState()))
    } else Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Network(Modifier.fillMaxWidth())
        Inputs(Modifier.fillMaxWidth())
    }
}

@Composable
private fun BluetoothEventLog(activity: MainActivity) {
    val entries by activity.bluetoothJournal.entries.collectAsState()
    val scope = rememberCoroutineScope()
    var fullLog by rememberSaveable { mutableStateOf(false) }
    var pendingExport by rememberSaveable { mutableStateOf<String?>(null) }
    val writer = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        val report = pendingExport
        pendingExport = null
        if (uri != null && report != null) scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    checkNotNull(activity.contentResolver.openOutputStream(uri, "wt")).use {
                        it.write(report.toByteArray(Charsets.UTF_8))
                    }
                }
            }
            activity.inform(if (result.isSuccess) "Bluetooth log exported." else "Could not export the Bluetooth log.")
        }
    }
    PanelGroup("Bluetooth event log") {
        FlowRow {
            TextButton(onClick = { activity.copy(activity.bluetoothReport(), "Bluetooth log") }) { Text("Copy log") }
            TextButton(onClick = {
                pendingExport = activity.bluetoothReport()
                writer.launch("droidoller-bluetooth-log.txt")
            }) { Text("Export .txt") }
            TextButton(onClick = { fullLog = true }, enabled = entries.isNotEmpty()) { Text("View full log") }
            if (activity.bluetoothMode && activity.bluetoothStatus.canRecoverRegistration) {
                TextButton(onClick = activity::startBluetoothRecovery) { Text("Fix Bluetooth") }
            }
            if (activity.bluetoothMode && activity.bluetoothStatus.state == BluetoothState.ERROR) {
                TextButton(onClick = activity::startBluetooth) { Text("Retry Bluetooth") }
            }
        }
        if (entries.isEmpty()) {
            Hint("Start Bluetooth to record connection and registration events.")
        } else {
            Text(entries.takeLast(5).joinToString("\n"), color = TextMuted, fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodySmall)
        }
    }
    if (fullLog) {
        AlertDialog(onDismissRequest = { fullLog = false }, title = { Text("Bluetooth event log") },
            text = {
                SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
                    Text(entries.joinToString("\n"), fontFamily = FontFamily.Monospace,
                        style = MaterialTheme.typography.bodySmall)
                }
            }, confirmButton = { TextButton(onClick = { fullLog = false }) { Text("Done") } })
    }
}

@Composable
private fun InputVisuals(input: PadState, activity: MainActivity) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        StickPlot("Left", input.lx, input.ly)
        StickPlot("Right", input.rx, input.ry)
        Column(Modifier.weight(1f)) {
            DiagnosticRow("ZL", "${input.pressures[11]} / 255")
            LinearProgressIndicator(progress = { input.pressures[11] / 255f }, modifier = Modifier.fillMaxWidth())
            DiagnosticRow("ZR", "${input.pressures[10]} / 255")
            LinearProgressIndicator(progress = { input.pressures[10] / 255f }, modifier = Modifier.fillMaxWidth())
        }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        for (button in Button.entries) {
            val color = if (input.pressed(button)) Accent else Line
            val shape = RoundedCornerShape(5.dp)
            Text(button.label(activity.profile.labels),
                Modifier.border(1.dp, color, shape).padding(horizontal = 4.dp, vertical = 2.dp),
                color = if (input.pressed(button)) Accent else TextMuted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun StickPlot(label: String, x: Float, y: Float) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(52.dp)) {
            val radius = size.minDimension * .45f
            drawCircle(Outline, radius, style = Stroke(1.3.dp.toPx()))
            drawLine(Line, Offset(center.x - radius, center.y), Offset(center.x + radius, center.y))
            drawLine(Line, Offset(center.x, center.y - radius), Offset(center.x, center.y + radius))
            drawCircle(Accent, 3.5.dp.toPx(), center + Offset(x * radius, -y * radius))
        }
        Text("$label ${number(x)}, ${number(y)}", fontSize = 11.sp, color = TextMuted, fontFamily = FontFamily.Monospace)
    }
}

@Composable
private fun DiagnosticRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, color = TextMuted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
        Text(value, color = TextBright, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

private fun number(value: Number) = String.format(Locale.ROOT, "%.2f", value.toDouble())
