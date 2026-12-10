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
import android.content.Context
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp

@Composable
fun CustomersScreen(onOpen: (Long) -> Unit, onGoReport: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val flow = remember { dao.customers() }
    val all by flow.collectAsState(initial = emptyList())
    var f by remember { mutableStateOf(CustFilter()) }
    var renewFor by remember { mutableStateOf<Customer?>(null) }
    val list = applyFilter(all, f)
    val owner = remember { ctx.getSharedPreferences("sec", Context.MODE_PRIVATE).getString("owner", "") ?: "" }
    val cs = MaterialTheme.colorScheme

    val active = all.count { statusText(it) == "Active" && daysLeft(it.endDate) > 3 }
    val expiring = all.count { statusText(it) == "Active" && daysLeft(it.endDate) <= 3 }
    val expired = all.count { statusText(it) == "Expired" }
    val notStarted = all.count { statusText(it) == "Not started" }
    val dueTotal: Long = all.filter { it.payStatus == "UNPAID" }.sumOf { it.dueAmount }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        item { ScreenHeader(if (owner.isNotEmpty()) "Hi, $owner" else "Hello", "Manage all your customers") }

        item {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Customers overview", fontWeight = FontWeight.SemiBold)
                    SegmentBar(
                        listOf(
                            active to AccentTeal, expiring to AccentYellow,
                            expired to AccentPink, notStarted to cs.primary
                        )
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Stat("ACTIVE", "$active", Modifier.weight(1f))
                        Stat("EXPIRING", "$expiring", Modifier.weight(1f))
                        Stat("EXPIRED", "$expired", Modifier.weight(1f))
                        Stat("DUE", money(dueTotal), Modifier.weight(1f))
                    }
                    PillButton("View report", onGoReport, Modifier.fillMaxWidth())
                }
            }
        }

        item { SectionHeader("Customers", "${list.size} of ${all.size}") }
        item { FilterBar(f = f, onChange = { f = it }, months = expiryMonths(all)) }

        if (all.isEmpty()) {
            item {
                Text(
                    "No customers yet. Tap the + button to add one.",
                    color = cs.onSurfaceVariant, modifier = Modifier.padding(16.dp)
                )
            }
        }

        items(list, key = { "c${it.id}" }) { c ->
            val st = statusText(c)
            val left = daysLeft(c.endDate)
            val accent = when {
                st == "Expired" -> AccentPink
                st == "Not started" -> cs.primary
                left <= 3 -> AccentYellow
                else -> AccentTeal
            }
            AppCard(Modifier.fillMaxWidth().clickable { onOpen(c.id) }, color = tinted(accent)) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(c.name.trim().take(1).uppercase().ifEmpty { "?" }, accent)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${if (c.plan == "DOUBLE") "2 time" else "1 time"} • $st" +
                                (if (left > 0) " • $left days left" else ""),
                            fontSize = 12.sp, color = cs.onSurfaceVariant
                        )
                        Text(
                            payLabel(c.payStatus) +
                                (if (c.payStatus == "UNPAID" && c.dueAmount > 0) " • due ${money(c.dueAmount)}" else ""),
                            fontSize = 12.sp,
                            color = if (c.payStatus == "UNPAID") AccentPink else cs.onSurfaceVariant
                        )
                    }
                    PillButton("Renew", { renewFor = c }, kind = "WHITE", compact = true)
                }
            }
        }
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
    val cs = MaterialTheme.colorScheme

    var existing by remember { mutableStateOf<Customer?>(null) }
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var diet by remember { mutableStateOf("Veg") }
    var plan by remember { mutableStateOf("DOUBLE") }
    var start by remember { mutableStateOf(LocalDate.now()) }
    var end by remember { mutableStateOf(calendarEnd(LocalDate.now())) }
    var pay by remember { mutableStateOf("UNPAID") }
    var due by remember { mutableStateOf("") }

    LaunchedEffect(editId) {
        if (editId != null) {
            val c = dao.customer(editId)
            if (c != null) {
                existing = c
                name = c.name; phone = c.phone; diet = c.diet; plan = c.plan
                start = LocalDate.parse(c.startDate); end = LocalDate.parse(c.endDate)
                pay = c.payStatus
                due = if (c.dueAmount > 0) c.dueAmount.toString() else ""
            }
        }
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
        BackHeader(if (editId == null) "New customer" else "Edit customer", onDone)
        Column(
            Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AppField(name, { name = it }, "Name")
                    AppField(phone, { phone = it }, "Phone", keyboardType = KeyboardType.Phone)
                    Text("Diet", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppChip("Veg", diet == "Veg") { diet = "Veg" }
                        AppChip("Non-veg", diet == "Non-veg") { diet = "Non-veg" }
                    }
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Meal plan", fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        AppChip("Single (1 time)", plan == "SINGLE") { plan = "SINGLE" }
                        AppChip("Double (2 time)", plan == "DOUBLE") { plan = "DOUBLE" }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        DateTile("START DATE", pretty(start), Modifier.weight(1f)) {
                            pickDate(ctx, start) { d -> start = d; end = calendarEnd(d) }
                        }
                        DateTile("EXPIRY DATE", pretty(end), Modifier.weight(1f)) {
                            pickDate(ctx, end) { d -> end = d }
                        }
                    }
                    Text(
                        "Expiry is set automatically to (start date + 1 month - 1 day). You can change it.",
                        fontSize = 12.sp, color = cs.onSurfaceVariant
                    )
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    PaymentSection(
                        status = pay,
                        onChange = { pay = it },
                        amount = due,
                        onAmountChange = { due = it }
                    )
                }
            }

            PillButton(
                "Save",
                modifier = Modifier.fillMaxWidth(),
                enabled = name.isNotBlank() && !end.isBefore(start) && (editId == null || existing != null),
                onClick = {
                    scope.launch {
                        val old = existing
                        val c = Customer(
                            id = old?.id ?: 0,
                            name = name.trim(), phone = phone.trim(), diet = diet, plan = plan,
                            startDate = start.toString(), endDate = end.toString(),
                            absentDays = old?.absentDays ?: 0, payStatus = pay,
                            dueAmount = if (pay == "UNPAID") (due.toLongOrNull() ?: 0L) else 0L,
                            createdAt = old?.createdAt ?: System.currentTimeMillis()
                        )
                        if (old == null) dao.insertCustomer(c) else dao.updateCustomer(c)
                        onDone()
                    }
                }
            )
            PillButton("Cancel", onDone, Modifier.fillMaxWidth(), kind = "SOFT")
        }
    }
}

@Composable
fun DetailScreen(id: Long, onBack: () -> Unit, onCalendar: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val pngSaver = rememberFileSaver("image/png")
    val cs = MaterialTheme.colorScheme

    var customer by remember { mutableStateOf<Customer?>(null) }
    var taken by remember { mutableStateOf<List<String>>(emptyList()) }
    var msg by remember { mutableStateOf("") }
    var absent by remember { mutableStateOf("") }
    var dueText by remember { mutableStateOf("") }

    suspend fun load() {
        customer = dao.customer(id)
        taken = dao.mealsOnDate(id, todayStr())
    }
    LaunchedEffect(id) { load() }

    val c = customer ?: return
    LaunchedEffect(c.dueAmount) { dueText = if (c.dueAmount > 0) c.dueAmount.toString() else "" }
    val card = remember(c.id, c.name, c.plan) {
        qrCardBitmap(QrCodec.encode(ctx, c.id), c.name, planLabel(c.plan))
    }
    val left = daysLeft(c.endDate)
    val st = statusText(c)
    val accent = when {
        st == "Expired" -> AccentPink
        st == "Not started" -> cs.primary
        left <= 3 -> AccentYellow
        else -> AccentTeal
    }

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
        BackHeader("Customer", onBack)
        Column(
            Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppCard(Modifier.fillMaxWidth(), color = tinted(accent)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(c.name.trim().take(1).uppercase().ifEmpty { "?" }, accent, 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(c.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                        Text(c.phone, fontSize = 13.sp, color = cs.onSurfaceVariant)
                        Text(
                            st + (if (left > 0) " • $left days left" else ""),
                            fontSize = 13.sp, fontWeight = FontWeight.Medium
                        )
                    }
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    KeyValue("Diet", c.diet)
                    KeyValue("Meal plan", planLabel(c.plan))
                    KeyValue("Period", "${pretty(c.startDate)} - ${pretty(c.endDate)}")
                    KeyValue("Payment", payLabel(c.payStatus), warn = c.payStatus == "UNPAID")
                    if (c.payStatus == "UNPAID" && c.dueAmount > 0) KeyValue("Amount due", money(c.dueAmount), warn = true)
                    KeyValue("Absent days added", "${c.absentDays}")
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(
                    Modifier.padding(16.dp).fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Image(card.asImageBitmap(), contentDescription = "QR code", modifier = Modifier.size(240.dp, 288.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillButton("Share QR", { shareBitmap(ctx, card, c.name) }, Modifier.weight(1f))
                        PillButton("Save QR", {
                            pngSaver("QR_${safeName(c.name)}.png", { out -> card.compress(Bitmap.CompressFormat.PNG, 100, out) }, null)
                        }, Modifier.weight(1f), kind = "SOFT")
                    }
                }
            }
            PillButton("Attendance calendar", onCalendar, Modifier.fillMaxWidth(), kind = "SOFT")
            SectionHeader("Mark meal manually")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                mealOptions(c.plan).forEach { m ->
                    val done = m in taken
                    BigTile(
                        emoji = if (m == "EVENING") "🌙" else if (m == "MORNING") "🌅" else "🍽️",
                        label = (if (m == "MEAL") "Mark meal" else mealLabel(m)) + (if (done) " ✓" else ""),
                        color = if (m == "EVENING") AccentTeal else cs.primary,
                        enabled = !done,
                        modifier = Modifier.weight(1f),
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
                    )
                }
            }
            if (msg.isNotEmpty()) Text(msg, color = cs.onSurfaceVariant)

            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Absent days", fontWeight = FontWeight.SemiBold)
                    AppField(
                        absent, { absent = it.filter(Char::isDigit).take(3) },
                        "Days of meals missed", keyboardType = KeyboardType.Number
                    )
                    PillButton(
                        "Add absent days (extends expiry)",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = (absent.toIntOrNull() ?: 0) > 0,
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
                    )
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    PaymentSection(
                        status = c.payStatus,
                        onChange = { s ->
                            scope.launch {
                                dao.updateCustomer(
                                    c.copy(payStatus = s, dueAmount = if (s == "UNPAID") c.dueAmount else 0L)
                                )
                                load()
                            }
                        },
                        amount = dueText,
                        onAmountChange = { dueText = it }
                    )
                    if (c.payStatus == "UNPAID") {
                        PillButton("Save amount", {
                            scope.launch {
                                dao.updateCustomer(c.copy(dueAmount = dueText.toLongOrNull() ?: 0L))
                                msg = "Amount saved"
                                load()
                            }
                        }, Modifier.fillMaxWidth(), kind = "SOFT")
                    }
                }
            }
        }
    }
}
