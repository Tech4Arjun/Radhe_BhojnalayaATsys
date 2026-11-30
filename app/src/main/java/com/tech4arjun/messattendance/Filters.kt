package com.tech4arjun.messattendance

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import java.time.format.DateTimeFormatter

data class CustFilter(
    val query: String = "",
    val sort: String = "NAME",     // NAME, EXPIRY, PLAN, PAY
    val plan: String = "ALL",      // ALL, SINGLE, DOUBLE
    val pay: String = "ALL",       // ALL, UNPAID, CASH, ONLINE
    val month: String = "ALL"      // ALL or yyyy-MM (expiry month)
)

private fun payOrder(s: String) = when (s) { "UNPAID" -> 0; "CASH" -> 1; else -> 2 }

fun applyFilter(list: List<Customer>, f: CustFilter): List<Customer> {
    val q = f.query.trim().lowercase()
    val filtered = list.filter { c ->
        (q.isEmpty() || c.name.lowercase().contains(q) || c.phone.contains(q)) &&
            (f.plan == "ALL" || c.plan == f.plan) &&
            (f.pay == "ALL" || c.payStatus == f.pay) &&
            (f.month == "ALL" || c.endDate.startsWith(f.month))
    }
    return when (f.sort) {
        "EXPIRY" -> filtered.sortedBy { it.endDate }
        "PLAN" -> filtered.sortedWith(
            compareBy<Customer>({ if (it.plan == "SINGLE") 0 else 1 }, { it.name.lowercase() })
        )
        "PAY" -> filtered.sortedWith(
            compareBy<Customer>({ payOrder(it.payStatus) }, { it.name.lowercase() })
        )
        else -> filtered.sortedBy { it.name.lowercase() }
    }
}

fun expiryMonths(list: List<Customer>): List<String> =
    list.map { it.endDate.take(7) }.distinct().sorted()

fun monthLabel(m: String): String =
    try { YearMonth.parse(m).format(DateTimeFormatter.ofPattern("MMM yyyy")) } catch (e: Exception) { m }

@Composable
fun MenuButton(
    title: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit
) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }) {
            Text("$title: ${options.firstOrNull { it.first == selected }?.second ?: selected} ▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (k, v) ->
                DropdownMenuItem(text = { Text(v) }, onClick = { onSelect(k); open = false })
            }
        }
    }
}

@Composable
fun FilterBar(f: CustFilter, onChange: (CustFilter) -> Unit, months: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        OutlinedTextField(
            value = f.query,
            onValueChange = { onChange(f.copy(query = it)) },
            label = { Text("Search name or phone") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Sort:")
            listOf("NAME" to "Name", "EXPIRY" to "Expiry", "PLAN" to "Meal plan", "PAY" to "Payment")
                .forEach { (k, v) ->
                    FilterChip(selected = f.sort == k, onClick = { onChange(f.copy(sort = k)) }, label = { Text(v) })
                }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MenuButton("Meal", listOf("ALL" to "All", "SINGLE" to "Single", "DOUBLE" to "Double"), f.plan) {
                onChange(f.copy(plan = it))
            }
            MenuButton(
                "Payment",
                listOf("ALL" to "All", "UNPAID" to "Unpaid", "CASH" to "Cash", "ONLINE" to "Online"),
                f.pay
            ) { onChange(f.copy(pay = it)) }
            MenuButton(
                "Expiry month",
                listOf("ALL" to "All") + months.map { it to monthLabel(it) },
                f.month
            ) { onChange(f.copy(month = it)) }
        }
    }
}

@Composable
fun KeyValue(k: String, v: String, warn: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
        Text(k, Modifier.weight(0.4f), style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(v, Modifier.weight(0.6f), style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface)
    }
}

// One table row. All rows share the same ScrollState so the table scrolls sideways together.
@Composable
fun TableRow(
    cells: List<String>,
    widths: List<Dp>,
    scroll: ScrollState,
    header: Boolean = false,
    shaded: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val bg = when {
        header -> MaterialTheme.colorScheme.primaryContainer
        shaded -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
        else -> MaterialTheme.colorScheme.surface
    }
    val base = if (onClick != null) Modifier.fillMaxWidth().clickable { onClick() } else Modifier.fillMaxWidth()
    Row(base.background(bg).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically) {
        cells.forEachIndexed { i, t ->
            Text(
                t,
                modifier = Modifier.width(widths[i]).padding(horizontal = 6.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (header) FontWeight.Bold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
