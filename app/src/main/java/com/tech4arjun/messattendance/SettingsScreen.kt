// package com.tech4arjun.messattendance

// import android.net.Uri
// import android.widget.Toast
// import androidx.activity.compose.BackHandler
// import androidx.activity.compose.rememberLauncherForActivityResult
// import androidx.activity.result.contract.ActivityResultContracts
// import androidx.compose.foundation.Image
// import androidx.compose.foundation.background
// import androidx.compose.foundation.clickable
// import androidx.compose.foundation.isSystemInDarkTheme
// import androidx.compose.foundation.layout.*
// import androidx.compose.foundation.lazy.LazyColumn
// import androidx.compose.foundation.lazy.items
// import androidx.compose.foundation.rememberScrollState
// import androidx.compose.foundation.shape.CircleShape
// import androidx.compose.foundation.shape.RoundedCornerShape
// import androidx.compose.foundation.verticalScroll
// import androidx.compose.material3.*
// import androidx.compose.runtime.*
// import androidx.compose.ui.Alignment
// import androidx.compose.ui.Modifier
// import androidx.compose.ui.draw.clip
// import androidx.compose.ui.graphics.Color
// import androidx.compose.ui.graphics.asImageBitmap
// import androidx.compose.ui.layout.ContentScale
// import androidx.compose.ui.platform.LocalContext
// import androidx.compose.ui.unit.dp
// import androidx.compose.ui.unit.sp
// import kotlinx.coroutines.Dispatchers
// import kotlinx.coroutines.launch
// import kotlinx.coroutines.withContext
// import java.io.File
// import java.io.FileOutputStream

// // ---------- small building blocks ----------

// @Composable
// fun SettingsHeader(title: String, onBack: (() -> Unit)?) {
//     Row(
//         Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 12.dp),
//         verticalAlignment = Alignment.CenterVertically
//     ) {
//         if (onBack != null) {
//             IconButton(onClick = onBack) { Text("←", fontSize = 24.sp) }
//         } else {
//             Spacer(Modifier.width(16.dp))
//         }
//         Text(title, style = MaterialTheme.typography.titleLarge)
//     }
// }

// @Composable
// fun SectionLabel(text: String) {
//     Text(
//         text,
//         style = MaterialTheme.typography.labelLarge,
//         color = MaterialTheme.colorScheme.primary,
//         modifier = Modifier.padding(start = 24.dp, top = 16.dp, bottom = 4.dp)
//     )
// }

// @Composable
// fun IconBubble(emoji: String) {
//     Box(
//         Modifier.size(38.dp).background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
//         contentAlignment = Alignment.Center
//     ) { Text(emoji, fontSize = 18.sp) }
// }

// @Composable
// fun SettingsRow(
//     leading: @Composable () -> Unit,
//     title: String,
//     subtitle: String? = null,
//     onClick: () -> Unit,
//     trailing: @Composable () -> Unit = {
//         Text("›", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
//     }
// ) {
//     Row(
//         Modifier
//             .fillMaxWidth()
//             .padding(horizontal = 12.dp, vertical = 2.dp)
//             .clip(RoundedCornerShape(14.dp))
//             .clickable(onClick = onClick)
//             .padding(horizontal = 12.dp, vertical = 12.dp),
//         verticalAlignment = Alignment.CenterVertically
//     ) {
//         leading()
//         Spacer(Modifier.width(16.dp))
//         Column(Modifier.weight(1f)) {
//             Text(title, style = MaterialTheme.typography.bodyLarge)
//             if (subtitle != null) {
//                 Text(
//                     subtitle, style = MaterialTheme.typography.bodySmall,
//                     color = MaterialTheme.colorScheme.onSurfaceVariant
//                 )
//             }
//         }
//         trailing()
//     }
// }

// // ---------- settings navigation ----------

// @Composable
// fun SettingsScreen() {
//     var page by remember { mutableStateOf("MAIN") }
//     BackHandler(page != "MAIN") { page = "MAIN" }

//     when (page) {
//         "PAYMENT" -> PaymentMethodsPage(onBack = { page = "MAIN" })
//         "THEME" -> ThemePage(onBack = { page = "MAIN" })
//         else -> SettingsMain(onOpen = { page = it })
//     }
// }

// // ---------- main settings list ----------

// @Composable
// fun SettingsMain(onOpen: (String) -> Unit) {
//     val ctx = LocalContext.current
//     val dao = remember { AppDb.get(ctx).dao() }
//     val scope = rememberCoroutineScope()
//     val backupSaver = rememberFileSaver("application/json")
//     var importUri by remember { mutableStateOf<Uri?>(null) }
//     var busy by remember { mutableStateOf(false) }
//     val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
//         if (u != null) importUri = u
//     }

//     val sysDark = isSystemInDarkTheme()
//     val isDark = when (ThemeState.mode) {
//         "DARK" -> true
//         "LIGHT" -> false
//         else -> sysDark
//     }
//     val modeText = when (ThemeState.mode) { "DARK" -> "Dark"; "LIGHT" -> "Light"; else -> "System" }
//     val paletteText = palettes.firstOrNull { it.key == ThemeState.palette }?.label ?: "Purple"

//     Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
//         SettingsHeader("Settings", null)
//         if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

//         SettingsRow(
//             leading = { IconBubble("💳") },
//             title = "Payment methods",
//             subtitle = "Add or remove payment QR codes",
//             onClick = { onOpen("PAYMENT") }
//         )
//         SettingsRow(
//             leading = { IconBubble("🌙") },
//             title = "Dark mode",
//             onClick = {
//                 ThemeState.mode = if (isDark) "LIGHT" else "DARK"
//                 ThemeState.save(ctx)
//             },
//             trailing = {
//                 Switch(
//                     checked = isDark,
//                     onCheckedChange = {
//                         ThemeState.mode = if (it) "DARK" else "LIGHT"
//                         ThemeState.save(ctx)
//                     }
//                 )
//             }
//         )
//         SettingsRow(
//             leading = { IconBubble("🎨") },
//             title = "Theme & colors",
//             subtitle = "$modeText • $paletteText",
//             onClick = { onOpen("THEME") }
//         )

//         SectionLabel("Backup")
//         SettingsRow(
//             leading = { IconBubble("📤") },
//             title = "Export all data",
//             subtitle = "Save customers, history and payment QRs to a file",
//             onClick = {
//                 if (!busy) {
//                     scope.launch {
//                         busy = true
//                         try {
//                             val json = buildBackup(ctx, dao)
//                             backupSaver(
//                                 "Mess_Backup_${todayStr()}.json",
//                                 { out -> out.write(json.toByteArray(Charsets.UTF_8)) },
//                                 { Toast.makeText(ctx, "Backup saved. Keep this file safe.", Toast.LENGTH_LONG).show() }
//                             )
//                         } catch (e: Exception) {
//                             Toast.makeText(ctx, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
//                         }
//                         busy = false
//                     }
//                 }
//             }
//         )
//         SettingsRow(
//             leading = { IconBubble("📥") },
//             title = "Import backup",
//             subtitle = "Restore all data from a backup file",
//             onClick = { if (!busy) importPicker.launch(arrayOf("*/*")) }
//         )
//         Spacer(Modifier.height(24.dp))
//     }

//     importUri?.let { u ->
//         AlertDialog(
//             onDismissRequest = { importUri = null },
//             title = { Text("Import backup?") },
//             text = {
//                 Text("This will REPLACE all current customers, meal history and payment QRs in this app with the data from the backup file.")
//             },
//             confirmButton = {
//                 TextButton(onClick = {
//                     importUri = null
//                     scope.launch {
//                         busy = true
//                         val result = try {
//                             val text = withContext(Dispatchers.IO) {
//                                 ctx.contentResolver.openInputStream(u)?.use { String(it.readBytes(), Charsets.UTF_8) }
//                                     ?: throw IllegalStateException("Cannot open the file")
//                             }
//                             restoreBackup(ctx, dao, text)
//                         } catch (e: Exception) {
//                             "Import failed: ${e.message}"
//                         }
//                         busy = false
//                         Toast.makeText(ctx, result, Toast.LENGTH_LONG).show()
//                     }
//                 }) { Text("Import") }
//             },
//             dismissButton = { TextButton(onClick = { importUri = null }) { Text("Cancel") } }
//         )
//     }
// }

// // ---------- theme page ----------

// @Composable
// fun ThemePage(onBack: () -> Unit) {
//     val ctx = LocalContext.current
//     Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
//         SettingsHeader("Theme", onBack)

//         SectionLabel("Mode")
//         listOf(
//             Triple("SYSTEM", "System default", "📱"),
//             Triple("LIGHT", "Light", "☀️"),
//             Triple("DARK", "Dark", "🌙")
//         ).forEach { (key, name, emoji) ->
//             SettingsRow(
//                 leading = { IconBubble(emoji) },
//                 title = name,
//                 onClick = { ThemeState.mode = key; ThemeState.save(ctx) },
//                 trailing = {
//                     if (ThemeState.mode == key) {
//                         Text("✓", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
//                     }
//                 }
//             )
//         }

//         SectionLabel("Color")
//         palettes.forEach { p ->
//             SettingsRow(
//                 leading = { Box(Modifier.size(38.dp).background(Color(p.lPrimary), CircleShape)) },
//                 title = p.label,
//                 onClick = { ThemeState.palette = p.key; ThemeState.save(ctx) },
//                 trailing = {
//                     if (ThemeState.palette == p.key) {
//                         Text("✓", fontSize = 22.sp, color = MaterialTheme.colorScheme.primary)
//                     }
//                 }
//             )
//         }
//         Spacer(Modifier.height(24.dp))
//     }
// }

// // ---------- payment methods page ----------

// @Composable
// fun PaymentMethodsPage(onBack: () -> Unit) {
//     val ctx = LocalContext.current
//     val dao = remember { AppDb.get(ctx).dao() }
//     val scope = rememberCoroutineScope()
//     val flow = remember { dao.payMethods() }
//     val methods by flow.collectAsState(initial = emptyList())
//     var label by remember { mutableStateOf("") }
//     var uri by remember { mutableStateOf<Uri?>(null) }
//     var msg by remember { mutableStateOf("") }
//     val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
//         if (u != null) uri = u
//     }

//     LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 24.dp)) {
//         item { SettingsHeader("Payment methods", onBack) }
//         item {
//             Text(
//                 "Add your UPI / bank QR as an image. It opens when you choose Paid: Online.",
//                 style = MaterialTheme.typography.bodyMedium,
//                 modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
//             )
//         }
//         item {
//             Card(Modifier.fillMaxWidth().padding(16.dp)) {
//                 Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
//                     Text("Add new QR", style = MaterialTheme.typography.titleMedium)
//                     OutlinedTextField(
//                         value = label, onValueChange = { label = it },
//                         label = { Text("Name (e.g. PhonePe, GPay)") },
//                         singleLine = true, modifier = Modifier.fillMaxWidth()
//                     )
//                     OutlinedButton(onClick = { picker.launch("image/*") }, modifier = Modifier.fillMaxWidth()) {
//                         Text(if (uri == null) "Choose QR image" else "Image selected ✓ (tap to change)")
//                     }
//                     Button(
//                         enabled = label.isNotBlank() && uri != null,
//                         modifier = Modifier.fillMaxWidth(),
//                         onClick = {
//                             uri?.let { u ->
//                                 scope.launch {
//                                     val path = withContext(Dispatchers.IO) {
//                                         try {
//                                             val dir = File(ctx.filesDir, "pay")
//                                             dir.mkdirs()
//                                             val f = File(dir, "pay_${System.currentTimeMillis()}")
//                                             ctx.contentResolver.openInputStream(u)?.use { input ->
//                                                 FileOutputStream(f).use { out -> input.copyTo(out) }
//                                             }
//                                             if (f.length() > 0 && loadBitmap(f.absolutePath) != null) {
//                                                 f.absolutePath
//                                             } else {
//                                                 f.delete()
//                                                 null
//                                             }
//                                         } catch (e: Exception) {
//                                             null
//                                         }
//                                     }
//                                     if (path != null) {
//                                         dao.insertPay(PayMethod(label = label.trim(), path = path))
//                                         label = ""
//                                         uri = null
//                                         msg = "Saved"
//                                     } else {
//                                         msg = "Could not read that image"
//                                     }
//                                 }
//                             }
//                         }
//                     ) { Text("Save payment method") }
//                     if (msg.isNotEmpty()) Text(msg)
//                 }
//             }
//         }
//         items(methods, key = { "p${it.id}" }) { m ->
//             Card(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp)) {
//                 Column(
//                     Modifier.fillMaxWidth().padding(12.dp),
//                     horizontalAlignment = Alignment.CenterHorizontally,
//                     verticalArrangement = Arrangement.spacedBy(8.dp)
//                 ) {
//                     Text(m.label, style = MaterialTheme.typography.titleMedium)
//                     val bmp = remember(m.path) { loadBitmap(m.path, 700) }
//                     if (bmp != null) {
//                         Image(
//                             bmp.asImageBitmap(), contentDescription = m.label,
//                             modifier = Modifier.heightIn(max = 240.dp), contentScale = ContentScale.Fit
//                         )
//                     }
//                     OutlinedButton(onClick = {
//                         scope.launch {
//                             File(m.path).delete()
//                             dao.deletePay(m.id)
//                         }
//                     }) { Text("Delete") }
//                 }
//             }
//         }
//     }
// }

package com.tech4arjun.messattendance

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@Composable
fun SettingsRow(
    emoji: String,
    color: Color,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit = {
        Text("›", fontSize = 24.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
) {
    AppCard(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            IconTile(emoji, color, 42.dp)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Medium)
                if (subtitle != null) {
                    Text(subtitle, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            trailing()
        }
    }
}

@Composable
fun SettingsScreen() {
    var page by remember { mutableStateOf("MAIN") }
    BackHandler(page != "MAIN") { page = "MAIN" }

    when (page) {
        "PAYMENT" -> PaymentMethodsPage(onBack = { page = "MAIN" })
        "THEME" -> ThemePage(onBack = { page = "MAIN" })
        else -> SettingsMain(onOpen = { page = it })
    }
}

@Composable
fun SettingsMain(onOpen: (String) -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val backupSaver = rememberFileSaver("application/json")
    var importUri by remember { mutableStateOf<Uri?>(null) }
    var busy by remember { mutableStateOf(false) }
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { u ->
        if (u != null) importUri = u
    }

    val sysDark = isSystemInDarkTheme()
    val isDark = when (ThemeState.mode) {
        "DARK" -> true
        "LIGHT" -> false
        else -> sysDark
    }
    val modeText = when (ThemeState.mode) { "DARK" -> "Dark"; "LIGHT" -> "Light"; else -> "System" }
    val paletteText = palettes.firstOrNull { it.key == ThemeState.palette }?.label ?: "Purple"

    val doExport: () -> Unit = {
        if (!busy) {
            scope.launch {
                busy = true
                try {
                    val json = buildBackup(ctx, dao)
                    backupSaver(
                        "Mess_Backup_${todayStr()}.json",
                        { out -> out.write(json.toByteArray(Charsets.UTF_8)) },
                        { Toast.makeText(ctx, "Backup saved. Keep this file safe.", Toast.LENGTH_LONG).show() }
                    )
                } catch (e: Exception) {
                    Toast.makeText(ctx, "Export failed: ${e.message}", Toast.LENGTH_LONG).show()
                }
                busy = false
            }
        }
    }

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ScreenHeader("Customize your app", "Settings")
        if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())

        // banner (like the "Upgrade to Premium" card)
        AppCard(Modifier.fillMaxWidth(), color = cs.primary) {
            Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Back up your data", color = cs.onPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(
                        "Save customers, history and payment QRs in one file",
                        color = cs.onPrimary.copy(alpha = 0.85f), fontSize = 12.sp
                    )
                    Spacer(Modifier.height(12.dp))
                    PillButton("Export now", doExport, kind = "WHITE", compact = true)
                }
                Spacer(Modifier.width(12.dp))
                Text("💾", fontSize = 44.sp)
            }
        }

        SectionHeader("General")
        SettingsRow("💳", cs.primary, "Payment methods", "Add or remove payment QR codes", { onOpen("PAYMENT") })
        SettingsRow(
            "🌙", AccentTeal, "Dark mode",
            onClick = {
                ThemeState.mode = if (isDark) "LIGHT" else "DARK"
                ThemeState.save(ctx)
            },
            trailing = {
                Switch(
                    checked = isDark,
                    onCheckedChange = {
                        ThemeState.mode = if (it) "DARK" else "LIGHT"
                        ThemeState.save(ctx)
                    }
                )
            }
        )
        SettingsRow("🎨", AccentYellow, "Theme & colors", "$modeText • $paletteText", { onOpen("THEME") })

        SectionHeader("Backup")
        SettingsRow("📤", AccentPink, "Export all data", "Save everything to a backup file", { doExport() })
        SettingsRow(
            "📥", AccentTeal, "Import backup", "Restore all data from a backup file",
            { if (!busy) importPicker.launch(arrayOf("*/*")) }
        )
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
                        val result = try {
                            val text = withContext(Dispatchers.IO) {
                                ctx.contentResolver.openInputStream(u)?.use { String(it.readBytes(), Charsets.UTF_8) }
                                    ?: throw IllegalStateException("Cannot open the file")
                            }
                            restoreBackup(ctx, dao, text)
                        } catch (e: Exception) {
                            "Import failed: ${e.message}"
                        }
                        busy = false
                        Toast.makeText(ctx, result, Toast.LENGTH_LONG).show()
                    }
                }) { Text("Import") }
            },
            dismissButton = { TextButton(onClick = { importUri = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun ThemePage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val cs = MaterialTheme.colorScheme
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        BackHeader("Theme", onBack)
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            SectionHeader("Mode")
            listOf(
                Triple("SYSTEM", "System default", "📱"),
                Triple("LIGHT", "Light", "☀️"),
                Triple("DARK", "Dark", "🌙")
            ).forEach { (key, name, emoji) ->
                SettingsRow(
                    emoji, cs.primary, name,
                    onClick = { ThemeState.mode = key; ThemeState.save(ctx) },
                    trailing = {
                        if (ThemeState.mode == key) Text("✓", fontSize = 22.sp, color = cs.primary)
                    }
                )
            }
            SectionHeader("Color")
            palettes.forEach { p ->
                SettingsRow(
                    "", Color(p.lPrimary), p.label,
                    onClick = { ThemeState.palette = p.key; ThemeState.save(ctx) },
                    trailing = {
                        if (ThemeState.palette == p.key) Text("✓", fontSize = 22.sp, color = cs.primary)
                    }
                )
            }
        }
    }
}

@Composable
fun PaymentMethodsPage(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val cs = MaterialTheme.colorScheme
    val flow = remember { dao.payMethods() }
    val methods by flow.collectAsState(initial = emptyList())
    var label by remember { mutableStateOf("") }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var msg by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u ->
        if (u != null) uri = u
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item { BackHeader("Payment methods", onBack) }
        item {
            Text(
                "Add your UPI / bank QR as an image. It opens when you choose Paid: Online.",
                color = cs.onSurfaceVariant, modifier = Modifier.padding(horizontal = 4.dp)
            )
        }
        item {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Add new QR", fontWeight = FontWeight.SemiBold)
                    AppField(label, { label = it }, "Name (e.g. PhonePe, GPay)")
                    PillButton(
                        if (uri == null) "Choose QR image" else "Image selected ✓ (tap to change)",
                        { picker.launch("image/*") }, Modifier.fillMaxWidth(), kind = "SOFT"
                    )
                    PillButton(
                        "Save payment method",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = label.isNotBlank() && uri != null,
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
                    )
                    if (msg.isNotEmpty()) Text(msg, color = cs.onSurfaceVariant)
                }
            }
        }
        items(methods, key = { "p${it.id}" }) { m ->
            AppCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(m.label, fontWeight = FontWeight.SemiBold)
                    val bmp = remember(m.path) { loadBitmap(m.path, 700) }
                    if (bmp != null) {
                        Image(
                            bmp.asImageBitmap(), contentDescription = m.label,
                            modifier = Modifier.heightIn(max = 240.dp), contentScale = ContentScale.Fit
                        )
                    }
                    PillButton("Delete", {
                        scope.launch {
                            File(m.path).delete()
                            dao.deletePay(m.id)
                        }
                    }, kind = "DANGER", compact = true)
                }
            }
        }
    }
}
