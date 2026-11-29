package com.tech4arjun.messattendance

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
        setContent {
            MaterialTheme {
                Surface(Modifier.fillMaxSize()) { PinGate { AppRoot() } }
            }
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
