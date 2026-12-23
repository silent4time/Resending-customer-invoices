package ir.carunit.invoicesms.data

import android.content.Context

enum class GatewayType(val key: String, val labelFa: String) {
    KAVENEGAR("kavenegar", "کاوه‌نگار (Kavenegar)"),
    SMS_IR("sms_ir", "SMS.ir (نسخه ۱ REST)"),
    MELIPAYAMAK("melipayamak", "ملی‌پیامک (MeliPayamak)"),
    IPPANEL_EDGE("ippanel", "فراز اس‌ام‌اس / آی‌پی‌پنل (Edge جدید)"),
    IPPANEL_LEGACY("ippanel_legacy", "فراز اس‌ام‌اس / آی‌پی‌پنل (API2 کلاسیک)"),
    GHASEDAK("ghasedak", "قاصدک (Ghasedak)"),
    CUSTOM_REST("custom", "درگاه سفارشی (Custom REST API)"),
    LOCAL_SIM("sim", "ارسال با سیم‌کارت گوشی");

    companion object {
        fun fromKey(key: String): GatewayType = entries.find { it.key == key } ?: IPPANEL_EDGE
    }
}

class AppSettings(context: Context) {
    private val prefs = context.getSharedPreferences("invoice_app_settings", Context.MODE_PRIVATE)

    var selectedGateway: GatewayType
        get() = GatewayType.fromKey(prefs.getString("gateway", GatewayType.IPPANEL_EDGE.key) ?: "ippanel")
        set(value) = prefs.edit().putString("gateway", value.key).apply()

    var apiKey: String
        get() = prefs.getString("api_key", "") ?: ""
        set(value) = prefs.edit().putString("api_key", value.trim()).apply()

    var username: String
        get() = prefs.getString("username", "") ?: ""
        set(value) = prefs.edit().putString("username", value.trim()).apply()

    var password: String
        get() = prefs.getString("password", "") ?: ""
        set(value) = prefs.edit().putString("password", value).apply()

    var senderNumber: String
        get() = prefs.getString("sender_number", "") ?: ""
        set(value) = prefs.edit().putString("sender_number", value.trim()).apply()

    var patternCode: String
        get() = prefs.getString("pattern_code", "") ?: ""
        set(value) = prefs.edit().putString("pattern_code", value.trim()).apply()

    var ippanelUseAccessKeyPrefix: Boolean
        get() = prefs.getBoolean("ippanel_access_key_prefix", false)
        set(value) = prefs.edit().putBoolean("ippanel_access_key_prefix", value).apply()

    var customEndpointUrl: String
        get() = prefs.getString("custom_url", "") ?: ""
        set(value) = prefs.edit().putString("custom_url", value.trim()).apply()

    var customHttpMethod: String
        get() = prefs.getString("custom_method", "POST") ?: "POST"
        set(value) = prefs.edit().putString("custom_method", value.uppercase()).apply()

    var customHeadersJson: String
        get() = prefs.getString("custom_headers", "{\"Authorization\":\"Bearer {apiKey}\"}") ?: "{}"
        set(value) = prefs.edit().putString("custom_headers", value).apply()

    var customBodyTemplate: String
        get() = prefs.getString("custom_body", "{\"to\":\"{receptor}\",\"message\":\"{message}\",\"from\":\"{sender}\"}") ?: ""
        set(value) = prefs.edit().putString("custom_body", value).apply()

    var defaultSmsTemplate: String
        get() = prefs.getString(
            "default_sms_template",
            "{name} عزیز، سلام.\nمانده صورتحساب شما در {company}: {amount}\nلطفاً به شماره کارت:\n{card}\nواریز فرمایید.\nتاریخ: {date}"
        ) ?: ""
        set(value) = prefs.edit().putString("default_sms_template", value).apply()

    var cardNumber: String
        get() = prefs.getString("card_number", "") ?: ""
        set(value) = prefs.edit().putString("card_number", value.trim()).apply()

    var shebaNumber: String
        get() = prefs.getString("sheba_number", "") ?: ""
        set(value) = prefs.edit().putString("sheba_number", value.trim()).apply()

    var companyName: String
        get() = prefs.getString("company_name", "فروشگاه من") ?: "فروشگاه من"
        set(value) = prefs.edit().putString("company_name", value.trim()).apply()

    var currencyUnit: String
        get() = prefs.getString("currency_unit", "تومان") ?: "تومان"
        set(value) = prefs.edit().putString("currency_unit", value).apply()

    var costPerPart: Int
        get() = prefs.getInt("cost_per_part", 250)
        set(value) = prefs.edit().putInt("cost_per_part", value).apply()

    var themeMode: String // SYSTEM, LIGHT, DARK
        get() = prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM"
        set(value) = prefs.edit().putString("theme_mode", value).apply()

    var selectedSimSubId: Int
        get() = prefs.getInt("sim_sub_id", -1)
        set(value) = prefs.edit().putInt("sim_sub_id", value).apply()
}
