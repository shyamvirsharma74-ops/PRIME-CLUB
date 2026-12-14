package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.data.model.AdminGatewayConfig
import com.example.data.model.MembershipPlan
import com.example.data.model.PaymentOrder
import com.example.data.model.PlatformSetting
import com.example.data.repository.PrimeRepository
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryGlassCard
import com.example.ui.components.PrimeFormatters
import com.example.ui.components.StatusBadge
import com.example.ui.components.UpiQrCodeCard
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.IvoryText
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.WarmSilver

@Composable
fun AdminUpiAndGatewaySection(
    plans: List<MembershipPlan>,
    settings: PlatformSetting,
    gatewayConfig: AdminGatewayConfig,
    pendingQrOrders: List<PaymentOrder>,
    isBusy: Boolean,
    onSaveGatewaySettings: (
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
    onApproveSandboxQrOrder: (PaymentOrder) -> Unit
) {
    var merchantUpiId by remember(settings.merchantUpiId, gatewayConfig.merchantUpiId) {
        mutableStateOf(
            gatewayConfig.merchantUpiId.ifBlank { settings.merchantUpiId.ifBlank { "primeclub@okaxis" } }
        )
    }
    var merchantDisplayName by remember(settings.merchantDisplayName, gatewayConfig.merchantDisplayName) {
        mutableStateOf(
            gatewayConfig.merchantDisplayName.ifBlank { settings.merchantDisplayName.ifBlank { "PRIME CLUB" } }
        )
    }
    var qrEnabled by remember(settings.qrPaymentsEnabled) {
        mutableStateOf(settings.qrPaymentsEnabled)
    }
    var autoPayEnabled by remember(settings.upiAutoPayEnabled) {
        mutableStateOf(settings.upiAutoPayEnabled)
    }
    var paymentMode by remember(settings.paymentMode, gatewayConfig.mode) {
        mutableStateOf(gatewayConfig.mode.ifBlank { settings.paymentMode.ifBlank { "TEST_SANDBOX" } })
    }
    var keyId by remember(settings.razorpayPublicKeyId, gatewayConfig.keyId) {
        mutableStateOf(gatewayConfig.keyId.ifBlank { settings.razorpayPublicKeyId })
    }
    var keySecretInput by remember { mutableStateOf("") }
    var webhookSecretInput by remember { mutableStateOf("") }

    var selectedPreviewPlanId by remember(plans) {
        mutableStateOf(plans.firstOrNull()?.id.orEmpty())
    }
    val previewPlan = plans.firstOrNull { it.id == selectedPreviewPlanId } ?: plans.firstOrNull()

    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 1. Dynamic Plan QR Generator
        LuxuryGlassCard(highlighted = true) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.QrCode2, contentDescription = null, tint = ChampagneGold)
                Text(
                    text = "Dynamic Plan UPI QR Generator",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Select any plan to preview or share an instant merchant UPI QR coded with exact INR pricing.",
                style = MaterialTheme.typography.bodySmall,
                color = WarmSilver
            )
            Spacer(modifier = Modifier.height(10.dp))
            if (plans.isNotEmpty()) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(plans, key = { it.id }) { plan ->
                        val isSelected = plan.id == previewPlan?.id
                        Surface(
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { selectedPreviewPlanId = plan.id },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) PrimeGold else ObsidianElevated,
                            border = BorderStroke(1.dp, if (isSelected) PrimeGold else ObsidianStroke)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.Center
                            ) {
                                Text(
                                    text = "${plan.name} (${plan.billingCycle.take(1)})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (isSelected) ObsidianVoid else IvoryText,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = PrimeFormatters.formatInr(plan.priceInr),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (isSelected) ObsidianVoid else ChampagneGold
                                )
                            }
                        }
                    }
                }
            }
            if (previewPlan != null) {
                Spacer(modifier = Modifier.height(12.dp))
                val adminRef = "PCADMIN-${previewPlan.code}-${previewPlan.billingCycle.take(1)}"
                val previewUri = PrimeRepository.buildUpiUri(
                    merchantUpiId = merchantUpiId.ifBlank { "primeclub@okaxis" },
                    merchantName = merchantDisplayName.ifBlank { "PRIME CLUB" },
                    orderRef = adminRef,
                    planName = previewPlan.name,
                    amountInr = previewPlan.priceInr
                )
                UpiQrCodeCard(
                    upiUri = previewUri,
                    orderRef = adminRef,
                    merchantUpiId = merchantUpiId.ifBlank { "primeclub@okaxis" },
                    amountInr = previewPlan.priceInr,
                    planName = previewPlan.name
                )
            }
        }

        // 2. Merchant UPI & Gateway Credentials Form
        LuxuryGlassCard {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = ChampagneGold)
                Text(
                    text = "Merchant UPI & Payment Gateway",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Key Secret & Webhook Secret are encrypted/stored server-side and never sent to customer devices.",
                style = MaterialTheme.typography.bodySmall,
                color = WarmSilver
            )
            Spacer(modifier = Modifier.height(12.dp))

            LuxuryInputField(merchantUpiId, { merchantUpiId = it }, "Merchant UPI ID (VPA)")
            Spacer(modifier = Modifier.height(8.dp))
            LuxuryInputField(merchantDisplayName, { merchantDisplayName = it }, "Merchant Display Name")
            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Dynamic UPI QR Payments Enabled", style = MaterialTheme.typography.bodyMedium, color = IvoryText)
                Switch(
                    checked = qrEnabled,
                    onCheckedChange = { qrEnabled = it },
                    modifier = Modifier.testTag("admin_toggle_qr_enabled"),
                    colors = SwitchDefaults.colors(checkedTrackColor = PrimeGold, checkedThumbColor = ObsidianVoid)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("UPI AutoPay Mandates Enabled", style = MaterialTheme.typography.bodyMedium, color = IvoryText)
                Switch(
                    checked = autoPayEnabled,
                    onCheckedChange = { autoPayEnabled = it },
                    modifier = Modifier.testTag("admin_toggle_autopay_enabled"),
                    colors = SwitchDefaults.colors(checkedTrackColor = PrimeGold, checkedThumbColor = ObsidianVoid)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Gateway Mode", style = MaterialTheme.typography.labelSmall, color = ChampagneGold)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("TEST_SANDBOX", "LIVE").forEach { modeOption ->
                    val active = paymentMode == modeOption
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable { paymentMode = modeOption },
                        shape = RoundedCornerShape(12.dp),
                        color = if (active) PrimeGold else ObsidianElevated,
                        border = BorderStroke(1.dp, if (active) PrimeGold else ObsidianStroke)
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (modeOption == "LIVE") "LIVE GATEWAY" else "TEST SANDBOX",
                                style = MaterialTheme.typography.labelMedium,
                                color = if (active) ObsidianVoid else IvoryText,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            LuxuryInputField(keyId, { keyId = it }, "Razorpay Key ID (Public, e.g. rzp_live_...)")
            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusBadge(if (gatewayConfig.hasKeySecret) "KEY SECRET SET" else "KEY SECRET MISSING")
                StatusBadge(if (gatewayConfig.hasWebhookSecret) "WEBHOOK SECRET SET" else "WEBHOOK MISSING")
            }
            Spacer(modifier = Modifier.height(8.dp))

            SecretInputField(
                value = keySecretInput,
                onValueChange = { keySecretInput = it },
                label = if (gatewayConfig.hasKeySecret) {
                    "Update Key Secret (current: ${gatewayConfig.keySecretMasked})"
                } else {
                    "Razorpay Key Secret (never displayed)"
                }
            )
            Spacer(modifier = Modifier.height(8.dp))
            SecretInputField(
                value = webhookSecretInput,
                onValueChange = { webhookSecretInput = it },
                label = if (gatewayConfig.hasWebhookSecret) {
                    "Update Webhook Secret (configured)"
                } else {
                    "Razorpay Webhook Secret"
                }
            )

            Spacer(modifier = Modifier.height(12.dp))
            GoldPrimaryButton(
                text = "Save Payment & Gateway Settings",
                isLoading = isBusy,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("admin_save_gateway_settings"),
                onClick = {
                    onSaveGatewaySettings(
                        settings,
                        merchantUpiId,
                        merchantDisplayName,
                        qrEnabled,
                        autoPayEnabled,
                        paymentMode,
                        keyId,
                        keySecretInput,
                        webhookSecretInput
                    )
                    keySecretInput = ""
                    webhookSecretInput = ""
                }
            )
        }

        // 3. Pending QR Orders Verification
        Text(
            text = "Pending UPI QR Orders (${pendingQrOrders.size})",
            style = MaterialTheme.typography.titleMedium,
            color = ChampagneGold
        )
        if (pendingQrOrders.isEmpty()) {
            LuxuryGlassCard {
                Text(
                    text = "No QR payment orders awaiting verification.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WarmSilver
                )
            }
        } else {
            pendingQrOrders.forEach { order ->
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
                                    "Customer UTR: ${order.utrReference}",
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
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("admin_verify_qr_${order.id}"),
                        onClick = { onApproveSandboxQrOrder(order) }
                    )
                }
            }
        }
    }
}

@Composable
private fun SecretInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = true,
        visualTransformation = PasswordVisualTransformation(),
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PrimeGold,
            unfocusedBorderColor = ObsidianStroke,
            focusedLabelColor = ChampagneGold,
            unfocusedLabelColor = WarmSilver,
            focusedTextColor = IvoryText,
            unfocusedTextColor = IvoryText,
            cursorColor = PrimeGold
        )
    )
}
