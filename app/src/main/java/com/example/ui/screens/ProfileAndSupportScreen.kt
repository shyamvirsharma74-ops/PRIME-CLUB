package com.example.ui.screens

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import coil.compose.AsyncImage
import com.example.R
import com.example.data.model.PlatformSetting
import com.example.data.model.UiState
import com.example.data.model.UserProfile
import com.example.data.repository.signOutUser
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryGlassCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadge
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.CrimsonAlert
import com.example.ui.theme.IvoryText
import com.example.ui.theme.ObsidianElevated
import com.example.ui.theme.ObsidianStroke
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.WarmSilver

@Composable
fun ProfileAndSupportScreen(
    profileState: UiState<UserProfile?>,
    settingsState: UiState<PlatformSetting>,
    isBusy: Boolean,
    isAdmin: Boolean,
    onSaveProfile: (String, String, String) -> Unit,
    onSubmitInquiry: (String, String, String, String, () -> Unit) -> Unit,
    onNavigateToAdmin: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val profile = (profileState as? UiState.Success)?.data
    val settings = (settingsState as? UiState.Success)?.data ?: PlatformSetting()

    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("") }

    LaunchedEffect(profile?.userId, profile?.fullName, profile?.phone, profile?.city) {
        if (profile != null) {
            fullName = profile.fullName
            phone = profile.phone
            city = profile.city
        }
    }

    var showContactDialog by remember { mutableStateOf(false) }
    var infoModalTitle by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Profile & Concierge",
                subtitle = "Account details, support desk & legal governance"
            )
        }

        item {
            LuxuryGlassCard(highlighted = true) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    AsyncImage(
                        model = profile?.photoUrl?.takeIf { it.isNotBlank() } ?: R.drawable.img_privilege_crest,
                        placeholder = painterResource(id = R.drawable.img_privilege_crest),
                        error = painterResource(id = R.drawable.img_privilege_crest),
                        contentDescription = "Member avatar",
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .border(1.5.dp, PrimeGold, CircleShape),
                        contentScale = ContentScale.Crop
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile?.fullName?.ifBlank { "Prime Member" } ?: "Prime Member",
                            style = MaterialTheme.typography.titleLarge,
                            color = IvoryText
                        )
                        Text(
                            text = profile?.email ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = WarmSilver
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatusBadge(profile?.membershipTier ?: "NONE")
                            if (isAdmin) StatusBadge("ADMIN")
                        }
                    }
                }
            }
        }

        if (isAdmin) {
            item {
                GoldPrimaryButton(
                    text = "Open Admin Dashboard",
                    onClick = onNavigateToAdmin,
                    icon = Icons.Default.AdminPanelSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("profile_admin_button")
                )
            }
        }

        item {
            LuxuryGlassCard {
                Text(
                    text = "Personal Details",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold
                )
                Spacer(modifier = Modifier.height(12.dp))
                LuxuryInputField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = "Full Name",
                    modifier = Modifier.testTag("profile_name_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                LuxuryInputField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = "Phone Number (+91 ...)",
                    modifier = Modifier.testTag("profile_phone_input")
                )
                Spacer(modifier = Modifier.height(10.dp))
                LuxuryInputField(
                    value = city,
                    onValueChange = { city = it },
                    label = "Home City",
                    modifier = Modifier.testTag("profile_city_input")
                )
                Spacer(modifier = Modifier.height(14.dp))
                GoldPrimaryButton(
                    text = "Save Profile",
                    isLoading = isBusy,
                    icon = Icons.Default.Save,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("save_profile_button"),
                    onClick = { onSaveProfile(fullName, phone, city) }
                )
            }
        }

        item {
            LuxuryGlassCard {
                Text(
                    text = "Concierge & Governance",
                    style = MaterialTheme.typography.titleMedium,
                    color = ChampagneGold
                )
                Spacer(modifier = Modifier.height(12.dp))
                GoldOutlinedButton(
                    text = "Contact Concierge Desk",
                    icon = Icons.Default.SupportAgent,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("contact_concierge_button"),
                    onClick = { showContactDialog = true }
                )
                Spacer(modifier = Modifier.height(8.dp))
                GoldOutlinedButton(
                    text = "About PRIME CLUB",
                    icon = Icons.Default.Info,
                    modifier = Modifier.fillMaxWidth(),
                    onClick = { infoModalTitle = "About PRIME CLUB" }
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    GoldOutlinedButton(
                        text = "Terms",
                        icon = Icons.Default.Policy,
                        modifier = Modifier.weight(1f),
                        onClick = { infoModalTitle = "Terms & Conditions" }
                    )
                    GoldOutlinedButton(
                        text = "Privacy",
                        icon = Icons.Default.Policy,
                        modifier = Modifier.weight(1f),
                        onClick = { infoModalTitle = "Privacy Policy" }
                    )
                }
            }
        }

        item {
            GoldOutlinedButton(
                text = "Sign Out",
                tint = CrimsonAlert,
                icon = Icons.AutoMirrored.Filled.Logout,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sign_out_button"),
                onClick = {
                    signOutUser(credentialManager = credentialManager, scope = scope)
                }
            )
            Spacer(modifier = Modifier.height(16.dp))
        }
    }

    if (showContactDialog) {
        var subject by remember { mutableStateOf("") }
        var message by remember { mutableStateOf("") }
        var formError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { showContactDialog = false },
            containerColor = ObsidianElevated,
            titleContentColor = ChampagneGold,
            textContentColor = IvoryText,
            title = { Text("Concierge Inquiry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        "Direct desk: ${settings.supportEmail} • ${settings.conciergePhone}",
                        style = MaterialTheme.typography.bodySmall,
                        color = WarmSilver
                    )
                    LuxuryInputField(
                        value = subject,
                        onValueChange = {
                            subject = it
                            formError = null
                        },
                        label = "Subject"
                    )
                    LuxuryInputField(
                        value = message,
                        onValueChange = {
                            message = it
                            formError = null
                        },
                        label = "Message",
                        singleLine = false
                    )
                    if (formError != null) {
                        Text(formError!!, color = CrimsonAlert, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        if (subject.trim().length < 2 || message.trim().length < 5) {
                            formError = "Please enter a subject and detailed message."
                        } else {
                            onSubmitInquiry(
                                profile?.fullName ?: "Prime Member",
                                profile?.email ?: settings.supportEmail,
                                subject,
                                message
                            ) {
                                showContactDialog = false
                            }
                        }
                    }
                ) {
                    Text("Send Inquiry", color = PrimeGold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showContactDialog = false }) {
                    Text("Cancel", color = WarmSilver)
                }
            }
        )
    }

    if (infoModalTitle != null) {
        AlertDialog(
            onDismissRequest = { infoModalTitle = null },
            containerColor = ObsidianElevated,
            titleContentColor = ChampagneGold,
            textContentColor = IvoryText,
            title = { Text(infoModalTitle!!) },
            text = {
                Text(
                    when (infoModalTitle) {
                        "About PRIME CLUB" ->
                            "${settings.brandName} — ${settings.tagline}\n\nAn international luxury membership platform uniting private lounge access, bespoke concierge privileges, and seamless recurring UPI AutoPay billing across web and Android."
                        "Terms & Conditions" ->
                            "Memberships renew automatically on the configured Monthly or Yearly billing cycle unless cancelled or revoked prior to the renewal date. Paid tiers are activated strictly after verified payment gateway confirmation."
                        else ->
                            "Customer PII, UPI handles, subscriptions, and tax invoices are isolated per authenticated user ID via zero-trust Firestore security rules. Gateway secrets remain server-side on Firebase Cloud Functions."
                    },
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { infoModalTitle = null }) {
                    Text("Close", color = PrimeGold)
                }
            }
        )
    }
}

@Composable
fun LuxuryInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        minLines = if (singleLine) 1 else 3,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = PrimeGold,
            unfocusedBorderColor = ObsidianStroke,
            focusedLabelColor = ChampagneGold,
            unfocusedLabelColor = WarmSilver,
            focusedTextColor = IvoryText,
            unfocusedTextColor = IvoryText
        ),
        modifier = modifier.fillMaxWidth()
    )
}
