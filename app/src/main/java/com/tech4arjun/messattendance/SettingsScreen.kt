package com.tech4arjun.messattendance

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun SettingsScreen() {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val backupSaver = rememberFileSaver("application/json")
    val flow = remember { dao.payMethods() }
    val methods by flow.collectAsState(initial = emptyList())

    var label by remember { mutableStateOf("") }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var msg by remember { mutableStateOf("") }
    var backupMsg by remember { mutableStateOf("") }
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) uri = u
    }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) importUri = u
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { Text("Settings", style = MaterialTheme.typography.headlineSmall) }

        // ---------- theme ----------
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Theme", style = MaterialTheme.typography.titleMedium)
                    Text("Mode")
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("SYSTEM" to "System", "LIGHT" to "Light", "DARK" to "Dark").forEach { (k, v) ->
                            FilterChip(
                                selected = ThemeState.mode == k,
                                onClick = { ThemeState.mode = k; ThemeState.save(ctx) },
                                label = { Text(v) }
                            )
                        }
                    }
                    Text("Color")
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        palettes.forEach { p ->
                            FilterChip(
                                selected = ThemeState.palette == p.key,
                                onClick = { ThemeState.palette = p.key; ThemeState.save(ctx) },
                                label = { Text(p.label) },
                                leadingIcon = {
                                    Box(Modifier.size(14.dp).background(Color(p.lPrimary), CircleShape))
                                }
                            )
                        }
                    }
                }
            }
        }

        // ---------- backup ----------
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Backup", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Export saves ALL data (customers, meal history, payment QRs) in one file. " +
                            "Import it in a new install to get everything back, including working customer QR codes.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                    Button(
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            scope.launch {
                                busy = true
                                try {
                                    val json = buildBackup(ctx, dao)
                                    backupSaver(
                                        "Mess_Backup_${todayStr()}.json",
                                        { out -> out.write(json.toByteArray(Charsets.UTF_8)) },
                                        { backupMsg = "Backup saved. Keep this file safe and private." }
                                    )
                                } catch (e: Exception) {
                                    backupMsg = "Export failed: ${e.message}"
                                }
                                busy = false
                            }
                        }
                    ) { Text("Export all data (backup)") }
                    OutlinedButton(
                        enabled = !busy,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = { importPicker.launch(arrayOf("*/*")) }
                    ) { Text("Import backup (restore)") }
                    if (backupMsg.isNotEmpty()) Text(backupMsg)
                }
            }
        }

        // ---------- payment methods ----------
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Payment methods", style = MaterialTheme.typography.titleLarge)
                Text("Add your UPI / bank QR as an image. It opens when you choose Paid: Online.")
            }
        }
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Add new QR", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = label, onValueChange = { label = it },
                        label = { Text("Name (e.g. PhonePe, GPay)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
                        Text(if (uri == null) "Choose QR image" else "Image selected ✓ (tap to change)")
                    }
                    Button(
                        enabled = label.isNotBlank() && uri != null,
                        modifier = Modifier.fillMaxWidth(),
                        onClick = {
                            uri?.let { u ->
                                scope.launch {
                                    val path = withContext(Dispatchers.IO) {
                                        try {
                                            val dir = File(ctx.filesDir, "pay")
                                            dir.mkdirs()
                                            val f = File(dir, "pay_${System.currentTimeMillis()}")
                                            ctx.contentResolver.openInputStream(u)?.use { input ->
                                                FileOutputStream(f).use { out -> input.copyTo(out) }
                                            }
                                            if (f.length() > 0 && loadBitmap(f.absolutePath) != null) {
                                                f.absolutePath
                                            } else {
                                                f.delete()
                                                null
                                            }
                                        } catch (e: Exception) {
                                            null
                                        }
                                    }
                                    if (path != null) {
                                        dao.insertPay(PayMethod(label = label.trim(), path = path))
                                        label = ""
                                        uri = null
                                        msg = "Saved"
                                    } else {
                                        msg = "Could not read that image"
                                    }
                                }
                            }
                        }
                    ) { Text("Save payment method") }
                    if (msg.isNotEmpty()) Text(msg)
                }
            }
        }
        items(methods, key = { "p${it.id}" }) { m ->
            Card(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(m.label, style = MaterialTheme.typography.titleMedium)
                    val bmp = remember(m.path) { loadBitmap(m.path, 700) }
                    if (bmp != null) {
                        Image(
                            bmp.asImageBitmap(), contentDescription = m.label,
                            modifier = Modifier.heightIn(max = 240.dp), contentScale = ContentScale.Fit
                        )
                    }
                    OutlinedButton(onClick = {
                        scope.launch {
                            File(m.path).delete()
                            dao.deletePay(m.id)
                        }
                    }) { Text("Delete") }
                }
            }
        }
    }

    importUri?.let { u ->
        AlertDialog(
            onDismissRequest = { importUri = null },
            title = { Text("Import backup?") },
            text = {
                Text("This will REPLACE all current customers, meal history and payment QRs in this app with the data from the backup file.")
            },
            confirmButton = {
                TextButton(onClick = {
                    importUri = null
                    scope.launch {
                        busy = true
                        backupMsg = try {
                            val text = withContext(Dispatchers.IO) {
                                ctx.contentResolver.openInputStream(u)?.use { String(it.readBytes(), Charsets.UTF_8) }
                                    ?: throw IllegalStateException("Cannot open the file")
                            }
                            restoreBackup(ctx, dao, text)
                        } catch (e: Exception) {
                            "Import failed: ${e.message}"
                        }
                        busy = false
                    }
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { importUri = null }) { Text("Cancel") } }
        )
    }
}
