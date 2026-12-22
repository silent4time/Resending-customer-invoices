package ir.carunit.invoicesms

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.fragment.app.FragmentActivity
import ir.carunit.invoicesms.data.AppDatabase
import ir.carunit.invoicesms.data.AppSettings
import ir.carunit.invoicesms.ui.screens.*
import ir.carunit.invoicesms.ui.theme.InvoiceSmsTheme
import ir.carunit.invoicesms.ui.theme.loadVazirmatn
import ir.carunit.invoicesms.util.SecurityManager

class MainActivity : FragmentActivity() {

    private lateinit var security: SecurityManager
    private lateinit var settings: AppSettings
    private lateinit var db: AppDatabase

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        security = SecurityManager(this)
        settings = AppSettings(this)
        db = AppDatabase.get(this)
        val vazir = loadVazirmatn(this)

        setContent {
            var themeMode by remember { mutableStateOf(settings.themeMode) }
            var unlocked by remember { mutableStateOf(false) }
            var lockError by remember { mutableStateOf<String?>(null) }
            var tab by remember { mutableStateOf(0) }
            var quickCustomerId by remember { mutableStateOf<Long?>(null) }

            val customers by db.customerDao().observeAll().collectAsState(initial = emptyList())
            val logs by db.smsLogDao().observeAll().collectAsState(initial = emptyList())
            val batches by db.scheduledBatchDao().observeAll().collectAsState(initial = emptyList())

            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                InvoiceSmsTheme(themeMode = themeMode, fontFamily = vazir) {
                    if (!unlocked) {
                        val isSetup = !security.hasPin()
                        val canBio = security.biometricEnabled && security.canUseBiometric(this)
                        LockScreen(
                            isSetupMode = isSetup,
                            showBiometricButton = canBio,
                            errorMessage = lockError,
                            onPinEntered = { entered ->
                                if (isSetup) {
                                    security.setPin(entered)
                                    unlocked = true
                                } else if (security.verifyPin(entered)) {
                                    lockError = null
                                    unlocked = true
                                } else {
                                    lockError = "رمز عبور اشتباه است"
                                }
                            },
                            onBiometricClick = {
                                security.promptBiometric(
                                    activity = this,
                                    onSuccess = { unlocked = true },
                                    onError = { lockError = it }
                                )
                            }
                        )
                    } else {
                        Scaffold(
                            bottomBar = {
                                NavigationBar {
                                    NavigationBarItem(
                                        selected = tab == 0,
                                        onClick = { tab = 0 },
                                        icon = { Icon(Icons.Default.Dashboard, null) },
                                        label = { Text("داشبورد") }
                                    )
                                    NavigationBarItem(
                                        selected = tab == 1,
                                        onClick = { tab = 1 },
                                        icon = { Icon(Icons.Default.People, null) },
                                        label = { Text("مشتریان") }
                                    )
                                    NavigationBarItem(
                                        selected = tab == 2,
                                        onClick = { tab = 2 },
                                        icon = { Icon(Icons.Default.Sms, null) },
                                        label = { Text("ارسال پیامک") }
                                    )
                                    NavigationBarItem(
                                        selected = tab == 3,
                                        onClick = { tab = 3 },
                                        icon = { Icon(Icons.Default.History, null) },
                                        label = { Text("تاریخچه") }
                                    )
                                    NavigationBarItem(
                                        selected = tab == 4,
                                        onClick = { tab = 4 },
                                        icon = { Icon(Icons.Default.Settings, null) },
                                        label = { Text("تنظیمات") }
                                    )
                                }
                            }
                        ) { padding ->
                            Box(modifier = Modifier.padding(padding)) {
                                when (tab) {
                                    0 -> DashboardScreen(
                                        customers = customers,
                                        logs = logs,
                                        scheduledBatches = batches,
                                        settings = settings,
                                        onNavigateToSms = { quickCustomerId = null; tab = 2 },
                                        onNavigateToCustomers = { tab = 1 },
                                        onNavigateToSettings = { tab = 4 }
                                    )
                                    1 -> CustomersScreen(
                                        customers = customers,
                                        settings = settings,
                                        db = db,
                                        onQuickSms = { c -> quickCustomerId = c.id; tab = 2 }
                                    )
                                    2 -> SmsComposeScreen(
                                        customers = customers,
                                        settings = settings,
                                        db = db,
                                        preselectedCustomerId = quickCustomerId
                                    )
                                    3 -> HistoryScreen(
                                        logs = logs,
                                        settings = settings,
                                        db = db
                                    )
                                    4 -> SettingsScreen(
                                        settings = settings,
                                        security = security,
                                        db = db,
                                        onThemeChanged = { themeMode = it }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onPause() {
        super.onPause()
        security.lastBackgroundTime = System.currentTimeMillis()
    }
}
