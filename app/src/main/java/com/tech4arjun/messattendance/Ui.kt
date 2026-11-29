package com.tech4arjun.messattendance

import android.app.DatePickerDialog
import android.content.Context
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import java.io.OutputStream
import java.time.LocalDate

fun pickDate(ctx: Context, initial: LocalDate, onPicked: (LocalDate) -> Unit) {
    DatePickerDialog(
        ctx,
        { _, y, m, d -> onPicked(LocalDate.of(y, m + 1, d)) },
        initial.year, initial.monthValue - 1, initial.dayOfMonth
    ).show()
}

fun csvWriter(content: String): (OutputStream) -> Unit = { out ->
    out.write(("\uFEFF" + content).toByteArray(Charsets.UTF_8))
}

// Opens the system "save file" screen. onDone runs only after the file is really saved.
@Composable
fun rememberFileSaver(mime: String): (String, (OutputStream) -> Unit, (() -> Unit)?) -> Unit {
    val ctx = LocalContext.current
    var pending by remember { mutableStateOf<Pair<(OutputStream) -> Unit, (() -> Unit)?>?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(mime)) { uri ->
        val p = pending
        pending = null
        if (uri != null && p != null) {
            var ok = false
            try {
                ctx.contentResolver.openOutputStream(uri)?.use { p.first(it) }
                ok = true
                Toast.makeText(ctx, "Saved", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(ctx, "Save failed: ${e.message}", Toast.LENGTH_LONG).show()
            }
            if (ok) p.second?.invoke()
        }
    }
    return { name, writer, done ->
        pending = Pair(writer, done)
        launcher.launch(name)
    }
}
