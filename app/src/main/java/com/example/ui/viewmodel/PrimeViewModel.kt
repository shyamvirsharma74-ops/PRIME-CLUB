package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AdminGatewayConfig
import com.example.data.model.CheckoutLaunchResult
import com.example.data.model.Invoice
import com.example.data.model.MembershipPlan
import com.example.data.model.NotificationItem
import com.example.data.model.PaymentMandate
import com.example.data.model.PaymentOrder
import com.example.data.model.PaymentRecord
import com.example.data.model.PlatformSetting
import com.example.data.model.Subscription
import com.example.data.model.UiState
import com.example.data.model.UpiAppOption
import com.example.data.model.UserProfile
import com.example.data.repository.PrimeRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class ActionFeedback(
    val message: String,
    val isError: Boolean = false
)

class PrimeViewModel(
    private val repository: PrimeRepository,
    val currentUserId: String,
    val userEmail: String,
    val isEmailVerified: Boolean
) : ViewModel() {

    val isAdmin: Boolean =
        userEmail.equals(PrimeRepository.ADMIN_EMAIL, ignoreCase = true) && isEmailVerified

    val userProfileState: StateFlow<UiState<UserProfile?>> =
        repository.observeUserProfile(currentUserId)
            .toUiStateFlow("Failed to load member profile")

    val plansState: StateFlow<UiState<List<MembershipPlan>>> =
        repository.observePlans()
            .toUiStateFlow("Failed to load membership plans")

    val subscriptionsState: StateFlow<UiState<List<Subscription>>> =
        repository.observeUserSubscriptions(currentUserId)
            .toUiStateFlow("Failed to load subscriptions")

    val paymentOrdersState: StateFlow<UiState<List<PaymentOrder>>> =
        repository.observeUserPaymentOrders(currentUserId)
            .toUiStateFlow("Failed to load UPI QR orders")

    val mandatesState: StateFlow<UiState<List<PaymentMandate>>> =
        repository.observeUserMandates(currentUserId)
            .toUiStateFlow("Failed to load UPI AutoPay mandates")

    val paymentsState: StateFlow<UiState<List<PaymentRecord>>> =
        repository.observeUserPayments(currentUserId)
            .toUiStateFlow("Failed to load payment history")

    val invoicesState: StateFlow<UiState<List<Invoice>>> =
        repository.observeUserInvoices(currentUserId)
            .toUiStateFlow("Failed to load invoices")

    val notificationsState: StateFlow<UiState<List<NotificationItem>>> =
        repository.observeUserNotifications(currentUserId)
            .toUiStateFlow("Failed to load notifications")

    val settingsState: StateFlow<UiState<PlatformSetting>> =
        repository.observePublicSettings()
            .toUiStateFlow("Failed to load platform settings")

    // Admin streams (active only for verified admin)
    val adminUsersState: StateFlow<UiState<List<UserProfile>>> =
        repository.observeAllUsers().toUiStateFlow("Failed to load customers")

    val adminSubscriptionsState: StateFlow<UiState<List<Subscription>>> =
        repository.observeAllSubscriptions().toUiStateFlow("Failed to load all subscriptions")

    val adminPaymentOrdersState: StateFlow<UiState<List<PaymentOrder>>> =
        repository.observeAllPaymentOrders().toUiStateFlow("Failed to load all QR orders")

    val adminPaymentsState: StateFlow<UiState<List<PaymentRecord>>> =
        repository.observeAllPayments().toUiStateFlow("Failed to load all payments")

    val adminMandatesState: StateFlow<UiState<List<PaymentMandate>>> =
        repository.observeAllMandates().toUiStateFlow("Failed to load all mandates")

    val adminGatewayConfigState: StateFlow<UiState<AdminGatewayConfig>> =
        repository.observeAdminGatewayConfig().toUiStateFlow("Failed to load gateway config")

    private val _isBusy = MutableStateFlow(false)
    val isBusy: StateFlow<Boolean> = _isBusy.asStateFlow()

    private val _feedback = MutableStateFlow<ActionFeedback?>(null)
    val feedback: StateFlow<ActionFeedback?> = _feedback.asStateFlow()

    private val _checkoutResult = MutableStateFlow<CheckoutLaunchResult?>(null)
    val checkoutResult: StateFlow<CheckoutLaunchResult?> = _checkoutResult.asStateFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile()
            if (isAdmin) {
                repository.adminSeedDefaultPlansAndSettings()
            }
        }
    }

    fun clearFeedback() {
        _feedback.value = null
    }

    fun clearCheckoutResult() {
        _checkoutResult.value = null
    }

    fun updateProfile(fullName: String, phone: String, city: String) {
        launchBusy("Profile updated") {
            repository.updateProfile(fullName, phone, city)
        }
    }

    fun createDynamicQrOrder(plan: MembershipPlan, settings: PlatformSetting) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.createDynamicUpiQrOrder(plan, settings)
            _isBusy.value = false
            res.fold(
                onSuccess = { qrReady ->
                    _checkoutResult.value = qrReady
                },
                onFailure = { err ->
                    _feedback.value = ActionFeedback(
                        err.localizedMessage ?: "Unable to generate UPI QR order",
                        isError = true
                    )
                }
            )
        }
    }

    fun submitOrVerifyQrOrder(order: PaymentOrder, utrReference: String) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.submitOrVerifyQrOrder(order, utrReference)
            _isBusy.value = false
            res.fold(
                onSuccess = { msg ->
                    _checkoutResult.value = null
                    _feedback.value = ActionFeedback(msg, isError = false)
                },
                onFailure = { err ->
                    _feedback.value = ActionFeedback(
                        err.localizedMessage ?: "Unable to verify QR order",
                        isError = true
                    )
                }
            )
        }
    }

    fun startUpiAutoPayCheckout(plan: MembershipPlan, upiId: String, upiApp: UpiAppOption) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.initiateUpiAutoPayCheckout(plan, upiId, upiApp)
            _isBusy.value = false
            res.fold(
                onSuccess = { launchResult ->
                    _checkoutResult.value = launchResult
                },
                onFailure = { err ->
                    _feedback.value = ActionFeedback(
                        err.localizedMessage ?: "Unable to start UPI AutoPay setup",
                        isError = true
                    )
                }
            )
        }
    }

    fun cancelSubscription(subscriptionId: String, mandateId: String) {
        launchBusy("Subscription cancelled & AutoPay mandate revoked") {
            repository.cancelSubscriptionAndRevokeMandate(subscriptionId, mandateId)
        }
    }

    fun updateMandateStatus(mandateId: String, subscriptionId: String, newStatus: String) {
        val label = when (newStatus) {
            "PAUSED" -> "UPI AutoPay mandate paused"
            "ACTIVE" -> "UPI AutoPay mandate resumed"
            else -> "UPI AutoPay mandate revoked"
        }
        launchBusy(label) {
            repository.updateMandateState(mandateId, subscriptionId, newStatus)
        }
    }

    fun markNotificationRead(notificationId: String) {
        viewModelScope.launch {
            repository.markNotificationRead(notificationId)
        }
    }

    fun submitInquiry(name: String, email: String, subject: String, message: String, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.submitContactInquiry(name, email, subject, message)
            _isBusy.value = false
            res.fold(
                onSuccess = {
                    _feedback.value = ActionFeedback("Concierge inquiry submitted")
                    onSuccess()
                },
                onFailure = { err ->
                    _feedback.value = ActionFeedback(err.localizedMessage ?: "Submission failed", isError = true)
                }
            )
        }
    }

    // --- ADMIN ACTIONS ---

    fun adminSeedPlans() {
        launchBusy("Default luxury plans initialized") {
            repository.adminSeedDefaultPlansAndSettings()
        }
    }

    fun adminSavePlan(
        planId: String?,
        code: String,
        name: String,
        tagline: String,
        billingCycle: String,
        priceInr: Long,
        razorpayPlanId: String,
        features: List<String>,
        active: Boolean,
        featured: Boolean,
        sortOrder: Long
    ) {
        launchBusy(if (planId == null) "Membership plan created" else "Membership plan updated") {
            repository.adminSavePlan(
                planId = planId,
                code = code,
                name = name,
                tagline = tagline,
                billingCycle = billingCycle,
                priceInr = priceInr,
                razorpayPlanId = razorpayPlanId,
                features = features,
                active = active,
                featured = featured,
                sortOrder = sortOrder
            )
        }
    }

    fun adminSavePaymentGatewaySettings(
        currentSettings: PlatformSetting,
        merchantUpiId: String,
        merchantDisplayName: String,
        qrPaymentsEnabled: Boolean,
        upiAutoPayEnabled: Boolean,
        paymentMode: String,
        gatewayKeyId: String,
        gatewayKeySecret: String,
        gatewayWebhookSecret: String
    ) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.adminSavePaymentGatewaySettings(
                currentSettings = currentSettings,
                merchantUpiId = merchantUpiId,
                merchantDisplayName = merchantDisplayName,
                qrPaymentsEnabled = qrPaymentsEnabled,
                upiAutoPayEnabled = upiAutoPayEnabled,
                paymentMode = paymentMode,
                gatewayKeyId = gatewayKeyId,
                gatewayKeySecret = gatewayKeySecret,
                gatewayWebhookSecret = gatewayWebhookSecret
            )
            _isBusy.value = false
            res.fold(
                onSuccess = { msg -> _feedback.value = ActionFeedback(msg, isError = false) },
                onFailure = { err ->
                    _feedback.value = ActionFeedback(err.localizedMessage ?: "Failed to save payment settings", isError = true)
                }
            )
        }
    }

    fun adminApproveSandboxQrOrder(order: PaymentOrder) {
        launchBusy("Verified UPI QR payment & activated ${order.planName}") {
            repository.adminVerifyAndCaptureQrOrder(order)
        }
    }

    fun adminApproveSandboxSubscription(subscription: Subscription, mandate: PaymentMandate?) {
        launchBusy("Verified & activated ${subscription.planName}") {
            repository.adminVerifyAndCaptureSandboxSubscription(subscription, mandate)
        }
    }

    fun adminIssueRefund(payment: PaymentRecord, reason: String) {
        launchBusy("Refund processed for ₹${payment.amountInr}") {
            repository.adminIssueRefund(payment, reason)
        }
    }

    fun adminSendRenewalReminders(subscriptions: List<Subscription>) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = repository.adminSendRenewalReminders(subscriptions)
            _isBusy.value = false
            res.fold(
                onSuccess = { count ->
                    _feedback.value = ActionFeedback("Sent renewal reminders to $count active AutoPay member(s)")
                },
                onFailure = { err ->
                    _feedback.value = ActionFeedback(err.localizedMessage ?: "Failed to dispatch reminders", isError = true)
                }
            )
        }
    }

    fun adminSaveSettings(setting: PlatformSetting) {
        launchBusy("Platform settings updated") {
            repository.adminUpdateSettings(setting)
        }
    }

    fun adminSendNotification(targetUserId: String, title: String, body: String, category: String) {
        launchBusy("Notification dispatched") {
            repository.adminSendNotification(targetUserId, title, body, category)
        }
    }

    private fun launchBusy(successMessage: String, block: suspend () -> Result<Unit>) {
        viewModelScope.launch {
            _isBusy.value = true
            val res = block()
            _isBusy.value = false
            res.fold(
                onSuccess = { _feedback.value = ActionFeedback(successMessage, isError = false) },
                onFailure = { err ->
                    _feedback.value = ActionFeedback(
                        err.localizedMessage ?: "Operation failed",
                        isError = true
                    )
                }
            )
        }
    }

    private fun <T> Flow<T>.toUiStateFlow(fallbackMessage: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val root = firestoreError ?: error
                Log.w(TAG, fallbackMessage, root)
                emit(UiState.Error(root.localizedMessage ?: fallbackMessage))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000L),
                initialValue = UiState.Loading
            )

    private companion object {
        const val TAG = "PrimeViewModel"
    }
}
