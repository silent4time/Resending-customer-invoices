package ir.carunit.invoicesms.sms

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import androidx.core.content.ContextCompat
import ir.carunit.invoicesms.data.AppSettings
import ir.carunit.invoicesms.data.GatewayType
import ir.carunit.invoicesms.util.PersianDateUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

data class SmsSendResult(
    val success: Boolean,
    val messageId: String = "",
    val error: String = "",
    val channelLabel: String = ""
)

object SmsGatewayManager {
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .build()

    fun getAvailableSims(context: Context): List<SubscriptionInfo> {
        return try {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) {
                return emptyList()
            }
            val sm = context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
            sm.activeSubscriptionInfoList ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    suspend fun sendSms(
        context: Context,
        phone: String,
        message: String,
        settings: AppSettings,
        gatewayOverride: GatewayType? = null
    ): SmsSendResult = withContext(Dispatchers.IO) {
        val gateway = gatewayOverride ?: settings.selectedGateway
        val normalizedPhone = PersianDateUtils.normalizeIranPhone(phone)
        if (!PersianDateUtils.isValidIranMobile(normalizedPhone)) {
            return@withContext SmsSendResult(
                false,
                error = "شماره موبایل نامعتبر است: $phone (فرمت صحیح: 09xxxxxxxxx)",
                channelLabel = gateway.labelFa
            )
        }
        try {
            when (gateway) {
                GatewayType.KAVENEGAR -> sendKavenegar(normalizedPhone, message, settings)
                GatewayType.SMS_IR -> sendSmsIr(normalizedPhone, message, settings)
                GatewayType.MELIPAYAMAK -> sendMeliPayamak(normalizedPhone, message, settings)
                GatewayType.IPPANEL_EDGE -> sendIpPanelEdge(normalizedPhone, message, settings)
                GatewayType.IPPANEL_LEGACY -> sendIpPanelLegacy(normalizedPhone, message, settings)
                GatewayType.GHASEDAK -> sendGhasedak(normalizedPhone, message, settings)
                GatewayType.CUSTOM_REST -> sendCustomRest(normalizedPhone, message, settings)
                GatewayType.LOCAL_SIM -> sendViaLocalSim(context, normalizedPhone, message, settings.selectedSimSubId)
            }
        } catch (e: SecurityException) {
            SmsSendResult(false, error = "مجوز دسترسی به پیامک داده نشده است. از تنظیمات گوشی مجوز SEND_SMS را فعال کنید.", channelLabel = gateway.labelFa)
        } catch (e: Exception) {
            SmsSendResult(false, error = e.localizedMessage ?: "خطای نامشخص در ارتباط با درگاه", channelLabel = gateway.labelFa)
        }
    }

    private fun sendKavenegar(phone: String, message: String, s: AppSettings): SmsSendResult {
        if (s.apiKey.isBlank()) return SmsSendResult(false, error = "کلید API کاوه‌نگار وارد نشده است", channelLabel = GatewayType.KAVENEGAR.labelFa)
        val url = "https://api.kavenegar.com/v1/${s.apiKey}/sms/send.json"
        val form = FormBody.Builder()
            .add("receptor", phone)
            .add("message", message)
            .apply { if (s.senderNumber.isNotBlank()) add("sender", s.senderNumber) }
            .build()
        val req = Request.Builder().url(url).post(form).build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return SmsSendResult(false, error = "HTTP ${resp.code}: $body", channelLabel = GatewayType.KAVENEGAR.labelFa)
            val json = JSONObject(body)
            val status = json.optJSONObject("return")?.optInt("status", 0) ?: 0
            val msgId = json.optJSONArray("entries")?.optJSONObject(0)?.optString("messageid").orEmpty()
            return if (status == 200) {
                SmsSendResult(true, messageId = msgId, channelLabel = GatewayType.KAVENEGAR.labelFa)
            } else {
                val err = json.optJSONObject("return")?.optString("message").orEmpty()
                SmsSendResult(false, error = err.ifBlank { "خطای کاوه‌نگار ($status)" }, channelLabel = GatewayType.KAVENEGAR.labelFa)
            }
        }
    }

    private fun sendSmsIr(phone: String, message: String, s: AppSettings): SmsSendResult {
        if (s.apiKey.isBlank() || s.senderNumber.isBlank()) {
            return SmsSendResult(false, error = "کلید API و خط اختصاصی SMS.ir الزامی است", channelLabel = GatewayType.SMS_IR.labelFa)
        }
        val payload = JSONObject().apply {
            put("lineNumber", s.senderNumber)
            put("messageText", message)
            put("mobiles", JSONArray().put(phone))
        }
        val req = Request.Builder()
            .url("https://api.sms.ir/v1/send/bulk")
            .addHeader("X-API-KEY", s.apiKey)
            .addHeader("Accept", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return SmsSendResult(false, error = "HTTP ${resp.code}: $body", channelLabel = GatewayType.SMS_IR.labelFa)
            val json = JSONObject(body)
            val status = json.optInt("status", 0)
            val packId = json.optJSONObject("data")?.optString("packId").orEmpty()
            return if (status == 1) {
                SmsSendResult(true, messageId = packId, channelLabel = GatewayType.SMS_IR.labelFa)
            } else {
                SmsSendResult(false, error = json.optString("message", "خطا در SMS.ir: $body"), channelLabel = GatewayType.SMS_IR.labelFa)
            }
        }
    }

    private fun sendMeliPayamak(phone: String, message: String, s: AppSettings): SmsSendResult {
        if (s.username.isBlank() || s.password.isBlank()) {
            return SmsSendResult(false, error = "نام کاربری و رمز وب‌سرویس/توکن ملی‌پیامک الزامی است", channelLabel = GatewayType.MELIPAYAMAK.labelFa)
        }
        val payload = JSONObject().apply {
            put("username", s.username)
            put("password", s.password)
            put("to", phone)
            put("from", s.senderNumber)
            put("text", message)
            put("isFlash", false)
        }
        val req = Request.Builder()
            .url("https://rest.payamak-panel.com/api/SendSMS/SendSMS")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return SmsSendResult(false, error = "HTTP ${resp.code}: $body", channelLabel = GatewayType.MELIPAYAMAK.labelFa)
            val json = JSONObject(body)
            val retStatus = json.optInt("RetStatus", 0)
            val value = json.optString("Value", "")
            return if (retStatus == 1) {
                SmsSendResult(true, messageId = value, channelLabel = GatewayType.MELIPAYAMAK.labelFa)
            } else {
                SmsSendResult(false, error = json.optString("StrRetStatus", "خطا در ملی‌پیامک: $body"), channelLabel = GatewayType.MELIPAYAMAK.labelFa)
            }
        }
    }

    private fun sendIpPanelEdge(phone: String, message: String, s: AppSettings): SmsSendResult {
        if (s.apiKey.isBlank() || s.senderNumber.isBlank()) {
            return SmsSendResult(false, error = "توکن API و شماره خط فرستنده فراز/آی‌پی‌پنل الزامی است", channelLabel = GatewayType.IPPANEL_EDGE.labelFa)
        }
        val e164 = "+98" + phone.removePrefix("0")
        val payload = JSONObject().apply {
            put("sending_type", "webservice")
            put("from_number", s.senderNumber)
            put("message", message)
            put("params", JSONObject().apply {
                put("recipients", JSONArray().put(e164))
            })
        }
        val authValue = if (s.ippanelUseAccessKeyPrefix && !s.apiKey.startsWith("AccessKey ", ignoreCase = true)) {
            "AccessKey ${s.apiKey}"
        } else {
            s.apiKey
        }
        val req = Request.Builder()
            .url("https://edge.ippanel.com/v1/api/send")
            .addHeader("Authorization", authValue)
            .addHeader("Accept", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                return SmsSendResult(false, error = "HTTP ${resp.code}: $body", channelLabel = GatewayType.IPPANEL_EDGE.labelFa)
            }
            val json = JSONObject(body)
            val ok = json.optJSONObject("meta")?.optBoolean("status", false) ?: false
            val msgId = json.optJSONObject("data")?.optJSONArray("message_outbox_ids")?.optString(0).orEmpty()
            return if (ok) {
                SmsSendResult(true, messageId = msgId, channelLabel = GatewayType.IPPANEL_EDGE.labelFa)
            } else {
                val err = json.optJSONObject("meta")?.optString("message").orEmpty()
                SmsSendResult(false, error = err.ifBlank { "خطای فراز/آی‌پی‌پنل: $body" }, channelLabel = GatewayType.IPPANEL_EDGE.labelFa)
            }
        }
    }

    private fun sendIpPanelLegacy(phone: String, message: String, s: AppSettings): SmsSendResult {
        if (s.apiKey.isBlank() || s.senderNumber.isBlank()) {
            return SmsSendResult(false, error = "کلید API و شماره خط فرستنده آی‌پی‌پنل کلاسیک الزامی است", channelLabel = GatewayType.IPPANEL_LEGACY.labelFa)
        }
        val payload = JSONObject().apply {
            put("recipient", JSONArray().put(phone))
            put("sender", s.senderNumber)
            put("message", message)
        }
        val req = Request.Builder()
            .url("https://api2.ippanel.com/api/v1/sms/send/webservice/single")
            .addHeader("apikey", s.apiKey)
            .addHeader("Accept", "application/json")
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return SmsSendResult(false, error = "HTTP ${resp.code}: $body", channelLabel = GatewayType.IPPANEL_LEGACY.labelFa)
            val json = JSONObject(body)
            val status = json.optString("status", "")
            val code = json.optInt("code", 0)
            val msgId = json.optJSONObject("data")?.optString("message_id").orEmpty()
            return if (status.equals("OK", true) || code == 200) {
                SmsSendResult(true, messageId = msgId, channelLabel = GatewayType.IPPANEL_LEGACY.labelFa)
            } else {
                SmsSendResult(false, error = json.optString("error_message", "خطای IPPanel API2: $body"), channelLabel = GatewayType.IPPANEL_LEGACY.labelFa)
            }
        }
    }

    private fun sendGhasedak(phone: String, message: String, s: AppSettings): SmsSendResult {
        if (s.apiKey.isBlank()) return SmsSendResult(false, error = "کلید API قاصدک الزامی است", channelLabel = GatewayType.GHASEDAK.labelFa)
        val payload = JSONObject().apply {
            put("message", message)
            put("receptor", phone)
            if (s.senderNumber.isNotBlank()) put("lineNumber", s.senderNumber)
        }
        val req = Request.Builder()
            .url("https://gateway.ghasedak.me/rest/api/v1/WebService/SendSingleSms")
            .addHeader("ApiKey", s.apiKey)
            .post(payload.toString().toRequestBody(jsonMedia))
            .build()
        client.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) return SmsSendResult(false, error = "HTTP ${resp.code}: $body", channelLabel = GatewayType.GHASEDAK.labelFa)
            val json = JSONObject(body)
            val ok = json.optBoolean("isSuccess", false)
            val msgId = json.optJSONObject("data")?.optString("messageId").orEmpty()
            return if (ok) {
                SmsSendResult(true, messageId = msgId, channelLabel = GatewayType.GHASEDAK.labelFa)
            } else {
                SmsSendResult(false, error = json.optString("message", "خطا در قاصدک: $body"), channelLabel = GatewayType.GHASEDAK.labelFa)
            }
        }
    }

    private fun sendCustomRest(phone: String, message: String, s: AppSettings): SmsSendResult {
        if (s.customEndpointUrl.isBlank()) {
            return SmsSendResult(false, error = "آدرس API درگاه سفارشی وارد نشده است", channelLabel = GatewayType.CUSTOM_REST.labelFa)
        }
        val rawBody = s.customBodyTemplate
            .replace("{receptor}", JSONObject.quote(phone).removeSurrounding("\""))
            .replace("{message}", JSONObject.quote(message).removeSurrounding("\""))
            .replace("{sender}", JSONObject.quote(s.senderNumber).removeSurrounding("\""))
            .replace("{apiKey}", JSONObject.quote(s.apiKey).removeSurrounding("\""))
        val builder = Request.Builder().url(s.customEndpointUrl)
        if (s.customHttpMethod.equals("GET", true)) {
            builder.get()
        } else {
            builder.post(rawBody.toRequestBody(jsonMedia))
        }
        try {
            val headersObj = JSONObject(s.customHeadersJson.ifBlank { "{}" })
            headersObj.keys().forEach { key ->
                builder.addHeader(key, headersObj.getString(key).replace("{apiKey}", s.apiKey))
            }
        } catch (_: Exception) { }
        client.newCall(builder.build()).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            return if (resp.isSuccessful) {
                SmsSendResult(true, messageId = "HTTP-${resp.code}", channelLabel = "درگاه سفارشی")
            } else {
                SmsSendResult(false, error = "HTTP ${resp.code}: $body", channelLabel = "درگاه سفارشی")
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun sendViaLocalSim(context: Context, phone: String, message: String, subId: Int): SmsSendResult {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return SmsSendResult(false, error = "مجوز ارسال پیامک (SEND_SMS) داده نشده است.", channelLabel = "سیم‌کارت گوشی")
        }
        val smsManager: SmsManager = when {
            subId != -1 && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
                context.getSystemService(SmsManager::class.java).createForSubscriptionId(subId)
            }
            subId != -1 -> SmsManager.getSmsManagerForSubscriptionId(subId)
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> context.getSystemService(SmsManager::class.java)
            else -> SmsManager.getDefault()
        }
        val parts = smsManager.divideMessage(message)
        smsManager.sendMultipartTextMessage(phone, null, parts, null, null)
        return SmsSendResult(true, messageId = "SIM-${System.currentTimeMillis()}", channelLabel = "سیم‌کارت گوشی")
    }
}
