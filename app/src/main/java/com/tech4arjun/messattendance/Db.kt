package com.tech4arjun.messattendance

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity
data class Customer(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String, val phone: String, val diet: String
)

@Entity(indices = [Index("customerId")])
data class MealPackage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val startDate: String, val endDate: String,   // yyyy-MM-dd
    val meals: String,                            // "LUNCH,DINNER"
    val paid: Boolean
)

@Entity(indices = [Index(value = ["customerId", "meal", "date"], unique = true)])
data class MealLog(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long, val meal: String, val date: String,
    val time: Long, val manual: Boolean = false
)

data class CustomerRow(val id: Long, val name: String, val phone: String, val endDate: String?, val meals: String?)
data class MealCount(val meal: String, val total: Int)
data class ExportRow(val name: String, val phone: String, val meal: String, val date: String, val time: Long, val manual: Boolean)

@Dao
interface AppDao {
    @Insert suspend fun insertCustomer(c: Customer): Long
    @Insert suspend fun insertPackage(p: MealPackage): Long
    @Insert(onConflict = OnConflictStrategy.IGNORE) suspend fun insertLog(l: MealLog): Long

    @Query("SELECT * FROM Customer WHERE id = :id") suspend fun customer(id: Long): Customer?

    @Query("SELECT * FROM MealPackage WHERE customerId = :id ORDER BY endDate DESC LIMIT 1")
    suspend fun latestPackage(id: Long): MealPackage?

    @Query("UPDATE MealPackage SET endDate = :end, paid = 1 WHERE id = :id")
    suspend fun extendPackage(id: Long, end: String)

    @Query("""SELECT c.id AS id, c.name AS name, c.phone AS phone, p.endDate AS endDate, p.meals AS meals
        FROM Customer c LEFT JOIN MealPackage p
        ON p.id = (SELECT id FROM MealPackage WHERE customerId = c.id ORDER BY endDate DESC LIMIT 1)
        ORDER BY c.name""")
    fun rows(): Flow<List<CustomerRow>>

    @Query("SELECT meal, COUNT(*) AS total FROM MealLog WHERE date = :date GROUP BY meal")
    fun countsForDate(date: String): Flow<List<MealCount>>

    @Query("""SELECT c.name AS name, c.phone AS phone, l.meal AS meal, l.date AS date, l.time AS time, l.manual AS manual
        FROM MealLog l JOIN Customer c ON c.id = l.customerId ORDER BY l.time""")
    suspend fun exportRows(): List<ExportRow>
}

@Database(entities = [Customer::class, MealPackage::class, MealLog::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        @Volatile private var inst: AppDb? = null
        fun get(ctx: Context): AppDb = inst ?: synchronized(this) {
            inst ?: Room.databaseBuilder(ctx.applicationContext, AppDb::class.java, "mess.db")
                .build().also { inst = it }
        }
    }
}
