package com.tech4arjun.messattendance

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun ReportScreen() {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val csvSaver = rememberFileSaver("text/csv")

    var preset by remember { mutableStateOf("MONTH") }
    var from by remember { mutableStateOf(LocalDate.now().withDayOfMonth(1)) }
    var to by remember { mutableStateOf(LocalDate.now()) }
    var selectedId by remember { mutableStateOf<Long?>(null) }
    var menu by remember { mutableStateOf(false) }

    val qFrom = if (preset == "ALL") "0000-01-01" else from.toString()
    val qTo = if (preset == "ALL") "9999-12-31" else to.toString()
    val periodText = if (preset == "ALL") "All time" else "${pretty(from)} to ${pretty(to)}"

    val customersFlow = remember { dao.customers() }
    val customers by customersFlow.collectAsState(initial = emptyList())
    val logsFlow = remember(qFrom, qTo) { dao.logsBetween(qFrom, qTo) }
    val allLogs by logsFlow.collectAsState(initial = emptyList())

    val selected = customers.firstOrNull { it.id == selectedId }
    val logs = if (selected != null) allLogs.filter { it.customerId == selected.id } else allLogs
    val shown = if (selected != null) listOf(selected) else customers
    val counts = logs.groupingBy { it.customerId }.eachCount()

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
        contentPadding = PaddingValues(16.dp, 16.dp, 16.dp, 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Report", style = MaterialTheme.typography.headlineSmall)
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    Box {
                        OutlinedButton(onClick = { menu = true }) {
                            Text("Customer: ${selected?.name ?: "All customers"}")
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("All customers") }, onClick = { selectedId = null; menu = false })
                            customers.forEach { c ->
                                DropdownMenuItem(text = { Text(c.name) }, onClick = { selectedId = c.id; menu = false })
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("Summary: $periodText", style = MaterialTheme.typography.titleMedium)
                    Text("Total meals served: ${logs.size}", style = MaterialTheme.typography.titleLarge)
                    Text("• Single-plan meals: ${logs.count { it.meal == "MEAL" }}")
                    Text("• Morning meals: ${logs.count { it.meal == "MORNING" }}")
                    Text("• Evening meals: ${logs.count { it.meal == "EVENING" }}")
                    Text("• Customers who ate: ${logs.map { it.customerId }.distinct().size}")
                    Text("• Manual entries: ${logs.count { it.manual }}")
                    Spacer(Modifier.height(6.dp))
                    Text("Customers: ${shown.size}  (Active ${shown.count { statusText(it) == "Active" }}, " +
                        "Expired ${shown.count { statusText(it) == "Expired" }}, " +
                        "Not started ${shown.count { statusText(it) == "Not started" }})")
                    Text("Payments: Cash ${shown.count { it.payStatus == "CASH" }} • " +
                        "Online ${shown.count { it.payStatus == "ONLINE" }} • " +
                        "Unpaid ${shown.count { it.payStatus == "UNPAID" }}")
                    Text("Absent days added (total): ${shown.sumOf { it.absentDays }}")
                }
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(modifier = Modifier.fillMaxWidth(), onClick = {
                    csvSaver(
                        "Report_${if (preset == "ALL") "all_time" else "${from}_to_${to}"}.csv",
                        csvWriter(fullCsv("Report: $periodText" + (if (selected != null) " | ${selected.name}" else ""), shown, logs)),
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

        item { Text("Customers (${shown.size})", style = MaterialTheme.typography.titleMedium) }
        items(shown, key = { "c${it.id}" }) { c ->
            Card(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp)) {
                    Text(c.name, style = MaterialTheme.typography.titleMedium)
                    Text("${c.phone} • ${c.diet} • ${planLabel(c.plan)}")
                    Text("${pretty(c.startDate)} to ${pretty(c.endDate)} • ${statusText(c)}")
                    Text("${payLabel(c.payStatus)} • Absent days added: ${c.absentDays}")
                    Text("Meals in this report: ${counts[c.id] ?: 0}")
                    TextButton(onClick = {
                        scope.launch {
                            val ls = dao.logsOfCustomer(c.id)
                            csvSaver("Customer_${safeName(c.name)}.csv", csvWriter(customerCsv(c, ls)), null)
                        }
                    }) { Text("Export this customer (all dates)") }
                }
            }
        }

        item { Text("Meal history (${logs.size})", style = MaterialTheme.typography.titleMedium) }
        if (logs.isEmpty()) {
            item { Text("No meals in this period.") }
        }
        items(logs, key = { "l${it.id}" }) { l ->
            Column {
                Text(
                    "${pretty(l.date)}  ${timeText(l.time)} • ${l.name} • ${mealLabel(l.meal)}" +
                        (if (l.manual) " (manual)" else ""),
                    style = MaterialTheme.typography.bodyMedium
                )
                HorizontalDivider(Modifier.padding(top = 6.dp))
            }
        }
    }
}
