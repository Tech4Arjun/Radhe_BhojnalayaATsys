package com.tech4arjun.messattendance

import android.content.Context
import android.util.Base64
import androidx.room.withTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

suspend fun buildBackup(ctx: Context, dao: AppDao): String {
    QrCodec.encode(ctx, 0L) // makes sure the QR secret exists
    val customers = dao.customersOnce()
    val logs = dao.logsRaw()
    val pays = dao.payMethodsOnce()
    return withContext(Dispatchers.IO) {
        val root = JSONObject()
        root.put("app", "MessAttendance")
        root.put("version", 1)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("secret", ctx.getSharedPreferences("sec", Context.MODE_PRIVATE).getString("k", "") ?: "")

        val ca = JSONArray()
        customers.forEach { c ->
            val o = JSONObject()
            o.put("id", c.id); o.put("name", c.name); o.put("phone", c.phone); o.put("diet", c.diet)
            o.put("plan", c.plan); o.put("startDate", c.startDate); o.put("endDate", c.endDate)
            o.put("absentDays", c.absentDays)
            o.put("dueAmount", c.dueAmount)
            o.put("payStatus", c.payStatus); o.put("createdAt", c.createdAt)
            ca.put(o)
        }
        root.put("customers", ca)

        val la = JSONArray()
        logs.forEach { l ->
            val o = JSONObject()
            o.put("id", l.id); o.put("customerId", l.customerId); o.put("meal", l.meal)
            o.put("date", l.date); o.put("time", l.time); o.put("manual", l.manual)
            la.put(o)
        }
        root.put("logs", la)

        val pa = JSONArray()
        pays.forEach { p ->
            val f = File(p.path)
            if (f.exists()) {
                val o = JSONObject()
                o.put("id", p.id); o.put("label", p.label)
                o.put("image", Base64.encodeToString(f.readBytes(), Base64.NO_WRAP))
                pa.put(o)
            }
        }
        root.put("pay", pa)
        root.toString()
    }
}

// Replaces ALL current data with the backup. The file is fully read first,
// so a bad file never wipes your current data.
suspend fun restoreBackup(ctx: Context, dao: AppDao, text: String): String {
    val root = JSONObject(text)
    if (root.optString("app") != "MessAttendance") {
        throw IllegalArgumentException("This is not a backup file from this app")
    }
    if (root.optInt("version", 0) > 1) {
        throw IllegalArgumentException("Backup is from a newer app version")
    }

    val customers = ArrayList<Customer>()
    val ca = root.getJSONArray("customers")
    for (i in 0 until ca.length()) {
        val o = ca.getJSONObject(i)
        customers.add(
            Customer(
                id = o.getLong("id"), name = o.getString("name"), phone = o.getString("phone"),
                diet = o.getString("diet"), plan = o.getString("plan"),
                startDate = o.getString("startDate"), endDate = o.getString("endDate"),
                absentDays = o.optInt("absentDays", 0),
                dueAmount = o.optLong("dueAmount", 0L), payStatus = o.optString("payStatus", "UNPAID"),
                createdAt = o.optLong("createdAt", System.currentTimeMillis())
            )
        )
    }

    val logs = ArrayList<MealLog>()
    val la = root.getJSONArray("logs")
    for (i in 0 until la.length()) {
        val o = la.getJSONObject(i)
        logs.add(
            MealLog(
                id = o.getLong("id"), customerId = o.getLong("customerId"), meal = o.getString("meal"),
                date = o.getString("date"), time = o.getLong("time"), manual = o.optBoolean("manual", false)
            )
        )
    }

    val payInfo = ArrayList<Triple<Long, String, ByteArray>>()
    val pa = root.optJSONArray("pay")
    if (pa != null) {
        for (i in 0 until pa.length()) {
            val o = pa.getJSONObject(i)
            val img = o.optString("image", "")
            if (img.isNotEmpty()) {
                payInfo.add(Triple(o.getLong("id"), o.getString("label"), Base64.decode(img, Base64.DEFAULT)))
            }
        }
    }

    val oldPaths = dao.payMethodsOnce().map { it.path }
    val newPays = withContext(Dispatchers.IO) {
        val dir = File(ctx.filesDir, "pay")
        dir.mkdirs()
        payInfo.map { (id, label, bytes) ->
            val f = File(dir, "pay_${id}_${System.currentTimeMillis()}")
            f.writeBytes(bytes)
            PayMethod(id = id, label = label, path = f.absolutePath)
        }
    }

    AppDb.get(ctx).withTransaction {
        dao.clearLogs()
        dao.clearCustomers()
        dao.clearPay()
        dao.insertCustomers(customers)
        dao.insertLogs(logs)
        newPays.forEach { dao.insertPay(it) }
    }

    oldPaths.forEach { File(it).delete() }
    val secret = root.optString("secret", "")
    if (secret.isNotEmpty()) {
        ctx.getSharedPreferences("sec", Context.MODE_PRIVATE).edit().putString("k", secret).apply()
    }
    return "Restored: ${customers.size} customers, ${logs.size} meal records, ${newPays.size} payment QR(s)."
}
