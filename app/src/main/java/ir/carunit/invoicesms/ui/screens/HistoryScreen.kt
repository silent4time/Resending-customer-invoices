package ir.carunit.invoicesms.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.carunit.invoicesms.data.AppDatabase
import ir.carunit.invoicesms.data.AppSettings
import ir.carunit.invoicesms.data.SmsLogEntity
import ir.carunit.invoicesms.sms.SmsGatewayManager
import ir.carunit.invoicesms.util.CsvBackupHelper
import ir.carunit.invoicesms.util.PersianDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun HistoryScreen(
    logs: List<SmsLogEntity>,
    settings: AppSettings,
    db: AppDatabase
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    Column(modifier = Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("تاریخچه ارسال پیامک‌ها", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            FilledTonalButton(onClick = {
                val file = CsvBackupHelper.exportSmsLogsCsv(context, logs)
                CsvBackupHelper.shareFile(context, file, "خروجی گزارش پیامک‌ها")
            }) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("خروجی اکسل")
            }
        }

        if (logs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("هنوز پیامکی ارسال نشده است.", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(logs, key = { it.id }) { log ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(log.customerName, fontWeight = FontWeight.Bold)
                                val ok = log.status == "SENT" || log.status == "DELIVERED"
                                Text(
                                    text = if (ok) "ارسال موفق" else "ناموفق",
                                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Text(
                                "${PersianDateUtils.toPersianDigits(log.phone)} • ${log.channelName} • ${PersianDateUtils.formatDateTimeFromMillis(log.sentAtMillis)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(log.messageText, style = MaterialTheme.typography.bodyMedium, maxLines = 3)
                            if (log.errorMessage.isNotBlank()) {
                                Text("خطا: ${log.errorMessage}", color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.labelSmall)
                            }
                            if (log.status == "FAILED") {
                                TextButton(onClick = {
                                    scope.launch {
                                        val res = SmsGatewayManager.sendSms(context, log.phone, log.messageText, settings)
                                        withContext(Dispatchers.IO) {
                                            db.smsLogDao().update(
                                                log.copy(
                                                    status = if (res.success) "SENT" else "FAILED",
                                                    providerMessageId = res.messageId,
                                                    errorMessage = res.error,
                                                    sentAtMillis = System.currentTimeMillis()
                                                )
                                            )
                                        }
                                    }
                                }) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("تلاش مجدد")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
