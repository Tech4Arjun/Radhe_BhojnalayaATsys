package com.tech4arjun.messattendance

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

object Meals {
    val all = listOf("BREAKFAST", "LUNCH", "DINNER")
    fun current(): String {
        val h = LocalTime.now().hour
        return when { h < 11 -> "BREAKFAST"; h < 16 -> "LUNCH"; else -> "DINNER" }
    }
    fun today(): String = LocalDate.now().toString()
}

fun daysLeft(end: String): Long =
    ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(end)) + 1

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

sealed class ScanResult {
    data class Ok(val name: String, val daysLeft: Long) : ScanResult()
    data class Fail(val reason: String, val name: String? = null) : ScanResult()
}

suspend fun checkIn(dao: AppDao, customerId: Long, meal: String, manual: Boolean): ScanResult {
    val c = dao.customer(customerId) ?: return ScanResult.Fail("Customer not found")
    val p = dao.latestPackage(customerId) ?: return ScanResult.Fail("No package", c.name)
    val today = LocalDate.now()
    if (today.isBefore(LocalDate.parse(p.startDate))) return ScanResult.Fail("Package not started", c.name)
    if (today.isAfter(LocalDate.parse(p.endDate))) return ScanResult.Fail("Package expired", c.name)
    if (!p.paid) return ScanResult.Fail("Payment pending", c.name)
    if (meal !in p.meals.split(",")) return ScanResult.Fail("$meal is not in this package", c.name)
    val row = dao.insertLog(
        MealLog(customerId = customerId, meal = meal, date = today.toString(),
            time = System.currentTimeMillis(), manual = manual)
    )
    if (row == -1L) return ScanResult.Fail("Already taken: $meal", c.name)
    return ScanResult.Ok(c.name, daysLeft(p.endDate))
}

suspend fun checkInQr(ctx: Context, dao: AppDao, raw: String, meal: String): ScanResult {
    val id = QrCodec.decode(ctx, raw) ?: return ScanResult.Fail("Invalid QR")
    return checkIn(dao, id, meal, false)
}
