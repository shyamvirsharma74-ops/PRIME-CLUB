package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class BillingCycle(val label: String) {
    MONTHLY("Monthly"),
    YEARLY("Yearly");

    companion object {
        fun fromRaw(raw: String?): BillingCycle =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MONTHLY
    }
}

enum class MembershipTier(val label: String) {
    NONE("Standard Guest"),
    SILVER("Prime Silver"),
    GOLD("Prime Gold"),
    BLACK("Prime Black");

    companion object {
        fun fromRaw(raw: String?): MembershipTier =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: NONE
    }
}

enum class UpiAppOption(val displayName: String, val packageHint: String) {
    GPAY("Google Pay", "com.google.android.apps.nbu.paisa.user"),
    PHONEPE("PhonePe", "com.phonepe.app"),
    PAYTM("Paytm", "net.one97.paytm"),
    BHIM("BHIM UPI", "in.org.npci.upiapp"),
    OTHER("Other UPI App", "");

    companion object {
        fun fromRaw(raw: String?): UpiAppOption =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: GPAY
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val email: String = "",
    val phone: String = "",
    val city: String = "",
    val memberCode: String = "",
    val membershipTier: String = "NONE",
    val membershipStatus: String = "INACTIVE",
    val activePlanId: String = "",
    val activeSubscriptionId: String = "",
    val photoUrl: String = "",
    val role: String = "customer",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class MembershipPlan(
    @DocumentId val id: String = "",
    val code: String = "SILVER",
    val name: String = "",
    val tagline: String = "",
    val billingCycle: String = "MONTHLY",
    val priceInr: Long = 0L,
    val currency: String = "INR",
    val razorpayPlanId: String = "",
    val features: List<String> = emptyList(),
    val active: Boolean = true,
    val featured: Boolean = false,
    val sortOrder: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Subscription(
    @DocumentId val id: String = "",
    val userId: String = "",
    val userEmail: String = "",
    val userName: String = "",
    val planId: String = "",
    val planCode: String = "GOLD",
    val planName: String = "",
    val billingCycle: String = "MONTHLY",
    val amountInr: Long = 0L,
    val status: String = "PENDING",
    val razorpaySubscriptionId: String = "",
    val mandateId: String = "",
    val autoRenew: Boolean = true,
    val cancelAtPeriodEnd: Boolean = false,
    val startDate: Timestamp? = null,
    val currentPeriodEnd: Timestamp? = null,
    val nextBillingDate: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentOrder(
    @DocumentId val id: String = "",
    val orderRef: String = "",
    val userId: String = "",
    val userName: String = "",
    val userEmail: String = "",
    val planId: String = "",
    val planCode: String = "GOLD",
    val planName: String = "",
    val billingCycle: String = "MONTHLY",
    val subtotalInr: Long = 0L,
    val taxInr: Long = 0L,
    val amountInr: Long = 0L,
    val currency: String = "INR",
    val merchantUpiId: String = "",
    val upiUri: String = "",
    val paymentMethod: String = "UPI_QR",
    val razorpayOrderId: String = "",
    val razorpayQrId: String = "",
    val razorpayPaymentId: String = "",
    val utrReference: String = "",
    val subscriptionId: String = "",
    val invoiceId: String = "",
    val status: String = "QR_GENERATED",
    val failureReason: String = "",
    val expiresAt: Timestamp? = null,
    val paidAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentMandate(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subscriptionId: String = "",
    val planName: String = "",
    val upiId: String = "",
    val upiApp: String = "GPAY",
    val razorpayMandateId: String = "",
    val razorpayCustomerId: String = "",
    val maxAmountInr: Long = 0L,
    val frequency: String = "MONTHLY",
    val status: String = "PENDING_AUTH",
    val shortUrl: String = "",
    val retryCount: Long = 0L,
    val lastFailureReason: String = "",
    val nextDebitAt: Timestamp? = null,
    val lastDebitAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PaymentRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val subscriptionId: String = "",
    val orderId: String = "",
    val mandateId: String = "",
    val invoiceId: String = "",
    val planName: String = "",
    val amountInr: Long = 0L,
    val currency: String = "INR",
    val paymentMethod: String = "UPI_AUTOPAY",
    val upiApp: String = "",
    val razorpayPaymentId: String = "",
    val razorpayOrderId: String = "",
    val status: String = "CREATED",
    val failureReason: String = "",
    val refundAmountInr: Long = 0L,
    val paidAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Invoice(
    @DocumentId val id: String = "",
    val invoiceNumber: String = "",
    val userId: String = "",
    val customerName: String = "",
    val customerEmail: String = "",
    val subscriptionId: String = "",
    val paymentId: String = "",
    val planName: String = "",
    val billingCycle: String = "MONTHLY",
    val paymentMethod: String = "UPI_AUTOPAY",
    val paymentReference: String = "",
    val orderRef: String = "",
    val subtotalInr: Long = 0L,
    val taxInr: Long = 0L,
    val totalInr: Long = 0L,
    val currency: String = "INR",
    val status: String = "PAID",
    val issuedAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class NotificationItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val body: String = "",
    val category: String = "SYSTEM",
    val read: Boolean = false,
    val actionRoute: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PlatformSetting(
    @DocumentId val id: String = "",
    val brandName: String = "PRIME CLUB",
    val tagline: String = "EXPERIENCE THE PRIVILEGE.",
    val supportEmail: String = "concierge@primeclub.luxury",
    val conciergePhone: String = "+91 22 6900 9999",
    val merchantUpiId: String = "primeclub@okaxis",
    val merchantDisplayName: String = "PRIME CLUB",
    val razorpayPublicKeyId: String = "",
    val qrPaymentsEnabled: Boolean = true,
    val paymentMode: String = "TEST_SANDBOX",
    val upiAutoPayEnabled: Boolean = true,
    val gstPercentage: Long = 18L,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AdminGatewayConfig(
    @DocumentId val id: String = "",
    val provider: String = "RAZORPAY",
    val keyId: String = "",
    val keySecretMasked: String = "",
    val hasKeySecret: Boolean = false,
    val hasWebhookSecret: Boolean = false,
    val merchantUpiId: String = "primeclub@okaxis",
    val merchantDisplayName: String = "PRIME CLUB",
    val qrPaymentsEnabled: Boolean = true,
    val upiAutoPayEnabled: Boolean = true,
    val mode: String = "TEST_SANDBOX",
    val updatedBy: String = "",
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ContactInquiry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val email: String = "",
    val subject: String = "",
    val message: String = "",
    val status: String = "NEW",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

sealed interface CheckoutLaunchResult {
    data class LiveGatewayRedirect(
        val subscriptionId: String,
        val mandateId: String,
        val razorpaySubscriptionId: String,
        val shortUrl: String,
        val upiApp: UpiAppOption
    ) : CheckoutLaunchResult

    data class SandboxPendingApproval(
        val subscriptionId: String,
        val mandateId: String,
        val planName: String,
        val amountInr: Long,
        val upiId: String,
        val upiApp: UpiAppOption
    ) : CheckoutLaunchResult

    data class DynamicQrOrderReady(
        val order: PaymentOrder,
        val isLiveGateway: Boolean
    ) : CheckoutLaunchResult
}
