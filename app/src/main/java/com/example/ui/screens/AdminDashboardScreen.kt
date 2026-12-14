package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminGatewayConfig
import com.example.data.model.MembershipPlan
import com.example.data.model.PaymentMandate
import com.example.data.model.PaymentOrder
import com.example.data.model.PaymentRecord
import com.example.data.model.PlatformSetting
import com.example.data.model.Subscription
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryGlassCard
import com.example.ui.components.PrimeFormatters
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.IvoryText
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.WarmSilver

@Composable
fun AdminDashboardScreen(
    isAdmin: Boolean,
    usersState: UiState<List<UserProfile>>,
    plansState: UiState<List<MembershipPlan>>,
    subscriptionsState: UiState<List<Subscription>>,
    paymentOrdersState: UiState<List<PaymentOrder>>,
    paymentsState: UiState<List<PaymentRecord>>,
    mandatesState: UiState<List<PaymentMandate>>,
    settingsState: UiState<PlatformSetting>,
    gatewayConfigState: UiState<AdminGatewayConfig>,
    isBusy: Boolean,
    onSeedPlans: () -> Unit,
    onSavePlan: (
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
    ) -> Unit,
    onApproveSandboxQrOrder: (PaymentOrder) -> Unit,
    onApproveSandboxSubscription: (Subscription, PaymentMandate?) -> Unit,
    onSavePaymentGatewaySettings: (
        currentSettings: PlatformSetting,
        merchantUpiId: String,
        merchantDisplayName: String,
        qrPaymentsEnabled: Boolean,
        upiAutoPayEnabled: Boolean,
        paymentMode: String,
        gatewayKeyId: String,
        gatewayKeySecret: String,
        gatewayWebhookSecret: String
    ) -> Unit,
    onSendRenewalReminders: (List<Subscription>) -> Unit,
    onIssueRefund: (PaymentRecord, String) -> Unit,
    onSaveSettings: (PlatformSetting) -> Unit,
    onSendNotification: (String, String, String, String) -> Unit,
    onBack: () -> Unit
) {
    if (!isAdmin) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "Restricted Admin Console",
                style = MaterialTheme.typography.headlineMedium,
                color = CrimsonAlert
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "Administrator verification is required to access platform controls.",
                style = MaterialTheme.typography.bodyMedium,
                color = WarmSilver
            )
            Spacer(modifier = Modifier.height(16.dp))
            GoldOutlinedButton(text = "Return Home", onClick = onBack)
        }
        return
    }

    var selectedTab by remember { mutableIntStateOf(0) } // 0: Overview, 1: Plans, 2: UPI & QR, 3: Ledger, 4: Settings
    var editingPlan by remember { mutableStateOf<MembershipPlan?>(null) }
    var showCreatePlan by remember { mutableStateOf(false) }

    val users = (usersState as? UiState.Success)?.data.orEmpty()
    val plans = (plansState as? UiState.Success)?.data.orEmpty()
    val subs = (subscriptionsState as? UiState.Success)?.data.orEmpty()
    val orders = (paymentOrdersState as? UiState.Success)?.data.orEmpty()
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()
    val mandates = (mandatesState as? UiState.Success)?.data.orEmpty()
    val currentSettings = (settingsState as? UiState.Success)?.data ?: PlatformSetting()
    val gatewayConfig = (gatewayConfigState as? UiState.Success)?.data ?: AdminGatewayConfig()

    val activeSubs = subs.count { it.status == "ACTIVE" }
    val expiredSubs = subs.count { it.status in listOf("EXPIRED", "CANCELLED") }
    val pendingSubs = subs.filter { it.status == "PENDING" }
    val pendingQrOrders = orders.filter { it.status in listOf("QR_GENERATED", "VERIFICATION_PENDING") }
    val monthlyRev = subs.filter { it.status == "ACTIVE" && it.billingCycle == "MONTHLY" }.sumOf { it.amountInr }
    val yearlyRev = subs.filter { it.status == "ACTIVE" && it.billingCycle == "YEARLY" }.sumOf { it.amountInr }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                IconButton(onClick = onBack, modifier = Modifier.size(48.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = "Back",
                        tint = ChampagneGold
                    )
                }
                SectionHeader(
                    title = "Admin Console",
                    subtitle = "Revenue, UPI QR, AutoPay mandates, gateway keys & member ops"
                )
            }
        }

        item {
            val tabLabels = listOf("Overview", "Plans", "UPI & QR", "Ledger", "Settings")
            LazyRow(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                itemsIndexed(tabLabels) { idx, label ->
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clickable { selectedTab = idx }
                            .testTag("admin_tab_$idx"),
                        shape = RoundedCornerShape(12.dp),
                        color = if (selectedTab == idx) PrimeGold else ObsidianElevated,
                        border = BorderStroke(1.dp, if (selectedTab == idx) PrimeGold else ObsidianStroke)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selectedTab == idx) ObsidianVoid else IvoryText,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }

        when (selectedTab) {
            0 -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdminKpiTile("CUSTOMERS", "${users.size}", Modifier.weight(1f))
                        AdminKpiTile("ACTIVE", "$activeSubs", Modifier.weight(1f))
                        AdminKpiTile("EXPIRED", "$expiredSubs", Modifier.weight(1f))
                    }
                }
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        AdminKpiTile("MONTHLY MRR", PrimeFormatters.formatInr(monthlyRev), Modifier.weight(1f))
                        AdminKpiTile("YEARLY ARR", PrimeFormatters.formatInr(yearlyRev), Modifier.weight(1f))
                        AdminKpiTile("QR PENDING", "${pendingQrOrders.size}", Modifier.weight(1f))
                    }
                }
                item {
                    GoldOutlinedButton(
                        text = "Dispatch AutoPay Renewal Reminders",
                        icon = Icons.Default.NotificationsActive,
                        enabled = !isBusy,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_send_renewal_reminders"),
                        onClick = { onSendRenewalReminders(subs) }
                    )
                }

                item {
                    Text(
                        text = "Pending UPI QR Verifications (${pendingQrOrders.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold
                    )
                }
                if (pendingQrOrders.isEmpty()) {
                    item {
                        LuxuryGlassCard {
                            Text(
                                text = "No UPI QR orders awaiting verification.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarmSilver
                            )
                        }
                    }
                } else {
                    items(pendingQrOrders, key = { "qr_${it.id}" }) { order ->
                        LuxuryGlassCard(highlighted = order.status == "VERIFICATION_PENDING") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(order.orderRef.ifBlank { order.id }, style = MaterialTheme.typography.labelSmall, color = PrimeGold)
                                    Text(
                                        "${order.userName.ifBlank { order.userEmail }} • ${order.planName}",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = IvoryText
                                    )
                                    Text(
                                        "${PrimeFormatters.formatInr(order.amountInr)} • VPA: ${order.merchantUpiId}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarmSilver
                                    )
                                    if (order.utrReference.isNotBlank()) {
                                        Text(
                                            "UTR: ${order.utrReference}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = EmeraldVerified
                                        )
                                    }
                                }
                                StatusBadge(order.status)
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            GoldPrimaryButton(
                                text = "Verify QR Payment & Activate",
                                icon = Icons.Default.CheckCircle,
                                isLoading = isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onApproveSandboxQrOrder(order) }
                            )
                        }
                    }
                }

                item {
                    Text(
                        text = "Pending AutoPay Mandate Approvals (${pendingSubs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold
                    )
                }
                if (pendingSubs.isEmpty()) {
                    item {
                        LuxuryGlassCard {
                            Text(
                                text = "No pending mandate authorizations waiting for verification.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarmSilver
                            )
                        }
                    }
                } else {
                    items(pendingSubs, key = { it.id }) { sub ->
                        val linkedMandate = mandates.firstOrNull {
                            it.id == sub.mandateId || it.subscriptionId == sub.id
                        }
                        LuxuryGlassCard(highlighted = true) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(sub.userName, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                                    Text(
                                        "${sub.planName} • ${PrimeFormatters.formatInr(sub.amountInr)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarmSilver
                                    )
                                    if (linkedMandate != null) {
                                        Text(
                                            "UPI: ${linkedMandate.upiId} (${linkedMandate.upiApp})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = PrimeGold
                                        )
                                    }
                                }
                                StatusBadge(sub.status)
                            }
                            Spacer(modifier = Modifier.height(12.dp))
                            GoldPrimaryButton(
                                text = "Verify AutoPay & Activate",
                                icon = Icons.Default.CheckCircle,
                                isLoading = isBusy,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("admin_verify_sub_${sub.id}"),
                                onClick = { onApproveSandboxSubscription(sub, linkedMandate) }
                            )
                        }
                    }
                }
            }

            1 -> {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        GoldPrimaryButton(
                            text = "New Plan",
                            icon = Icons.Default.Add,
                            modifier = Modifier.weight(1f),
                            onClick = { showCreatePlan = true }
                        )
                        GoldOutlinedButton(
                            text = "Seed Defaults",
                            icon = Icons.Default.Refresh,
                            modifier = Modifier.weight(1f),
                            onClick = onSeedPlans
                        )
                    }
                }
                items(plans, key = { it.id }) { plan ->
                    LuxuryGlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${plan.name} (${plan.billingCycle})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = IvoryText
                                )
                                Text(
                                    "${PrimeFormatters.formatInr(plan.priceInr)} • Tier ${plan.code}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = ChampagneGold
                                )
                            }
                            StatusBadge(if (plan.active) "ACTIVE" else "PAUSED")
                        }
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            GoldOutlinedButton(
                                text = "Edit",
                                icon = Icons.Default.Edit,
                                modifier = Modifier.weight(1f),
                                onClick = { editingPlan = plan }
                            )
                            GoldOutlinedButton(
                                text = if (plan.active) "Deactivate" else "Activate",
                                modifier = Modifier.weight(1f),
                                onClick = {
                                    onSavePlan(
                                        plan.id,
                                        plan.code,
                                        plan.name,
                                        plan.tagline,
                                        plan.billingCycle,
                                        plan.priceInr,
                                        plan.razorpayPlanId,
                                        plan.features,
                                        !plan.active,
                                        plan.featured,
                                        plan.sortOrder
                                    )
                                }
                            )
                        }
                    }
                }
            }

            2 -> {
                item {
                    AdminUpiAndGatewaySection(
                        plans = plans,
                        settings = currentSettings,
                        gatewayConfig = gatewayConfig,
                        pendingQrOrders = pendingQrOrders,
                        isBusy = isBusy,
                        onSaveGatewaySettings = onSavePaymentGatewaySettings,
                        onApproveSandboxQrOrder = onApproveSandboxQrOrder
                    )
                }
            }

            3 -> {
                item {
                    Text(
                        text = "All Payment & Refund Transactions (${payments.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = ChampagneGold
                    )
                }
                items(payments, key = { it.id }) { pay ->
                    LuxuryGlassCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(pay.planName, style = MaterialTheme.typography.titleMedium, color = IvoryText)
                                Text(
                                    "${PrimeFormatters.formatInr(pay.amountInr)} • ${pay.paymentMethod.replace("_", " ")} • ${pay.razorpayPaymentId}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = WarmSilver
                                )
                            }
                            StatusBadge(pay.status)
                        }
                        if (pay.status == "CAPTURED") {
                            Spacer(modifier = Modifier.height(10.dp))
                            GoldOutlinedButton(
                                text = "Issue Refund",
                                tint = CrimsonAlert,
                                enabled = !isBusy,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = { onIssueRefund(pay, "Admin-initiated refund") }
                            )
                        }
                    }
                }
            }

            else -> {
                item {
                    AdminSettingsAndNotifyCard(
                        settings = currentSettings,
                        users = users,
                        isBusy = isBusy,
                        onSaveSettings = onSaveSettings,
                        onSendNotification = onSendNotification
                    )
                }
            }
        }
    }

    if (showCreatePlan || editingPlan != null) {
        PlanEditorDialog(
            existing = editingPlan,
            onDismiss = {
                showCreatePlan = false
                editingPlan = null
            },
            onSave = { code, name, tagline, cycle, price, rzpPlanId, features, active, featured, sort ->
                onSavePlan(
                    editingPlan?.id,
                    code,
                    name,
                    tagline,
                    cycle,
                    price,
                    rzpPlanId,
                    features,
                    active,
                    featured,
                    sort
                )
                showCreatePlan = false
                editingPlan = null
            }
        )
    }
}

@Composable
private fun AdminKpiTile(label: String, value: String, modifier: Modifier = Modifier) {
    LuxuryGlassCard(modifier = modifier, contentPadding = PaddingValues(14.dp)) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = WarmSilver)
        Spacer(modifier = Modifier.height(4.dp))
        Text(value, style = MaterialTheme.typography.titleLarge, color = ChampagneGold, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AdminSettingsAndNotifyCard(
    settings: PlatformSetting,
    users: List<UserProfile>,
    isBusy: Boolean,
    onSaveSettings: (PlatformSetting) -> Unit,
    onSendNotification: (String, String, String, String) -> Unit
) {
    var brandName by remember(settings) { mutableStateOf(settings.brandName) }
    var tagline by remember(settings) { mutableStateOf(settings.tagline) }
    var supportEmail by remember(settings) { mutableStateOf(settings.supportEmail) }
    var phone by remember(settings) { mutableStateOf(settings.conciergePhone) }
    var autoPayEnabled by remember(settings) { mutableStateOf(settings.upiAutoPayEnabled) }

    var notifTitle by remember { mutableStateOf("") }
    var notifBody by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        LuxuryGlassCard {
            Text("Website & App Settings", style = MaterialTheme.typography.titleMedium, color = ChampagneGold)
            Spacer(modifier = Modifier.height(10.dp))
            LuxuryInputField(brandName, { brandName = it }, "Brand Name")
            Spacer(modifier = Modifier.height(8.dp))
            LuxuryInputField(tagline, { tagline = it }, "Tagline")
            Spacer(modifier = Modifier.height(8.dp))
            LuxuryInputField(supportEmail, { supportEmail = it }, "Concierge Email")
            Spacer(modifier = Modifier.height(8.dp))
            LuxuryInputField(phone, { phone = it }, "Concierge Phone")
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("UPI AutoPay Enabled", style = MaterialTheme.typography.bodyMedium, color = IvoryText)
                Switch(
                    checked = autoPayEnabled,
                    onCheckedChange = { autoPayEnabled = it },
                    colors = SwitchDefaults.colors(checkedTrackColor = PrimeGold, checkedThumbColor = ObsidianVoid)
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            GoldPrimaryButton(
                text = "Save Platform Settings",
                isLoading = isBusy,
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    onSaveSettings(
                        settings.copy(
                            brandName = brandName,
                            tagline = tagline,
                            supportEmail = supportEmail,
                            conciergePhone = phone,
                            upiAutoPayEnabled = autoPayEnabled
                        )
                    )
                }
            )
        }

        LuxuryGlassCard {
            Text("Broadcast Member Notification", style = MaterialTheme.typography.titleMedium, color = ChampagneGold)
            Spacer(modifier = Modifier.height(8.dp))
            LuxuryInputField(notifTitle, { notifTitle = it }, "Title")
            Spacer(modifier = Modifier.height(8.dp))
            LuxuryInputField(notifBody, { notifBody = it }, "Message", singleLine = false)
            Spacer(modifier = Modifier.height(10.dp))
            GoldOutlinedButton(
                text = "Send to First Member (${users.firstOrNull()?.fullName ?: "None"})",
                icon = Icons.Default.Send,
                enabled = !isBusy && users.isNotEmpty() && notifTitle.isNotBlank() && notifBody.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
                onClick = {
                    val target = users.firstOrNull() ?: return@GoldOutlinedButton
                    onSendNotification(target.userId, notifTitle, notifBody, "CONCIERGE")
                    notifTitle = ""
                    notifBody = ""
                }
            )
        }
    }
}

@Composable
private fun PlanEditorDialog(
    existing: MembershipPlan?,
    onDismiss: () -> Unit,
    onSave: (
        code: String,
        name: String,
        tagline: String,
        cycle: String,
        price: Long,
        rzpPlanId: String,
        features: List<String>,
        active: Boolean,
        featured: Boolean,
        sortOrder: Long
    ) -> Unit
) {
    var code by remember { mutableStateOf(existing?.code ?: "GOLD") }
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var tagline by remember { mutableStateOf(existing?.tagline ?: "") }
    var cycle by remember { mutableStateOf(existing?.billingCycle ?: "MONTHLY") }
    var priceText by remember { mutableStateOf((existing?.priceInr ?: 2999L).toString()) }
    var rzpPlanId by remember { mutableStateOf(existing?.razorpayPlanId ?: "") }
    var featuresText by remember {
        mutableStateOf(
            existing?.features?.joinToString("\n") ?: "Priority Lounge Access\n24/7 Private Concierge"
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = ObsidianElevated,
        titleContentColor = ChampagneGold,
        textContentColor = IvoryText,
        title = { Text(if (existing == null) "Create Plan" else "Edit ${existing.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LuxuryInputField(code, { code = it.uppercase() }, "Tier Code (SILVER / GOLD / BLACK)")
                LuxuryInputField(name, { name = it }, "Plan Name")
                LuxuryInputField(tagline, { tagline = it }, "Tagline")
                LuxuryInputField(cycle, { cycle = it.uppercase() }, "Billing Cycle (MONTHLY / YEARLY)")
                LuxuryInputField(priceText, { priceText = it.filter { ch -> ch.isDigit() } }, "Price (INR)")
                LuxuryInputField(rzpPlanId, { rzpPlanId = it }, "Razorpay Plan ID (optional)")
                LuxuryInputField(featuresText, { featuresText = it }, "Privileges (one per line)", singleLine = false)
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val price = priceText.toLongOrNull() ?: 1499L
                    val safeCode = if (code in listOf("SILVER", "GOLD", "BLACK")) code else "GOLD"
                    val safeCycle = if (cycle == "YEARLY") "YEARLY" else "MONTHLY"
                    val features = featuresText.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    onSave(
                        safeCode,
                        name.ifBlank { "Prime $safeCode" },
                        tagline.ifBlank { "Signature club privilege" },
                        safeCycle,
                        price.coerceIn(99L, 5_000_000L),
                        rzpPlanId,
                        features.ifEmpty { listOf("Prime Club Access") },
                        existing?.active ?: true,
                        existing?.featured ?: false,
                        existing?.sortOrder ?: 10L
                    )
                }
            ) {
                Text("Save Plan", color = PrimeGold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = WarmSilver)
            }
        }
    )
}
