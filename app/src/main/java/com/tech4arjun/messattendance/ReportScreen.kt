package com.tech4arjun.messattendance

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import java.time.Instant

@Composable
fun ReportScreen() {
    val ctx = LocalContext.current
    val dao = remember { AppDb.get(ctx).dao() }
    val scope = rememberCoroutineScope()
    val today = remember { Meals.today() }
    val countsFlow = remember { dao.countsForDate(today) }
    val rowsFlow = remember { dao.rows() }
    val counts by countsFlow.collectAsState(initial = emptyList())
    val rows by rowsFlow.collectAsState(initial = emptyList())
    val expiring = rows.mapNotNull { r -> r.endDate?.let { r to daysLeft(it) } }.filter { it.second <= 3 }

    Column(Modifier.fillMaxSize().padding(16.dp).verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Today: $today", style = MaterialTheme.typography.headlineSmall)
        Meals.all.forEach { m ->
            Text("$m: ${counts.firstOrNull { it.meal == m }?.total ?: 0}", style = MaterialTheme.typography.titleLarge)
        }
        Spacer(Modifier.height(8.dp))
        Text("Expiring soon / expired", style = MaterialTheme.typography.titleMedium)
        if (expiring.isEmpty()) Text("None")
        expiring.forEach { (r, left) ->
            Text("${r.name} • ${r.phone} • " + if (left <= 0) "expired" else "$left days left")
        }
        Spacer(Modifier.height(8.dp))
        Button(modifier = Modifier.fillMaxWidth(), onClick = {
            scope.launch {
                val csv = buildString {
                    appendLine("name,phone,meal,date,time,manual")
                    dao.exportRows().forEach {
                        appendLine("\"${it.name}\",${it.phone},${it.meal},${it.date},${Instant.ofEpochMilli(it.time)},${it.manual}")
                    }
                }
                val i = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, csv) }
                ctx.startActivity(Intent.createChooser(i, "Share logs"))
            }
        }) { Text("Share all logs (CSV)") }
    }
}
