package ir.carunit.invoicesms.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.carunit.invoicesms.data.AppSettings
import ir.carunit.invoicesms.data.CustomerEntity
import ir.carunit.invoicesms.data.ScheduledBatchEntity
import ir.carunit.invoicesms.data.SmsLogEntity
import ir.carunit.invoicesms.util.PersianDateUtils

@Composable
fun DashboardScreen(
    customers: List<CustomerEntity>,
    logs: List<SmsLogEntity>,
    scheduledBatches: List<ScheduledBatchEntity>,
    settings: AppSettings,
    onNavigateToSms: () -> Unit,
    onNavigateToCustomers: () -> Unit,
    onNavigateToSettings: () -> Unit
) {
    val debtors = customers.filter { it.remainingDebt > 0 }
    val totalRemaining = debtors.sumOf { it.remainingDebt }
    val pendingBatches = scheduledBatches.count { it.status == "PENDING" }
    val todayDate = PersianDateUtils.todayJalali().formatLong()
    val sentSuccessCount = logs.count { it.status == "SENT" || it.status == "DELIVERED" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header card with Jalali date synced to device clock
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = settings.companyName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "امروز: $todayDate",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(16.dp))
                Text(
                    text = "مجموع مطالبات باقی‌مانده",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f)
                )
                Text(
                    text = PersianDateUtils.formatMoney(totalRemaining, settings.currencyUnit),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onPrimary,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        // KPI Grid
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard(
                title = "تعداد بدهکاران",
                value = PersianDateUtils.toPersianDigits(debtors.size.toString()),
                icon = Icons.Default.People,
                modifier = Modifier.weight(1f)
            )
            KpiCard(
                title = "پیامک‌های موفق",
                value = PersianDateUtils.toPersianDigits(sentSuccessCount.toString()),
                icon = Icons.Default.CheckCircle,
                modifier = Modifier.weight(1f)
            )
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            KpiCard(
                title = "ارسال زمان‌بندی‌شده",
                value = PersianDateUtils.toPersianDigits(pendingBatches.toString()),
                icon = Icons.Default.ScheduleSend,
                modifier = Modifier.weight(1f)
            )
            KpiCard(
                title = "درگاه فعال",
                value = settings.selectedGateway.labelFa.substringBefore(" ("),
                icon = Icons.Default.Hub,
                modifier = Modifier.weight(1f)
            )
        }

        // Quick Actions
        Text("دسترسی سریع", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Button(
            onClick = onNavigateToSms,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            Icon(Icons.Default.Send, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("ارسال یا زمان‌بندی پیامک گروهی")
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OutlinedButton(
                onClick = onNavigateToCustomers,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("مدیریت بدهکاران")
            }
            OutlinedButton(
                onClick = onNavigateToSettings,
                modifier = Modifier.weight(1f).height(48.dp)
            ) {
                Icon(Icons.Default.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text("تنظیمات درگاه")
            }
        }
    }
}

@Composable
private fun KpiCard(title: String, value: String, icon: ImageVector, modifier: Modifier = Modifier) {
    Card(modifier = modifier, colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(title, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
