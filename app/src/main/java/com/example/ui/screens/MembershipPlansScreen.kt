package com.example.ui.screens

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.CheckoutLaunchResult
import com.example.data.model.MembershipPlan
import com.example.data.model.PaymentOrder
import com.example.data.model.PlatformSetting
import com.example.data.model.Subscription
import com.example.data.model.UiState
import com.example.data.model.UpiAppOption
import com.example.data.remote.PaymentGatewayConfig
import com.example.ui.components.EmptyStateLuxuryCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryGlassCard
import com.example.ui.components.PrimeFormatters
import com.example.ui.components.PrivilegeBulletRow
import com.example.ui.components.SandboxModeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.components.UpiQrCodeCard
import com.example.ui.theme.AmberPending
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.IvoryText
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.WarmSilver

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MembershipPlansScreen(
    plansState: UiState<List<MembershipPlan>>,
    subscriptionsState: UiState<List<Subscription>>,
    settingsState: UiState<PlatformSetting>,
    isBusy: Boolean,
    isAdmin: Boolean,
    checkoutResult: CheckoutLaunchResult?,
    onCreateDynamicQrOrder: (MembershipPlan, PlatformSetting) -> Unit,
    onVerifyOrSubmitQrOrder: (PaymentOrder, String) -> Unit,
    onStartAutoPayCheckout: (MembershipPlan, String, UpiAppOption) -> Unit,
    onDismissCheckoutResult: () -> Unit,
    onSeedPlansAsAdmin: () -> Unit,
    onNavigateToMandates: () -> Unit
) {
    val context = LocalContext.current
    var selectedCycle by remember { mutableStateOf("MONTHLY") }
    var selectedPlanForQrSummary by remember { mutableStateOf<MembershipPlan?>(null) }
    var selectedPlanForAutoPay by remember { mutableStateOf<MembershipPlan?>(null) }
    var upiIdInput by remember { mutableStateOf("") }
    var selectedUpiApp by remember { mutableStateOf(UpiAppOption.GPAY) }
    var upiValidationError by remember { mutableStateOf<String?>(null) }
    var utrInput by remember { mutableStateOf("") }

    val subscriptions = (subscriptionsState as? UiState.Success)?.data.orEmpty()
    val activeSub = subscriptions.firstOrNull { it.status == "ACTIVE" }
    val settings = (settingsState as? UiState.Success)?.data ?: PlatformSetting()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Membership Tiers",
                subtitle = "Pay once via Dynamic UPI QR or Enable AutoPay for recurring renewals"
            )
        }

        item {
            SandboxModeBanner()
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CycleToggleChip(
                    label = "Monthly Billing",
                    selected = selectedCycle == "MONTHLY",
                    onClick = { selectedCycle = "MONTHLY" },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("billing_toggle_monthly")
                )
                CycleToggleChip(
                    label = "Yearly (Save 2 Mo)",
                    selected = selectedCycle == "YEARLY",
                    onClick = { selectedCycle = "YEARLY" },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("billing_toggle_yearly")
                )
            }
        }

        when (plansState) {
            is UiState.Loading -> {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = PrimeGold)
                    }
                }
            }
            is UiState.Error -> {
                item { ErrorStateCard(plansState.message) }
            }
            is UiState.Success -> {
                val filtered = plansState.data.filter {
                    it.active && it.billingCycle.equals(selectedCycle, ignoreCase = true)
                }
                if (filtered.isEmpty()) {
                    item {
                        EmptyStateLuxuryCard(
                            icon = Icons.Default.Diamond,
                            title = "No $selectedCycle Plans Published",
                            subtitle = if (isAdmin) {
                                "Initialize default Silver, Gold, and Black luxury plans in Firestore."
                            } else {
                                "Membership tiers are configured by PRIME CLUB administrators."
                            },
                            actionText = if (isAdmin) "Initialize Luxury Plans" else null,
                            onAction = if (isAdmin) onSeedPlansAsAdmin else null
                        )
                    }
                } else {
                    items(filtered, key = { it.id }) { plan ->
                        val isCurrentPlan = activeSub?.planId == plan.id
                        LuxuryGlassCard(highlighted = plan.featured || isCurrentPlan) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.Top
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "PRIME ${plan.code}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimeGold
                                    )
                                    Text(
                                        text = plan.name,
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = IvoryText
                                    )
                                }
                                if (isCurrentPlan) {
                                    StatusBadge("ACTIVE")
                                } else if (plan.featured) {
                                    StatusBadge("SIGNATURE")
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = plan.tagline,
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarmSilver
                            )

                            Spacer(modifier = Modifier.height(14.dp))
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text(
                                    text = PrimeFormatters.formatInr(plan.priceInr),
                                    style = MaterialTheme.typography.displayMedium,
                                    color = ChampagneGold,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = if (plan.billingCycle == "YEARLY") " / year" else " / month",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = WarmSilver,
                                    modifier = Modifier.padding(bottom = 4.dp)
                                )
                            }

                            Spacer(modifier = Modifier.height(14.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                plan.features.forEach { feat ->
                                    PrivilegeBulletRow(feat)
                                }
                            }

                            Spacer(modifier = Modifier.height(18.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                if (settings.qrPaymentsEnabled) {
                                    GoldPrimaryButton(
                                        text = if (isCurrentPlan) "Current Active Tier" else "Pay via UPI QR",
                                        enabled = !isCurrentPlan && !isBusy,
                                        icon = Icons.Default.QrCode2,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("pay_qr_plan_${plan.id}"),
                                        onClick = { selectedPlanForQrSummary = plan }
                                    )
                                }
                                if (settings.upiAutoPayEnabled) {
                                    GoldOutlinedButton(
                                        text = if (isCurrentPlan) "AutoPay Configured" else "Enable AutoPay (Recurring)",
                                        enabled = !isCurrentPlan && !isBusy,
                                        icon = Icons.Default.AccountBalanceWallet,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("enable_autopay_plan_${plan.id}"),
                                        onClick = {
                                            upiValidationError = null
                                            selectedPlanForAutoPay = plan
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // 1. Dynamic UPI QR Order Review Sheet (One-Time Payment — clearly distinguishes from AutoPay)
    val qrPlan = selectedPlanForQrSummary
    if (qrPlan != null) {
        val gstPct = settings.gstPercentage.coerceIn(0L, 30L)
        val subtotal = ((qrPlan.priceInr * 100.0) / (100.0 + gstPct)).toLong()
        val tax = qrPlan.priceInr - subtotal
        ModalBottomSheet(
            onDismissRequest = { selectedPlanForQrSummary = null },
            containerColor = ObsidianElevated,
            contentColor = IvoryText
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Dynamic UPI QR Checkout",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ChampagneGold
                )
                Text(
                    text = "${qrPlan.name} (${qrPlan.billingCycle.lowercase()})",
                    style = MaterialTheme.typography.titleMedium,
                    color = IvoryText
                )
                HorizontalDivider(color = ObsidianStroke)
                PriceRow("Membership Base", PrimeFormatters.formatInr(subtotal))
                PriceRow("GST ($gstPct%)", PrimeFormatters.formatInr(tax))
                PriceRow("Total Payable", PrimeFormatters.formatInr(qrPlan.priceInr))
                PriceRow("Merchant UPI ID", settings.merchantUpiId.ifBlank { "Not configured" })
                HorizontalDivider(color = ObsidianStroke)
                Text(
                    text = "One-time UPI QR payments activate your membership for a single ${qrPlan.billingCycle.lowercase()} term after verified payment confirmation and do NOT enable AutoPay. Use 'Enable AutoPay' for automatic renewals.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberPending
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GoldOutlinedButton(
                        text = "Cancel",
                        onClick = { selectedPlanForQrSummary = null },
                        modifier = Modifier.weight(1f)
                    )
                    GoldPrimaryButton(
                        text = "Generate Order QR",
                        icon = Icons.Default.QrCode2,
                        isLoading = isBusy,
                        modifier = Modifier
                            .weight(1.5f)
                            .testTag("generate_qr_button"),
                        onClick = {
                            selectedPlanForQrSummary = null
                            utrInput = ""
                            onCreateDynamicQrOrder(qrPlan, settings)
                        }
                    )
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // 2. Separate Enable AutoPay Bottom Sheet (Recurring Mandate)
    val planForAutoPay = selectedPlanForAutoPay
    if (planForAutoPay != null) {
        ModalBottomSheet(
            onDismissRequest = { selectedPlanForAutoPay = null },
            containerColor = ObsidianElevated,
            contentColor = IvoryText
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = "Enable UPI AutoPay Mandate",
                    style = MaterialTheme.typography.headlineMedium,
                    color = ChampagneGold
                )
                Text(
                    text = "${planForAutoPay.name} • ${PrimeFormatters.formatInr(planForAutoPay.priceInr)} / ${planForAutoPay.billingCycle.lowercase()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = IvoryText
                )

                Text(
                    text = "Select UPI App for Mandate Authorization",
                    style = MaterialTheme.typography.labelMedium,
                    color = WarmSilver
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        UpiAppOption.GPAY,
                        UpiAppOption.PHONEPE,
                        UpiAppOption.PAYTM,
                        UpiAppOption.BHIM
                    ).forEach { app ->
                        FilterChip(
                            selected = selectedUpiApp == app,
                            onClick = { selectedUpiApp = app },
                            label = { Text(app.displayName.split(" ").first()) },
                            modifier = Modifier.heightIn(min = 48.dp),
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = PrimeGold,
                                selectedLabelColor = ObsidianVoid,
                                containerColor = ObsidianVoid,
                                labelColor = IvoryText
                            )
                        )
                    }
                }

                OutlinedTextField(
                    value = upiIdInput,
                    onValueChange = {
                        upiIdInput = it
                        upiValidationError = null
                    },
                    label = { Text("Customer UPI ID / VPA (e.g., member@okicici)") },
                    singleLine = true,
                    isError = upiValidationError != null,
                    supportingText = {
                        if (upiValidationError != null) {
                            Text(upiValidationError!!, color = MaterialTheme.colorScheme.error)
                        } else {
                            Text("Recurring mandate max cap: ${PrimeFormatters.formatInr(planForAutoPay.priceInr)} (${planForAutoPay.billingCycle})")
                        }
                    },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = PrimeGold,
                        unfocusedBorderColor = ObsidianStroke,
                        focusedLabelColor = ChampagneGold,
                        focusedTextColor = IvoryText,
                        unfocusedTextColor = IvoryText
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("upi_id_input")
                )

                Text(
                    text = if (PaymentGatewayConfig.isLiveBackendConfigured()) {
                        "Authorize recurring debits in your UPI app via Razorpay Subscriptions checkout. Cancel or pause anytime."
                    } else {
                        "Sandbox Mode: Creates a PENDING_AUTH mandate request. Paid activation occurs only after verified backend/admin payment confirmation."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = AmberPending
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GoldOutlinedButton(
                        text = "Cancel",
                        onClick = { selectedPlanForAutoPay = null },
                        modifier = Modifier.weight(1f)
                    )
                    GoldPrimaryButton(
                        text = "Authorize AutoPay",
                        isLoading = isBusy,
                        modifier = Modifier
                            .weight(1.4f)
                            .testTag("authorize_autopay_button"),
                        onClick = {
                            val clean = upiIdInput.trim()
                            if (!clean.contains("@") || clean.length < 5) {
                                upiValidationError = "Enter a valid UPI ID such as name@okhdfcbank"
                            } else {
                                selectedPlanForAutoPay = null
                                onStartAutoPayCheckout(planForAutoPay, clean, selectedUpiApp)
                            }
                        }
                    )
                }
                Spacer(modifier = Modifier.height(18.dp))
            }
        }
    }

    // 3. Checkout / Dynamic QR Result Dialog
    if (checkoutResult != null) {
        when (checkoutResult) {
            is CheckoutLaunchResult.DynamicQrOrderReady -> {
                val order = checkoutResult.order
                AlertDialog(
                    onDismissRequest = onDismissCheckoutResult,
                    containerColor = ObsidianElevated,
                    titleContentColor = ChampagneGold,
                    textContentColor = IvoryText,
                    title = { Text("Scan & Pay via UPI QR") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            UpiQrCodeCard(
                                upiUri = order.upiUri,
                                orderRef = order.orderRef,
                                merchantUpiId = order.merchantUpiId,
                                amountInr = order.amountInr,
                                planName = order.planName,
                                qrSize = 190.dp
                            )
                            GoldOutlinedButton(
                                text = "Open Installed UPI App",
                                icon = Icons.Default.AccountBalanceWallet,
                                modifier = Modifier.fillMaxWidth(),
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(order.upiUri))
                                        context.startActivity(intent)
                                    }
                                }
                            )
                            if (!checkoutResult.isLiveGateway) {
                                OutlinedTextField(
                                    value = utrInput,
                                    onValueChange = { utrInput = it },
                                    label = { Text("12-digit UPI UTR / Reference ID") },
                                    singleLine = true,
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = PrimeGold,
                                        unfocusedBorderColor = ObsidianStroke,
                                        focusedLabelColor = ChampagneGold,
                                        focusedTextColor = IvoryText,
                                        unfocusedTextColor = IvoryText
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("qr_utr_input")
                                )
                            }
                            Text(
                                text = if (checkoutResult.isLiveGateway) {
                                    "After paying in GPay, PhonePe, Paytm, or BHIM, tap Verify Payment. Activation happens only after Razorpay confirms capture."
                                } else {
                                    "Sandbox Verification: Enter your UPI reference / UTR to submit for Admin verification. One-time QR never enables AutoPay."
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = if (checkoutResult.isLiveGateway) EmeraldVerified else AmberPending
                            )
                        }
                    },
                    confirmButton = {
                        TextButton(
                            enabled = !isBusy,
                            onClick = { onVerifyOrSubmitQrOrder(order, utrInput) }
                        ) {
                            Text(
                                if (checkoutResult.isLiveGateway) "Verify Gateway Payment" else "Submit for Verification",
                                color = PrimeGold
                            )
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = onDismissCheckoutResult) {
                            Text("Close", color = WarmSilver)
                        }
                    }
                )
            }
            is CheckoutLaunchResult.LiveGatewayRedirect -> {
                AlertDialog(
                    onDismissRequest = onDismissCheckoutResult,
                    containerColor = ObsidianElevated,
                    titleContentColor = ChampagneGold,
                    textContentColor = IvoryText,
                    title = { Text("Razorpay AutoPay Ready") },
                    text = {
                        Text(
                            "Subscription ${checkoutResult.razorpaySubscriptionId} is ready for ${checkoutResult.upiApp.displayName} authorization. Tap Open Checkout to approve your recurring UPI AutoPay mandate."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                val intent = Intent(Intent.ACTION_VIEW, Uri.parse(checkoutResult.shortUrl))
                                context.startActivity(intent)
                                onDismissCheckoutResult()
                            }
                        ) {
                            Text("Open Razorpay Checkout", color = PrimeGold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = onDismissCheckoutResult) {
                            Text("Close", color = WarmSilver)
                        }
                    }
                )
            }
            is CheckoutLaunchResult.SandboxPendingApproval -> {
                AlertDialog(
                    onDismissRequest = onDismissCheckoutResult,
                    containerColor = ObsidianElevated,
                    titleContentColor = ChampagneGold,
                    textContentColor = IvoryText,
                    title = { Text("AutoPay Mandate Requested (Pending)") },
                    text = {
                        Text(
                            "Subscription (${checkoutResult.planName}) and UPI AutoPay mandate for ${checkoutResult.upiId} (${checkoutResult.upiApp.displayName}) were recorded as PENDING_AUTH.\n\nBecause live Razorpay Cloud Functions credentials are not configured yet, membership remains PENDING until verified by backend webhook or approved in the Admin Console."
                        )
                    },
                    confirmButton = {
                        TextButton(
                            onClick = {
                                onDismissCheckoutResult()
                                onNavigateToMandates()
                            }
                        ) {
                            Text("View Mandates", color = PrimeGold)
                        }
                    },
                    dismissButton = {
                        TextButton(onClick = onDismissCheckoutResult) {
                            Text("Close", color = WarmSilver)
                        }
                    }
                )
            }
        }
    }
}

@Composable
private fun PriceRow(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = WarmSilver)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = IvoryText, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun CycleToggleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) PrimeGold else ObsidianElevated,
        border = BorderStroke(1.dp, if (selected) PrimeGold else ObsidianStroke)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (selected) {
                Icon(
                    imageVector = Icons.Default.Star,
                    contentDescription = null,
                    tint = ObsidianVoid,
                    modifier = Modifier.padding(end = 6.dp)
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = if (selected) ObsidianVoid else IvoryText,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
            )
        }
    }
}
