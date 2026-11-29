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
    val dao = AppDb.get(LocalContext.current).dao()
    val flow = remember { dao.customers() }
    val list by flow.collectAsState(initial = emptyList())

    Box(Modifier.fillMaxSize()) {
        if (list.isEmpty()) {
            Text("No customers yet. Tap + Add customer.", Modifier.align(Alignment.Center).padding(24.dp))
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp)) {
            items(list, key = { it.id }) { c ->
                val left = daysLeft(c.endDate)
                val st = statusText(c)
                val warn = st != "Active" || left <= 3 || c.payStatus == "UNPAID"
                Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { onOpen(c.id) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(c.name, style = MaterialTheme.typography.titleMedium)
                        Text("${c.phone} • ${planLabel(c.plan)}")
                        Text(
                            "$st • " + (if (left > 0) "$left days left" else "ended ${pretty(c.endDate)}") +
                                " • ${payLabel(c.payStatus)}",
                            color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
        ExtendedFloatingActionButton(
            onClick = onAdd, modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
        ) { Text("+ Add customer") }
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
fun DetailScreen(id: Long, onEdit: () -> Unit, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val pngSaver = rememberFileSaver("image/png")
    val csvSaver = rememberFileSaver("text/csv")

    var customer by remember { mutableStateOf<Customer?>(null) }
    var taken by remember { mutableStateOf<List<String>>(emptyList()) }
    var msg by remember { mutableStateOf("") }
    var absent by remember { mutableStateOf("") }
    var showDelete by remember { mutableStateOf(false) }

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
        Text("${c.phone} • ${c.diet} • ${planLabel(c.plan)}")
        Text("${pretty(c.startDate)} to ${pretty(c.endDate)}  (${statusText(c)}, ${if (left > 0) "$left days left" else "ended"})")
        Text("${payLabel(c.payStatus)} • Absent days added so far: ${c.absentDays}")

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

        HorizontalDivider()
        Button(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    val today = LocalDate.now()
                    val oldEnd = LocalDate.parse(c.endDate)
                    val ns = if (oldEnd.plusDays(1).isAfter(today)) oldEnd.plusDays(1) else today
                    val ne = calendarEnd(ns)
                    dao.updateCustomer(c.copy(startDate = ns.toString(), endDate = ne.toString(), payStatus = "UNPAID"))
                    msg = "Renewed: ${pretty(ns)} to ${pretty(ne)}. Set payment status."
                    load()
                }
            }
        ) { Text("Renew for next month") }

        OutlinedButton(
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    val logs = dao.logsOfCustomer(c.id)
                    csvSaver("Customer_${safeName(c.name)}.csv", csvWriter(customerCsv(c, logs)), null)
                }
            }
        ) { Text("Export this customer's data (CSV)") }

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = onEdit) { Text("Edit") }
            Button(
                onClick = { showDelete = true },
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) { Text("Delete") }
        }
        TextButton(onClick = onBack) { Text("Back") }
    }

    if (showDelete) {
        AlertDialog(
            onDismissRequest = { showDelete = false },
            title = { Text("Delete ${c.name}?") },
            confirmButton = {},
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This removes the customer and all their meal history from the database.")
                    Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        showDelete = false
                        scope.launch {
                            val logs = dao.logsOfCustomer(c.id)
                            csvSaver(
                                "Customer_${safeName(c.name)}.csv",
                                csvWriter(customerCsv(c, logs)),
                                { scope.launch { deleteCustomerAll(dao, c.id); onBack() } }
                            )
                        }
                    }) { Text("Download & Delete") }
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            showDelete = false
                            scope.launch { deleteCustomerAll(dao, c.id); onBack() }
                        }
                    ) { Text("Delete") }
                    TextButton(modifier = Modifier.fillMaxWidth(), onClick = { showDelete = false }) { Text("Cancel") }
                }
            }
        )
    }
}
