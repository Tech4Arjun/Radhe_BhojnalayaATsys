package com.tech4arjun.messattendance

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
data class Customer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val diet: String,
    val plan: String,                    // SINGLE or DOUBLE
    val startDate: String,               // yyyy-MM-dd
    val endDate: String,
    val absentDays: Int = 0,
    val payStatus: String = "UNPAID",    // UNPAID, CASH, ONLINE
    @ColumnInfo(defaultValue = "0") val dueAmount: Long = 0,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(indices = [Index(value = ["customerId", "meal", "date"], unique = true)])
data class MealLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val meal: String,                    // MEAL, MORNING, EVENING
    val date: String,
    val time: Long,
    val manual: Boolean = false
)

@Entity
data class PayMethod(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val label: String,
    val path: String
)

data class LogRow(
    val id: Long, val customerId: Long, val name: String, val phone: String,
    val meal: String, val date: String, val time: Long, val manual: Boolean
)

@Dao
interface AppDao {
    @Insert suspend fun insertCustomers(list: List<Customer>)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertLogs(list: List<MealLog>)
    @Query("DELETE FROM MealLog") suspend fun clearLogs()
    @Query("DELETE FROM Customer") suspend fun clearCustomers()
    @Query("DELETE FROM PayMethod") suspend fun clearPay()
    @Query("SELECT * FROM PayMethod ORDER BY id") suspend fun payMethodsOnce(): List<PayMethod>
    @Query("SELECT * FROM MealLog ORDER BY id") suspend fun logsRaw(): List<MealLog>
    
    @Insert suspend fun insertCustomer(c: Customer): Long
    @Update suspend fun updateCustomer(c: Customer)
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertLog(l: MealLog): Long

    @Query("SELECT * FROM Customer WHERE id = :id") suspend fun customer(id: Long): Customer?
    @Query("SELECT * FROM Customer ORDER BY name COLLATE NOCASE") fun customers(): Flow<List<Customer>>
    @Query("SELECT * FROM Customer ORDER BY name COLLATE NOCASE") suspend fun customersOnce(): List<Customer>

    @Query("SELECT meal FROM MealLog WHERE customerId = :id AND date = :day")
    suspend fun mealsOnDate(id: Long, day: String): List<String>

    @Query("DELETE FROM MealLog WHERE customerId = :id") suspend fun deleteLogsOf(id: Long)
    @Query("DELETE FROM Customer WHERE id = :id") suspend fun deleteCustomerRow(id: Long)

    @Query("""SELECT l.id AS id, l.customerId AS customerId, c.name AS name, c.phone AS phone,
        l.meal AS meal, l.date AS date, l.time AS time, l.manual AS manual
        FROM MealLog l JOIN Customer c ON c.id = l.customerId
        WHERE l.date >= :startDate AND l.date <= :endDate
        ORDER BY l.date DESC, l.time DESC""")
    fun logsBetween(startDate: String, endDate: String): Flow<List<LogRow>>

    @Query("""SELECT l.id AS id, l.customerId AS customerId, c.name AS name, c.phone AS phone,
        l.meal AS meal, l.date AS date, l.time AS time, l.manual AS manual
        FROM MealLog l JOIN Customer c ON c.id = l.customerId
        WHERE l.customerId = :id ORDER BY l.date DESC, l.time DESC""")
    suspend fun logsOfCustomer(id: Long): List<LogRow>

    @Query("""SELECT l.id AS id, l.customerId AS customerId, c.name AS name, c.phone AS phone,
        l.meal AS meal, l.date AS date, l.time AS time, l.manual AS manual
        FROM MealLog l JOIN Customer c ON c.id = l.customerId
        ORDER BY l.date DESC, l.time DESC""")
    suspend fun allLogs(): List<LogRow>

    @Insert suspend fun insertPay(p: PayMethod): Long
    @Query("SELECT * FROM PayMethod ORDER BY id") fun payMethods(): Flow<List<PayMethod>>
    @Query("DELETE FROM PayMethod WHERE id = :id") suspend fun deletePay(id: Long)
}

// @Database(entities = [Customer::class, MealLog::class, PayMethod::class], version = 2, exportSchema = false)
// abstract class AppDb : RoomDatabase() {
//     abstract fun dao(): AppDao

//     companion object {
//         @Volatile private var inst: AppDb? = null
//         fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
//             inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "mess.db")
//                 .fallbackToDestructiveMigration()
//                 .build().also { inst = it }
//         }
//     }
// }
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE Customer ADD COLUMN dueAmount INTEGER NOT NULL DEFAULT 0")
    }
}

@Database(entities = [Customer::class, MealLog::class, PayMethod::class], version = 3, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "mess.db")
                .addMigrations(MIGRATION_2_3)
                .fallbackToDestructiveMigration()
                .build().also { inst = it }
        }
    }
}
