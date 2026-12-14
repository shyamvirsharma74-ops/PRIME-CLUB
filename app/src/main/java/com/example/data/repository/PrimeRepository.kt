package com.example.data.repository

import android.content.Context
import android.net.Uri
import com.example.R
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
import com.example.data.model.UpiAppOption
import com.example.data.model.UserProfile
import com.example.data.remote.CreateQrOrderRequest
import com.example.data.remote.CreateSubscriptionRequest
import com.example.data.remote.MandateActionRequest
import com.example.data.remote.OperationType
import com.example.data.remote.PaymentGatewayConfig
import com.example.data.remote.PrimePaymentApi
import com.example.data.remote.RefundRequest
import com.example.data.remote.SaveGatewayConfigRequest
import com.example.data.remote.VerifyQrOrderRequest
import com.example.data.remote.handleFirestoreError
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.Date
import java.util.Locale

class PrimeRepository(
    private val db: FirebaseFirestore,
    private val paymentApi: PrimePaymentApi? = PrimePaymentApi.createOrNull(),
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun isCurrentUserAdmin(): Boolean {
        val user = auth.currentUser ?: return false
        return user.email.equals(ADMIN_EMAIL, ignoreCase = true) && user.isEmailVerified
    }

    // --- REALTIME STREAMS ---

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("Cross-user profile read denied")
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (!snap.exists()) null
                    else snap.toObject(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observePlans(): Flow<List<MembershipPlan>> =
        db.collection("membership_plans")
            .snapshots()
            .map { snap ->
                snap.toObjects(MembershipPlan::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.sortOrder }
            }
            .catch { error ->
                logStreamError(error, OperationType.LIST, "membership_plans", auth.currentUser?.uid)
                throw error
            }

    fun observeUserSubscriptions(userId: String): Flow<List<Subscription>> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("Cross-user subscription read denied")
        emitAll(
            db.collection("subscriptions")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Subscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "subscriptions", uid)
                    throw error
                }
        )
    }

    fun observeUserPaymentOrders(userId: String): Flow<List<PaymentOrder>> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("Cross-user payment order read denied")
        emitAll(
            db.collection("payment_orders")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "payment_orders", uid)
                    throw error
                }
        )
    }

    fun observeUserMandates(userId: String): Flow<List<PaymentMandate>> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("Cross-user mandate read denied")
        emitAll(
            db.collection("payment_mandates")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentMandate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "payment_mandates", uid)
                    throw error
                }
        )
    }

    fun observeUserPayments(userId: String): Flow<List<PaymentRecord>> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("Cross-user payment read denied")
        emitAll(
            db.collection("payments")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "payments", uid)
                    throw error
                }
        )
    }

    fun observeUserInvoices(userId: String): Flow<List<Invoice>> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("Cross-user invoice read denied")
        emitAll(
            db.collection("invoices")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(Invoice::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "invoices", uid)
                    throw error
                }
        )
    }

    fun observeUserNotifications(userId: String): Flow<List<NotificationItem>> = flow {
        val uid = requireUserId()
        if (uid != userId) throw IllegalStateException("Cross-user notifications read denied")
        emitAll(
            db.collection("notifications")
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snap ->
                    snap.toObjects(NotificationItem::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "notifications", uid)
                    throw error
                }
        )
    }

    fun observePublicSettings(): Flow<PlatformSetting> =
        db.collection("settings").document("public")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(PlatformSetting::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: PlatformSetting()
                } else {
                    PlatformSetting()
                }
            }
            .catch { error ->
                logStreamError(error, OperationType.GET, "settings/public", auth.currentUser?.uid)
                throw error
            }

    // --- ADMIN REALTIME STREAMS ---

    fun observeAllUsers(): Flow<List<UserProfile>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserAdmin()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("users")
                .snapshots()
                .map { it.toObjects(UserProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "users", uid)
                    throw error
                }
        )
    }

    fun observeAllSubscriptions(): Flow<List<Subscription>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserAdmin()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("subscriptions")
                .snapshots()
                .map { snap ->
                    snap.toObjects(Subscription::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "subscriptions", uid)
                    throw error
                }
        )
    }

    fun observeAllPaymentOrders(): Flow<List<PaymentOrder>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserAdmin()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("payment_orders")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "payment_orders", uid)
                    throw error
                }
        )
    }

    fun observeAllPayments(): Flow<List<PaymentRecord>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserAdmin()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("payments")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "payments", uid)
                    throw error
                }
        )
    }

    fun observeAllMandates(): Flow<List<PaymentMandate>> = flow {
        val uid = requireUserId()
        if (!isCurrentUserAdmin()) {
            emit(emptyList())
            return@flow
        }
        emitAll(
            db.collection("payment_mandates")
                .snapshots()
                .map { snap ->
                    snap.toObjects(PaymentMandate::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        .sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, "payment_mandates", uid)
                    throw error
                }
        )
    }

    fun observeAdminGatewayConfig(): Flow<AdminGatewayConfig> = flow {
        val uid = requireUserId()
        if (!isCurrentUserAdmin()) {
            emit(AdminGatewayConfig())
            return@flow
        }
        emitAll(
            db.collection("admin_payment_config").document("gateway")
                .snapshots()
                .map { snap ->
                    if (snap.exists()) {
                        snap.toObject(AdminGatewayConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                            ?: AdminGatewayConfig()
                    } else {
                        AdminGatewayConfig()
                    }
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, "admin_payment_config/gateway", uid)
                    throw error
                }
        )
    }

    // --- CUSTOMER MUTATIONS ---

    suspend fun ensureUserProfile(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not authenticated"))
        val path = "users/$uid"
        return try {
            val docRef = db.collection("users").document(uid)
            val snap = docRef.get().await()
            if (!snap.exists()) {
                val user = auth.currentUser!!
                val displayName = (user.displayName ?: "Prime Member").trim().take(80).ifEmpty { "Prime Member" }
                val email = (user.email ?: "member@primeclub.luxury").trim().take(120)
                val memberCode = "PC-${uid.take(6).uppercase()}"
                val payload = mapOf(
                    "userId" to uid,
                    "fullName" to displayName,
                    "email" to email,
                    "memberCode" to memberCode,
                    "membershipTier" to "NONE",
                    "membershipStatus" to "INACTIVE",
                    "photoUrl" to (user.photoUrl?.toString()?.take(500)),
                    "role" to "customer",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateProfile(fullName: String, phone: String, city: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid"
        return try {
            val cleanName = fullName.trim()
            require(cleanName.length in 2..80) { "Full name must be between 2 and 80 characters" }
            val cleanPhone = phone.trim().take(20)
            val cleanCity = city.trim().take(60)
            val updates = mapOf(
                "fullName" to cleanName,
                "phone" to cleanPhone,
                "city" to cleanCity,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("users").document(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Generates a unique one-time Dynamic UPI QR Payment Order.
     * Note: One-time QR payment NEVER enables UPI AutoPay.
     */
    suspend fun createDynamicUpiQrOrder(
        plan: MembershipPlan,
        settings: PlatformSetting
    ): Result<CheckoutLaunchResult.DynamicQrOrderReady> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Please sign in first"))
        if (!settings.qrPaymentsEnabled) {
            return Result.failure(IllegalStateException("UPI QR payments are currently disabled by the administrator."))
        }
        val merchantUpiId = settings.merchantUpiId.trim()
        if (merchantUpiId.isEmpty() || !merchantUpiId.contains("@")) {
            return Result.failure(IllegalStateException("Merchant UPI ID is not configured by the administrator yet."))
        }

        return try {
            val api = paymentApi
            if (api != null && PaymentGatewayConfig.isLiveBackendConfigured()) {
                val idToken = user.getIdToken(false).await().token
                    ?: throw IllegalStateException("Unable to fetch Firebase ID token")
                val resp = api.createQrOrder(
                    bearerToken = "Bearer $idToken",
                    body = CreateQrOrderRequest(planId = plan.id)
                )
                val order = PaymentOrder(
                    id = resp.orderId,
                    orderRef = resp.orderRef,
                    userId = user.uid,
                    userName = user.displayName ?: "Prime Member",
                    userEmail = user.email ?: "",
                    planId = plan.id,
                    planCode = plan.code,
                    planName = plan.name,
                    billingCycle = plan.billingCycle,
                    subtotalInr = resp.subtotalInr,
                    taxInr = resp.taxInr,
                    amountInr = resp.amountInr,
                    currency = "INR",
                    merchantUpiId = resp.merchantUpiId,
                    upiUri = resp.upiUri,
                    paymentMethod = "UPI_QR",
                    razorpayOrderId = resp.razorpayOrderId,
                    razorpayQrId = resp.razorpayQrId,
                    status = resp.status
                )
                Result.success(CheckoutLaunchResult.DynamicQrOrderReady(order, isLiveGateway = true))
            } else {
                // Sandbox QR Order: creates strictly QR_GENERATED order (never PAID)
                val orderRef = db.collection("payment_orders").document()
                val orderCode = "PCORD-${orderRef.id.take(8).uppercase()}"
                val totalInr = plan.priceInr
                val gst = settings.gstPercentage.coerceIn(0L, 30L)
                val subtotalInr = ((totalInr * 100.0) / (100.0 + gst)).toLong()
                val taxInr = totalInr - subtotalInr
                val upiUri = buildUpiUri(
                    merchantUpiId = merchantUpiId,
                    merchantName = settings.merchantDisplayName.ifBlank { settings.brandName },
                    orderRef = orderCode,
                    planName = plan.name,
                    amountInr = totalInr
                )
                val expiresAt = Timestamp(Date(System.currentTimeMillis() + 20 * 60 * 1000L))
                val userName = (user.displayName ?: "Prime Member").trim().take(80).ifEmpty { "Prime Member" }
                val userEmail = (user.email ?: "member@primeclub.luxury").trim().take(120)

                val payload = mapOf(
                    "orderRef" to orderCode,
                    "userId" to user.uid,
                    "userName" to userName,
                    "userEmail" to userEmail,
                    "planId" to plan.id,
                    "planCode" to plan.code,
                    "planName" to plan.name,
                    "billingCycle" to plan.billingCycle,
                    "subtotalInr" to subtotalInr,
                    "taxInr" to taxInr,
                    "amountInr" to totalInr,
                    "currency" to "INR",
                    "merchantUpiId" to merchantUpiId,
                    "upiUri" to upiUri,
                    "paymentMethod" to "UPI_QR",
                    "status" to "QR_GENERATED",
                    "expiresAt" to expiresAt,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                orderRef.set(payload).await()

                val order = PaymentOrder(
                    id = orderRef.id,
                    orderRef = orderCode,
                    userId = user.uid,
                    userName = userName,
                    userEmail = userEmail,
                    planId = plan.id,
                    planCode = plan.code,
                    planName = plan.name,
                    billingCycle = plan.billingCycle,
                    subtotalInr = subtotalInr,
                    taxInr = taxInr,
                    amountInr = totalInr,
                    currency = "INR",
                    merchantUpiId = merchantUpiId,
                    upiUri = upiUri,
                    paymentMethod = "UPI_QR",
                    status = "QR_GENERATED",
                    expiresAt = expiresAt
                )
                Result.success(CheckoutLaunchResult.DynamicQrOrderReady(order, isLiveGateway = false))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "payment_orders")
            Result.failure(e)
        }
    }

    /**
     * In Live mode: asks Cloud Functions to verify the order with Razorpay API before activating.
     * In Sandbox mode: submits optional UTR and sets VERIFICATION_PENDING (never self-activates).
     */
    suspend fun submitOrVerifyQrOrder(
        order: PaymentOrder,
        utrReference: String
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val api = paymentApi
            if (api != null && PaymentGatewayConfig.isLiveBackendConfigured() && order.razorpayOrderId.isNotBlank()) {
                val idToken = user.getIdToken(false).await().token
                    ?: throw IllegalStateException("Unable to fetch Firebase ID token")
                val resp = api.verifyQrOrder(
                    bearerToken = "Bearer $idToken",
                    body = VerifyQrOrderRequest(
                        orderId = order.id,
                        razorpayOrderId = order.razorpayOrderId
                    )
                )
                if (!resp.ok) {
                    throw IllegalStateException(resp.message.ifBlank { "Payment not captured by gateway yet." })
                }
                Result.success(resp.message.ifBlank { "Payment verified and membership activated." })
            } else {
                val cleanUtr = utrReference.trim().take(60)
                require(cleanUtr.length >= 6) { "Enter a valid UPI Reference / UTR (min 6 characters) for verification." }
                db.collection("payment_orders").document(order.id).update(
                    mapOf(
                        "utrReference" to cleanUtr,
                        "status" to "VERIFICATION_PENDING",
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                Result.success("Payment UTR submitted (VERIFICATION_PENDING). Membership activates after verified gateway/admin confirmation.")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "payment_orders/${order.id}")
            Result.failure(e)
        }
    }

    suspend fun initiateUpiAutoPayCheckout(
        plan: MembershipPlan,
        upiId: String,
        upiApp: UpiAppOption
    ): Result<CheckoutLaunchResult> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Please sign in first"))
        val uid = user.uid
        val cleanUpi = upiId.trim().lowercase()
        if (!cleanUpi.contains("@") || cleanUpi.length < 5 || cleanUpi.length > 100) {
            return Result.failure(IllegalArgumentException("Enter a valid UPI ID (e.g., name@okicici)"))
        }

        return try {
            val api = paymentApi
            if (api != null && PaymentGatewayConfig.isLiveBackendConfigured()) {
                val idToken = user.getIdToken(false).await().token
                    ?: throw IllegalStateException("Unable to fetch Firebase ID token")
                val response = api.createSubscription(
                    bearerToken = "Bearer $idToken",
                    body = CreateSubscriptionRequest(
                        planId = plan.id,
                        upiId = cleanUpi,
                        upiApp = upiApp.name
                    )
                )
                Result.success(
                    CheckoutLaunchResult.LiveGatewayRedirect(
                        subscriptionId = response.subscriptionId,
                        mandateId = response.mandateId,
                        razorpaySubscriptionId = response.razorpaySubscriptionId,
                        shortUrl = response.shortUrl,
                        upiApp = upiApp
                    )
                )
            } else {
                val subRef = db.collection("subscriptions").document()
                val mandateRef = db.collection("payment_mandates").document()
                val userName = (user.displayName ?: "Prime Member").trim().take(80).ifEmpty { "Prime Member" }
                val userEmail = (user.email ?: "member@primeclub.luxury").trim().take(120)

                val subPayload = mapOf(
                    "userId" to uid,
                    "userEmail" to userEmail,
                    "userName" to userName,
                    "planId" to plan.id,
                    "planCode" to plan.code,
                    "planName" to plan.name,
                    "billingCycle" to plan.billingCycle,
                    "amountInr" to plan.priceInr,
                    "status" to "PENDING",
                    "mandateId" to mandateRef.id,
                    "autoRenew" to true,
                    "cancelAtPeriodEnd" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                subRef.set(subPayload).await()

                val mandatePayload = mapOf(
                    "userId" to uid,
                    "subscriptionId" to subRef.id,
                    "planName" to plan.name,
                    "upiId" to cleanUpi,
                    "upiApp" to upiApp.name,
                    "maxAmountInr" to plan.priceInr,
                    "frequency" to plan.billingCycle,
                    "status" to "PENDING_AUTH",
                    "retryCount" to 0L,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                mandateRef.set(mandatePayload).await()

                Result.success(
                    CheckoutLaunchResult.SandboxPendingApproval(
                        subscriptionId = subRef.id,
                        mandateId = mandateRef.id,
                        planName = plan.name,
                        amountInr = plan.priceInr,
                        upiId = cleanUpi,
                        upiApp = upiApp
                    )
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "subscriptions")
            Result.failure(e)
        }
    }

    suspend fun cancelSubscriptionAndRevokeMandate(
        subscriptionId: String,
        mandateId: String
    ): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val api = paymentApi
            if (api != null && PaymentGatewayConfig.isLiveBackendConfigured() && mandateId.isNotBlank()) {
                val token = user.getIdToken(false).await().token ?: ""
                api.performMandateAction(
                    bearerToken = "Bearer $token",
                    body = MandateActionRequest(
                        mandateId = mandateId,
                        subscriptionId = subscriptionId,
                        action = "REVOKE"
                    )
                )
            } else {
                db.collection("subscriptions").document(subscriptionId).update(
                    mapOf(
                        "status" to "CANCELLED",
                        "autoRenew" to false,
                        "cancelAtPeriodEnd" to true,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                if (mandateId.isNotBlank()) {
                    db.collection("payment_mandates").document(mandateId).update(
                        mapOf(
                            "status" to "REVOKED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "subscriptions/$subscriptionId")
            Result.failure(e)
        }
    }

    suspend fun updateMandateState(mandateId: String, subscriptionId: String, newStatus: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            val api = paymentApi
            if (api != null && PaymentGatewayConfig.isLiveBackendConfigured()) {
                val token = user.getIdToken(false).await().token ?: ""
                val action = when (newStatus) {
                    "PAUSED" -> "PAUSE"
                    "ACTIVE" -> "RESUME"
                    else -> "REVOKE"
                }
                api.performMandateAction(
                    bearerToken = "Bearer $token",
                    body = MandateActionRequest(
                        mandateId = mandateId,
                        subscriptionId = subscriptionId,
                        action = action
                    )
                )
            } else {
                require(newStatus in listOf("PAUSED", "REVOKED")) { "In sandbox mode, customer can pause or revoke mandates" }
                db.collection("payment_mandates").document(mandateId).update(
                    mapOf(
                        "status" to newStatus,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "payment_mandates/$mandateId")
            Result.failure(e)
        }
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        val path = "notifications/$notificationId"
        return try {
            requireUserId()
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun submitContactInquiry(
        name: String,
        email: String,
        subject: String,
        message: String
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docRef = db.collection("contact_inquiries").document()
        return try {
            require(name.trim().length in 2..80) { "Name must be 2–80 characters" }
            require(email.trim().length in 3..120) { "Enter a valid email" }
            require(subject.trim().length in 2..120) { "Subject must be 2–120 characters" }
            require(message.trim().length in 5..1200) { "Message must be 5–1200 characters" }
            val payload = mapOf(
                "userId" to uid,
                "name" to name.trim(),
                "email" to email.trim(),
                "subject" to subject.trim(),
                "message" to message.trim(),
                "status" to "NEW",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docRef.path)
            Result.failure(e)
        }
    }

    // --- ADMIN OPERATIONS (Role-Gated in Firestore Rules & Cloud Functions) ---

    suspend fun adminSeedDefaultPlansAndSettings(): Result<Unit> {
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "Admin privileges required" }

            val existingPlans = db.collection("membership_plans").limit(1).get().await()
            if (existingPlans.isEmpty) {
                val defaults = listOf(
                    "silver_monthly" to mapOf(
                        "code" to "SILVER",
                        "name" to "Prime Silver",
                        "tagline" to "Essential executive privileges and partner access",
                        "billingCycle" to "MONTHLY",
                        "priceInr" to 1499L,
                        "currency" to "INR",
                        "razorpayPlanId" to "plan_prime_silver_monthly",
                        "features" to listOf(
                            "4 Domestic Airport Lounge Visits / Qtr",
                            "Priority Dining Reservations",
                            "Member-Only Lifestyle Offers",
                            "UPI QR & AutoPay Instant Renewal"
                        ),
                        "active" to true,
                        "featured" to false,
                        "sortOrder" to 1L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "gold_monthly" to mapOf(
                        "code" to "GOLD",
                        "name" to "Prime Gold",
                        "tagline" to "Signature hospitality, chauffeur transfers & dining privileges",
                        "billingCycle" to "MONTHLY",
                        "priceInr" to 2999L,
                        "currency" to "INR",
                        "razorpayPlanId" to "plan_prime_gold_monthly",
                        "features" to listOf(
                            "Unlimited Domestic & 8 Global Lounges",
                            "Complimentary Fine Dining Upgrades",
                            "Dedicated Relationship Concierge",
                            "2x Complimentary Airport Chauffeur"
                        ),
                        "active" to true,
                        "featured" to true,
                        "sortOrder" to 2L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "black_monthly" to mapOf(
                        "code" to "BLACK",
                        "name" to "Prime Black",
                        "tagline" to "By-invitation private aviation, global clubs & 24/7 concierge",
                        "billingCycle" to "MONTHLY",
                        "priceInr" to 6999L,
                        "currency" to "INR",
                        "razorpayPlanId" to "plan_prime_black_monthly",
                        "features" to listOf(
                            "Unlimited Global First-Class Lounges + 2 Guests",
                            "24/7 Dedicated Private Lifestyle Concierge",
                            "Private Yacht, Golf & Art Salon Invitations",
                            "Zero-Fee Priority Upgrades & Transfers"
                        ),
                        "active" to true,
                        "featured" to false,
                        "sortOrder" to 3L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "gold_yearly" to mapOf(
                        "code" to "GOLD",
                        "name" to "Prime Gold Annual",
                        "tagline" to "Annual privilege with 2 months complimentary",
                        "billingCycle" to "YEARLY",
                        "priceInr" to 29990L,
                        "currency" to "INR",
                        "razorpayPlanId" to "plan_prime_gold_yearly",
                        "features" to listOf(
                            "All Prime Gold Privileges for 12 Months",
                            "Save ₹5,998 vs Monthly Billing",
                            "Complimentary Taj & Oberoi Weekend Perks",
                            "Annual UPI AutoPay Mandate Cap"
                        ),
                        "active" to true,
                        "featured" to true,
                        "sortOrder" to 4L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    "black_yearly" to mapOf(
                        "code" to "BLACK",
                        "name" to "Prime Black Annual",
                        "tagline" to "The pinnacle annual obsidian & gold membership",
                        "billingCycle" to "YEARLY",
                        "priceInr" to 69990L,
                        "currency" to "INR",
                        "razorpayPlanId" to "plan_prime_black_yearly",
                        "features" to listOf(
                            "All Prime Black Global Privileges",
                            "Engraved Physical Black Titanium Card",
                            "Save ₹13,998 vs Monthly Billing",
                            "Priority Private Aviation Charter Rates"
                        ),
                        "active" to true,
                        "featured" to false,
                        "sortOrder" to 5L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                defaults.forEach { (id, data) ->
                    db.collection("membership_plans").document(id).set(data).await()
                }
            }

            val settingsRef = db.collection("settings").document("public")
            if (!settingsRef.get().await().exists()) {
                settingsRef.set(
                    mapOf(
                        "brandName" to "PRIME CLUB",
                        "tagline" to "EXPERIENCE THE PRIVILEGE.",
                        "supportEmail" to "concierge@primeclub.luxury",
                        "conciergePhone" to "+91 22 6900 9999",
                        "merchantUpiId" to "primeclub@okaxis",
                        "merchantDisplayName" to "PRIME CLUB",
                        "razorpayPublicKeyId" to "",
                        "qrPaymentsEnabled" to true,
                        "paymentMode" to "TEST_SANDBOX",
                        "upiAutoPayEnabled" to true,
                        "gstPercentage" to 18L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "membership_plans")
            Result.failure(e)
        }
    }

    suspend fun adminSavePlan(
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
    ): Result<Unit> {
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "Admin privileges required" }
            val cleanFeatures = features.map { it.trim() }.filter { it.isNotEmpty() }.take(12)
            require(cleanFeatures.isNotEmpty()) { "Add at least one privilege feature" }
            require(priceInr in 99..5_000_000) { "Price must be between ₹99 and ₹50,00,000" }

            if (planId.isNullOrBlank()) {
                val docRef = db.collection("membership_plans").document()
                val payload = mapOf(
                    "code" to code,
                    "name" to name.trim(),
                    "tagline" to tagline.trim(),
                    "billingCycle" to billingCycle,
                    "priceInr" to priceInr,
                    "currency" to "INR",
                    "razorpayPlanId" to razorpayPlanId.trim().ifEmpty { null },
                    "features" to cleanFeatures,
                    "active" to active,
                    "featured" to featured,
                    "sortOrder" to sortOrder,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                docRef.set(payload).await()
            } else {
                val updates = mapOf(
                    "code" to code,
                    "name" to name.trim(),
                    "tagline" to tagline.trim(),
                    "billingCycle" to billingCycle,
                    "priceInr" to priceInr,
                    "currency" to "INR",
                    "razorpayPlanId" to razorpayPlanId.trim(),
                    "features" to cleanFeatures,
                    "active" to active,
                    "featured" to featured,
                    "sortOrder" to sortOrder,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                db.collection("membership_plans").document(planId).update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "membership_plans")
            Result.failure(e)
        }
    }

    /**
     * Admin Payment & Gateway Settings:
     * - Public non-secret fields (merchantUpiId, qrPaymentsEnabled, keyId) -> settings/public
     * - Secret credentials (keySecret, webhookSecret) -> sent ONLY over HTTPS to Cloud Functions when live;
     *   never written in plaintext to client-readable Firestore documents.
     */
    suspend fun adminSavePaymentGatewaySettings(
        currentSettings: PlatformSetting,
        merchantUpiId: String,
        merchantDisplayName: String,
        qrPaymentsEnabled: Boolean,
        upiAutoPayEnabled: Boolean,
        paymentMode: String,
        gatewayKeyId: String,
        gatewayKeySecret: String,
        gatewayWebhookSecret: String
    ): Result<String> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            check(isCurrentUserAdmin()) { "Admin privileges required" }
            val cleanUpi = merchantUpiId.trim().lowercase()
            require(cleanUpi.contains("@") && cleanUpi.length >= 5) {
                "Enter a valid Merchant UPI ID (e.g. primeclub@okaxis)"
            }
            val cleanDisplay = merchantDisplayName.trim().ifEmpty { "PRIME CLUB" }.take(80)
            val cleanKeyId = gatewayKeyId.trim().take(80)
            val safeMode = if (paymentMode == "LIVE") "LIVE" else "TEST_SANDBOX"

            val api = paymentApi
            if (api != null && PaymentGatewayConfig.isLiveBackendConfigured()) {
                val token = user.getIdToken(false).await().token ?: ""
                val resp = api.saveGatewayConfig(
                    bearerToken = "Bearer $token",
                    body = SaveGatewayConfigRequest(
                        provider = "RAZORPAY",
                        keyId = cleanKeyId,
                        keySecret = gatewayKeySecret.trim(),
                        webhookSecret = gatewayWebhookSecret.trim(),
                        merchantUpiId = cleanUpi,
                        merchantDisplayName = cleanDisplay,
                        qrPaymentsEnabled = qrPaymentsEnabled,
                        upiAutoPayEnabled = upiAutoPayEnabled,
                        mode = safeMode
                    )
                )
                Result.success(resp.message.ifBlank { "Payment & gateway settings encrypted and saved on backend." })
            } else {
                // Pre-deployment fallback: stores public UPI & QR config + masked status only (no plaintext secrets stored in Firestore)
                db.collection("settings").document("public").set(
                    mapOf(
                        "brandName" to currentSettings.brandName,
                        "tagline" to currentSettings.tagline,
                        "supportEmail" to currentSettings.supportEmail,
                        "conciergePhone" to currentSettings.conciergePhone,
                        "merchantUpiId" to cleanUpi,
                        "merchantDisplayName" to cleanDisplay,
                        "razorpayPublicKeyId" to cleanKeyId,
                        "qrPaymentsEnabled" to qrPaymentsEnabled,
                        "upiAutoPayEnabled" to upiAutoPayEnabled,
                        "paymentMode" to safeMode,
                        "gstPercentage" to currentSettings.gstPercentage,
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()

                val hasSecretInput = gatewayKeySecret.isNotBlank()
                val hasWebhookInput = gatewayWebhookSecret.isNotBlank()
                db.collection("admin_payment_config").document("gateway").set(
                    mapOf(
                        "provider" to "RAZORPAY",
                        "keyId" to cleanKeyId,
                        "keySecretMasked" to if (hasSecretInput) "••••${gatewayKeySecret.trim().takeLast(4)}" else "",
                        "hasKeySecret" to hasSecretInput,
                        "hasWebhookSecret" to hasWebhookInput,
                        "merchantUpiId" to cleanUpi,
                        "merchantDisplayName" to cleanDisplay,
                        "qrPaymentsEnabled" to qrPaymentsEnabled,
                        "upiAutoPayEnabled" to upiAutoPayEnabled,
                        "mode" to safeMode,
                        "updatedBy" to (user.email ?: ADMIN_EMAIL),
                        "updatedAt" to FieldValue.serverTimestamp()
                    ),
                    SetOptions.merge()
                ).await()

                val msg = if (hasSecretInput || hasWebhookInput) {
                    "Merchant UPI & QR settings saved. Note: Deploy Cloud Functions + functions/.env to store API & webhook secrets server-side."
                } else {
                    "Merchant UPI ID & QR payment settings saved."
                }
                Result.success(msg)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "admin_payment_config/gateway")
            Result.failure(e)
        }
    }

    suspend fun adminVerifyAndCaptureQrOrder(order: PaymentOrder): Result<Unit> {
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "Admin privileges required" }
            check(order.status != "PAID") { "Order already verified & paid" }

            val periodEndCal = Calendar.getInstance().apply {
                time = Date()
                if (order.billingCycle == "YEARLY") add(Calendar.YEAR, 1)
                else add(Calendar.MONTH, 1)
            }
            val nextPeriodEnd = Timestamp(periodEndCal.time)

            val subRef = db.collection("subscriptions").document()
            val payRef = db.collection("payments").document()
            val invRef = db.collection("invoices").document()
            val notifRef = db.collection("notifications").document()
            val paymentRefCode = order.utrReference.ifBlank { "sbx_qr_${payRef.id.take(10)}" }
            val invNumber = "PC-${Calendar.getInstance().get(Calendar.YEAR)}-${invRef.id.take(6).uppercase()}"

            subRef.set(
                mapOf(
                    "userId" to order.userId,
                    "userEmail" to order.userEmail,
                    "userName" to order.userName,
                    "planId" to order.planId,
                    "planCode" to order.planCode,
                    "planName" to order.planName,
                    "billingCycle" to order.billingCycle,
                    "amountInr" to order.amountInr,
                    "status" to "ACTIVE",
                    "autoRenew" to false, // One-time UPI QR NEVER enables AutoPay
                    "cancelAtPeriodEnd" to false,
                    "startDate" to FieldValue.serverTimestamp(),
                    "currentPeriodEnd" to nextPeriodEnd,
                    "nextBillingDate" to nextPeriodEnd,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            payRef.set(
                mapOf(
                    "userId" to order.userId,
                    "subscriptionId" to subRef.id,
                    "orderId" to order.id,
                    "invoiceId" to invRef.id,
                    "planName" to order.planName,
                    "amountInr" to order.amountInr,
                    "currency" to "INR",
                    "paymentMethod" to "UPI_QR",
                    "razorpayOrderId" to order.razorpayOrderId,
                    "razorpayPaymentId" to paymentRefCode,
                    "status" to "CAPTURED",
                    "paidAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            invRef.set(
                mapOf(
                    "invoiceNumber" to invNumber,
                    "userId" to order.userId,
                    "customerName" to order.userName,
                    "customerEmail" to order.userEmail,
                    "subscriptionId" to subRef.id,
                    "paymentId" to payRef.id,
                    "planName" to order.planName,
                    "billingCycle" to order.billingCycle,
                    "paymentMethod" to "UPI_QR",
                    "paymentReference" to paymentRefCode,
                    "orderRef" to order.orderRef,
                    "subtotalInr" to order.subtotalInr,
                    "taxInr" to order.taxInr,
                    "totalInr" to order.amountInr,
                    "currency" to "INR",
                    "status" to "PAID",
                    "issuedAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("payment_orders").document(order.id).update(
                mapOf(
                    "status" to "PAID",
                    "razorpayPaymentId" to paymentRefCode,
                    "subscriptionId" to subRef.id,
                    "invoiceId" to invRef.id,
                    "paidAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("users").document(order.userId).update(
                mapOf(
                    "membershipTier" to order.planCode,
                    "membershipStatus" to "ACTIVE",
                    "activePlanId" to order.planId,
                    "activeSubscriptionId" to subRef.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            notifRef.set(
                mapOf(
                    "userId" to order.userId,
                    "title" to "${order.planName} Activated (UPI QR)",
                    "body" to "Payment of ₹${order.amountInr} verified. Receipt $invNumber is ready. Enable AutoPay separately for automatic renewals.",
                    "category" to "MEMBERSHIP",
                    "read" to false,
                    "actionRoute" to "payments",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "payment_orders/${order.id}")
            Result.failure(e)
        }
    }

    suspend fun adminVerifyAndCaptureSandboxSubscription(
        subscription: Subscription,
        mandate: PaymentMandate?
    ): Result<Unit> {
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "Admin privileges required" }

            val periodEndCal = Calendar.getInstance().apply {
                time = Date()
                if (subscription.billingCycle == "YEARLY") add(Calendar.YEAR, 1)
                else add(Calendar.MONTH, 1)
            }
            val nextPeriodEnd = Timestamp(periodEndCal.time)

            val payRef = db.collection("payments").document()
            val invRef = db.collection("invoices").document()
            val notifRef = db.collection("notifications").document()

            val totalInr = subscription.amountInr
            val subtotalInr = ((totalInr * 100.0) / 118.0).toLong()
            val taxInr = totalInr - subtotalInr
            val invNumber = "PC-${Calendar.getInstance().get(Calendar.YEAR)}-${invRef.id.take(6).uppercase()}"
            val payRefCode = "sbx_pay_${payRef.id.take(10)}"

            db.collection("subscriptions").document(subscription.id).update(
                mapOf(
                    "status" to "ACTIVE",
                    "autoRenew" to true,
                    "cancelAtPeriodEnd" to false,
                    "startDate" to FieldValue.serverTimestamp(),
                    "currentPeriodEnd" to nextPeriodEnd,
                    "nextBillingDate" to nextPeriodEnd,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (mandate != null) {
                db.collection("payment_mandates").document(mandate.id).update(
                    mapOf(
                        "status" to "ACTIVE",
                        "retryCount" to 0L,
                        "lastFailureReason" to "",
                        "lastDebitAt" to FieldValue.serverTimestamp(),
                        "nextDebitAt" to nextPeriodEnd,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            payRef.set(
                mapOf(
                    "userId" to subscription.userId,
                    "subscriptionId" to subscription.id,
                    "mandateId" to (mandate?.id ?: subscription.mandateId),
                    "invoiceId" to invRef.id,
                    "planName" to subscription.planName,
                    "amountInr" to totalInr,
                    "currency" to "INR",
                    "paymentMethod" to "UPI_AUTOPAY",
                    "upiApp" to (mandate?.upiApp ?: "GPAY"),
                    "razorpayPaymentId" to payRefCode,
                    "status" to "CAPTURED",
                    "paidAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            invRef.set(
                mapOf(
                    "invoiceNumber" to invNumber,
                    "userId" to subscription.userId,
                    "customerName" to subscription.userName,
                    "customerEmail" to subscription.userEmail,
                    "subscriptionId" to subscription.id,
                    "paymentId" to payRef.id,
                    "planName" to subscription.planName,
                    "billingCycle" to subscription.billingCycle,
                    "paymentMethod" to "UPI_AUTOPAY",
                    "paymentReference" to payRefCode,
                    "subtotalInr" to subtotalInr,
                    "taxInr" to taxInr,
                    "totalInr" to totalInr,
                    "currency" to "INR",
                    "status" to "PAID",
                    "issuedAt" to FieldValue.serverTimestamp(),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("users").document(subscription.userId).update(
                mapOf(
                    "membershipTier" to subscription.planCode,
                    "membershipStatus" to "ACTIVE",
                    "activePlanId" to subscription.planId,
                    "activeSubscriptionId" to subscription.id,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            notifRef.set(
                mapOf(
                    "userId" to subscription.userId,
                    "title" to "${subscription.planName} Activated",
                    "body" to "Your UPI AutoPay mandate & payment of ₹$totalInr have been verified. Receipt $invNumber is ready.",
                    "category" to "MEMBERSHIP",
                    "read" to false,
                    "actionRoute" to "payments",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "subscriptions/${subscription.id}")
            Result.failure(e)
        }
    }

    suspend fun adminIssueRefund(payment: PaymentRecord, reason: String): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            check(isCurrentUserAdmin()) { "Admin privileges required" }
            val api = paymentApi
            if (api != null && PaymentGatewayConfig.isLiveBackendConfigured()) {
                val token = user.getIdToken(false).await().token ?: ""
                api.issueRefund(
                    bearerToken = "Bearer $token",
                    body = RefundRequest(
                        paymentId = payment.id,
                        amountInr = payment.amountInr,
                        reason = reason.trim().ifEmpty { "Admin refund" }
                    )
                )
            } else {
                db.collection("payments").document(payment.id).update(
                    mapOf(
                        "status" to "REFUNDED",
                        "refundAmountInr" to payment.amountInr,
                        "failureReason" to reason.trim().take(240),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                if (payment.invoiceId.isNotBlank()) {
                    db.collection("invoices").document(payment.invoiceId).update(
                        mapOf(
                            "status" to "REFUNDED",
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                val notifRef = db.collection("notifications").document()
                notifRef.set(
                    mapOf(
                        "userId" to payment.userId,
                        "title" to "Refund Processed",
                        "body" to "₹${payment.amountInr} for ${payment.planName} has been marked refunded.",
                        "category" to "PAYMENT",
                        "read" to false,
                        "actionRoute" to "payments",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, "payments/${payment.id}")
            Result.failure(e)
        }
    }

    suspend fun adminSendRenewalReminders(subscriptions: List<Subscription>): Result<Int> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        return try {
            check(isCurrentUserAdmin()) { "Admin privileges required" }
            val api = paymentApi
            if (api != null && PaymentGatewayConfig.isLiveBackendConfigured()) {
                val token = user.getIdToken(false).await().token ?: ""
                val resp = api.sendRenewalReminders("Bearer $token")
                Result.success(resp.notifiedCount)
            } else {
                val eligible = subscriptions.filter { it.status == "ACTIVE" && it.autoRenew }
                eligible.forEach { sub ->
                    db.collection("notifications").document().set(
                        mapOf(
                            "userId" to sub.userId,
                            "title" to "Upcoming Renewal: ${sub.planName}",
                            "body" to "Your ${sub.billingCycle.lowercase()} AutoPay renewal (₹${sub.amountInr}) is tracked in AutoPay Mandates.",
                            "category" to "MANDATE",
                            "read" to false,
                            "actionRoute" to "mandates",
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
                Result.success(eligible.size)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    suspend fun adminUpdateSettings(setting: PlatformSetting): Result<Unit> {
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "Admin privileges required" }
            db.collection("settings").document("public").set(
                mapOf(
                    "brandName" to setting.brandName.trim(),
                    "tagline" to setting.tagline.trim(),
                    "supportEmail" to setting.supportEmail.trim(),
                    "conciergePhone" to setting.conciergePhone.trim(),
                    "merchantUpiId" to setting.merchantUpiId.trim(),
                    "merchantDisplayName" to setting.merchantDisplayName.trim().ifEmpty { "PRIME CLUB" },
                    "razorpayPublicKeyId" to setting.razorpayPublicKeyId.trim(),
                    "qrPaymentsEnabled" to setting.qrPaymentsEnabled,
                    "paymentMode" to setting.paymentMode,
                    "upiAutoPayEnabled" to setting.upiAutoPayEnabled,
                    "gstPercentage" to setting.gstPercentage,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, "settings/public")
            Result.failure(e)
        }
    }

    suspend fun adminSendNotification(
        targetUserId: String,
        title: String,
        body: String,
        category: String
    ): Result<Unit> {
        return try {
            requireUserId()
            check(isCurrentUserAdmin()) { "Admin privileges required" }
            val ref = db.collection("notifications").document()
            ref.set(
                mapOf(
                    "userId" to targetUserId,
                    "title" to title.trim(),
                    "body" to body.trim(),
                    "category" to category,
                    "read" to false,
                    "actionRoute" to "home",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, "notifications")
            Result.failure(e)
        }
    }

    private fun logStreamError(
        error: Throwable,
        operationType: OperationType,
        path: String,
        expectedUid: String?
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val ex = firestoreError ?: (error as? Exception)
        if (ex != null && (expectedUid == null || auth.currentUser?.uid == expectedUid)) {
            handleFirestoreError(ex, operationType, path)
        }
    }

    companion object {
        const val ADMIN_EMAIL = "sshyamvir420@gmail.com"

        fun buildUpiUri(
            merchantUpiId: String,
            merchantName: String,
            orderRef: String,
            planName: String,
            amountInr: Long
        ): String {
            val amountStr = String.format(Locale.US, "%.2f", amountInr.toDouble())
            return Uri.Builder()
                .scheme("upi")
                .authority("pay")
                .appendQueryParameter("pa", merchantUpiId.trim())
                .appendQueryParameter("pn", merchantName.trim().ifEmpty { "PRIME CLUB" })
                .appendQueryParameter("tr", orderRef)
                .appendQueryParameter("tn", "$planName ($orderRef)")
                .appendQueryParameter("am", amountStr)
                .appendQueryParameter("cu", "INR")
                .build()
                .toString()
        }
    }
}
