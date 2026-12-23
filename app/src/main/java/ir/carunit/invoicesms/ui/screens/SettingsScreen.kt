package ir.carunit.invoicesms.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import ir.carunit.invoicesms.data.AppDatabase
import ir.carunit.invoicesms.data.AppSettings
import ir.carunit.invoicesms.data.CustomerEntity
import ir.carunit.invoicesms.data.GatewayType
import ir.carunit.invoicesms.sms.SmsGatewayManager
import ir.carunit.invoicesms.sms.SmsTemplateEngine
import ir.carunit.invoicesms.util.CsvBackupHelper
import ir.carunit.invoicesms.util.PersianDateUtils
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
    var patternCode by remember { mutableStateOf(settings.patternCode) }
    var useAccessKeyPrefix by remember { mutableStateOf(settings.ippanelUseAccessKeyPrefix) }
    var customUrl by remember { mutableStateOf(settings.customEndpointUrl) }
    var customMethod by remember { mutableStateOf(settings.customHttpMethod) }
    var customHeaders by remember { mutableStateOf(settings.customHeadersJson) }
    var customBody by remember { mutableStateOf(settings.customBodyTemplate) }
    var defaultTemplate by remember { mutableStateOf(settings.defaultSmsTemplate) }
    var cardNumber by remember { mutableStateOf(settings.cardNumber) }
    var shebaNumber by remember { mutableStateOf(settings.shebaNumber) }
    var companyName by remember { mutableStateOf(settings.companyName) }
    var costPerPart by remember { mutableStateOf(settings.costPerPart.toString()) }
    var biometric by remember { mutableStateOf(security.biometricEnabled) }
    var themeMode by remember { mutableStateOf(settings.themeMode) }
    var testPhone by remember { mutableStateOf("") }
    var testResult by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var savedMsg by remember { mutableStateOf<String?>(null) }

    val smsPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    fun saveAll() {
        settings.selectedGateway = gateway
        settings.apiKey = apiKey
        settings.username = username
        settings.password = password
        settings.senderNumber = sender
        settings.patternCode = patternCode
        settings.ippanelUseAccessKeyPrefix = useAccessKeyPrefix
        settings.customEndpointUrl = customUrl
        settings.customHttpMethod = customMethod
        settings.customHeadersJson = customHeaders
        settings.customBodyTemplate = customBody
        settings.defaultSmsTemplate = defaultTemplate
        settings.cardNumber = cardNumber
        settings.shebaNumber = shebaNumber
        settings.companyName = companyName
        settings.costPerPart = costPerPart.toIntOrNull() ?: 250
        settings.themeMode = themeMode
        security.biometricEnabled = biometric
    }

    val sampleCustomer = CustomerEntity(name = "علی رضایی", phone = "09120000000", totalDebt = 2_500_000L, paidAmount = 500_000L)
    val preview = SmsTemplateEngine.render(defaultTemplate, sampleCustomer, settings)
    val partInfo = PersianDateUtils.calculateSmsParts(preview)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("قالب یکسان متن پیامک (برای همه)", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SmsTemplateEngine.variables.forEach { (token, label) ->
                AssistChip(onClick = { defaultTemplate += " $token" }, label = { Text(label) })
            }
        }
        OutlinedTextField(
            value = defaultTemplate,
            onValueChange = { defaultTemplate = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
            label = { Text("متن پیش‌فرض پیامک برای تمام مشتریان") }
        )
        Text(
            "طول پیش‌نمایش: ${PersianDateUtils.toPersianDigits(partInfo.charCount.toString())} کاراکتر • ${PersianDateUtils.toPersianDigits(partInfo.partCount.toString())} صفحه",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.primary
        )

        Divider()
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
            OutlinedTextField(value = apiKey, onValueChange = { apiKey = it }, label = { Text("کلید API / توکن درگاه") }, modifier = Modifier.fillMaxWidth())
        }

        if (gateway != GatewayType.LOCAL_SIM) {
            OutlinedTextField(value = sender, onValueChange = { sender = it }, label = { Text("شماره خط اختصاصی فرستنده") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = patternCode, onValueChange = { patternCode = it }, label = { Text("کد پترن / الگو (اختیاری)") }, modifier = Modifier.fillMaxWidth())
        }

        if (gateway == GatewayType.IPPANEL_EDGE) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("افزودن پیشوند AccessKey به هدر Authorization")
                Switch(checked = useAccessKeyPrefix, onCheckedChange = { useAccessKeyPrefix = it })
            }
        }

        if (gateway == GatewayType.CUSTOM_REST) {
            OutlinedTextField(value = customUrl, onValueChange = { customUrl = it }, label = { Text("آدرس Endpoint (HTTPS)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = customMethod, onValueChange = { customMethod = it }, label = { Text("متد HTTP (POST / GET)") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = customHeaders, onValueChange = { customHeaders = it }, label = { Text("Headers JSON") }, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(value = customBody, onValueChange = { customBody = it }, label = { Text("Body JSON Template") }, modifier = Modifier.fillMaxWidth())
        }

        // Test SMS section
        OutlinedTextField(
            value = testPhone,
            onValueChange = { testPhone = it },
            label = { Text("شماره موبایل تست (مثلاً 0912...)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )
        OutlinedButton(
            onClick = {
                saveAll()
                if (gateway == GatewayType.LOCAL_SIM) {
                    smsPermLauncher.launch(arrayOf(Manifest.permission.SEND_SMS, Manifest.permission.READ_PHONE_STATE))
                }
                testing = true
                scope.launch {
                    val res = SmsGatewayManager.sendSms(context, testPhone, "پیامک آزمایشی از برنامه بدهکاران", settings, gateway)
                    testing = false
                    testResult = if (res.success) "تست موفق! شناسه: ${res.messageId}" else "خطا: ${res.error}"
                }
            },
            enabled = !testing && testPhone.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(if (testing) "در حال ارسال تست..." else "ارسال پیامک آزمایشی و تست درگاه")
        }
        testResult?.let {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                Text(it, modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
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
                saveAll()
                savedMsg = "همه تنظیمات و قالب پیامک با موفقیت ذخیره شد."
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
