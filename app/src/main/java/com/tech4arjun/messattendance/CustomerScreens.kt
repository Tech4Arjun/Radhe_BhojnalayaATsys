package com.tech4arjun.messattendance

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun CustomersScreen(onAdd: () -> Unit, onOpen: (Long) -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val flow = remember { dao.customers() }
    val all by flow.collectAsState(initial = emptyList())
    var f by remember { mutableStateOf(CustFilter()) }
    var renewFor by remember { mutableStateOf<Customer?>(null) }
    val list = applyFilter(all, f)

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item { FilterBar(f = f, onChange = { f = it }, months = expiryMonths(all)) }
            item { Text("${list.size} of ${all.size} customers", style = MaterialTheme.typography.bodySmall) }
            if (all.isEmpty()) {
                item { Text("No customers yet. Tap + Add customer.") }
            }
            items(list, key = { "c${it.id}" }) { c ->
                val left = daysLeft(c.endDate)
                val st = statusText(c)
                Card(Modifier.fillMaxWidth().clickable { onOpen(c.id) }) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(c.name, style = MaterialTheme.typography.titleMedium)
                            Text(c.phone, style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.height(6.dp))
                            KeyValue("Meal plan", planLabel(c.plan))
                            KeyValue("Period", "${pretty(c.startDate)} - ${pretty(c.endDate)}")
                            KeyValue(
                                "Status",
                                st + (if (left > 0) " ($left days left)" else ""),
                                warn = st != "Active" || left <= 3
                            )
                            KeyValue("Payment", payLabel(c.payStatus), warn = c.payStatus == "UNPAID")
                        }
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = { renewFor = c },
                            contentPadding = PaddingValues(horizontal = 12.dp)
                        ) { Text("Renew") }
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onAdd, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Text("+ Add customer") }
    }

    renewFor?.let { c ->
        val (ns, ne) = renewPeriod(c)
        AlertDialog(
            onDismissRequest = { renewFor = null },
            title = { Text("Renew ${c.name}?") },
            text = { Text("New period: ${pretty(ns)} to ${pretty(ne)}.\nPayment will be set to Unpaid.") },
            confirmButton = {
                TextButton(onClick = {
                    renewFor = null
                    scope.launch {
                        dao.updateCustomer(
                            c.copy(startDate = ns.toString(), endDate = ne.toString(), payStatus = "UNPAID")
                        )
                    }
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { renewFor = null }) { Text("Cancel") } }
        )
    }
}

@Composable
fun CustomerFormScreen(editId: Long?, onDone: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()

    var existing by remember { mutableStateOf<Customer?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var diet by remember { mutableStateOf("Veg") }
    var plan by remember { mutableStateOf("DOUBLE") }
    var start by remember { mutableStateOf(LocalDate.now()) }
    var end by remember { mutableStateOf(calendarEnd(LocalDate.now())) }
    var pay by remember { mutableStateOf("UNPAID") }

    LaunchedEffect(editId) {
        if (editId != null) {
            val c = dao.customer(editId)
            if (c != null) {
                existing = c
                name = c.name; phone = c.phone; diet = c.diet; plan = c.plan
                start = LocalDate.parse(c.startDate); end = LocalDate.parse(c.endDate)
                pay = c.payStatus
            }
        }
    }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(if (editId == null) "New customer" else "Edit customer", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            phone, { phone = it }, label = { Text("Phone") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            modifier = Modifier.fillMaxWidth()
        )

        Text("Diet")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Veg", "Non-veg").forEach { d ->
                FilterChip(selected = diet == d, onClick = { diet = d }, label = { Text(d) })
            }
        }

        Text("Meal plan")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = plan == "SINGLE", onClick = { plan = "SINGLE" }, label = { Text("Single (1 time)") })
            FilterChip(selected = plan == "DOUBLE", onClick = { plan = "DOUBLE" }, label = { Text("Double (2 time)") })
        }

        OutlinedButton(
            onClick = { pickDate(ctx, start) { d -> start = d; end = calendarEnd(d) } },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Start date: ${pretty(start)}") }
        OutlinedButton(
            onClick = { pickDate(ctx, end) { d -> end = d } },
            modifier = Modifier.fillMaxWidth()
        ) { Text("Expiry date: ${pretty(end)}") }
        Text(
            "Expiry is set automatically to (start date + 1 month - 1 day). You can change it.",
            style = MaterialTheme.typography.bodySmall
        )

        PaymentSection(status = pay, onChange = { pay = it })

        Button(
            enabled = name.isNotBlank() && !end.isBefore(start) && (editId == null || existing != null),
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    val old = existing
                    val c = Customer(
                        id = old?.id ?: 0,
                        name = name.trim(), phone = phone.trim(), diet = diet, plan = plan,
                        startDate = start.toString(), endDate = end.toString(),
                        absentDays = old?.absentDays ?: 0, payStatus = pay,
                        createdAt = old?.createdAt ?: System.currentTimeMillis()
                    )
                    if (old == null) dao.insertCustomer(c) else dao.updateCustomer(c)
                    onDone()
                }
            }
        ) { Text("Save") }
        TextButton(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Cancel") }
    }
}

@Composable
fun DetailScreen(id: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val pngSaver = rememberFileSaver("image/png")

    var customer by remember { mutableStateOf<Customer?>(null) }
    var taken by remember { mutableStateOf<List<String>>(emptyList()) }
    var msg by remember { mutableStateOf("") }
    var absent by remember { mutableStateOf("") }

    suspend fun load() {
        customer = dao.customer(id)
        taken = dao.mealsOnDate(id, todayStr())
    }
    LaunchedEffect(id) { load() }

    val c = customer ?: return
    val card = remember(c.id, c.name, c.plan) {
        qrCardBitmap(QrCodec.encode(ctx, c.id), c.name, planLabel(c.plan))
    }
    val left = daysLeft(c.endDate)

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(c.name, style = MaterialTheme.typography.headlineSmall)
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp)) {
                KeyValue("Phone", c.phone)
                KeyValue("Diet", c.diet)
                KeyValue("Meal plan", planLabel(c.plan))
                KeyValue("Period", "${pretty(c.startDate)} - ${pretty(c.endDate)}")
                KeyValue(
                    "Status",
                    statusText(c) + (if (left > 0) " ($left days left)" else ""),
                    warn = statusText(c) != "Active"
                )
                KeyValue("Payment", payLabel(c.payStatus), warn = c.payStatus == "UNPAID")
                KeyValue("Absent days added", "${c.absentDays}")
            }
        }

        Image(card.asImageBitmap(), contentDescription = "QR code", modifier = Modifier.size(260.dp, 312.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { shareBitmap(ctx, card, c.name) }) { Text("Share QR") }
            OutlinedButton(onClick = {
                pngSaver("QR_${safeName(c.name)}.png", { out -> card.compress(Bitmap.CompressFormat.PNG, 100, out) }, null)
            }) { Text("Save QR") }
        }

        HorizontalDivider()
        Text("Mark meal manually", style = MaterialTheme.typography.titleMedium)
        mealOptions(c.plan).forEach { m ->
            val done = m in taken
            val text = "Mark " + mealLabel(m).lowercase()
            Button(
                modifier = Modifier.fillMaxWidth(),
                enabled = !done,
                onClick = {
                    scope.launch {
                        val denied = entryDenied(c)
                        msg = if (denied != null) denied else when (val r = markMeal(dao, c, m, true)) {
                            is ScanResult.Ok -> "Marked: ${r.mealText}"
                            is ScanResult.Fail -> r.reason
                        }
                        load()
                    }
                }
            ) { Text(if (done) "$text ✓ taken today" else text) }
        }
        if (msg.isNotEmpty()) Text(msg)

        HorizontalDivider()
        Text("Absent days", style = MaterialTheme.typography.titleMedium)
        OutlinedTextField(
            absent, { absent = it.filter(Char::isDigit).take(3) },
            label = { Text("Days of meals missed") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            enabled = (absent.toIntOrNull() ?: 0) > 0,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    val n = absent.toInt()
                    val newEnd = LocalDate.parse(c.endDate).plusDays(n.toLong())
                    dao.updateCustomer(c.copy(endDate = newEnd.toString(), absentDays = c.absentDays + n))
                    absent = ""
                    msg = "Expiry extended by $n day(s) to ${pretty(newEnd)}"
                    load()
                }
            }
        ) { Text("Add absent days (extends expiry)") }

        HorizontalDivider()
        PaymentSection(
            status = c.payStatus,
            onChange = { s -> scope.launch { dao.updateCustomer(c.copy(payStatus = s)); load() } }
        )

        TextButton(onClick = onBack) { Text("Back") }
    }
}
