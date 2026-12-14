package com.example.data.remote

import com.example.BuildConfig
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.moshi.MoshiConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import java.util.concurrent.TimeUnit

object PaymentGatewayConfig {
    fun isLiveBackendConfigured(): Boolean {
        val baseUrl = BuildConfig.PRIME_FUNCTIONS_BASE_URL.trim()
        val rzpKey = BuildConfig.RAZORPAY_KEY_ID.trim()
        return baseUrl.isNotEmpty() &&
            !baseUrl.equals("UNCONFIGURED", ignoreCase = true) &&
            baseUrl.startsWith("https://") &&
            rzpKey.isNotEmpty() &&
            !rzpKey.equals("UNCONFIGURED", ignoreCase = true)
    }

    fun baseUrlOrNull(): String? {
        val raw = BuildConfig.PRIME_FUNCTIONS_BASE_URL.trim()
        if (raw.isEmpty() || raw.equals("UNCONFIGURED", ignoreCase = true)) return null
        return if (raw.endsWith("/")) raw else "$raw/"
    }

    fun razorpayKeyId(): String = BuildConfig.RAZORPAY_KEY_ID.trim()
}

@JsonClass(generateAdapter = true)
data class CreateQrOrderRequest(
    val planId: String
)

@JsonClass(generateAdapter = true)
data class CreateQrOrderResponse(
    val orderId: String,
    val orderRef: String,
    val upiUri: String,
    val merchantUpiId: String,
    val subtotalInr: Long,
    val taxInr: Long,
    val amountInr: Long,
    val razorpayOrderId: String = "",
    val razorpayQrId: String = "",
    val razorpayKeyId: String = "",
    val status: String
)

@JsonClass(generateAdapter = true)
data class VerifyQrOrderRequest(
    val orderId: String,
    val razorpayOrderId: String = "",
    val razorpayPaymentId: String = "",
    val razorpaySignature: String = ""
)

@JsonClass(generateAdapter = true)
data class VerifyQrOrderResponse(
    val ok: Boolean,
    val status: String = "",
    val invoiceNumber: String = "",
    val message: String = ""
)

@JsonClass(generateAdapter = true)
data class CreateSubscriptionRequest(
    val planId: String,
    val upiId: String,
    val upiApp: String
)

@JsonClass(generateAdapter = true)
data class CreateSubscriptionResponse(
    val subscriptionId: String,
    val mandateId: String,
    val razorpaySubscriptionId: String,
    val shortUrl: String,
    val status: String
)

@JsonClass(generateAdapter = true)
data class VerifyPaymentRequest(
    val subscriptionId: String,
    val razorpayPaymentId: String,
    val razorpaySubscriptionId: String,
    val razorpaySignature: String
)

@JsonClass(generateAdapter = true)
data class MandateActionRequest(
    val mandateId: String,
    val subscriptionId: String,
    val action: String // "PAUSE", "RESUME", "REVOKE"
)

@JsonClass(generateAdapter = true)
data class RefundRequest(
    val paymentId: String,
    val amountInr: Long,
    val reason: String
)

@JsonClass(generateAdapter = true)
data class GatewayConfigResponse(
    val provider: String = "RAZORPAY",
    val keyId: String = "",
    val keySecretMasked: String = "",
    val hasKeySecret: Boolean = false,
    val hasWebhookSecret: Boolean = false,
    val merchantUpiId: String = "",
    val merchantDisplayName: String = "PRIME CLUB",
    val qrPaymentsEnabled: Boolean = true,
    val upiAutoPayEnabled: Boolean = true,
    val mode: String = "TEST_SANDBOX"
)

@JsonClass(generateAdapter = true)
data class SaveGatewayConfigRequest(
    val provider: String = "RAZORPAY",
    val keyId: String = "",
    val keySecret: String = "",
    val webhookSecret: String = "",
    val merchantUpiId: String,
    val merchantDisplayName: String,
    val qrPaymentsEnabled: Boolean,
    val upiAutoPayEnabled: Boolean,
    val mode: String
)

@JsonClass(generateAdapter = true)
data class RenewalReminderResponse(
    val ok: Boolean,
    val notifiedCount: Int = 0
)

@JsonClass(generateAdapter = true)
data class GenericApiResponse(
    val ok: Boolean,
    val message: String = ""
)

interface PrimePaymentApi {
    @POST("v1/orders/create")
    suspend fun createQrOrder(
        @Header("Authorization") bearerToken: String,
        @Body body: CreateQrOrderRequest
    ): CreateQrOrderResponse

    @POST("v1/orders/verify")
    suspend fun verifyQrOrder(
        @Header("Authorization") bearerToken: String,
        @Body body: VerifyQrOrderRequest
    ): VerifyQrOrderResponse

    @POST("v1/subscriptions/create")
    suspend fun createSubscription(
        @Header("Authorization") bearerToken: String,
        @Body body: CreateSubscriptionRequest
    ): CreateSubscriptionResponse

    @POST("v1/subscriptions/verify")
    suspend fun verifyPayment(
        @Header("Authorization") bearerToken: String,
        @Body body: VerifyPaymentRequest
    ): GenericApiResponse

    @POST("v1/mandates/action")
    suspend fun performMandateAction(
        @Header("Authorization") bearerToken: String,
        @Body body: MandateActionRequest
    ): GenericApiResponse

    @GET("v1/admin/gateway-config")
    suspend fun getGatewayConfig(
        @Header("Authorization") bearerToken: String
    ): GatewayConfigResponse

    @POST("v1/admin/gateway-config")
    suspend fun saveGatewayConfig(
        @Header("Authorization") bearerToken: String,
        @Body body: SaveGatewayConfigRequest
    ): GenericApiResponse

    @POST("v1/subscriptions/send-renewal-reminders")
    suspend fun sendRenewalReminders(
        @Header("Authorization") bearerToken: String
    ): RenewalReminderResponse

    @POST("v1/admin/refund")
    suspend fun issueRefund(
        @Header("Authorization") bearerToken: String,
        @Body body: RefundRequest
    ): GenericApiResponse

    companion object {
        fun createOrNull(): PrimePaymentApi? {
            val baseUrl = PaymentGatewayConfig.baseUrlOrNull() ?: return null
            val logging = HttpLoggingInterceptor().apply {
                level = if (BuildConfig.DEBUG) HttpLoggingInterceptor.Level.BASIC
                else HttpLoggingInterceptor.Level.NONE
            }
            val client = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS)
                .readTimeout(30, TimeUnit.SECONDS)
                .addInterceptor(logging)
                .build()
            val moshi = Moshi.Builder()
                .addLast(KotlinJsonAdapterFactory())
                .build()
            return Retrofit.Builder()
                .baseUrl(baseUrl)
                .client(client)
                .addConverterFactory(MoshiConverterFactory.create(moshi))
                .build()
                .create(PrimePaymentApi::class.java)
        }
    }
}
