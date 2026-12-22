package ir.carunit.invoicesms.sms

import ir.carunit.invoicesms.data.AppSettings
import ir.carunit.invoicesms.data.CustomerEntity
import ir.carunit.invoicesms.util.PersianDateUtils

object SmsTemplateEngine {
    val defaultTemplate =
        "{name} عزیز، سلام.\nمانده صورتحساب شما در {company}: {amount}\nلطفاً به شماره کارت:\n{card}\nواریز فرمایید.\nتاریخ: {date}"

    val variables = listOf(
        "{name}" to "نام مشتری",
        "{amount}" to "مانده بدهی",
        "{total}" to "مبلغ کل",
        "{paid}" to "پرداخت‌شده",
        "{card}" to "شماره کارت",
        "{sheba}" to "شماره شبا",
        "{date}" to "تاریخ امروز",
        "{due_date}" to "سررسید",
        "{company}" to "نام فروشگاه"
    )

    fun render(template: String, customer: CustomerEntity, settings: AppSettings): String {
        val unit = settings.currencyUnit
        val today = PersianDateUtils.todayJalali().formatPersian()
        val due = customer.dueDateMillis?.let { PersianDateUtils.fromMillis(it).formatPersian() } ?: "نامشخص"
        return template
            .replace("{name}", customer.name)
            .replace("{amount}", PersianDateUtils.formatMoney(customer.remainingDebt, unit))
            .replace("{total}", PersianDateUtils.formatMoney(customer.totalDebt, unit))
            .replace("{paid}", PersianDateUtils.formatMoney(customer.paidAmount, unit))
            .replace("{card}", settings.cardNumber.ifBlank { "—" })
            .replace("{sheba}", settings.shebaNumber.ifBlank { "—" })
            .replace("{date}", today)
            .replace("{due_date}", due)
            .replace("{company}", settings.companyName)
    }
}
