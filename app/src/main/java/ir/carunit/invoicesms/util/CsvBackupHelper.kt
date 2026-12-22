package ir.carunit.invoicesms.util

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import ir.carunit.invoicesms.data.CustomerEntity
import ir.carunit.invoicesms.data.SmsLogEntity
import java.io.File

object CsvBackupHelper {

    fun exportCustomersCsv(context: Context, customers: List<CustomerEntity>): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val dateStr = PersianDateUtils.todayJalali().format().replace("/", "-")
        val file = File(dir, "customers-backup-$dateStr.csv")
        val sb = StringBuilder()
        // UTF-8 BOM so Microsoft Excel renders Persian properly
        sb.append('﻿')
        sb.appendLine("نام,شماره تلفن,مبلغ کل,پرداخت شده,باقی مانده,تاریخ سررسید شمسی,یادآوری تکراری,یادداشت")
        for (c in customers) {
            val due = c.dueDateMillis?.let { PersianDateUtils.fromMillis(it).format() } ?: ""
            sb.appendLine(
                listOf(
                    escape(c.name),
                    escape(c.phone),
                    c.totalDebt.toString(),
                    c.paidAmount.toString(),
                    c.remainingDebt.toString(),
                    due,
                    escape(c.recurringType),
                    escape(c.note)
                ).joinToString(",")
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun exportSmsLogsCsv(context: Context, logs: List<SmsLogEntity>): File {
        val dir = File(context.cacheDir, "exports").apply { mkdirs() }
        val dateStr = PersianDateUtils.todayJalali().format().replace("/", "-")
        val file = File(dir, "sms-report-$dateStr.csv")
        val sb = StringBuilder()
        sb.append('﻿')
        sb.appendLine("نام مشتری,شماره تلفن,کانال ارسال,وضعیت,تعداد پارت,تاریخ شمسی,شناسه پیگیری,متن پیامک,خطا")
        for (l in logs) {
            sb.appendLine(
                listOf(
                    escape(l.customerName),
                    escape(l.phone),
                    escape(l.channelName),
                    escape(l.status),
                    l.partCount.toString(),
                    escape(PersianDateUtils.formatDateTimeFromMillis(l.sentAtMillis)),
                    escape(l.providerMessageId),
                    escape(l.messageText),
                    escape(l.errorMessage)
                ).joinToString(",")
            )
        }
        file.writeText(sb.toString(), Charsets.UTF_8)
        return file
    }

    fun parseCustomersCsv(csvContent: String): List<CustomerEntity> {
        val cleaned = csvContent.removePrefix("﻿")
        val lines = cleaned.lines().filter { it.isNotBlank() }
        if (lines.size <= 1) return emptyList()
        val results = mutableListOf<CustomerEntity>()
        for (line in lines.drop(1)) {
            val cols = splitCsvLine(line)
            if (cols.size >= 2) {
                val name = cols[0].trim()
                val phone = PersianDateUtils.normalizeIranPhone(cols[1].trim())
                if (name.isBlank() || phone.isBlank()) continue
                val total = cols.getOrNull(2)?.trim()?.toLongOrNull() ?: 0L
                val paid = cols.getOrNull(3)?.trim()?.toLongOrNull() ?: 0L
                val recurring = cols.getOrNull(6)?.trim()?.ifBlank { "ONCE" } ?: "ONCE"
                val note = cols.getOrNull(7)?.trim().orEmpty()
                results.add(
                    CustomerEntity(
                        name = name,
                        phone = phone,
                        totalDebt = total,
                        paidAmount = paid,
                        recurringType = recurring,
                        note = note
                    )
                )
            }
        }
        return results
    }

    fun shareFile(context: Context, file: File, title: String) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, title))
    }

    private fun escape(value: String): String {
        val v = value
            .replace("\"", "\"\"")
            .replace("\n", " ")
            .replace("\r", " ")
        return "\"$v\""
    }

    private fun splitCsvLine(line: String): List<String> {
        val out = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    cur.append('"')
                    i++
                }
                ch == '"' -> inQuotes = !inQuotes
                ch == ',' && !inQuotes -> {
                    out.add(cur.toString())
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        out.add(cur.toString())
        return out
    }
}
