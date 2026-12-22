package ir.carunit.invoicesms.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.carunit.invoicesms.data.AppDatabase
import ir.carunit.invoicesms.data.AppSettings
import ir.carunit.invoicesms.data.GatewayType
import ir.carunit.invoicesms.util.CsvBackupHelper
import ir.carunit.invoicesms.util.SecurityManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: AppSettings,
    security: SecurityManager,
    db: AppDatabase,
    onThemeChanged: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var gateway by remember { mutableStateOf(settings.selectedGateway) }
    var apiKey by remember { mutableStateOf(settings.apiKey) }
    var username by remember { mutableStateOf(settings.username) }
    var password by remember { mutableStateOf(settings.password) }
    var sender by remember { mutableStateOf(settings.senderNumber) }
    var customUrl by remember { mutableStateOf(settings.customEndpointUrl) }
    var cardNumber by remember { mutableStateOf(settings.cardNumber) }
    var shebaNumber by remember { mutableStateOf(settings.shebaNumber) }
    var companyName by remember { mutableStateOf(settings.companyName) }
    var costPerPart by remember { mutableStateOf(settings.costPerPart.toString()) }
    var biometric by remember { mutableStateOf(security.biometricEnabled) }
    var themeMode by remember { mutableStateOf(settings.themeMode) }
    var expanded by remember { mutableStateOf(false) }
    var savedMsg by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("تنظیمات درگاه پیامک", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)

        ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
            OutlinedTextField(
                value = gateway.labelFa,
                onValueChange = {},
                readOnly = true,
                label = { Text("انتخاب درگاه پیامکی ایرانی") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
                modifier = Modifier.menuAnchor().fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                GatewayType.entries.forEach { gt ->
                    DropdownMenuItem(
                        text = { Text(gt.labelFa) },
                        onClick = { gateway = gt; expanded = false }
                    )
                }
            }
        }

        if (gateway == GatewayType.MELIPAYAMAK) {
            OutlinedTextField(value = username, onValueChange = { username = it }, label = { Text("نام کاربری ملی‌پیامک") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = password, onValueChange = { password = it }, label = { Text("رمز عبور / توکن وب‌سرویس") }, modifier = Modifier.fillMaxWidth())
        } else if (gateway != GatewayType.LOCAL_SIM) {
            OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("کلید API درگاه") }, modifier = Modifier.fillMaxWidth())
        }
        if (gateway != GatewayType.LOCAL_SIM) {
            OutlinedTextField(value = sender, onValueChange = { sender = it }, label = { Text("شماره خط اختصاصی فرستنده") }, modifier = Modifier.fillMaxWidth())
        }
        if (gateway == GatewayType.CUSTOM_REST) {
            OutlinedTextField(value = customUrl, onValueChange = { customUrl = it }, label = { Text("آدرس Endpoint درگاه سفارشی (HTTPS)") }, modifier = Modifier.fillMaxWidth())
        }

        Divider()
        Text("مشخصات کسب‌وکار و بانکی", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        OutlinedTextField(value = companyName, onValueChange = { companyName = it }, label = { Text("نام فروشگاه / شرکت") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = cardNumber, onValueChange = { cardNumber = it }, label = { Text("شماره کارت پیش‌فرض") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = shebaNumber, onValueChange = { shebaNumber = it }, label = { Text("شماره شبا (اختیاری)") }, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(value = costPerPart, onValueChange = { costPerPart = it }, label = { Text("تعرفه هر صفحه پیامک (${settings.currencyUnit})") }, modifier = Modifier.fillMaxWidth())

        Divider()
        Text("ظاهر و امنیت", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = themeMode == "SYSTEM", onClick = { themeMode = "SYSTEM"; onThemeChanged("SYSTEM") }, label = { Text("سیستم") })
            FilterChip(selected = themeMode == "LIGHT", onClick = { themeMode = "LIGHT"; onThemeChanged("LIGHT") }, label = { Text("روشن") })
            FilterChip(selected = themeMode == "DARK", onClick = { themeMode = "DARK"; onThemeChanged("DARK") }, label = { Text("تاریک") })
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("ورود با اثرانگشت")
            Switch(checked = biometric, onCheckedChange = { biometric = it })
        }

        Button(
            onClick = {
                settings.selectedGateway = gateway
                settings.apiKey = apiKey
                settings.username = username
                settings.password = password
                settings.senderNumber = sender
                settings.customEndpointUrl = customUrl
                settings.cardNumber = cardNumber
                settings.shebaNumber = shebaNumber
                settings.companyName = companyName
                settings.costPerPart = costPerPart.toIntOrNull() ?: 250
                settings.themeMode = themeMode
                security.biometricEnabled = biometric
                savedMsg = "تنظیمات با موفقیت ذخیره شد."
            },
            modifier = Modifier.fillMaxWidth().height(50.dp)
        ) {
            Text("ذخیره تنظیمات")
        }

        OutlinedButton(
            onClick = {
                scope.launch {
                    val list = withContext(Dispatchers.IO) { db.customerDao().getAll() }
                    val file = CsvBackupHelper.exportCustomersCsv(context, list)
                    CsvBackupHelper.shareFile(context, file, "پشتیبان مشتریان (Excel/CSV)")
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text("پشتیبان‌گیری از مشتریان (CSV / Excel)")
        }

        savedMsg?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}
