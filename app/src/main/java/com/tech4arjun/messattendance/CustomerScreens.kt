package com.tech4arjun.messattendance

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
    val flow = remember { dao.rows() }
    val rows by flow.collectAsState(initial = emptyList())

    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 88.dp)) {
            items(rows) { r ->
                val left = r.endDate?.let { daysLeft(it) }
                Card(Modifier.fillMaxWidth().padding(bottom = 8.dp).clickable { onOpen(r.id) }) {
                    Column(Modifier.padding(16.dp)) {
                        Text(r.name, style = MaterialTheme.typography.titleMedium)
                        Text(r.phone)
                        Text(
                            when {
                                left == null -> "No package"
                                left <= 0 -> "Expired"
                                left <= 3 -> "$left days left"
                                else -> "$left days left"
                            },
                            color = if (left == null || left <= 3) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.onSurface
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
fun AddCustomerScreen(onDone: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var diet by remember { mutableStateOf("Veg") }
    var days by remember { mutableStateOf("30") }
    var meals by remember { mutableStateOf(setOf("LUNCH", "DINNER")) }
    var paid by remember { mutableStateOf(true) }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("New customer", style = MaterialTheme.typography.headlineSmall)
        OutlinedTextField(name, { name = it }, label = { Text("Name") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(phone, { phone = it }, label = { Text("Phone") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), modifier = Modifier.fillMaxWidth())
        Row {
            listOf("Veg", "Non-veg").forEach { d ->
                FilterChip(selected = diet == d, onClick = { diet = d }, label = { Text(d) },
                    modifier = Modifier.padding(end = 8.dp))
            }
        }
        OutlinedTextField(days, { days = it.filter(Char::isDigit) }, label = { Text("Package days") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.fillMaxWidth())
        Text("Meals included")
        Row {
            Meals.all.forEach { m ->
                FilterChip(selected = m in meals, onClick = { meals = if (m in meals) meals - m else meals + m },
                    label = { Text(m) }, modifier = Modifier.padding(end = 8.dp))
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(paid, { paid = it }); Text("Paid")
        }
        Button(
            enabled = name.isNotBlank() && meals.isNotEmpty() && (days.toIntOrNull() ?: 0) > 0,
            modifier = Modifier.fillMaxWidth(),
            onClick = {
                scope.launch {
                    val id = dao.insertCustomer(Customer(name = name.trim(), phone = phone.trim(), diet = diet))
                    val start = LocalDate.now()
                    dao.insertPackage(
                        MealPackage(customerId = id, startDate = start.toString(),
                            endDate = start.plusDays(days.toLong() - 1).toString(),
                            meals = meals.joinToString(","), paid = paid)
                    )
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
    var customer by remember { mutableStateOf<Customer?>(null) }
    var pkg by remember { mutableStateOf<MealPackage?>(null) }
    var msg by remember { mutableStateOf("") }

    suspend fun load() { customer = dao.customer(id); pkg = dao.latestPackage(id) }
    LaunchedEffect(id) { load() }

    val c = customer ?: return
    val qr = remember(id) { qrBitmap(QrCodec.encode(ctx, id)).asImageBitmap() }

    Column(
        Modifier.fillMaxSize().systemBarsPadding().padding(16.dp).verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(c.name, style = MaterialTheme.typography.headlineSmall)
        Text("${c.phone} • ${c.diet}")
        pkg?.let {
            Text("${it.startDate} to ${it.endDate}\n${it.meals.replace(",", " + ")} • ${if (it.paid) "Paid" else "Unpaid"}")
        }
        Image(qr, contentDescription = "QR code", modifier = Modifier.size(260.dp))
        Text("Screenshot this QR and send it to the customer", style = MaterialTheme.typography.bodySmall)

        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch {
                val p = pkg ?: return@launch
                val today = LocalDate.now()
                val oldEnd = LocalDate.parse(p.endDate)
                val newEnd = if (oldEnd.isBefore(today)) today.plusDays(29) else oldEnd.plusDays(30)
                dao.extendPackage(p.id, newEnd.toString())
                load(); msg = "Renewed for 30 days"
            }
        }) { Text("Renew 30 days") }

        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch {
                val m = Meals.current()
                msg = when (val r = checkIn(dao, id, m, true)) {
                    is ScanResult.Ok -> "Marked $m"
                    is ScanResult.Fail -> r.reason
                }
            }
        }) { Text("Mark ${Meals.current()} manually") }

        if (msg.isNotEmpty()) Text(msg)
        TextButton(onClick = onBack) { Text("Back") }
    }
}
