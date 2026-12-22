package ir.carunit.invoicesms.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "customers")
data class CustomerEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phone: String,
    val totalDebt: Long = 0L,
    val paidAmount: Long = 0L,
    val dueDateMillis: Long? = null,
    val recurringType: String = "ONCE", // ONCE, WEEKLY, BIWEEKLY, MONTHLY
    val note: String = "",
    val createdAtMillis: Long = System.currentTimeMillis(),
    val updatedAtMillis: Long = System.currentTimeMillis()
) {
    val remainingDebt: Long get() = (totalDebt - paidAmount).coerceAtLeast(0L)
    val isPaidOff: Boolean get() = totalDebt > 0 && remainingDebt == 0L
}

@Entity(tableName = "payments")
data class PaymentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val amount: Long,
    val note: String = "",
    val paidAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "sms_templates")
data class SmsTemplateEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val body: String,
    val isDefault: Boolean = false
)

@Entity(tableName = "sms_logs")
data class SmsLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val customerId: Long,
    val customerName: String,
    val phone: String,
    val messageText: String,
    val channelName: String,
    val partCount: Int = 1,
    val status: String, // SENT, DELIVERED, FAILED, QUEUED
    val providerMessageId: String = "",
    val errorMessage: String = "",
    val sentAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "scheduled_batches")
data class ScheduledBatchEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val scheduledAtMillis: Long,
    val templateBody: String,
    val channelKey: String,
    val recipientIdsCsv: String,
    val status: String = "PENDING", // PENDING, RUNNING, DONE, CANCELLED
    val workRequestId: String = ""
)

@Dao
interface CustomerDao {
    @Query("SELECT * FROM customers ORDER BY (totalDebt - paidAmount) DESC, name ASC")
    fun observeAll(): Flow<List<CustomerEntity>>

    @Query("SELECT * FROM customers")
    suspend fun getAll(): List<CustomerEntity>

    @Query("SELECT * FROM customers WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CustomerEntity?

    @Query("SELECT * FROM customers WHERE phone = :phone LIMIT 1")
    suspend fun getByPhone(phone: String): CustomerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(customer: CustomerEntity): Long

    @Update
    suspend fun update(customer: CustomerEntity)

    @Delete
    suspend fun delete(customer: CustomerEntity)
}

@Dao
interface PaymentDao {
    @Query("SELECT * FROM payments WHERE customerId = :customerId ORDER BY paidAtMillis DESC")
    fun observeForCustomer(customerId: Long): Flow<List<PaymentEntity>>

    @Insert
    suspend fun insert(payment: PaymentEntity)
}

@Dao
interface SmsTemplateDao {
    @Query("SELECT * FROM sms_templates ORDER BY isDefault DESC, id ASC")
    fun observeAll(): Flow<List<SmsTemplateEntity>>

    @Query("SELECT * FROM sms_templates")
    suspend fun getAll(): List<SmsTemplateEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(template: SmsTemplateEntity): Long

    @Delete
    suspend fun delete(template: SmsTemplateEntity)
}

@Dao
interface SmsLogDao {
    @Query("SELECT * FROM sms_logs ORDER BY sentAtMillis DESC")
    fun observeAll(): Flow<List<SmsLogEntity>>

    @Query("SELECT * FROM sms_logs")
    suspend fun getAll(): List<SmsLogEntity>

    @Insert
    suspend fun insert(log: SmsLogEntity): Long

    @Update
    suspend fun update(log: SmsLogEntity)

    @Query("DELETE FROM sms_logs")
    suspend fun clearAll()
}

@Dao
interface ScheduledBatchDao {
    @Query("SELECT * FROM scheduled_batches ORDER BY scheduledAtMillis ASC")
    fun observeAll(): Flow<List<ScheduledBatchEntity>>

    @Query("SELECT * FROM scheduled_batches WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ScheduledBatchEntity?

    @Insert
    suspend fun insert(batch: ScheduledBatchEntity): Long

    @Update
    suspend fun update(batch: ScheduledBatchEntity)

    @Delete
    suspend fun delete(batch: ScheduledBatchEntity)
}

@Database(
    entities = [
        CustomerEntity::class,
        PaymentEntity::class,
        SmsTemplateEntity::class,
        SmsLogEntity::class,
        ScheduledBatchEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun customerDao(): CustomerDao
    abstract fun paymentDao(): PaymentDao
    abstract fun templateDao(): SmsTemplateDao
    abstract fun smsLogDao(): SmsLogDao
    abstract fun scheduledBatchDao(): ScheduledBatchDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "invoice_sms.db"
                ).fallbackToDestructiveMigration().build().also { INSTANCE = it }
            }
        }
    }
}
