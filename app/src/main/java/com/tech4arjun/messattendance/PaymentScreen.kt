package com.tech4arjun.messattendance

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream


// Unpaid / Cash / Online chips. Online opens your saved payment QR.
@Composable
fun PaymentSection(status: String, onChange: (String) -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val flow = remember { dao.payMethods() }
    val methods by flow.collectAsState(initial = emptyList())
    var showQr by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Payment", style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = status == "UNPAID", onClick = { onChange("UNPAID") }, label = { Text("Unpaid") })
            FilterChip(selected = status == "CASH", onClick = { onChange("CASH") }, label = { Text("Paid: Cash") })
            FilterChip(
                selected = status == "ONLINE",
                onClick = { onChange("ONLINE"); showQr = true },
                label = { Text("Paid: Online") }
            )
        }
        if (status == "ONLINE") {
            OutlinedButton(onClick = { showQr = true }) { Text("Show payment QR") }
        }
    }

    if (showQr) {
        AlertDialog(
            onDismissRequest = { showQr = false },
            title = { Text("Scan to pay") },
            confirmButton = { TextButton(onClick = { showQr = false }) { Text("Close") } },
            text = {
                Column(
                    Modifier.verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (methods.isEmpty()) {
                        Text("No payment QR added yet. Add one in the Payment tab.")
                    } else {
                        val idx = selected.coerceIn(0, methods.size - 1)
                        if (methods.size > 1) {
                            Row(Modifier.horizontalScroll(rememberScrollState())) {
                                methods.forEachIndexed { i, m ->
                                    FilterChip(
                                        selected = i == idx, onClick = { selected = i },
                                        label = { Text(m.label) }, modifier = Modifier.padding(end = 6.dp)
                                    )
                                }
                            }
                        }
                        val bmp = remember(methods[idx].path) { loadBitmap(methods[idx].path) }
                        if (bmp != null) {
                            Image(
                                bmp.asImageBitmap(), contentDescription = "Payment QR",
                                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                                contentScale = ContentScale.Fit
                            )
                        } else {
                            Text("Image not found")
                        }
                    }
                }
            }
        )
    }
}

@Composable
fun PaymentScreen() {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val flow = remember { dao.payMethods() }
    val methods by flow.collectAsState(initial = emptyList())
    var label by remember { mutableStateOf("") }
    var uri by remember { mutableStateOf<Uri?>(null) }
    var msg by remember { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { u -> uri = u }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Payment methods", style = MaterialTheme.typography.headlineSmall)
                Text("Add your UPI / bank QR as an image (PNG, JPG, WEBP...). It opens when you choose Paid: Online.")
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
        items(methods, key = { it.id }) { m ->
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
}
