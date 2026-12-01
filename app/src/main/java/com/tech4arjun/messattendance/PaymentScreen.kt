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

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType

// Unpaid / Cash / Online. Unpaid can remember an amount. Online opens your saved payment QR.
@Composable
fun PaymentSection(
    status: String,
    onChange: (String) -> Unit,
    amount: String = "",
    onAmountChange: ((String) -> Unit)? = null
) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val flow = remember { dao.payMethods() }
    val methods by flow.collectAsState(initial = emptyList())
    var showQr by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(0) }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Payment", fontWeight = FontWeight.SemiBold)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppChip("Unpaid", status == "UNPAID") { onChange("UNPAID") }
            AppChip("Paid: Cash", status == "CASH") { onChange("CASH") }
            AppChip("Paid: Online", status == "ONLINE") { onChange("ONLINE"); showQr = true }
        }
        if (status == "UNPAID" && onAmountChange != null) {
            AppField(
                value = amount,
                onValueChange = { onAmountChange(it.filter(Char::isDigit).take(9)) },
                label = "Amount due (₹)",
                keyboardType = KeyboardType.Number
            )
        }
        if (status == "ONLINE") {
            PillButton("Show payment QR", { showQr = true }, kind = "SOFT")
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
                        Text("No payment QR added yet. Add one in Settings.")
                    } else {
                        val idx = selected.coerceIn(0, methods.size - 1)
                        if (methods.size > 1) {
                            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                methods.forEachIndexed { i, m -> AppChip(m.label, i == idx) { selected = i } }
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
