package com.tech4arjun.messattendance

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

// PRESENT  = all meals of the day taken
// PARTIAL  = double plan with only one meal
// ABSENT   = inside the package, the day is over, no meal
// UPCOMING = today without a meal yet, or a future day inside the package
// OUT      = outside the package period
private fun dayState(c: Customer, d: LocalDate, logs: List<LogRow>?, today: LocalDate): String {
    if (logs != null && logs.isNotEmpty()) {
        val taken = logs.map { it.meal }.distinct().size
        return if (taken >= mealOptions(c.plan).size) "PRESENT" else "PARTIAL"
    }
    val start = LocalDate.parse(c.startDate)
    val end = LocalDate.parse(c.endDate)
    if (d.isBefore(start) || d.isAfter(end)) return "OUT"
    return if (d.isBefore(today)) "ABSENT" else "UPCOMING"
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(color))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DayCell(d: LocalDate, state: String, isToday: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val (bg, fg) = when (state) {
        "PRESENT" -> Pair(AccentTeal, Color.White)
        "PARTIAL" -> Pair(AccentYellow, Color(0xFF3B2F00))
        "ABSENT" -> Pair(AccentPink.copy(alpha = 0.18f), AccentPink)
        "OUT" -> Pair(Color.Transparent, cs.onSurfaceVariant.copy(alpha = 0.45f))
        else -> Pair(Color.Transparent, cs.onSurface)
    }
    Box(modifier.aspectRatio(1f).padding(3.dp), contentAlignment = Alignment.Center) {
        var inner: Modifier = Modifier.fillMaxSize().clip(CircleShape).background(bg)
        if (isToday) inner = inner.border(2.dp, cs.primary, CircleShape)
        Box(inner.clickable(onClick = onClick), contentAlignment = Alignment.Center) {
            Text(
                "${d.dayOfMonth}", color = fg, fontSize = 13.sp,
                fontWeight = if (state == "PRESENT" || state == "PARTIAL") FontWeight.Bold else FontWeight.Normal
            )
        }
    }
}

@Composable
fun AttendanceScreen(id: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val cs = MaterialTheme.colorScheme

    var customer by remember { mutableStateOf<Customer?>(null) }
    var logs by remember { mutableStateOf<List<LogRow>>(emptyList()) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var selected by remember { mutableStateOf<LocalDate?>(null) }

    LaunchedEffect(id) {
        customer = dao.customer(id)
        logs = dao.logsOfCustomer(id)
    }

    val c = customer ?: return
    val today = LocalDate.now()
    val byDate = logs.groupBy { it.date }
    val days = (1..month.lengthOfMonth()).map { month.atDay(it) }
    val states = days.associateWith { d -> dayState(c, d, byDate[d.toString()], today) }
    val present = states.values.count { it == "PRESENT" }
    val partial = states.values.count { it == "PARTIAL" }
    val absent = states.values.count { it == "ABSENT" }
    val monthMeals = days.sumOf { byDate[it.toString()]?.size ?: 0 }

    // summary of the current package (today counts only after a meal was taken)
    val pStart = LocalDate.parse(c.startDate)
    val pEnd = LocalDate.parse(c.endDate)
    val limit = if (byDate.containsKey(today.toString())) today else today.minusDays(1)
    val lastCounted = if (limit.isBefore(pEnd)) limit else pEnd
    val passed = if (lastCounted.isBefore(pStart)) 0 else (ChronoUnit.DAYS.between(pStart, lastCounted) + 1).toInt()
    val withMeal = byDate.keys.count { k ->
        val d = LocalDate.parse(k)
        !d.isBefore(pStart) && !d.isAfter(lastCounted)
    }
    val absentInPackage = if (passed > withMeal) passed - withMeal else 0

    val offset = month.atDay(1).dayOfWeek.value % 7          // Sunday = 0
    val rows = (offset + month.lengthOfMonth() + 6) / 7

    Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())) {
        BackHeader("Attendance", onBack)
        Column(
            Modifier.padding(horizontal = 16.dp).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            AppCard(Modifier.fillMaxWidth(), color = tinted(cs.primary)) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconTile(c.name.trim().take(1).uppercase().ifEmpty { "?" }, cs.primary, 48.dp)
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(c.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(planLabel(c.plan), fontSize = 12.sp, color = cs.onSurfaceVariant)
                        Text("${pretty(c.startDate)} - ${pretty(c.endDate)}", fontSize = 12.sp, color = cs.onSurfaceVariant)
                    }
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Current package", fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth()) {
                        Stat("DAYS PASSED", "$passed", Modifier.weight(1f))
                        Stat("DAYS WITH MEAL", "$withMeal", Modifier.weight(1f))
                        Stat("ABSENT", "$absentInPackage", Modifier.weight(1f))
                    }
                    Text(
                        "Absent days are counted inside the current package period only.",
                        fontSize = 11.sp, color = cs.onSurfaceVariant
                    )
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { month = month.minusMonths(1) }) { Text("‹", fontSize = 28.sp) }
                        Text(
                            month.format(DateTimeFormatter.ofPattern("MMMM yyyy")),
                            Modifier.weight(1f), textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold
                        )
                        IconButton(
                            enabled = month.isBefore(YearMonth.now()),
                            onClick = { month = month.plusMonths(1) }
                        ) { Text("›", fontSize = 28.sp) }
                    }
                    Row(Modifier.fillMaxWidth()) {
                        listOf("S", "M", "T", "W", "T", "F", "S").forEach {
                            Text(
                                it, Modifier.weight(1f), textAlign = TextAlign.Center,
                                fontSize = 12.sp, color = cs.onSurfaceVariant
                            )
                        }
                    }
                    for (r in 0 until rows) {
                        Row(Modifier.fillMaxWidth()) {
                            for (col in 0 until 7) {
                                val dayNum = r * 7 + col - offset + 1
                                if (dayNum < 1 || dayNum > month.lengthOfMonth()) {
                                    Spacer(Modifier.weight(1f).aspectRatio(1f))
                                } else {
                                    val d = month.atDay(dayNum)
                                    DayCell(d, states[d] ?: "OUT", d == today, Modifier.weight(1f)) { selected = d }
                                }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        LegendDot(AccentTeal, "Present")
                        LegendDot(AccentYellow, "Partial")
                        LegendDot(AccentPink, "Absent")
                    }
                }
            }

            AppCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("This month", fontWeight = FontWeight.SemiBold)
                    Row(Modifier.fillMaxWidth()) {
                        Stat("PRESENT", "$present", Modifier.weight(1f))
                        Stat("PARTIAL", "$partial", Modifier.weight(1f))
                        Stat("ABSENT", "$absent", Modifier.weight(1f))
                        Stat("MEALS", "$monthMeals", Modifier.weight(1f))
                    }
                }
            }
        }
    }

    selected?.let { d ->
        val dayLogs = (byDate[d.toString()] ?: emptyList()).sortedBy { it.time }
        val st = states[d] ?: dayState(c, d, byDate[d.toString()], today)
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(pretty(d)) },
            confirmButton = { TextButton(onClick = { selected = null }) { Text("Close") } },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        when (st) {
                            "PRESENT" -> "Present"
                            "PARTIAL" -> "Present (one meal only)"
                            "ABSENT" -> "Absent"
                            "UPCOMING" -> "No meal recorded yet"
                            else -> "Outside the package period"
                        },
                        fontWeight = FontWeight.SemiBold
                    )
                    dayLogs.forEach { l ->
                        Text("${mealLabel(l.meal)} at ${timeText(l.time)} (${if (l.manual) "manual" else "QR scan"})")
                    }
                }
            }
        )
    }
}
