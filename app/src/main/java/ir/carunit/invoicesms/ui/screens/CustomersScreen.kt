package ir.carunit.invoicesms.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import ir.carunit.invoicesms.data.AppDatabase
import ir.carunit.invoicesms.data.AppSettings
import ir.carunit.invoicesms.data.CustomerEntity
import ir.carunit.invoicesms.data.PaymentEntity
import ir.carunit.invoicesms.util.ContactsHelper
import ir.carunit.invoicesms.util.PersianDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomersScreen(
    customers: List<CustomerEntity>,
    settings: AppSettings,
    db: AppDatabase,
    onQuickSms: (CustomerEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var searchQuery by remember { mutableStateOf("") }
    var filterMode by remember { mutableStateOf("DEBTORS") } // ALL, DEBTORS, PAID, OVERDUE
    var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var paymentCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var statusMessage by remember { mutableStateOf<String?>(null) }

    val contactPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            scope.launch {
                val contacts = withContext(Dispatchers.IO) { ContactsHelper.loadContacts(context) }
                var added = 0
                withContext(Dispatchers.IO) {
                    contacts.forEach { pc ->
                        if (db.customerDao().getByPhone(pc.phone) == null) {
                            db.customerDao().insert(CustomerEntity(name = pc.name, phone = pc.phone))
                            added++
                        }
                    }
                }
                statusMessage = "${PersianDateUtils.toPersianDigits(added.toString())} مخاطب جدید همگام‌سازی شد."
            }
        } else {
            statusMessage = "دسترسی به مخاطبین داده نشد."
        }
    }

    val now = System.currentTimeMillis()
    val filtered = customers.filter { c ->
        val matchesSearch = searchQuery.isBlank() ||
            c.name.contains(searchQuery, ignoreCase = true) ||
            c.phone.contains(PersianDateUtils.toEnglishDigits(searchQuery))
        val matchesFilter = when (filterMode) {
            "DEBTORS" -> c.remainingDebt > 0
            "PAID" -> c.isPaidOff
            "OVERDUE" -> c.remainingDebt > 0 && (c.dueDateMillis ?: Long.MAX_VALUE) < now
            else -> true
        }
        matchesSearch && matchesFilter
    }

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { editingCustomer = null; showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "افزودن مشتری")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("جستجوی نام یا شماره...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                FilledTonalIconButton(
                    onClick = { contactPermLauncher.launch(Manifest.permission.READ_CONTACTS) }
                ) {
                    Icon(Icons.Default.Sync, contentDescription = "همگام‌سازی مخاطبین")
                }
            }

            statusMessage?.let { msg ->
                AssistChip(
                    onClick = { statusMessage = null },
                    label = { Text(msg) },
                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filterMode == "ALL", onClick = { filterMode = "ALL" }, label = { Text("همه") })
                FilterChip(selected = filterMode == "DEBTORS", onClick = { filterMode = "DEBTORS" }, label = { Text("بدهکاران") })
                FilterChip(selected = filterMode == "OVERDUE", onClick = { filterMode = "OVERDUE" }, label = { Text("سررسید گذشته") })
                FilterChip(selected = filterMode == "PAID", onClick = { filterMode = "PAID" }, label = { Text("تسویه‌شده") })
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 84.dp)
            ) {
                items(filtered, key = { it.id }) { customer ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text(customer.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                    Text(
                                        PersianDateUtils.toPersianDigits(customer.phone),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Text(
                                    text = if (customer.remainingDebt > 0)
                                        PersianDateUtils.formatMoney(customer.remainingDebt, settings.currencyUnit)
                                    else "تسویه شده",
                                    color = if (customer.remainingDebt > 0) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            if (customer.note.isNotBlank()) {
                                Text(customer.note, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                TextButton(onClick = { paymentCustomer = customer }) {
                                    Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ثبت پرداخت")
                                }
                                TextButton(onClick = { onQuickSms(customer) }) {
                                    Icon(Icons.Default.Sms, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ارسال پیامک")
                                }
                                TextButton(onClick = { editingCustomer = customer; showAddDialog = true }) {
                                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("ویرایش")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        CustomerDebtDialog(
            initial = editingCustomer,
            currencyUnit = settings.currencyUnit,
            onDismiss = { showAddDialog = false },
            onSave = { entity ->
                scope.launch(Dispatchers.IO) {
                    if (entity.id == 0L) db.customerDao().insert(entity) else db.customerDao().update(entity)
                }
                showAddDialog = false
            },
            onDelete = { entity ->
                scope.launch(Dispatchers.IO) { db.customerDao().delete(entity) }
                showAddDialog = false
            }
        )
    }

    paymentCustomer?.let { c ->
        var amountStr by remember { mutableStateOf("") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { paymentCustomer = null },
            title = { Text("ثبت پرداخت برای ${c.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("مانده فعلی: ${PersianDateUtils.formatMoney(c.remainingDebt, settings.currencyUnit)}")
                    OutlinedTextField(
                        value = amountStr,
                        onValueChange = { amountStr = it },
                        label = { Text("مبلغ پرداختی (${settings.currencyUnit})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = note,
                        onValueChange = { note = it },
                        label = { Text("توضیحات (اختیاری)") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    val paid = PersianDateUtils.toEnglishDigits(amountStr).toLongOrNull() ?: 0L
                    if (paid > 0L) {
                        scope.launch(Dispatchers.IO) {
                            db.paymentDao().insert(PaymentEntity(customerId = c.id, amount = paid, note = note))
                            db.customerDao().update(c.copy(paidAmount = c.paidAmount + paid, updatedAtMillis = System.currentTimeMillis()))
                        }
                    }
                    paymentCustomer = null
                }) { Text("ثبت پرداخت") }
            },
            dismissButton = {
                TextButton(onClick = { paymentCustomer = null }) { Text("انصراف") }
            }
        )
    }
}

@Composable
private fun CustomerDebtDialog(
    initial: CustomerEntity?,
    currencyUnit: String,
    onDismiss: () -> Unit,
    onSave: (CustomerEntity) -> Unit,
    onDelete: (CustomerEntity) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var phone by remember { mutableStateOf(initial?.phone ?: "") }
    var totalDebt by remember { mutableStateOf(initial?.totalDebt?.takeIf { it > 0 }?.toString() ?: "") }
    var paidAmount by remember { mutableStateOf(initial?.paidAmount?.takeIf { it > 0 }?.toString() ?: "") }
    var recurring by remember { mutableStateOf(initial?.recurringType ?: "ONCE") }
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val today = PersianDateUtils.todayJalali()
    val initDue = initial?.dueDateMillis?.let { PersianDateUtils.fromMillis(it) } ?: today
    var dueYear by remember { mutableStateOf(initDue.year.toString()) }
    var dueMonth by remember { mutableStateOf(initDue.month.toString()) }
    var dueDay by remember { mutableStateOf(initDue.day.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "ثبت بدهی جدید" else "ویرایش صورتحساب مشتری") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("نام و نام خانوادگی") }, singleLine = true)
                OutlinedTextField(value = phone, onValueChange = { phone = it }, label = { Text("شماره موبایل") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone), singleLine = true)
                OutlinedTextField(value = totalDebt, onValueChange = { totalDebt = it }, label = { Text("مبلغ کل بدهی ($currencyUnit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(value = paidAmount, onValueChange = { paidAmount = it }, label = { Text("مبلغ پرداخت‌شده ($currencyUnit)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                Text("تاریخ سررسید (هجری شمسی):", style = MaterialTheme.typography.labelLarge)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(value = dueDay, onValueChange = { dueDay = it }, label = { Text("روز") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = dueMonth, onValueChange = { dueMonth = it }, label = { Text("ماه") }, modifier = Modifier.weight(1f), singleLine = true)
                    OutlinedTextField(value = dueYear, onValueChange = { dueYear = it }, label = { Text("سال") }, modifier = Modifier.weight(1.4f), singleLine = true)
                }
                OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("یادداشت") }, singleLine = true)
            }
        },
        confirmButton = {
            Button(onClick = {
                val total = PersianDateUtils.toEnglishDigits(totalDebt).toLongOrNull() ?: 0L
                val paid = PersianDateUtils.toEnglishDigits(paidAmount).toLongOrNull() ?: 0L
                val jy = PersianDateUtils.toEnglishDigits(dueYear).toIntOrNull() ?: today.year
                val jm = (PersianDateUtils.toEnglishDigits(dueMonth).toIntOrNull() ?: today.month).coerceIn(1, 12)
                val jd = (PersianDateUtils.toEnglishDigits(dueDay).toIntOrNull() ?: today.day).coerceIn(1, 31)
                val dueMs = PersianDateUtils.toMillis(jy, jm, jd)
                onSave(
                    (initial ?: CustomerEntity(name = "", phone = "")).copy(
                        name = name.trim(),
                        phone = PersianDateUtils.normalizeIranPhone(phone),
                        totalDebt = total,
                        paidAmount = paid,
                        dueDateMillis = dueMs,
                        recurringType = recurring,
                        note = note.trim(),
                        updatedAtMillis = System.currentTimeMillis()
                    )
                )
            }) { Text("ذخیره") }
        },
        dismissButton = {
            Row {
                if (initial != null) {
                    TextButton(onClick = { onDelete(initial) }) {
                        Text("حذف", color = MaterialTheme.colorScheme.error)
                    }
                }
                TextButton(onClick = onDismiss) { Text("انصراف") }
            }
        }
    )
}
