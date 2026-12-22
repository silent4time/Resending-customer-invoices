package ir.carunit.invoicesms.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ir.carunit.invoicesms.data.AppDatabase
import ir.carunit.invoicesms.data.AppSettings
import ir.carunit.invoicesms.data.GatewayType
import ir.carunit.invoicesms.data.SmsLogEntity
import ir.carunit.invoicesms.sms.SmsGatewayManager
import ir.carunit.invoicesms.sms.SmsTemplateEngine
import ir.carunit.invoicesms.util.PersianDateUtils

class BulkSmsWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val batchId = inputData.getLong("batch_id", -1L)
        if (batchId == -1L) return Result.failure()

        val db = AppDatabase.get(context)
        val settings = AppSettings(context)
        val batch = db.scheduledBatchDao().getById(batchId) ?: return Result.failure()

        db.scheduledBatchDao().update(batch.copy(status = "RUNNING"))
        val gateway = GatewayType.fromKey(batch.channelKey)
        val ids = batch.recipientIdsCsv.split(",").mapNotNull { it.trim().toLongOrNull() }

        var successCount = 0
        var failCount = 0

        for (cid in ids) {
            val customer = db.customerDao().getById(cid) ?: continue
            val text = SmsTemplateEngine.render(batch.templateBody, customer, settings)
            val partInfo = PersianDateUtils.calculateSmsParts(text)
            val res = SmsGatewayManager.sendSms(context, customer.phone, text, settings, gateway)
            db.smsLogDao().insert(
                SmsLogEntity(
                    customerId = customer.id,
                    customerName = customer.name,
                    phone = customer.phone,
                    messageText = text,
                    channelName = res.channelLabel,
                    partCount = partInfo.partCount,
                    status = if (res.success) "SENT" else "FAILED",
                    providerMessageId = res.messageId,
                    errorMessage = res.error
                )
            )
            if (res.success) successCount++ else failCount++
        }

        db.scheduledBatchDao().update(batch.copy(status = "DONE"))
        showNotification(
            "ارسال گروهی تکمیل شد",
            "موفق: ${PersianDateUtils.toPersianDigits(successCount.toString())} | ناموفق: ${PersianDateUtils.toPersianDigits(failCount.toString())}"
        )
        return Result.success()
    }

    private fun showNotification(title: String, content: String) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "bulk_sms_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(channelId, "ارسال پیامک", NotificationManager.IMPORTANCE_DEFAULT)
            nm.createNotificationChannel(ch)
        }
        val notif = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_email)
            .setContentTitle(title)
            .setContentText(content)
            .setAutoCancel(true)
            .build()
        nm.notify((System.currentTimeMillis() % 10000).toInt(), notif)
    }
}
