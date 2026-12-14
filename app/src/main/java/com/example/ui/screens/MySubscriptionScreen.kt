package com.example.ui.screens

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
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.Upgrade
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.PaymentMandate
import com.example.data.model.Subscription
import com.example.data.model.UiState
import com.example.ui.components.EmptyStateLuxuryCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryGlassCard
import com.example.ui.components.PrimeFormatters
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.IvoryText
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.WarmSilver

@Composable
fun MySubscriptionScreen(
    subscriptionsState: UiState<List<Subscription>>,
    mandatesState: UiState<List<PaymentMandate>>,
    isBusy: Boolean,
    onCancelSubscription: (String, String) -> Unit,
    onNavigateToPlans: () -> Unit,
    onNavigateToMandates: () -> Unit
) {
    var confirmCancelSub by remember { mutableStateOf<Subscription?>(null) }
    val mandates = (mandatesState as? UiState.Success)?.data.orEmpty()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "My Membership",
                subtitle = "Active subscription lifecycle, renewal dates & cancellation"
            )
        }

        when (subscriptionsState) {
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
            is UiState.Error -> item { ErrorStateCard(subscriptionsState.message) }
            is UiState.Success -> {
                val subs = subscriptionsState.data
                if (subs.isEmpty()) {
                    item {
                        EmptyStateLuxuryCard(
                            icon = Icons.Default.CardMembership,
                            title = "No Membership Yet",
                            subtitle = "Choose a Silver, Gold, or Black tier to unlock PRIME CLUB privileges.",
                            actionText = "Browse Membership Plans",
                            onAction = onNavigateToPlans
                        )
                    }
                } else {
                    items(subs, key = { it.id }) { sub ->
                        val linkedMandate = mandates.firstOrNull {
                            it.id == sub.mandateId || it.subscriptionId == sub.id
                        }
                        LuxuryGlassCard(highlighted = sub.status == "ACTIVE") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "PRIME ${sub.planCode}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = PrimeGold
                                    )
                                    Text(
                                        text = sub.planName,
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = IvoryText
                                    )
                                }
                                StatusBadge(status = sub.status)
                            }

                            Spacer(modifier = Modifier.height(12.dp))
                            DetailLine("Billing Rate", "${PrimeFormatters.formatInr(sub.amountInr)} / ${sub.billingCycle.lowercase()}")
                            DetailLine(
                                "Auto-Renew",
                                if (sub.autoRenew) "Enabled (UPI AutoPay Mandate)" else "One-Time UPI QR (Manual Renewal)"
                            )
                            DetailLine("Started On", PrimeFormatters.formatDate(sub.startDate ?: sub.createdAt))
                            DetailLine("Next Renewal / Expiry", PrimeFormatters.formatDate(sub.nextBillingDate ?: sub.currentPeriodEnd))
                            if (linkedMandate != null) {
                                DetailLine("Linked UPI Mandate", "${linkedMandate.upiId} (${linkedMandate.status})")
                            }
                            if (sub.razorpaySubscriptionId.isNotBlank()) {
                                DetailLine("Gateway Ref", sub.razorpaySubscriptionId)
                            }

                            Spacer(modifier = Modifier.height(16.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                GoldPrimaryButton(
                                    text = "Upgrade / Switch",
                                    onClick = onNavigateToPlans,
                                    icon = Icons.Default.Upgrade,
                                    modifier = Modifier.weight(1f)
                                )
                                GoldOutlinedButton(
                                    text = if (sub.autoRenew) "AutoPay" else "Enable AutoPay",
                                    onClick = onNavigateToMandates,
                                    icon = Icons.Default.AccountBalanceWallet,
                                    modifier = Modifier.weight(0.95f)
                                )
                            }

                            if (sub.status in listOf("ACTIVE", "PENDING", "PAUSED", "AUTHENTICATED")) {
                                Spacer(modifier = Modifier.height(10.dp))
                                GoldOutlinedButton(
                                    text = "Cancel Membership & Revoke Mandate",
                                    tint = CrimsonAlert,
                                    icon = Icons.Default.Cancel,
                                    enabled = !isBusy,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("cancel_subscription_${sub.id}"),
                                    onClick = { confirmCancelSub = sub }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    val subToCancel = confirmCancelSub
    if (subToCancel != null) {
        AlertDialog(
            onDismissRequest = { confirmCancelSub = null },
            containerColor = ObsidianElevated,
            titleContentColor = ChampagneGold,
            textContentColor = IvoryText,
            title = { Text("Cancel ${subToCancel.planName}?") },
            text = {
                Text(
                    "Cancelling stops automatic renewals and revokes the linked UPI AutoPay mandate immediately."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmCancelSub = null
                        onCancelSubscription(subToCancel.id, subToCancel.mandateId)
                    }
                ) {
                    Text("Confirm Cancellation", color = CrimsonAlert)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancelSub = null }) {
                    Text("Keep Membership", color = PrimeGold)
                }
            }
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String) {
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
