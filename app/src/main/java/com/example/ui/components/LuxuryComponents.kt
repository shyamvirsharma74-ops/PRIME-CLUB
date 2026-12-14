package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.remote.PaymentGatewayConfig
import com.example.ui.theme.AmberPending
import com.example.ui.theme.AntiqueGold
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.EmeraldVerified
import com.example.ui.theme.GoldMetallicBrush
import com.example.ui.theme.GoldWash
import com.example.ui.theme.IvoryText
import com.example.ui.theme.MutedBronze
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianGlass
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.ObsidianSurface
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.SlateInfo
import com.example.ui.theme.WarmSilver
import com.google.firebase.Timestamp
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Locale

object PrimeFormatters {
    private val inrFormat = NumberFormat.getCurrencyInstance(Locale("en", "IN")).apply {
        maximumFractionDigits = 0
    }
    private val dateFormat = SimpleDateFormat("dd MMM yyyy", Locale.getDefault())
    private val dateTimeFormat = SimpleDateFormat("dd MMM yyyy, hh:mm a", Locale.getDefault())

    fun formatInr(amount: Long): String = inrFormat.format(amount)

    fun formatDate(ts: Timestamp?): String =
        if (ts == null) "Pending" else dateFormat.format(ts.toDate())

    fun formatDateTime(ts: Timestamp?): String =
        if (ts == null) "Pending" else dateTimeFormat.format(ts.toDate())
}

@Composable
fun PrimeClubWordmark(modifier: Modifier = Modifier, compact: Boolean = false) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_privilege_crest),
            contentDescription = "Prime Club Crest",
            modifier = Modifier
                .size(if (compact) 30.dp else 40.dp)
                .clip(CircleShape)
                .border(1.dp, PrimeGold.copy(alpha = 0.65f), CircleShape),
            contentScale = ContentScale.Crop
        )
        Column {
            Text(
                text = "PRIME CLUB",
                style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineLarge,
                color = ChampagneGold,
                fontWeight = FontWeight.Bold,
                letterSpacing = 2.sp
            )
            if (!compact) {
                Text(
                    text = "EXPERIENCE THE PRIVILEGE.",
                    style = MaterialTheme.typography.labelSmall,
                    color = WarmSilver,
                    letterSpacing = 1.6.sp
                )
            }
        }
    }
}

@Composable
fun LuxuryGlassCard(
    modifier: Modifier = Modifier,
    highlighted: Boolean = false,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val borderBrush = if (highlighted) {
        GoldMetallicBrush
    } else {
        Brush.linearGradient(listOf(ObsidianStroke, PrimeGold.copy(alpha = 0.25f), ObsidianStroke))
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(
                width = if (highlighted) 1.4.dp else 1.dp,
                brush = borderBrush,
                shape = RoundedCornerShape(20.dp)
            ),
        shape = RoundedCornerShape(20.dp),
        color = ObsidianGlass,
        tonalElevation = 4.dp
    ) {
        Column(
            modifier = Modifier
                .background(
                    Brush.verticalGradient(
                        listOf(
                            ObsidianElevated.copy(alpha = 0.92f),
                            ObsidianSurface.copy(alpha = 0.96f)
                        )
                    )
                )
                .padding(contentPadding),
            content = content
        )
    }
}

@Composable
fun GoldPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    isLoading: Boolean = false,
    icon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled && !isLoading,
        modifier = modifier.heightIn(min = 50.dp),
        shape = RoundedCornerShape(14.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = PrimeGold,
            contentColor = ObsidianVoid,
            disabledContainerColor = ObsidianElevated,
            disabledContentColor = MutedBronze
        ),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp)
    ) {
        if (isLoading) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = ObsidianVoid,
                strokeWidth = 2.dp
            )
            Spacer(modifier = Modifier.width(10.dp))
        } else if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun GoldOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color = ChampagneGold,
    icon: ImageVector? = null
) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 48.dp),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, tint.copy(alpha = if (enabled) 0.7f else 0.25f)),
        colors = ButtonDefaults.outlinedButtonColors(
            contentColor = tint,
            disabledContentColor = MutedBronze
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp)
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun StatusBadge(status: String, modifier: Modifier = Modifier) {
    val normalized = status.uppercase()
    val (bg, fg) = when (normalized) {
        "ACTIVE", "CAPTURED", "PAID", "LIVE", "RESOLVED" -> EmeraldVerified.copy(alpha = 0.16f) to EmeraldVerified
        "PENDING", "PENDING_AUTH", "CREATED", "AUTHENTICATED", "TEST_SANDBOX", "IN_REVIEW",
        "QR_GENERATED", "VERIFICATION_PENDING", "RETRYING" ->
            AmberPending.copy(alpha = 0.16f) to AmberPending
        "PAUSED", "NEW" -> SlateInfo.copy(alpha = 0.16f) to SlateInfo
        "CANCELLED", "REVOKED", "EXPIRED", "FAILED", "PAST_DUE", "REFUNDED" ->
            CrimsonAlert.copy(alpha = 0.16f) to CrimsonAlert
        else -> GoldWash to ChampagneGold
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(999.dp),
        color = bg,
        border = BorderStroke(1.dp, fg.copy(alpha = 0.45f))
    ) {
        Text(
            text = normalized.replace("_", " "),
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun PrimeDigitalMemberCard(
    memberName: String,
    memberCode: String,
    tier: String,
    status: String,
    renewalDateText: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(210.dp)
            .border(1.4.dp, GoldMetallicBrush, RoundedCornerShape(24.dp)),
        shape = RoundedCornerShape(24.dp),
        color = ObsidianVoid
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Image(
                painter = painterResource(id = R.drawable.img_card_obsidian_gold),
                contentDescription = "Obsidian gold membership card backdrop",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.horizontalGradient(
                            listOf(
                                ObsidianVoid.copy(alpha = 0.88f),
                                ObsidianVoid.copy(alpha = 0.55f),
                                ObsidianVoid.copy(alpha = 0.72f)
                            )
                        )
                    )
            )
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(22.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Top
                ) {
                    Column {
                        Text(
                            text = "PRIME CLUB",
                            style = MaterialTheme.typography.titleMedium,
                            color = ChampagneGold,
                            letterSpacing = 2.5.sp
                        )
                        Text(
                            text = if (tier == "NONE") "GUEST PASS" else "PRIME $tier",
                            style = MaterialTheme.typography.headlineLarge,
                            color = IvoryText
                        )
                    }
                    StatusBadge(status = status)
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.Bottom
                ) {
                    Column {
                        Text(
                            text = memberName.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = IvoryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = memberCode.ifBlank { "PC-MEMBER" },
                            style = MaterialTheme.typography.labelSmall,
                            color = PrimeGold,
                            letterSpacing = 1.5.sp
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = "VALID THRU / RENEWAL",
                            style = MaterialTheme.typography.labelSmall,
                            color = WarmSilver
                        )
                        Text(
                            text = renewalDateText,
                            style = MaterialTheme.typography.labelLarge,
                            color = ChampagneGold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SandboxModeBanner(modifier: Modifier = Modifier) {
    val isLive = PaymentGatewayConfig.isLiveBackendConfigured()
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (isLive) EmeraldVerified.copy(alpha = 0.45f) else AmberPending.copy(alpha = 0.45f),
                RoundedCornerShape(14.dp)
            ),
        shape = RoundedCornerShape(14.dp),
        color = if (isLive) EmeraldVerified.copy(alpha = 0.10f) else AmberPending.copy(alpha = 0.10f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = if (isLive) Icons.Default.VerifiedUser else Icons.Default.Info,
                contentDescription = if (isLive) "Live payment mode" else "Test sandbox mode",
                tint = if (isLive) EmeraldVerified else AmberPending,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isLive) "LIVE RAZORPAY UPI AUTOPAY ACTIVE" else "TEST SANDBOX MODE — PRE-DEPLOYMENT",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isLive) EmeraldVerified else AmberPending
                )
                Text(
                    text = if (isLive) {
                        "Verified Cloud Functions signature & webhook activation enabled."
                    } else {
                        "Paid memberships never auto-activate without verified backend/admin payment confirmation."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = WarmSilver
                )
            }
        }
    }
}

@Composable
fun EmptyStateLuxuryCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionText: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    LuxuryGlassCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .clip(CircleShape)
                    .background(GoldWash)
                    .border(1.dp, PrimeGold.copy(alpha = 0.45f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = title,
                    tint = ChampagneGold,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = IvoryText
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = WarmSilver
            )
            if (actionText != null && onAction != null) {
                Spacer(modifier = Modifier.height(4.dp))
                GoldOutlinedButton(text = actionText, onClick = onAction)
            }
        }
    }
}

@Composable
fun ErrorStateCard(message: String, modifier: Modifier = Modifier) {
    LuxuryGlassCard(modifier = modifier) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Default.ErrorOutline,
                contentDescription = "Error",
                tint = CrimsonAlert,
                modifier = Modifier.size(24.dp)
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = IvoryText
            )
        }
    }
}

@Composable
fun SectionHeader(title: String, subtitle: String? = null, modifier: Modifier = Modifier) {
    Column(modifier = modifier.fillMaxWidth()) {
        Text(
            text = title,
            style = MaterialTheme.typography.headlineMedium,
            color = ChampagneGold
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = WarmSilver
            )
        }
    }
}

@Composable
fun PrivilegeBulletRow(text: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = Icons.Default.CheckCircle,
            contentDescription = null,
            tint = PrimeGold,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = IvoryText
        )
    }
}
