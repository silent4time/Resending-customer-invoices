package ir.carunit.invoicesms.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import ir.carunit.invoicesms.data.*
import ir.carunit.invoicesms.sms.SmsGatewayManager
import ir.carunit.invoicesms.sms.SmsTemplateEngine
import ir.carunit.invoicesms.util.PersianDateUtils
import ir.carunit.invoicesms.worker.BulkSmsWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

@Composable
fun SmsComposeScreen(
    customers: List<CustomerEntity>,
    settings: AppSettings,
    db: AppDatabase,
    preselectedCustomerId: Long? = null
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var templateText by remember { mutableStateOf(SmsTemplateEngine.defaultTemplate) }
    var selectedChannel by remember { mutableStateOf(settings.selectedGateway) }
    var selectedIds by remember {
        mutableStateOf(
            if (preselectedCustomerId != null) setOf(preselectedCustomerId)
            else customers.filter { it.remainingDebt > 0 }.map { it.id }.toSet()
        )
    }
    var isScheduled by remember { mutableStateOf(false) }
    val today = PersianDateUtils.todayJalali()
    var sYear by remember { mutableStateOf(today.year.toString()) }
    var sMonth by remember { mutableStateOf(today.month.toString()) }
    var sDay by remember { mutableStateOf(today.day.toString()) }
    var sHour by remember { mutableStateOf("09") }
    var sMinute by remember { mutableStateOf("00") }

    var sending by remember { mutableStateOf(false) }
    var statusBanner by remember { mutableStateOf<String?>(null) }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    val sampleCustomer = customers.firstOrNull { selectedIds.contains(it.id) }
        ?: CustomerEntity(name = "علی رضایی", phone = "09120000000", totalDebt = 2_500_000L, paidAmount = 500_000L)
    val preview = SmsTemplateEngine.render(templateText, sampleCustomer, settings)
    val partInfo = PersianDateUtils.calculateSmsParts(preview)
    val estCostPerMsg = partInfo.partCount * settings.costPerPart
    val totalEstCost = estCostPerMsg * selectedIds.size

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("متن پیامک و متغیرها", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SmsTemplateEngine.variables.forEach { (token, label) ->
                AssistChip(
                    onClick = { templateText += " $token" },
                    label = { Text(label) }
                )
            }
        }

        OutlinedTextField(
            value = templateText,
            onValueChange = { templateText = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 130.dp),
            label = { Text("قالب متن پیامک") }
        )

        // Live preview + SMS part/cost calculator
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("پیش‌نمایش زنده (${sampleCustomer.name}):", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                Text(preview, style = MaterialTheme.typography.bodyMedium)
                Divider()
                Text(
                    "طول: ${PersianDateUtils.toPersianDigits(partInfo.charCount.toString())} کاراکتر | " +
                        "${PersianDateUtils.toPersianDigits(partInfo.partCount.toString())} صفحه (پارت) | " +
                        "هزینه تقریبی کل: ${PersianDateUtils.formatMoney(totalEstCost.toLong(), settings.currencyUnit)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }

        // Channel selector (Gateway vs Local SIM)
        Text("کانال ارسال", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = selectedChannel != GatewayType.LOCAL_SIM,
                onClick = { selectedChannel = settings.selectedGateway.takeIf { it != GatewayType.LOCAL_SIM } ?: GatewayType.KAVENEGAR },
                label = { Text("درگاه پیامکی") }
            )
            FilterChip(
                selected = selectedChannel == GatewayType.LOCAL_SIM,
                onClick = {
                    selectedChannel = GatewayType.LOCAL_SIM
                    smsPermLauncher.launch(arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE))
                },
                label = { Text("سیم‌کارت گوشی") }
            )
        }

        // Recipients summary
        Card {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("گیرندگان انتخاب‌شده: ${PersianDateUtils.toPersianDigits(selectedIds.size.toString())} نفر", fontWeight = FontWeight.Bold)
                    Row {
                        TextButton(onClick = { selectedIds = customers.filter { it.remainingDebt > 0 }.map { it.id }.toSet() }) { Text("همه بدهکاران") }
                        TextButton(onClick = { selectedIds = emptySet() }) { Text("لغو") }
                    }
                }
            }
        }

        // Scheduling toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("زمان‌بندی ارسال گروهی (تاریخ شمسی)")
            Switch(checked = isScheduled, onCheckedChange = { isScheduled = it })
        }

        if (isScheduled) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = sDay, onValueChange = { sDay = it }, label = { Text("روز") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(value = sMonth, onValueChange = { sMonth = it }, label = { Text("ماه") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(value = sYear, onValueChange = { sYear = it }, label = { Text("سال") }, modifier = Modifier.weight(1.3f), singleLine = true)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(value = sHour, onValueChange = { sHour = it }, label = { Text("ساعت") }, modifier = Modifier.weight(1f), singleLine = true)
                OutlinedTextField(value = sMinute, onValueChange = { sMinute = it }, label = { Text("دقیقه") }, modifier = Modifier.weight(1f), singleLine = true)
            }
        }

        statusBanner?.let {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Text(it, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }

        Button(
            onClick = {
                if (selectedIds.isEmpty()) {
                    statusBanner = "لطفاً حداقل یک گیرنده انتخاب کنید."
                    return@Button
                }
                if (isScheduled) {
                    scope.launch {
                        val jy = PersianDateUtils.toEnglishDigits(sYear).toIntOrNull() ?: today.year
                        val jm = (PersianDateUtils.toEnglishDigits(sMonth).toIntOrNull() ?: today.month).coerceIn(1, 12)
                        val jd = (PersianDateUtils.toEnglishDigits(sDay).toIntOrNull() ?: today.day).coerceIn(1, 31)
                        val hh = (PersianDateUtils.toEnglishDigits(sHour).toIntOrNull() ?: 9).coerceIn(0, 23)
                        val mm = (PersianDateUtils.toEnglishDigits(sMinute).toIntOrNull() ?: 0).coerceIn(0, 59)
                        val targetMs = PersianDateUtils.toMillis(jy, jm, jd, hh, mm)
                        val delayMs = (targetMs - System.currentTimeMillis()).coerceAtLeast(1000L)

                        val batchId = withContext(Dispatchers.IO) {
                            db.scheduledBatchDao().insert(
                                ScheduledBatchEntity(
                                    title = "ارسال گروهی (${selectedIds.size} نفر)",
                                    scheduledAtMillis = targetMs,
                                    templateBody = templateText,
                                    channelKey = selectedChannel.key,
                                    recipientIdsCsv = selectedIds.joinToString(",")
                                )
                            )
                        }
                        val req = OneTimeWorkRequestBuilder<BulkSmsWorker>()
                            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
                            .setInputData(Data.Builder().putLong("batch_id", batchId).build())
                            .build()
                        WorkManager.getInstance(context).enqueue(req)
                        statusBanner = "ارسال گروهی برای ${PersianDateUtils.formatDateTimeFromMillis(targetMs)} زمان‌بندی شد."
                    }
                } else {
                    sending = true
                    scope.launch {
                        var ok = 0
                        var fail = 0
                        for (cid in selectedIds) {
                            val c = customers.find { it.id == cid } ?: continue
                            val text = SmsTemplateEngine.render(templateText, c, settings)
                            val res = SmsGatewayManager.sendSms(context, c.phone, text, settings, selectedChannel)
                            withContext(Dispatchers.IO) {
                                db.smsLogDao().insert(
                                    SmsLogEntity(
                                        customerId = c.id,
                                        customerName = c.name,
                                        phone = c.phone,
                                        messageText = text,
                                        channelName = res.channelLabel,
                                        partCount = PersianDateUtils.calculateSmsParts(text).partCount,
                                        status = if (res.success) "SENT" else "FAILED",
                                        providerMessageId = res.messageId,
                                        errorMessage = res.error
                                    )
                                )
                            }
                            if (res.success) ok++ else fail++
                        }
                        sending = false
                        statusBanner = "ارسال انجام شد — موفق: ${PersianDateUtils.toPersianDigits(ok.toString())} | ناموفق: ${PersianDateUtils.toPersianDigits(fail.toString())}"
                    }
                }
            },
            enabled = !sending,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (sending) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            else Icon(if (isScheduled) Icons.Default.ScheduleSend else Icons.Default.Send, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(if (isScheduled) "ثبت زمان‌بندی ارسال" else "ارسال فوری پیامک‌ها")
        }
    }
}
