package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentMandate
import com.example.data.model.UiState
import com.example.data.model.UpiAppOption
import com.example.data.remote.PaymentGatewayConfig
import com.example.ui.components.EmptyStateLuxuryCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryGlassCard
import com.example.ui.components.PrimeFormatters
import com.example.ui.components.SandboxModeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.AmberPending
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.IvoryText
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.SlateInfo
import com.example.ui.theme.WarmSilver

@Composable
fun AutoPayMandatesScreen(
    mandatesState: UiState<List<PaymentMandate>>,
    isBusy: Boolean,
    onUpdateMandateStatus: (String, String, String) -> Unit,
    onNavigateToPlans: () -> Unit
) {
    val context = LocalContext.current
    var mandateToRevoke by remember { mutableStateOf<PaymentMandate?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "UPI AutoPay Mandates",
                subtitle = "Authorize & manage recurring Google Pay, PhonePe, Paytm & BHIM mandates"
            )
        }

        item { SandboxModeBanner() }

        item {
            LuxuryGlassCard {
                Text(
                    text = "Enable Recurring AutoPay Separately",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Scanning a one-time UPI QR code pays only for the current term and does not enable AutoPay. Tap below to set up a dedicated recurring UPI AutoPay mandate.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarmSilver
                )
                Spacer(modifier = Modifier.height(10.dp))
                GoldPrimaryButton(
                    text = "Enable AutoPay Mandate",
                    icon = Icons.Default.Add,
                    modifier = Modifier.fillMaxWidth().testTag("open_autopay_setup"),
                    onClick = onNavigateToPlans
                )
            }
        }

        when (mandatesState) {
            is UiState.Loading -> {
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = PrimeGold)
                    }
                }
            }
            is UiState.Error -> item { ErrorStateCard(mandatesState.message) }
            is UiState.Success -> {
                val mandates = mandatesState.data
                if (mandates.isEmpty()) {
                    item {
                        EmptyStateLuxuryCard(
                            icon = Icons.Default.AccountBalanceWallet,
                            title = "No UPI AutoPay Mandates",
                            subtitle = "Use 'Enable AutoPay' on any monthly or yearly PRIME CLUB plan to authorize recurring renewals in your UPI app.",
                            actionText = "Choose a Plan for AutoPay",
                            onAction = onNavigateToPlans
                        )
                    }
                } else {
                    items(mandates, key = { it.id }) { mandate ->
                        val appDisplay = UpiAppOption.fromRaw(mandate.upiApp).displayName
                        LuxuryGlassCard(highlighted = mandate.status == "ACTIVE") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = appDisplay.uppercase(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimeGold
                                    )
                                    Text(
                                        text = mandate.upiId,
                                        style = MaterialTheme.typography.titleLarge,
                                        color = IvoryText
                                    )
                                }
                                StatusBadge(status = mandate.status)
                            }

                            Spacer(modifier = Modifier.height(10.dp))
                            MandateRow("Membership Plan", mandate.planName)
                            MandateRow("Max Mandate Cap", PrimeFormatters.formatInr(mandate.maxAmountInr))
                            MandateRow("Debit Frequency", mandate.frequency)
                            MandateRow("Next Scheduled Debit", PrimeFormatters.formatDate(mandate.nextDebitAt))
                            MandateRow("Last Verified Debit", PrimeFormatters.formatDate(mandate.lastDebitAt))
                            if (mandate.retryCount > 0L) {
                                MandateRow("Debit Retry Count", "${mandate.retryCount}")
                            }
                            if (mandate.razorpayMandateId.isNotBlank()) {
                                MandateRow("Razorpay Mandate ID", mandate.razorpayMandateId)
                            }
                            if (mandate.lastFailureReason.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = "Last Notice: ${mandate.lastFailureReason}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (mandate.status == "RETRYING") AmberPending else CrimsonAlert
                                )
                            }

                            if (mandate.status == "PENDING_AUTH" && mandate.shortUrl.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                GoldPrimaryButton(
                                    text = "Authorize in UPI App",
                                    modifier = Modifier.fillMaxWidth(),
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(mandate.shortUrl)))
                                        }
                                    }
                                )
                            }

                            if (mandate.status in listOf("ACTIVE", "PENDING_AUTH", "CREATED", "PAUSED", "RETRYING", "FAILED")) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (mandate.status == "ACTIVE") {
                                        GoldOutlinedButton(
                                            text = "Pause",
                                            tint = SlateInfo,
                                            icon = Icons.Default.PauseCircle,
                                            enabled = !isBusy,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("pause_mandate_${mandate.id}"),
                                            onClick = {
                                                onUpdateMandateStatus(
                                                    mandate.id,
                                                    mandate.subscriptionId,
                                                    "PAUSED"
                                                )
                                            }
                                        )
                                    } else if (mandate.status == "PAUSED" && PaymentGatewayConfig.isLiveBackendConfigured()) {
                                        GoldOutlinedButton(
                                            text = "Resume",
                                            icon = Icons.Default.PlayArrow,
                                            enabled = !isBusy,
                                            modifier = Modifier.weight(1f),
                                            onClick = {
                                                onUpdateMandateStatus(
                                                    mandate.id,
                                                    mandate.subscriptionId,
                                                    "ACTIVE"
                                                )
                                            }
                                        )
                                    } else if (mandate.status in listOf("FAILED", "RETRYING")) {
                                        GoldOutlinedButton(
                                            text = "Re-Authorize",
                                            icon = Icons.Default.Add,
                                            enabled = !isBusy,
                                            modifier = Modifier.weight(1f),
                                            onClick = onNavigateToPlans
                                        )
                                    }
                                    GoldOutlinedButton(
                                        text = "Revoke Mandate",
                                        tint = CrimsonAlert,
                                        icon = Icons.Default.Block,
                                        enabled = !isBusy,
                                        modifier = Modifier
                                            .weight(1f)
                                            .testTag("revoke_mandate_${mandate.id}"),
                                        onClick = { mandateToRevoke = mandate }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            LuxuryGlassCard {
                Text(
                    text = "NPCI & Razorpay Mandate Security",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Recurring debits execute only up to your authorized mandate cap. Signature verification (HMAC-SHA256) and webhook retry reconciliation run exclusively on Firebase Cloud Functions—API secrets never leave the server.",
                    style = MaterialTheme.typography.bodySmall,
                    color = WarmSilver
                )
            }
        }
    }

    val target = mandateToRevoke
    if (target != null) {
        AlertDialog(
            onDismissRequest = { mandateToRevoke = null },
            containerColor = ObsidianElevated,
            titleContentColor = ChampagneGold,
            textContentColor = IvoryText,
            title = { Text("Revoke UPI AutoPay Mandate?") },
            text = {
                Text("Revoking ${target.upiId} prevents any future automatic renewals for ${target.planName}.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        mandateToRevoke = null
                        onUpdateMandateStatus(target.id, target.subscriptionId, "REVOKED")
                    }
                ) {
                    Text("Revoke", color = CrimsonAlert)
                }
            },
            dismissButton = {
                TextButton(onClick = { mandateToRevoke = null }) {
                    Text("Cancel", color = PrimeGold)
                }
            }
        )
    }
}

@Composable
private fun MandateRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(text = label, style = MaterialTheme.typography.bodySmall, color = WarmSilver)
        Text(text = value, style = MaterialTheme.typography.bodyMedium, color = IvoryText)
    }
}
