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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.Diamond
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.NotificationItem
import com.example.data.model.PaymentMandate
import com.example.data.model.PaymentRecord
import com.example.data.model.PlatformSetting
import com.example.data.model.Subscription
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryGlassCard
import com.example.ui.components.PrimeClubWordmark
import com.example.ui.components.PrimeDigitalMemberCard
import com.example.ui.components.PrimeFormatters
import com.example.ui.components.PrivilegeBulletRow
import com.example.ui.components.SandboxModeBanner
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.IvoryText
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.WarmSilver

@Composable
fun HomeDashboardScreen(
    profileState: UiState<UserProfile?>,
    subscriptionsState: UiState<List<Subscription>>,
    mandatesState: UiState<List<PaymentMandate>>,
    paymentsState: UiState<List<PaymentRecord>>,
    notificationsState: UiState<List<NotificationItem>>,
    settingsState: UiState<PlatformSetting>,
    isAdmin: Boolean,
    onNavigateToPlans: () -> Unit,
    onNavigateToSubscription: () -> Unit,
    onNavigateToMandates: () -> Unit,
    onNavigateToPayments: () -> Unit,
    onNavigateToNotifications: () -> Unit,
    onNavigateToAdmin: () -> Unit
) {
    val profile = (profileState as? UiState.Success)?.data
    val subscriptions = (subscriptionsState as? UiState.Success)?.data.orEmpty()
    val mandates = (mandatesState as? UiState.Success)?.data.orEmpty()
    val payments = (paymentsState as? UiState.Success)?.data.orEmpty()
    val notifications = (notificationsState as? UiState.Success)?.data.orEmpty()
    val settings = (settingsState as? UiState.Success)?.data ?: PlatformSetting()

    val primarySub = subscriptions.firstOrNull { it.status == "ACTIVE" }
        ?: subscriptions.firstOrNull { it.status == "PENDING" }
        ?: subscriptions.firstOrNull()
    val activeMandate = mandates.firstOrNull { it.status == "ACTIVE" || it.status == "PENDING_AUTH" }
    val unreadCount = notifications.count { !it.read }

    val displayName = profile?.fullName?.ifBlank { "Prime Guest" } ?: "Prime Guest"
    val memberCode = profile?.memberCode?.ifBlank { "PC-MEMBER" } ?: "PC-MEMBER"
    val tier = primarySub?.planCode ?: profile?.membershipTier ?: "NONE"
    val status = primarySub?.status ?: profile?.membershipStatus ?: "INACTIVE"
    val renewalText = PrimeFormatters.formatDate(primarySub?.nextBillingDate ?: primarySub?.currentPeriodEnd)

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PrimeClubWordmark(compact = true)
                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (isAdmin) {
                        IconButton(
                            onClick = onNavigateToAdmin,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("open_admin_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.AdminPanelSettings,
                                contentDescription = "Open Admin Console",
                                tint = ChampagneGold
                            )
                        }
                    }
                    IconButton(
                        onClick = onNavigateToNotifications,
                        modifier = Modifier
                            .size(48.dp)
                            .testTag("open_notifications_button")
                    ) {
                        BadgedBox(
                            badge = {
                                if (unreadCount > 0) {
                                    Badge(containerColor = PrimeGold) {
                                        Text("$unreadCount")
                                    }
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Default.Notifications,
                                contentDescription = "Notifications",
                                tint = IvoryText
                            )
                        }
                    }
                }
            }
        }

        item {
            Column {
                Text(
                    text = "Welcome back, $displayName",
                    style = MaterialTheme.typography.headlineMedium,
                    color = IvoryText
                )
                Text(
                    text = settings.tagline,
                    style = MaterialTheme.typography.labelSmall,
                    color = PrimeGold
                )
            }
        }

        item {
            PrimeDigitalMemberCard(
                memberName = displayName,
                memberCode = memberCode,
                tier = tier,
                status = status,
                renewalDateText = renewalText
            )
        }

        item {
            SandboxModeBanner()
        }

        if (isAdmin) {
            item {
                LuxuryGlassCard(highlighted = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ADMIN CONSOLE READY",
                                style = MaterialTheme.typography.labelSmall,
                                color = PrimeGold
                            )
                            Text(
                                text = "Manage plans, approve test mandates, revenue & refunds",
                                style = MaterialTheme.typography.bodyMedium,
                                color = IvoryText
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        GoldOutlinedButton(
                            text = "Admin",
                            onClick = onNavigateToAdmin,
                            icon = Icons.Default.AdminPanelSettings
                        )
                    }
                }
            }
        }

        // Quick Metrics Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MetricTile(
                    label = "AUTOPAY MANDATE",
                    value = activeMandate?.status?.replace("_", " ") ?: "NOT LINKED",
                    sub = activeMandate?.upiId ?: "Setup via Plans",
                    modifier = Modifier.weight(1f),
                    onClick = onNavigateToMandates
                )
                MetricTile(
                    label = "TOTAL PAYMENTS",
                    value = "${payments.count { it.status == "CAPTURED" }}",
                    sub = PrimeFormatters.formatInr(payments.filter { it.status == "CAPTURED" }.sumOf { it.amountInr }),
                    modifier = Modifier.weight(1f),
                    onClick = onNavigateToPayments
                )
            }
        }

        // Active Membership CTA or Upgrade Banner
        item {
            LuxuryGlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = primarySub?.planName ?: "No Active Tier Selected",
                            style = MaterialTheme.typography.titleLarge,
                            color = ChampagneGold
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (primarySub != null) {
                                "${PrimeFormatters.formatInr(primarySub.amountInr)} / ${primarySub.billingCycle.lowercase()}"
                            } else {
                                "Explore Silver, Gold & Black memberships with UPI AutoPay"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = WarmSilver
                        )
                    }
                    if (primarySub != null) {
                        StatusBadge(status = primarySub.status)
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    GoldPrimaryButton(
                        text = if (primarySub == null) "Explore Plans" else "Manage Plan",
                        onClick = if (primarySub == null) onNavigateToPlans else onNavigateToSubscription,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("home_primary_cta"),
                        icon = Icons.Default.Diamond
                    )
                    GoldOutlinedButton(
                        text = "UPI AutoPay",
                        onClick = onNavigateToMandates,
                        modifier = Modifier.weight(1f),
                        icon = Icons.Default.AccountBalanceWallet
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "Privilege Concierge",
                subtitle = "Direct access to every membership capability"
            )
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                QuickActionRow(
                    icon = Icons.Default.CardMembership,
                    title = "Membership Plans",
                    subtitle = "Compare monthly & yearly Silver, Gold, Black tiers",
                    onClick = onNavigateToPlans
                )
                QuickActionRow(
                    icon = Icons.Default.AccountBalanceWallet,
                    title = "UPI AutoPay Mandates",
                    subtitle = "Google Pay, PhonePe & Paytm recurring debit control",
                    onClick = onNavigateToMandates
                )
                QuickActionRow(
                    icon = Icons.Default.ReceiptLong,
                    title = "Payments & GST Invoices",
                    subtitle = "Verified transaction history and tax receipts",
                    onClick = onNavigateToPayments
                )
            }
        }

        item {
            LuxuryGlassCard {
                Text(
                    text = "Signature Club Privileges",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold
                )
                Spacer(modifier = Modifier.height(10.dp))
                PrivilegeBulletRow("International airport lounge access & priority tarmac transfer")
                Spacer(modifier = Modifier.height(6.dp))
                PrivilegeBulletRow("24/7 private concierge desk at ${settings.conciergePhone}")
                Spacer(modifier = Modifier.height(6.dp))
                PrivilegeBulletRow("Transparent UPI AutoPay with instant pause or revocation")
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    sub: String,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .heightIn(min = 96.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(18.dp),
        color = ObsidianElevated,
        border = BorderStroke(1.dp, ObsidianStroke)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(text = label, style = MaterialTheme.typography.labelSmall, color = WarmSilver)
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                color = ChampagneGold,
                fontWeight = FontWeight.Bold
            )
            Text(text = sub, style = MaterialTheme.typography.bodySmall, color = IvoryText)
        }
    }
}

@Composable
private fun QuickActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 68.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = ObsidianElevated,
        border = BorderStroke(1.dp, ObsidianStroke)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = title,
                tint = PrimeGold,
                modifier = Modifier.size(24.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(text = title, style = MaterialTheme.typography.titleSmall, color = IvoryText)
                Text(text = subtitle, style = MaterialTheme.typography.bodySmall, color = WarmSilver)
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = PrimeGold,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
