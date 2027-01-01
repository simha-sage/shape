package com.simhasage.shape.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.simhasage.shape.Backup
import com.simhasage.shape.Keys
import com.simhasage.shape.Plan
import com.simhasage.shape.Prefs
import com.simhasage.shape.Reminder
import com.simhasage.shape.ShapeApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val timeFormat = DateTimeFormatter.ofPattern("h:mm a", Locale.ENGLISH)

@Composable
fun SettingsScreen(app: ShapeApp, prefs: Prefs) {
    val type = MaterialTheme.typography
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var page by rememberSaveable { mutableStateOf<String?>(null) }
    var dialog by rememberSaveable { mutableStateOf<String?>(null) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var loaded by remember { mutableStateOf<Backup.Data?>(null) }

    val saveFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) scope.launch {
            message = runCatching {
                val text = app.repo.backup()
                withContext(Dispatchers.IO) { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray()) } }
            }.fold({ "Backup saved." }, { "The backup could not be saved. Please try another folder." })
        }
    }
    val loadFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            runCatching {
                withContext(Dispatchers.IO) { Backup.read(context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }) }
            }.onSuccess { loaded = it }.onFailure { message = "This file is not a Shape backup. Nothing was changed." }
        }
    }

    BackHandler(page != null) { page = null }
    AnimatedContent(page, label = "settings") { p ->
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            Text(
                when (p) { "safety" -> "Safety"; "phone" -> "Phone settings"; else -> "Settings" },
                Modifier.padding(start = 4.dp, top = 8.dp), style = type.headlineLarge,
            )
            when (p) {
                "safety" -> { SafetyText(); BigButton("Back", Modifier.fillMaxWidth(), quiet = true) { page = null } }
                "phone" -> { PhoneSteps(); BigButton("Back", Modifier.fillMaxWidth(), quiet = true) { page = null } }
                else -> {
                    Card {
                        SettingRow("Start date", prefs.start.long() + prefs.start.format(DateTimeFormatter.ofPattern(" yyyy"))) { dialog = "start" }
                    }
                    Card {
                        Text("Rest time", style = type.titleMedium)
                        Stepper(
                            "${prefs.restSeconds} s", "60 to 90 seconds", "rest", Modifier.fillMaxWidth(),
                            { app.save { repo.set(Keys.REST, "${(repo.prefsNow().restSeconds - 5).coerceAtLeast(60)}") } },
                            { app.save { repo.set(Keys.REST, "${(repo.prefsNow().restSeconds + 5).coerceAtMost(90)}") } },
                        )
                    }
                    Card {
                        SwitchRow("Daily line", prefs.reminderOn) { on -> app.save { repo.set(Keys.REMINDER_ON, "$on"); Reminder.schedule(this) } }
                        if (prefs.reminderOn) SettingRow("Time", prefs.reminderTime.format(timeFormat)) { dialog = "time" }
                        SwitchRow("Timer sound", prefs.sound) { on -> app.save { repo.set(Keys.SOUND, "$on") } }
                        if (!prefs.sound) Text("The phone still vibrates.", color = Soft, style = type.bodySmall)
                    }
                    Card {
                        BigButton("Save backup", Modifier.fillMaxWidth()) { saveFile.launch("shape-backup-${LocalDate.now()}.json") }
                        BigButton("Load backup", Modifier.fillMaxWidth(), quiet = true) { loadFile.launch(arrayOf("application/json", "application/octet-stream", "text/plain")) }
                    }
                    Card {
                        SettingRow("Safety notes", "From your plan") { page = "safety" }
                        SettingRow("Phone settings", "So the timer rings on time") { page = "phone" }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }

    when (dialog) {
        "start" -> StartDateDialog(prefs.start, { dialog = null }) { d -> dialog = null; app.save { repo.set(Keys.START, "$d"); Reminder.schedule(this) } }
        "time" -> TimeDialog(prefs.reminderTime, { dialog = null }) { t -> dialog = null; app.save { repo.set(Keys.REMINDER_TIME, "$t"); Reminder.schedule(this) } }
    }
    message?.let { Ask(it, "OK", null, { message = null }) { message = null } }
    loaded?.let { data ->
        Ask("Load this backup? It has ${data.sessions.count { it.finishedAt != null }} finished days. It replaces everything that is in the app now.", "Load", "Cancel", { loaded = null }) {
            loaded = null
            app.save {
                timers.stop()
                val ok = runCatching { repo.restore(data) }.isSuccess
                Reminder.schedule(this)
                message = if (ok) "Backup loaded." else "The backup could not be loaded. Nothing was changed."
            }
        }
    }
}

@Composable
private fun SettingRow(title: String, value: String, click: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 60.dp).clickable(onClick = click), verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f)) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Text(value, color = LightGreen, style = MaterialTheme.typography.bodyMedium)
    }
    Ic(com.simhasage.shape.R.drawable.ic_next, null, tint = Soft)
}

@Composable
private fun SwitchRow(title: String, on: Boolean, change: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 60.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
    Switch(on, change, colors = SwitchDefaults.colors(checkedTrackColor = Green, checkedThumbColor = Cream))
}

@Composable
private fun Ask(text: String, yes: String, no: String?, dismiss: () -> Unit, confirm: () -> Unit) = AlertDialog(
    onDismissRequest = dismiss,
    confirmButton = { DialogButton(yes, confirm) },
    dismissButton = no?.let { { DialogButton(it, dismiss) } },
    text = { Text(text, style = MaterialTheme.typography.bodyLarge, color = Cream) },
    containerColor = PanelHigh,
)

@Composable
private fun DialogButton(text: String, click: () -> Unit) =
    TextButton(click) { Text(text, color = LightGreen, style = MaterialTheme.typography.labelLarge) }

/** Only Mondays, because every plan week starts on a Monday. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun StartDateDialog(now: LocalDate, dismiss: () -> Unit, save: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        now.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) =
                Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).dayOfWeek == DayOfWeek.MONDAY
        },
    )
    DatePickerDialog(
        dismiss,
        { DialogButton("Save") { state.selectedDateMillis?.let { save(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) } ?: dismiss() } },
        dismissButton = { DialogButton("Cancel", dismiss) },
    ) { DatePicker(state, title = { Text("Choose a Monday", Modifier.padding(24.dp, 16.dp, 24.dp, 0.dp), style = MaterialTheme.typography.bodyMedium) }) }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimeDialog(now: LocalTime, dismiss: () -> Unit, save: (LocalTime) -> Unit) {
    val state = rememberTimePickerState(now.hour, now.minute, false)
    AlertDialog(
        dismiss, { DialogButton("Save") { save(LocalTime.of(state.hour, state.minute)) } },
        dismissButton = { DialogButton("Cancel", dismiss) }, text = { TimePicker(state) }, containerColor = PanelHigh,
    )
}

// ---- First start ----

@Composable
fun Onboarding(finish: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(page > 0) { page-- }
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(16.dp)) {
        AnimatedContent(page, Modifier.weight(1f), label = "first") { p ->
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()), Arrangement.spacedBy(14.dp)) {
                Text(if (p == 0) "Safety" else "Phone settings", Modifier.padding(4.dp), style = MaterialTheme.typography.headlineLarge)
                if (p == 0) SafetyText() else PhoneSteps()
            }
        }
        BigButton(if (page == 0) "I have read this" else "Finish", Modifier.fillMaxWidth().padding(top = 12.dp)) { if (page == 0) page = 1 else finish() }
    }
}

@Composable
private fun SafetyText() = Plan.safety.forEach { Card { Text(it, style = MaterialTheme.typography.bodyLarge) } }

@Composable
private fun PhoneSteps() {
    val context = LocalContext.current
    val type = MaterialTheme.typography
    var allowed by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
    }
    var asked by rememberSaveable { mutableStateOf(false) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it; asked = true }
    Text("iQOO phones close apps in the background. Do these three steps so the timer and the daily line come on time.", Modifier.padding(4.dp), style = type.bodyLarge)
    Card {
        Text("1. Notifications", style = type.titleMedium)
        Text("They show the time left and the daily line.", color = Soft, style = type.bodyMedium)
        if (allowed) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { DoneMark(true); Text("Allowed", style = type.titleMedium) }
        else BigButton("Allow notifications", Modifier.fillMaxWidth()) {
            if (asked) context.open(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName))
            else ask.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    Card {
        Text("2. Autostart", style = type.titleMedium)
        Text("Find Shape in the list and turn Autostart on. If you do not see the list, open Settings, Apps, Autostart.", color = Soft, style = type.bodyMedium)
        BigButton("Open Autostart", Modifier.fillMaxWidth(), quiet = true) { PhoneScreens.open(context, PhoneScreens.autostart) }
    }
    Card {
        Text("3. High background power use", style = type.titleMedium)
        Text("Find Shape and allow it. If you do not see the list, open Settings, Battery, Background power consumption management, Shape, and choose “Don’t restrict”.", color = Soft, style = type.bodyMedium)
        BigButton("Open battery settings", Modifier.fillMaxWidth(), quiet = true) { PhoneScreens.open(context, PhoneScreens.battery) }
    }
}

private fun Context.open(i: Intent): Boolean = runCatching { startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

/** Funtouch OS screens. Their names differ between versions, so each is tried in turn; the app's own page always works. */
private object PhoneScreens {
    val autostart = listOf(
        "com.vivo.permissionmanager" to "com.vivo.permissionmanager.activity.BgStartUpManagerActivity",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.BgStartUpManager",
        "com.iqoo.secure" to "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity",
    )
    val battery = listOf(
        "com.vivo.abe" to "com.vivo.applicationbehaviorengine.ui.ExcessivePowerManagerActivity",
        "com.iqoo.powersaving" to "com.iqoo.powersaving.PowerSavingManagerActivity",
    )

    fun open(c: Context, screens: List<Pair<String, String>>) {
        screens.any { (p, a) -> c.open(Intent().setComponent(ComponentName(p, a))) } ||
            c.open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, "package:${c.packageName}".toUri()))
    }
}
