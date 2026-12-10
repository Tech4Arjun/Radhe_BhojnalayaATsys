package com.tech4arjun.messattendance

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("crash", Context.MODE_PRIVATE)
        val old = prefs.getString("log", null)

        Thread.setDefaultUncaughtExceptionHandler { _, e ->
            prefs.edit().putString("log", Log.getStackTraceString(e)).commit()
            android.os.Process.killProcess(android.os.Process.myPid())
            System.exit(10)
        }

        if (old != null) {
            setContent {
                MaterialTheme {
                    CrashScreen(old) {
                        prefs.edit().remove("log").apply()
                        recreate()
                    }
                }
            }
            return
        }

        ThemeState.load(this)
        setContent {
            AppTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    PinGate { AppRoot() }
                }
            }
        }
    }
}

@Composable
fun CrashScreen(log: String, onClear: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().systemBarsPadding().padding(12.dp)) {
        Text("App crashed. Share this log:", style = MaterialTheme.typography.titleMedium)
        Row {
            Button(onClick = {
                val i = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_TEXT, log)
                }
                ctx.startActivity(Intent.createChooser(i, "Share crash log"))
            }) { Text("Share log") }
            Spacer(Modifier.width(8.dp))
            OutlinedButton(onClick = onClear) { Text("Clear and retry") }
        }
        SelectionContainer(Modifier.verticalScroll(rememberScrollState())) {
            Text(log.take(3000), style = MaterialTheme.typography.bodySmall)
        }
    }

sealed class Screen {
    object Tabs : Screen()
    data class Form(val id: Long?) : Screen()
    data class Detail(val id: Long) : Screen()
    data class Attendance(val id: Long, val backTo: Screen) : Screen()
}

@Composable
fun RowScope.NavItem(emoji: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier.weight(1f).fillMaxHeight().clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(50))
                .background(if (selected) cs.primaryContainer else Color.Transparent)
                .padding(horizontal = 14.dp, vertical = 2.dp)
        ) { Text(emoji, fontSize = 20.sp) }
        Text(
            label, fontSize = 11.sp,
            color = if (selected) cs.primary else cs.onSurfaceVariant,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}

// bottom bar with a floating + in the middle (like the reference)
@Composable
fun BottomBar(tab: Int, onTab: (Int) -> Unit, onAdd: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val inset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    Box(Modifier.fillMaxWidth().height(88.dp + inset)) {
        Surface(
            modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth(),
            color = cs.surface,
            shadowElevation = 12.dp,
            shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
        ) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().height(64.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                NavItem("📷", "Scan", tab == 0) { onTab(0) }
                NavItem("👥", "Customers", tab == 1) { onTab(1) }
                Spacer(Modifier.weight(1f))
                NavItem("📊", "Report", tab == 2) { onTab(2) }
                NavItem("⚙️", "Settings", tab == 3) { onTab(3) }
            }
        }
        Box(
            Modifier.align(Alignment.TopCenter).size(56.dp)
                .shadow(8.dp, CircleShape).clip(CircleShape).background(cs.primary)
                .clickable(onClick = onAdd),
            contentAlignment = Alignment.Center
        ) { Text("+", color = cs.onPrimary, fontSize = 30.sp) }
    }
}

@Composable
@Composable
fun AppRoot() {
    var screen by remember { mutableStateOf<Screen>(Screen.Tabs) }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    BackHandler(screen != Screen.Tabs) {
        val s = screen
        screen = if (s is Screen.Attendance) s.backTo else Screen.Tabs
    }

    when (val s = screen) {
        is Screen.Form -> CustomerFormScreen(editId = s.id, onDone = { screen = Screen.Tabs })
        is Screen.Detail -> DetailScreen(
            id = s.id,
            onBack = { screen = Screen.Tabs },
            onCalendar = { screen = Screen.Attendance(s.id, s) }
        )
        is Screen.Attendance -> AttendanceScreen(id = s.id, onBack = { screen = s.backTo })
        Screen.Tabs -> {
            Scaffold(
                contentWindowInsets = WindowInsets(0.dp, 0.dp, 0.dp, 0.dp),
                bottomBar = {
                    BottomBar(
                        tab = tab,
                        onTab = { tab = it },
                        onAdd = { screen = Screen.Form(null) }
                    )
                }
            ) { pad ->
                Box(Modifier.padding(pad).statusBarsPadding()) {
                    when (tab) {
                        0 -> ScanScreen()
                        1 -> CustomersScreen(
                            onOpen = { screen = Screen.Detail(it) },
                            onGoReport = { tab = 2 }
                        )
                        2 -> ReportScreen(
                            onEdit = { screen = Screen.Form(it) },
                            onCalendar = { screen = Screen.Attendance(it, Screen.Tabs) }
                        )
                        else -> SettingsScreen()
                    }
                }
            }
        }
    }
}

@Composable
fun PinGate(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("sec", Context.MODE_PRIVATE) }
    var savedHash by remember { mutableStateOf(prefs.getString("pin_hash", null)) }
    var owner by remember { mutableStateOf(prefs.getString("owner", "") ?: "") }
    var pinLen by remember { mutableIntStateOf(prefs.getInt("pin_len", 4)) }
    var unlocked by rememberSaveable { mutableStateOf(false) }

    var name by remember { mutableStateOf("") }
    var len by remember { mutableIntStateOf(4) }
    var pin by remember { mutableStateOf("") }
    var pin2 by remember { mutableStateOf("") }
    var err by remember { mutableStateOf("") }

    if (unlocked) { content(); return }

    val setup = savedHash == null
    val need = if (setup) len else pinLen
    val cs = MaterialTheme.colorScheme

    Box(Modifier.fillMaxSize().background(cs.primary).systemBarsPadding().padding(20.dp)) {
        Column(
            Modifier.align(Alignment.Center).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                APP_NAME, color = cs.onPrimary, textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold
            )
            Text("Mess attendance", color = cs.onPrimary.copy(alpha = 0.8f))
            Spacer(Modifier.height(24.dp))

            AppCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(20.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        if (setup) "Create your account" else "Welcome back, $owner",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center
                    )
                    if (setup) {
                        AppField(name, { name = it }, "Your name", center = true)
                        Text("PIN length", fontSize = 12.sp, color = cs.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            AppChip("4 digits", len == 4) { len = 4; pin = ""; pin2 = "" }
                            AppChip("6 digits", len == 6) { len = 6; pin = ""; pin2 = "" }
                        }
                    }
                    AppField(
                        pin,
                        { if (it.length <= need && it.all(Char::isDigit)) pin = it },
                        if (setup) "Create PIN" else "Enter PIN",
                        keyboardType = KeyboardType.NumberPassword,
                        visual = PasswordVisualTransformation(),
                        center = true
                    )
                    if (setup) {
                        AppField(
                            pin2,
                            { if (it.length <= need && it.all(Char::isDigit)) pin2 = it },
                            "Confirm PIN",
                            keyboardType = KeyboardType.NumberPassword,
                            visual = PasswordVisualTransformation(),
                            center = true
                        )
                    }
                    if (err.isNotEmpty()) Text(err, color = cs.error)
                    PillButton(
                        if (setup) "Create account" else "Unlock",
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            if (setup) {
                                if (name.isBlank()) {
                                    err = "Enter your name"
                                } else if (pin.length != len) {
                                    err = "PIN must be $len digits"
                                } else if (pin != pin2) {
                                    err = "PINs do not match"
                                } else {
                                    val h = sha256("mess:$pin")
                                    prefs.edit().putString("owner", name.trim()).putInt("pin_len", len)
                                        .putString("pin_hash", h).apply()
                                    owner = name.trim(); pinLen = len; savedHash = h
                                    unlocked = true
                                }
                            } else {
                                if (sha256("mess:$pin") == savedHash) {
                                    unlocked = true
                                } else {
                                    err = "Wrong PIN"; pin = ""
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}
