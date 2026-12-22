package ir.carunit.invoicesms.util

import java.text.DecimalFormat
import java.util.Calendar
import java.util.Locale

data class JalaliDate(val year: Int, val month: Int, val day: Int) {
    fun format(): String = String.format(Locale.US, "%04d/%02d/%02d", year, month, day)
    fun formatPersian(): String = PersianDateUtils.toPersianDigits(format())
    fun formatLong(): String {
        val monthName = PersianDateUtils.monthNames.getOrElse(month - 1) { "" }
        return PersianDateUtils.toPersianDigits("$day $monthName $year")
    }
}

object PersianDateUtils {
    val monthNames = listOf(
        "فروردین", "اردیبهشت", "خرداد", "تیر", "مرداد", "شهریور",
        "مهر", "آبان", "آذر", "دی", "بهمن", "اسفند"
    )

    private val persianDigits = charArrayOf('۰', '۱', '۲', '۳', '۴', '۵', '۶', '۷', '۸', '۹')
    private val arabicDigits = charArrayOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩')

    fun toPersianDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '0'..'9' -> sb.append(persianDigits[ch - '0'])
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun toEnglishDigits(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            val pIdx = persianDigits.indexOf(ch)
            val aIdx = arabicDigits.indexOf(ch)
            when {
                pIdx >= 0 -> sb.append(('0' + pIdx))
                aIdx >= 0 -> sb.append(('0' + aIdx))
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun formatMoney(amount: Long, unit: String = "تومان"): String {
        val formatted = DecimalFormat("#,###").format(amount)
        return "${toPersianDigits(formatted)} $unit"
    }

    fun normalizeIranPhone(raw: String): String {
        var digits = toEnglishDigits(raw).filter { it.isDigit() || it == '+' }
        digits = when {
            digits.startsWith("+98") -> "0" + digits.removePrefix("+98")
            digits.startsWith("0098") -> "0" + digits.removePrefix("0098")
            digits.startsWith("98") && digits.length >= 12 -> "0" + digits.removePrefix("98")
            digits.startsWith("9") && digits.length == 10 -> "0$digits"
            else -> digits
        }
        return digits.filter { it.isDigit() }
    }

    fun isValidIranMobile(raw: String): Boolean {
        val n = normalizeIranPhone(raw)
        return n.length == 11 && n.startsWith("09")
    }

    /** Gregorian to Jalali (Kazimierz M. Borkowski / JDF standard algorithm) */
    fun gregorianToJalali(gy: Int, gm: Int, gd: Int): JalaliDate {
        val gdm = intArrayOf(0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334)
        var gy2 = if (gm > 2) gy + 1 else gy
        var days = 355666 + (365 * gy) + ((gy2 + 3) / 4) - ((gy2 + 99) / 100) + ((gy2 + 399) / 400) + gd + gdm[gm - 1]
        var jy = -1595 + (33 * (days / 12053))
        days %= 12053
        jy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            jy += (days - 1) / 365
            days = (days - 1) % 365
        }
        val jm: Int
        val jd: Int
        if (days < 186) {
            jm = 1 + (days / 31)
            jd = 1 + (days % 31)
        } else {
            jm = 7 + ((days - 186) / 30)
            jd = 1 + ((days - 186) % 30)
        }
        return JalaliDate(jy, jm, jd)
    }

    /** Jalali to Gregorian for converting picker selections back to device epoch */
    fun jalaliToGregorian(jyInput: Int, jm: Int, jd: Int): Triple<Int, Int, Int> {
        val jy = jyInput + 1595
        var days = -355668 + (365 * jy) + ((jy / 33) * 8) + (((jy % 33) + 3) / 4) + jd +
            if (jm < 7) (jm - 1) * 31 else ((jm - 7) * 30) + 186
        var gy = 400 * (days / 146097)
        days %= 146097
        if (days > 36524) {
            gy += 100 * (--days / 36524)
            days %= 36524
            if (days >= 365) days++
        }
        gy += 4 * (days / 1461)
        days %= 1461
        if (days > 365) {
            gy += (days - 1) / 365
            days = (days - 1) % 365
        }
        var gd = days + 1
        val salA = intArrayOf(
            0, 31,
            if ((gy % 4 == 0 && gy % 100 != 0) || (gy % 400 == 0)) 29 else 28,
            31, 30, 31, 30, 31, 31, 30, 31, 30, 31
        )
        var gm = 0
        while (gm < 13 && gd > salA[gm]) {
            gd -= salA[gm]
            gm++
        }
        return Triple(gy, gm, gd)
    }

    fun fromMillis(millis: Long): JalaliDate {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        return gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun formatDateTimeFromMillis(millis: Long): String {
        val cal = Calendar.getInstance().apply { timeInMillis = millis }
        val j = gregorianToJalali(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
        val hh = String.format(Locale.US, "%02d", cal.get(Calendar.HOUR_OF_DAY))
        val mm = String.format(Locale.US, "%02d", cal.get(Calendar.MINUTE))
        return toPersianDigits("${j.format()} - $hh:$mm")
    }

    fun toMillis(jy: Int, jm: Int, jd: Int, hour: Int = 9, minute: Int = 0): Long {
        val (gy, gm, gd) = jalaliToGregorian(jy, jm, jd)
        val cal = Calendar.getInstance()
        cal.set(gy, gm - 1, gd, hour, minute, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    fun todayJalali(): JalaliDate = fromMillis(System.currentTimeMillis())

    /** Accurate SMS part & cost calculation (Unicode/Persian vs Latin GSM-7) */
    fun calculateSmsParts(text: String): SmsPartInfo {
        if (text.isEmpty()) return SmsPartInfo(0, 0, true, 70)
        val isUnicode = text.any { it.code > 127 }
        val len = text.length
        val parts = if (isUnicode) {
            if (len <= 70) 1 else (len + 66) / 67
        } else {
            if (len <= 160) 1 else (len + 152) / 153
        }
        val nextBoundary = if (isUnicode) {
            if (len <= 70) 70 else parts * 67
        } else {
            if (len <= 160) 160 else parts * 153
        }
        return SmsPartInfo(len, parts, isUnicode, nextBoundary - len)
    }
}

data class SmsPartInfo(
    val charCount: Int,
    val partCount: Int,
    val isUnicode: Boolean,
    val remainingInCurrentPart: Int
)
