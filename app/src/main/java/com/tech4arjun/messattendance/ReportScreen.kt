package com.tech4arjun.messattendance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun ReportScreen(onEdit: (Long) -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val csvSaver = rememberFileSaver("text/csv")

    var preset by remember { mutableStateOf("MONTH") }
    var from by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var to by remember { mutableStateOf(LocalDate.now()) }
    var f by remember { mutableStateOf(CustFilter()) }
    var actionFor by remember { mutableStateOf<Customer?>(null) }
    var deleteFor by remember { mutableStateOf<Customer?>(null) }

    val qFrom = if (preset == "ALL") "0000-01-01" else from.toString()
    val qTo = if (preset == "ALL") "9999-12-31" else to.toString()
    val periodText = if (preset == "ALL") "All time" else "${pretty(from)} to ${pretty(to)}"

    val customersFlow = remember { dao.customers() }
    val customers by customersFlow.collectAsState(initial = emptyList())
    val logsFlow = remember(qFrom, qTo) { dao.logsBetween(qFrom, qTo) }
    val allLogs by logsFlow.collectAsState(initial = emptyList())

    val shown = applyFilter(customers, f)
    val shownIds = shown.map { it.id }.toSet()
    val logs = allLogs.filter { it.customerId in shownIds }
    val counts = logs.groupingBy { it.customerId }.eachCount()

    val custScroll = rememberScrollState()
    val logScroll = rememberScrollState()
    val custHead = listOf("#", "Name", "Phone", "Meal plan", "Start", "Expiry", "Status", "Payment", "Absent days", "Meals")
    val custW = listOf(36.dp, 120.dp, 110.dp, 80.dp, 100.dp, 100.dp, 90.dp, 100.dp, 80.dp, 60.dp)
    val logHead = listOf("#", "Date", "Time", "Customer", "Phone", "Meal", "Entry")
    val logW = listOf(40.dp, 100.dp, 80.dp, 120.dp, 110.dp, 110.dp, 80.dp)

    fun setPreset(p: String) {
        preset = p
        val today = LocalDate.now()
        if (p == "TODAY") {
            from = today; to = today
        } else if (p == "MONTH") {
            from = today.withDayOfMonth(1); to = today
        } else if (p == "LAST") {
            val lm = today.minusMonths(1)
            from = lm.withDayOfMonth(1); to = lm.withDayOfMonth(lm.lengthOfMonth())
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 32.dp)
    ) {
        // ---------- filters ----------
        item {
            Card(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Report", style = MaterialTheme.typography.headlineSmall)
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        listOf("TODAY" to "Today", "MONTH" to "This month", "LAST" to "Last month", "ALL" to "All time")
                            .forEach { (k, v) ->
                                FilterChip(selected = preset == k, onClick = { setPreset(k) }, label = { Text(v) })
                            }
                    }
                    if (preset != "ALL") {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = {
                                pickDate(ctx, from) { d ->
                                    from = d; preset = "CUSTOM"
                                    if (to.isBefore(from)) to = from
                                }
                            }) { Text("From: ${pretty(from)}") }
                            OutlinedButton(onClick = {
                                pickDate(ctx, to) { d ->
                                    to = d; preset = "CUSTOM"
                                    if (to.isBefore(from)) from = to
                                }
                            }) { Text("To: ${pretty(to)}") }
                        }
                    }
                    FilterBar(f = f, onChange = { f = it }, months = expiryMonths(customers))
                }
            }
        }

        // ---------- summary ----------
        item {
            Card(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                Column(Modifier.padding(12.dp)) {
                    Text("Summary", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(4.dp))
                    KeyValue("Period", periodText)
                    KeyValue("Total meals served", "${logs.size}")
                    KeyValue("Single-plan meals", "${logs.count { it.meal == "MEAL" }}")
                    KeyValue("Morning meals", "${logs.count { it.meal == "MORNING" }}")
                    KeyValue("Evening meals", "${logs.count { it.meal == "EVENING" }}")
                    KeyValue("Customers who ate", "${logs.map { it.customerId }.distinct().size}")
                    KeyValue("Manual entries", "${logs.count { it.manual }}")
                    HorizontalDivider(Modifier.padding(vertical = 4.dp))
                    KeyValue("Customers shown", "${shown.size} of ${customers.size}")
                    KeyValue("Active", "${shown.count { statusText(it) == "Active" }}")
                    KeyValue("Expired", "${shown.count { statusText(it) == "Expired" }}")
                    KeyValue("Not started", "${shown.count { statusText(it) == "Not started" }}")
                    KeyValue("Paid by cash", "${shown.count { it.payStatus == "CASH" }}")
                    KeyValue("Paid online", "${shown.count { it.payStatus == "ONLINE" }}")
                    KeyValue("Unpaid", "${shown.count { it.payStatus == "UNPAID" }}")
                    KeyValue("Absent days added (total)", "${shown.sumOf { it.absentDays }}")
                }
            }
        }

        // ---------- export ----------
        item {
            Column(Modifier.padding(bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(modifier = Modifier.fillMaxWidth(), onClick = {
                    csvSaver(
                        "Report_${if (preset == "ALL") "all_time" else "${from}_to_${to}"}.csv",
                        csvWriter(fullCsv("Report: $periodText", shown, logs)),
                        null
                    )
                }) { Text("Export this report (CSV)") }
                OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                    scope.launch {
                        val cs = dao.customersOnce()
                        val ls = dao.allLogs()
                        csvSaver("MessAttendance_ALL_DATA_${todayStr()}.csv", csvWriter(fullCsv("ALL DATA", cs, ls)), null)
                    }
                }) { Text("Export ALL data (everything)") }
            }
        }

        // ---------- customers table ----------
        item {
            Text(
                "Customers (${shown.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 6.dp)
            )
            Text(
                "Tap a row for Export / Edit / Delete. Swipe the table sideways to see all columns.",
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        item { TableRow(custHead, custW, custScroll, header = true) }
        if (shown.isEmpty()) {
            item { Text("No customers match.", Modifier.padding(8.dp)) }
        }
        itemsIndexed(shown, key = { _, c -> "c${c.id}" }) { i, c ->
            TableRow(
                cells = listOf(
                    "${i + 1}", c.name, c.phone,
                    if (c.plan == "DOUBLE") "Double" else "Single",
                    pretty(c.startDate), pretty(c.endDate), statusText(c),
                    payLabel(c.payStatus), "${c.absentDays}", "${counts[c.id] ?: 0}"
                ),
                widths = custW, scroll = custScroll, shaded = i % 2 == 1,
                onClick = { actionFor = c }
            )
        }

        // ---------- meal history table ----------
        item {
            Text(
                "Meal history (${logs.size})",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(top = 20.dp, bottom = 6.dp)
            )
        }
        item { TableRow(logHead, logW, logScroll, header = true) }
        if (logs.isEmpty()) {
            item { Text("No meals in this period.", Modifier.padding(8.dp)) }
        }
        itemsIndexed(logs, key = { _, l -> "l${l.id}" }) { i, l ->
            TableRow(
                cells = listOf(
                    "${i + 1}", pretty(l.date), timeText(l.time), l.name, l.phone,
                    mealLabel(l.meal), if (l.manual) "Manual" else "QR scan"
                ),
                widths = logW, scroll = logScroll, shaded = i % 2 == 1
            )
        }
    }

    // ---------- row actions ----------
    actionFor?.let { c ->
        AlertDialog(
            onDismissRequest = { actionFor = null },
            title = { Text(c.name) },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { actionFor = null }) { Text("Close") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        actionFor = null
                        scope.launch {
                            val ls = dao.logsOfCustomer(c.id)
                            csvSaver("Customer_${safeName(c.name)}.csv", csvWriter(customerCsv(c, ls)), null)
                        }
                    }) { Text("Export customer data") }
                    OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = {
                        actionFor = null
                        onEdit(c.id)
                    }) { Text("Edit") }
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = { actionFor = null; deleteFor = c }
                    ) { Text("Delete") }
                }
            }
        )
    }

    deleteFor?.let { c ->
        AlertDialog(
            onDismissRequest = { deleteFor = null },
            title = { Text("Delete ${c.name}?") },
            confirmButton = {},
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("This removes the customer and all their meal history from the database.")
                    Button(modifier = Modifier.fillMaxWidth(), onClick = {
                        deleteFor = null
                        scope.launch {
                            val ls = dao.logsOfCustomer(c.id)
                            csvSaver(
                                "Customer_${safeName(c.name)}.csv",
                                csvWriter(customerCsv(c, ls)),
                                { scope.launch { deleteCustomerAll(dao, c.id) } }
                            )
                        }
                    }) { Text("Download & Delete") }
                    Button(
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                        onClick = {
                            deleteFor = null
                            scope.launch { deleteCustomerAll(dao, c.id) }
                        }
                    ) { Text("Delete") }
                    TextButton(modifier = Modifier.fillMaxWidth(), onClick = { deleteFor = null }) { Text("Cancel") }
                }
            }
        )
    }
}
