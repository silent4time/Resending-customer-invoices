package ir.carunit.invoicesms.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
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

@Composable
fun CustomersScreen(
    customers: List<CustomerEntity>,
    settings: AppSettings,
    db: AppDatabase,
    onQuickSms: (CustomerEntity) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableStateOf(0) } // 0 = همه مخاطبین, 1 = فقط بدهکاران
    var searchQuery by remember { mutableStateOf("") }
    var editingCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var settleCustomer by remember { mutableStateOf<CustomerEntity?>(null) }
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

    val allMatches = customers.filter { c ->
        searchQuery.isBlank() ||
            c.name.contains(searchQuery, ignoreCase = true) ||
            c.phone.contains(PersianDateUtils.toEnglishDigits(searchQuery))
    }
    val debtorsOnly = allMatches.filter { it.remainingDebt > 0 }
    val activeList = if (selectedTab == 0) allMatches else debtorsOnly

    Scaffold(
        floatingActionButton = {
            FloatingActionButton(onClick = { editingCustomer = null; showAddDialog = true }) {
                Icon(Icons.Default.Add, contentDescription = "افزودن شخص")
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Search + Sync Contacts
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("جستجو در نام یا شماره...") },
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

            // Two tabs: All Contacts & Debtors Only
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("همه مخاطبین (${PersianDateUtils.toPersianDigits(allMatches.size.toString())})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("فقط بدهکاران (${PersianDateUtils.toPersianDigits(debtorsOnly.size.toString())})") }
                )
            }

            statusMessage?.let { msg ->
                AssistChip(
                    onClick = { statusMessage = null },
                    label = { Text(msg) },
                    leadingIcon = { Icon(Icons.Default.Info, contentDescription = null, modifier = Modifier.size(16.dp)) }
                )
            }

            // Horizontally scrollable table matching requested columns
            val hScroll = rememberScrollState()
            Column(modifier = Modifier.fillMaxSize().horizontalScroll(hScroll)) {
                // Table Header
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("تیک", modifier = Modifier.width(44.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Text("نام و نام خانوادگی", modifier = Modifier.width(136.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Text("شماره تلفن", modifier = Modifier.width(114.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Text("مبلغ بدهکاری", modifier = Modifier.width(110.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                    Text("تسویه / ویرایش / پیامک", modifier = Modifier.width(142.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
                }
                Divider()

                LazyColumn(
                    modifier = Modifier.fillMaxHeight(),
                    contentPadding = PaddingValues(bottom = 84.dp)
                ) {
                    items(activeList, key = { it.id }) { customer ->
                        val isDebtor = customer.remainingDebt > 0
                        Row(
                            modifier = Modifier
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = isDebtor,
                                onCheckedChange = { checked ->
                                    if (checked) {
                                        // Open debt form to enter amount & add to debtors list
                                        editingCustomer = customer
                                        showAddDialog = true
                                    } else {
                                        // Unchecking marks as settled
                                        settleCustomer = customer
                                    }
                                },
                                modifier = Modifier.width(44.dp)
                            )
                            Text(
                                text = customer.name,
                                modifier = Modifier.width(136.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                text = PersianDateUtils.toPersianDigits(customer.phone),
                                modifier = Modifier.width(114.dp),
                                maxLines = 1,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = if (isDebtor) PersianDateUtils.formatMoney(customer.remainingDebt, "")
                                else "۰",
                                modifier = Modifier.width(110.dp),
                                maxLines = 1,
                                color = if (isDebtor) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.bodyMedium
                            )
                            Row(
                                modifier = Modifier.width(142.dp),
                                horizontalArrangement = Arrangement.spacedBy(2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                IconButton(onClick = { settleCustomer = customer }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "تسویه", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { editingCustomer = customer; showAddDialog = true }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.Edit, contentDescription = "ویرایش", modifier = Modifier.size(20.dp))
                                }
                                IconButton(onClick = { onQuickSms(customer) }, modifier = Modifier.size(36.dp)) {
                                    Icon(Icons.Default.Sms, contentDescription = "ارسال پیامک", tint = MaterialTheme.colorScheme.secondary, modifier = Modifier.size(20.dp))
                                }
                            }
                        }
                        Divider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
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

    settleCustomer?.let { c ->
        var amountStr by remember { mutableStateOf(c.remainingDebt.takeIf { it > 0 }?.toString() ?: "") }
        var note by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { settleCustomer = null },
            title = { Text("تسویه / ثبت پرداخت برای ${c.name}") },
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
                    val paid = PersianDateUtils.toEnglishDigits(amountStr).toLongOrNull() ?: c.remainingDebt
                    if (paid > 0L) {
                        scope.launch(Dispatchers.IO) {
                            db.paymentDao().insert(PaymentEntity(customerId = c.id, amount = paid, note = note))
                            db.customerDao().update(
                                c.copy(paidAmount = c.paidAmount + paid, updatedAtMillis = System.currentTimeMillis())
                            )
                        }
                        statusMessage = "پرداخت برای ${c.name} ثبت شد."
                    }
                    settleCustomer = null
                }) { Text("تأیید و ثبت") }
            },
            dismissButton = {
                TextButton(onClick = { settleCustomer = null }) { Text("انصراف") }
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
    var note by remember { mutableStateOf(initial?.note ?: "") }
    val today = PersianDateUtils.todayJalali()
    val initDue = initial?.dueDateMillis?.let { PersianDateUtils.fromMillis(it) } ?: today
    var dueYear by remember { mutableStateOf(initDue.year.toString()) }
    var dueMonth by remember { mutableStateOf(initDue.month.toString()) }
    var dueDay by remember { mutableStateOf(initDue.day.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "افزودن شخص جدید" else "ویرایش بدهی ${initial.name}") },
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
