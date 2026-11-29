package com.tech4arjun.messattendance

import android.content.Intent
import android.util.Log
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.selection.SelectionContainer
import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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
    object Add : Screen()
    data class Detail(val id: Long) : Screen()
}

@Composable
fun AppRoot() {
    var screen by remember { mutableStateOf<Screen>(Screen.Tabs) }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    BackHandler(screen != Screen.Tabs) { screen = Screen.Tabs }

    when (val s = screen) {
        Screen.Add -> AddCustomerScreen(onDone = { screen = Screen.Tabs })
        is Screen.Detail -> DetailScreen(s.id, onBack = { screen = Screen.Tabs })
        Screen.Tabs -> Scaffold(bottomBar = {
            NavigationBar {
                listOf("Scan", "Customers", "Report").forEachIndexed { i, t ->
                    NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = {}, label = { Text(t) })
                }
            }
        }) { pad ->
            Box(Modifier.padding(pad).statusBarsPadding()) {
                when (tab) {
                    0 -> ScanScreen()
                    1 -> CustomersScreen(onAdd = { screen = Screen.Add }, onOpen = { screen = Screen.Detail(it) })
                    else -> ReportScreen()
                }
            }
        }
    }
}

@Composable
fun PinGate(content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val prefs = remember { ctx.getSharedPreferences("sec", Context.MODE_PRIVATE) }
    var saved by remember { mutableStateOf(prefs.getString("pin", null)) }
    var unlocked by rememberSaveable { mutableStateOf(false) }
    var input by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }

    if (unlocked) { content(); return }

    Column(Modifier.fillMaxSize().systemBarsPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
        Text(if (saved == null) "Create a 4-digit PIN" else "Enter PIN", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(
            value = input,
            onValueChange = { if (it.length <= 4 && it.all(Char::isDigit)) input = it },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
            singleLine = true
        )
        if (error) Text("Wrong PIN", color = MaterialTheme.colorScheme.error)
        Spacer(Modifier.height(12.dp))
        Button(onClick = {
            if (saved == null && input.length == 4) {
                prefs.edit().putString("pin", input).apply(); saved = input; unlocked = true
            } else if (saved != null && input == saved) unlocked = true
            else error = true
            input = ""
        }) { Text("Continue") }
    }
}
