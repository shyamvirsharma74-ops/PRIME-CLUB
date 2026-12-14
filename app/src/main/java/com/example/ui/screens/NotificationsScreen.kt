package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.example.data.model.NotificationItem
import com.example.data.model.UiState
import com.example.ui.components.EmptyStateLuxuryCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.LuxuryGlassCard
import com.example.ui.components.PrimeFormatters
import com.example.ui.components.SectionHeader
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.IvoryText
import com.example.ui.theme.PrimeGold
import com.example.ui.theme.WarmSilver

@Composable
fun NotificationsScreen(
    notificationsState: UiState<List<NotificationItem>>,
    onMarkRead: (String) -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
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
                    title = "Notifications",
                    subtitle = "Mandate alerts, billing receipts & concierge updates"
                )
            }
        }

        when (notificationsState) {
            is UiState.Loading -> item {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = PrimeGold)
                }
            }
            is UiState.Error -> item { ErrorStateCard(notificationsState.message) }
            is UiState.Success -> {
                val itemsList = notificationsState.data
                if (itemsList.isEmpty()) {
                    item {
                        EmptyStateLuxuryCard(
                            icon = Icons.Default.NotificationsNone,
                            title = "All Caught Up",
                            subtitle = "Payment confirmations, mandate updates, and concierge dispatches will appear here."
                        )
                    }
                } else {
                    items(itemsList, key = { it.id }) { item ->
                        LuxuryGlassCard(
                            highlighted = !item.read,
                            modifier = Modifier.clickable {
                                if (!item.read) onMarkRead(item.id)
                            }
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = item.category,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = PrimeGold
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = PrimeFormatters.formatDateTime(item.createdAt),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = WarmSilver
                                    )
                                    if (!item.read) {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(PrimeGold)
                                        )
                                    }
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = item.title,
                                style = MaterialTheme.typography.titleMedium,
                                color = IvoryText
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = item.body,
                                style = MaterialTheme.typography.bodyMedium,
                                color = WarmSilver
                            )
                        }
                    }
                }
            }
        }
    }
}
