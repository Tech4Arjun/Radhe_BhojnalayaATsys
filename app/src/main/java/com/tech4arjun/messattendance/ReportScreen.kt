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
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import java.time.LocalDate



@Composable
fun ReportScreen(onEdit: (Long) -> Unit, onCalendar: (Long) -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val csvSaver = rememberFileSaver("text/csv")
    val cs = MaterialTheme.colorScheme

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
    val custHead = listOf("#", "Name", "Phone", "Meal plan", "Start", "Expiry", "Status", "Payment", "Due (₹)", "Absent days", "Meals")
    val custW = listOf(36.dp, 120.dp, 110.dp, 80.dp, 100.dp, 100.dp, 90.dp, 100.dp, 70.dp, 80.dp, 60.dp)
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
        contentPadding = PaddingValues(16.dp, 0.dp, 16.dp, 24.dp)
    ) {
        item { ScreenHeader("Track every meal", "Reports") }

        item {
            AppCard(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("TODAY" to "Today", "MONTH" to "This month", "LAST" to "Last month", "ALL" to "All time")
                            .forEach { (k, v) -> AppChip(v, preset == k) { setPreset(k) } }
                    }
                    if (preset != "ALL") {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            DateTile("FROM", pretty(from), Modifier.weight(1f)) {
                                pickDate(ctx, from) { d ->
                                    from = d; preset = "CUSTOM"
                                    if (to.isBefore(from)) to = from
                                }
                            }
                            DateTile("TO", pretty(to), Modifier.weight(1f)) {
                                pickDate(ctx, to) { d ->
                                    to = d; preset = "CUSTOM"
                                    if (to.isBefore(from)) from = to
                                }
                            }
                        }
                    }
                    FilterBar(f = f, onChange = { f = it }, months = expiryMonths(customers))
                }
            }
        }

        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                PillButton("Export report", {
                    csvSaver(
                        "Report_${if (preset == "ALL") "all_time" else "${from}_to_${to}"}.csv",
                        csvWriter(fullCsv("Report: $periodText", shown, logs)),
                        null
                    )
                }, Modifier.weight(1f))
                PillButton("Export all data", {
                    scope.launch {
                        val cs2 = dao.customersOnce()
                        val ls = dao.allLogs()
                        csvSaver("MessAttendance_ALL_DATA_${todayStr()}.csv", csvWriter(fullCsv("ALL DATA", cs2, ls)), null)
                    }
                }, Modifier.weight(1f), kind = "SOFT")
            }
        }

        // ---------- customers table ----------
        item {
            Column {
                SectionHeader("Customers", "${shown.size} items")
                Text(
                    "Tap a row for Export / Edit / Delete. Swipe the table sideways to see all columns.",
                    fontSize = 12.sp, color = cs.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 8.dp)
                )
            }
        }
        item { TableRow(custHead, custW, custScroll, header = true) }
        if (shown.isEmpty()) {
            item { Text("No customers match.", Modifier.padding(8.dp), color = cs.onSurfaceVariant) }
        }
        itemsIndexed(shown, key = { _, c -> "c${c.id}" }) { i, c ->
            TableRow(
                cells = listOf(
                    "${i + 1}", c.name, c.phone,
                    if (c.plan == "DOUBLE") "Double" else "Single",
                    pretty(c.startDate), pretty(c.endDate), statusText(c),
                    payLabel(c.payStatus),
                    if (c.payStatus == "UNPAID") "${c.dueAmount}" else "-",
                    "${c.absentDays}", "${counts[c.id] ?: 0}"
                ),
                widths = custW, scroll = custScroll, shaded = i % 2 == 1,
                onClick = { actionFor = c }
            )
        }

        // ---------- meal history table ----------
        item { SectionHeader("Meal history", "${logs.size} items") }
        item { TableRow(logHead, logW, logScroll, header = true) }
        if (logs.isEmpty()) {
            item { Text("No meals in this period.", Modifier.padding(8.dp), color = cs.onSurfaceVariant) }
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
                    PillButton("Export customer data", {
                        actionFor = null
                        scope.launch {
                            val ls = dao.logsOfCustomer(c.id)
                            csvSaver("Customer_${safeName(c.name)}.csv", csvWriter(customerCsv(c, ls)), null)
                        }
                    }, Modifier.fillMaxWidth())
                    PillButton("Attendance calendar", { actionFor = null; onCalendar(c.id) }, Modifier.fillMaxWidth(), kind = "SOFT")
                    PillButton("Edit", { actionFor = null; onEdit(c.id) }, Modifier.fillMaxWidth(), kind = "SOFT")
                    PillButton("Delete", { actionFor = null; deleteFor = c }, Modifier.fillMaxWidth(), kind = "DANGER")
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
                    PillButton("Download & Delete", {
                        deleteFor = null
                        scope.launch {
                            val ls = dao.logsOfCustomer(c.id)
                            csvSaver(
                                "Customer_${safeName(c.name)}.csv",
                                csvWriter(customerCsv(c, ls)),
                                { scope.launch { deleteCustomerAll(dao, c.id) } }
                            )
                        }
                    }, Modifier.fillMaxWidth())
                    PillButton("Delete", {
                        deleteFor = null
                        scope.launch { deleteCustomerAll(dao, c.id) }
                    }, Modifier.fillMaxWidth(), kind = "DANGER")
                    PillButton("Cancel", { deleteFor = null }, Modifier.fillMaxWidth(), kind = "SOFT")
                }
            }
        )
    }
}
