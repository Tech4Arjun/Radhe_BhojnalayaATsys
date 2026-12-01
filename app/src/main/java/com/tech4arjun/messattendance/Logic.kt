package com.tech4arjun.messattendance

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.core.content.FileProvider
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

// ---------- dates ----------
fun todayStr(): String = LocalDate.now().toString()

fun daysLeft(end: String): Long =
    ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(end)) + 1

// start 5 Dec -> end 4 Jan
fun calendarEnd(start: LocalDate): LocalDate = start.plusMonths(1).minusDays(1)

private val prettyFmt = DateTimeFormatter.ofPattern("dd MMM yyyy")
fun pretty(d: LocalDate): String = d.format(prettyFmt)
fun pretty(d: String): String = try { LocalDate.parse(d).format(prettyFmt) } catch (e: Exception) { d }

fun timeText(t: Long): String =
    Instant.ofEpochMilli(t).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("hh:mm a"))

// ---------- labels ----------
fun planLabel(p: String) = if (p == "DOUBLE") "Double meal (2/day)" else "Single meal (1/day)"
fun mealLabel(m: String) = when (m) { "MORNING" -> "Morning meal"; "EVENING" -> "Evening meal"; else -> "Meal" }
fun payLabel(s: String) = when (s) { "CASH" -> "Paid (Cash)"; "ONLINE" -> "Paid (Online)"; else -> "Unpaid" }
fun mealOptions(plan: String) = if (plan == "DOUBLE") listOf("MORNING", "EVENING") else listOf("MEAL")
fun safeName(s: String) = s.filter { it.isLetterOrDigit() }.ifEmpty { "customer" }

fun statusText(c: Customer): String {
    val today = LocalDate.now()
    return when {
        today.isBefore(LocalDate.parse(c.startDate)) -> "Not started"
        today.isAfter(LocalDate.parse(c.endDate)) -> "Expired"
        else -> "Active"
    }
}

fun entryDenied(c: Customer): String? {
    val today = LocalDate.now()
    if (today.isBefore(LocalDate.parse(c.startDate))) return "Package not started"
    if (today.isAfter(LocalDate.parse(c.endDate))) return "Package expired"
    if (c.payStatus == "UNPAID") return "Payment pending"
    return null
}

fun sha256(s: String): String =
    MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

// ---------- QR ----------
object QrCodec {
    private fun secret(ctx: Context): ByteArray {
        val p = ctx.getSharedPreferences("sec", Context.MODE_PRIVATE)
        var s = p.getString("k", null)
        if (s == null) {
            s = UUID.randomUUID().toString() + UUID.randomUUID().toString()
            p.edit().putString("k", s).apply()
        }
        return s.toByteArray()
    }

    private fun sign(ctx: Context, id: Long): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret(ctx), "HmacSHA256"))
        return mac.doFinal(id.toString().toByteArray()).take(6).joinToString("") { "%02x".format(it) }
    }

    fun encode(ctx: Context, id: Long) = "MESS:$id:${sign(ctx, id)}"

    fun decode(ctx: Context, text: String): Long? {
        val p = text.split(":")
        if (p.size != 3 || p[0] != "MESS") return null
        val id = p[1].toLongOrNull() ?: return null
        return if (sign(ctx, id) == p[2]) id else null
    }
}

fun qrBitmap(text: String, size: Int = 600): Bitmap {
    val m = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) for (y in 0 until size)
        bmp.setPixel(x, y, if (m.get(x, y)) Color.BLACK else Color.WHITE)
    return bmp
}

// QR with the customer's name and plan under it (this is what you share)
fun qrCardBitmap(content: String, title: String, subtitle: String): Bitmap {
    val qr = qrBitmap(content, 600)
    val w = 700
    val h = 840
    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    val c = Canvas(bmp)
    c.drawColor(Color.WHITE)
    c.drawBitmap(qr, 50f, 40f, null)
    val p = Paint(Paint.ANTI_ALIAS_FLAG)
    p.color = Color.BLACK
    p.textAlign = Paint.Align.CENTER
    p.textSize = 48f
    p.isFakeBoldText = true
    c.drawText(title.take(26), w / 2f, 730f, p)
    p.textSize = 32f
    p.isFakeBoldText = false
    c.drawText(subtitle, w / 2f, 785f, p)
    return bmp
}

fun loadBitmap(path: String, maxSize: Int = 1000): Bitmap? {
    val o = BitmapFactory.Options()
    o.inJustDecodeBounds = true
    BitmapFactory.decodeFile(path, o)
    var s = 1
    while (o.outWidth / s > maxSize || o.outHeight / s > maxSize) s *= 2
    val o2 = BitmapFactory.Options()
    o2.inSampleSize = s
    return BitmapFactory.decodeFile(path, o2)
}

fun shareBitmap(ctx: Context, bmp: Bitmap, name: String) {
    val dir = File(ctx.cacheDir, "qr")
    dir.mkdirs()
    val f = File(dir, "QR_${safeName(name)}.png")
    FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
    val i = Intent(Intent.ACTION_SEND)
    i.type = "image/png"
    i.putExtra(Intent.EXTRA_STREAM, uri)
    i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    val chooser = Intent.createChooser(i, "Share QR")
    chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    ctx.startActivity(chooser)
}

// ---------- marking meals ----------
sealed class ScanResult {
    data class Ok(val name: String, val daysLeft: Long, val mealText: String) : ScanResult()
    data class Fail(val reason: String, val name: String? = null) : ScanResult()
}

suspend fun markMeal(dao: AppDao, c: Customer, meal: String, manual: Boolean): ScanResult {
    val row = dao.insertLog(
        MealLog(customerId = c.id, meal = meal, date = todayStr(),
            time = System.currentTimeMillis(), manual = manual)
    )
    return if (row == -1L) ScanResult.Fail("Already taken: ${mealLabel(meal)}", c.name)
    else ScanResult.Ok(c.name, daysLeft(c.endDate), mealLabel(meal))
}

suspend fun deleteCustomerAll(dao: AppDao, id: Long) {
    dao.deleteLogsOf(id)
    dao.deleteCustomerRow(id)
}

// ---------- CSV ----------
private fun csvQ(s: String) = "\"" + s.replace("\"", "\"\"") + "\""

// fun customersCsv(list: List<Customer>, counts: Map<Long, Int>): String {
//     val sb = StringBuilder("ID,Name,Phone,Diet,Plan,Start date,Expiry date,Absent days added,Payment,Meals in this report\n")
//     list.forEach { c ->
//         sb.append("${c.id},${csvQ(c.name)},${csvQ(c.phone)},${c.diet},${csvQ(planLabel(c.plan))},")
//         sb.append("${c.startDate},${c.endDate},${c.absentDays},${csvQ(payLabel(c.payStatus))},${counts[c.id] ?: 0}\n")
//     }
//     return sb.toString()
// }
fun money(n: Long) = "₹$n"

fun customersCsv(list: List<Customer>, counts: Map<Long, Int>): String {
    val sb = StringBuilder("ID,Name,Phone,Diet,Plan,Start date,Expiry date,Absent days added,Payment,Amount due,Meals in this report\n")
    list.forEach { c ->
        sb.append("${c.id},${csvQ(c.name)},${csvQ(c.phone)},${c.diet},${csvQ(planLabel(c.plan))},")
        sb.append("${c.startDate},${c.endDate},${c.absentDays},${csvQ(payLabel(c.payStatus))},${c.dueAmount},${counts[c.id] ?: 0}\n")
    }
    return sb.toString()
}

fun logsCsv(list: List<LogRow>): String {
    val sb = StringBuilder("Date,Time,Customer,Phone,Meal,Entry type\n")
    list.forEach { l ->
        sb.append("${l.date},${csvQ(timeText(l.time))},${csvQ(l.name)},${csvQ(l.phone)},")
        sb.append("${csvQ(mealLabel(l.meal))},${if (l.manual) "Manual" else "QR scan"}\n")
    }
    return sb.toString()
}

fun fullCsv(title: String, customers: List<Customer>, logs: List<LogRow>): String {
    val counts = logs.groupingBy { it.customerId }.eachCount()
    return title + "\n\nCUSTOMERS\n" + customersCsv(customers, counts) +
        "\nMEAL HISTORY\n" + logsCsv(logs)
}

fun customerCsv(c: Customer, logs: List<LogRow>): String =
    fullCsv("Customer report: ${c.name}", listOf(c), logs)
    
// New period for "Renew": starts the day after expiry (or today if already expired)
fun renewPeriod(c: Customer): Pair<LocalDate, LocalDate> {
    val today = LocalDate.now()
    val oldEnd = LocalDate.parse(c.endDate)
    val ns = if (oldEnd.plusDays(1).isAfter(today)) oldEnd.plusDays(1) else today
    return Pair(ns, calendarEnd(ns))
}
