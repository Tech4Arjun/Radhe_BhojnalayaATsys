package com.tech4arjun.messattendance

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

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

        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { PinGate { AppRoot() } }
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
}

sealed class Screen {
    object Tabs : Screen()
    data class Form(val id: Long?) : Screen()
    data class Detail(val id: Long) : Screen()
}

@Composable
fun AppRoot() {
    var screen by remember { mutableStateOf<Screen>(Screen.Tabs) }
    var tab by rememberSaveable { mutableIntStateOf(0) }

    BackHandler(screen != Screen.Tabs) {
        val s = screen
        screen = if (s is Screen.Form && s.id != null) Screen.Detail(s.id) else Screen.Tabs
    }

    when (val s = screen) {
        is Screen.Form -> CustomerFormScreen(
            editId = s.id,
            onDone = { screen = if (s.id != null) Screen.Detail(s.id) else Screen.Tabs }
        )
        is Screen.Detail -> DetailScreen(
            id = s.id,
            onEdit = { screen = Screen.Form(s.id) },
            onBack = { screen = Screen.Tabs }
        )
        Screen.Tabs -> {
            val tabs = listOf("📷" to "Scan", "👥" to "Customers", "📊" to "Report", "💳" to "Payment")
            Scaffold(bottomBar = {
                NavigationBar {
                    tabs.forEachIndexed { i, t ->
                        NavigationBarItem(
                            selected = tab == i,
                            onClick = { tab = i },
                            icon = { Text(t.first) },
                            label = { Text(t.second) }
                        )
                    }
                }
            }) { pad ->
                Box(Modifier.padding(pad).statusBarsPadding()) {
                    when (tab) {
                        0 -> ScanScreen()
                        1 -> CustomersScreen(
                            onAdd = { screen = Screen.Form(null) },
                            onOpen = { screen = Screen.Detail(it) }
                        )
                        2 -> ReportScreen()
                        else -> PaymentScreen()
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
    val center = LocalTextStyle.current.copy(textAlign = TextAlign.Center)

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            if (setup) "Create your account" else "Welcome back, $owner",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))

        if (setup) {
            OutlinedTextField(
                value = name, onValueChange = { name = it },
                label = { Text("Your name") }, singleLine = true,
                textStyle = center, modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(12.dp))
            Text("PIN length")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = len == 4, onClick = { len = 4; pin = ""; pin2 = "" }, label = { Text("4 digits") })
                FilterChip(selected = len == 6, onClick = { len = 6; pin = ""; pin2 = "" }, label = { Text("6 digits") })
            }
            Spacer(Modifier.height(12.dp))
        }

        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= need && it.all(Char::isDigit)) pin = it },
            label = { Text(if (setup) "Create PIN" else "Enter PIN") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true, textStyle = center, modifier = Modifier.fillMaxWidth()
        )
        if (setup) {
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = pin2,
                onValueChange = { if (it.length <= need && it.all(Char::isDigit)) pin2 = it },
                label = { Text("Confirm PIN") },
                visualTransformation = PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                singleLine = true, textStyle = center, modifier = Modifier.fillMaxWidth()
            )
        }
        if (err.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(err, color = MaterialTheme.colorScheme.error)
        }
        Spacer(Modifier.height(16.dp))
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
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
        }) { Text(if (setup) "Create account" else "Unlock") }
    }
}
