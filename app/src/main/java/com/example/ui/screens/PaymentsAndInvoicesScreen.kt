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
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.Invoice
import com.example.data.model.PaymentOrder
import com.example.data.model.PaymentRecord
import com.example.data.model.UiState
import com.example.data.remote.PaymentGatewayConfig
import com.example.ui.components.EmptyStateLuxuryCard
import com.example.ui.components.ErrorStateCard
import com.example.ui.components.GoldOutlinedButton
import com.example.ui.components.GoldPrimaryButton
import com.example.ui.components.LuxuryGlassCard
import com.example.ui.components.PrimeFormatters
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

@Composable
fun PaymentsAndInvoicesScreen(
    paymentsState: UiState<List<PaymentRecord>>,
    paymentOrdersState: UiState<List<PaymentOrder>>,
    invoicesState: UiState<List<Invoice>>,
    isBusy: Boolean,
    onVerifyOrSubmitQrOrder: (PaymentOrder, String) -> Unit
) {
    val context = LocalContext.current
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Payments, 1 = QR Orders, 2 = Receipts & Invoices
    var selectedInvoice by remember { mutableStateOf<Invoice?>(null) }
    var activeQrOrder by remember { mutableStateOf<PaymentOrder?>(null) }
    var utrInput by remember { mutableStateOf("") }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            SectionHeader(
                title = "Payments & Receipts",
                subtitle = "Verified UPI QR orders, AutoPay transactions & digital GST receipts"
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LedgerTabChip(
                    label = "Payments",
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_payments")
                )
                LedgerTabChip(
                    label = "QR Orders",
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_qr_orders")
                )
                LedgerTabChip(
                    label = "Receipts",
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    modifier = Modifier
                        .weight(1f)
                        .testTag("tab_invoices")
                )
            }
        }

        when (selectedTab) {
            0 -> {
                when (paymentsState) {
                    is UiState.Loading -> item {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = PrimeGold)
                        }
                    }
                    is UiState.Error -> item { ErrorStateCard(paymentsState.message) }
                    is UiState.Success -> {
                        if (paymentsState.data.isEmpty()) {
                            item {
                                EmptyStateLuxuryCard(
                                    icon = Icons.Default.ReceiptLong,
                                    title = "No Verified Payments Yet",
                                    subtitle = "Completed UPI QR orders and AutoPay debits appear here once verified."
                                )
                            }
                        } else {
                            items(paymentsState.data, key = { it.id }) { pay ->
                                LuxuryGlassCard {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = pay.planName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = IvoryText
                                            )
                                            Text(
                                                text = PrimeFormatters.formatDateTime(pay.paidAt ?: pay.createdAt),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = WarmSilver
                                            )
                                        }
                                        StatusBadge(status = pay.status)
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${pay.paymentMethod.replace("_", " ")} ${if (pay.upiApp.isNotBlank()) "• ${pay.upiApp}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = WarmSilver
                                        )
                                        Text(
                                            text = PrimeFormatters.formatInr(pay.amountInr),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = ChampagneGold,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (pay.razorpayPaymentId.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Ref: ${pay.razorpayPaymentId}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = WarmSilver
                                        )
                                    }
                                    if (pay.failureReason.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Note: ${pay.failureReason}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CrimsonAlert
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            1 -> {
                when (paymentOrdersState) {
                    is UiState.Loading -> item {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = PrimeGold)
                        }
                    }
                    is UiState.Error -> item { ErrorStateCard(paymentOrdersState.message) }
                    is UiState.Success -> {
                        if (paymentOrdersState.data.isEmpty()) {
                            item {
                                EmptyStateLuxuryCard(
                                    icon = Icons.Default.QrCode2,
                                    title = "No UPI QR Orders",
                                    subtitle = "Select a membership plan and choose Pay via UPI QR to generate a unique dynamic order QR."
                                )
                            }
                        } else {
                            items(paymentOrdersState.data, key = { it.id }) { order ->
                                LuxuryGlassCard(highlighted = order.status == "QR_GENERATED") {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = order.orderRef.ifBlank { order.id },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PrimeGold
                                            )
                                            Text(
                                                text = "${order.planName} (${order.billingCycle})",
                                                style = MaterialTheme.typography.titleMedium,
                                                color = IvoryText
                                            )
                                            Text(
                                                text = "Merchant VPA: ${order.merchantUpiId}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = WarmSilver
                                            )
                                        }
                                        StatusBadge(status = order.status)
                                    }
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = if (order.utrReference.isNotBlank()) "UTR: ${order.utrReference}" else "One-Time UPI QR",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (order.utrReference.isNotBlank()) EmeraldVerified else WarmSilver
                                        )
                                        Text(
                                            text = PrimeFormatters.formatInr(order.amountInr),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = ChampagneGold,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                    if (order.status in listOf("QR_GENERATED", "VERIFICATION_PENDING")) {
                                        Spacer(modifier = Modifier.height(10.dp))
                                        GoldOutlinedButton(
                                            text = if (order.status == "QR_GENERATED") "Open QR & Verify Payment" else "View Submitted QR Order",
                                            icon = Icons.Default.QrCode2,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("open_qr_order_${order.id}"),
                                            onClick = {
                                                utrInput = order.utrReference
                                                activeQrOrder = order
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            else -> {
                when (invoicesState) {
                    is UiState.Loading -> item {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator(color = PrimeGold)
                        }
                    }
                    is UiState.Error -> item { ErrorStateCard(invoicesState.message) }
                    is UiState.Success -> {
                        if (invoicesState.data.isEmpty()) {
                            item {
                                EmptyStateLuxuryCard(
                                    icon = Icons.Default.ReceiptLong,
                                    title = "No Digital Receipts Yet",
                                    subtitle = "Verified digital receipts & GST invoices are generated after confirmed payment."
                                )
                            }
                        } else {
                            items(invoicesState.data, key = { it.id }) { inv ->
                                LuxuryGlassCard(
                                    modifier = Modifier
                                        .clickable { selectedInvoice = inv }
                                        .testTag("invoice_card_${inv.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = inv.invoiceNumber,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = PrimeGold
                                            )
                                            Text(
                                                text = inv.planName,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = IvoryText
                                            )
                                            Text(
                                                text = "${inv.paymentMethod.replace("_", " ")} • ${PrimeFormatters.formatDate(inv.issuedAt ?: inv.createdAt)}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = WarmSilver
                                            )
                                        }
                                        Column(horizontalAlignment = Alignment.End) {
                                            StatusBadge(status = inv.status)
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = PrimeFormatters.formatInr(inv.totalInr),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = ChampagneGold,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val orderDialog = activeQrOrder
    if (orderDialog != null) {
        val isLive = PaymentGatewayConfig.isLiveBackendConfigured()
        AlertDialog(
            onDismissRequest = { activeQrOrder = null },
            containerColor = ObsidianElevated,
            titleContentColor = ChampagneGold,
            textContentColor = IvoryText,
            title = { Text("Order ${orderDialog.orderRef.ifBlank { orderDialog.id }}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    UpiQrCodeCard(
                        upiUri = orderDialog.upiUri,
                        orderRef = orderDialog.orderRef.ifBlank { orderDialog.id },
                        merchantUpiId = orderDialog.merchantUpiId,
                        amountInr = orderDialog.amountInr,
                        planName = orderDialog.planName
                    )
                    Text(
                        text = "One-time UPI QR pays this order only and does not enable AutoPay.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AmberPending
                    )
                    if (orderDialog.upiUri.isNotBlank()) {
                        GoldOutlinedButton(
                            text = "Open in UPI App",
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                runCatching {
                                    context.startActivity(
                                        Intent(Intent.ACTION_VIEW, Uri.parse(orderDialog.upiUri))
                                    )
                                }
                            }
                        )
                    }
                    if (!isLive && orderDialog.status == "QR_GENERATED") {
                        OutlinedTextField(
                            value = utrInput,
                            onValueChange = { utrInput = it.uppercase().take(24) },
                            label = { Text("12-Digit UPI UTR / Reference") },
                            singleLine = true,
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = PrimeGold,
                                unfocusedBorderColor = ObsidianStroke,
                                focusedLabelColor = ChampagneGold,
                                unfocusedLabelColor = WarmSilver,
                                focusedTextColor = IvoryText,
                                unfocusedTextColor = IvoryText
                            ),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            },
            confirmButton = {
                if (orderDialog.status == "QR_GENERATED" || isLive) {
                    GoldPrimaryButton(
                        text = if (isLive) "Verify Gateway" else "Submit UTR",
                        isLoading = isBusy,
                        enabled = !isBusy && (isLive || utrInput.trim().length >= 8),
                        onClick = {
                            onVerifyOrSubmitQrOrder(orderDialog, utrInput.trim())
                            activeQrOrder = null
                        }
                    )
                } else {
                    TextButton(onClick = { activeQrOrder = null }) {
                        Text("Close", color = PrimeGold)
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = { activeQrOrder = null }) {
                    Text("Dismiss", color = WarmSilver)
                }
            }
        )
    }

    val inv = selectedInvoice
    if (inv != null) {
        AlertDialog(
            onDismissRequest = { selectedInvoice = null },
            containerColor = ObsidianElevated,
            titleContentColor = ChampagneGold,
            textContentColor = IvoryText,
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Verified,
                        contentDescription = "Verified Digital Receipt",
                        tint = EmeraldVerified
                    )
                    Text("Digital Receipt ${inv.invoiceNumber}")
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "PRIME CLUB PRIVILEGE SERVICES • VERIFIED TAX INVOICE",
                        style = MaterialTheme.typography.labelSmall,
                        color = PrimeGold
                    )
                    HorizontalDivider(color = ObsidianStroke)
                    InvoiceLine("Member", inv.customerName)
                    InvoiceLine("Email", inv.customerEmail)
                    InvoiceLine("Plan", "${inv.planName} (${inv.billingCycle})")
                    InvoiceLine("Method", inv.paymentMethod.replace("_", " "))
                    if (inv.orderRef.isNotBlank()) {
                        InvoiceLine("Order Ref", inv.orderRef)
                    }
                    InvoiceLine(
                        "Payment Ref",
                        inv.paymentReference.ifBlank { inv.paymentId }
                    )
                    InvoiceLine("Issued Date", PrimeFormatters.formatDateTime(inv.issuedAt ?: inv.createdAt))
                    HorizontalDivider(color = ObsidianStroke)
                    InvoiceLine("Taxable Subtotal", PrimeFormatters.formatInr(inv.subtotalInr))
                    InvoiceLine("GST (18%)", PrimeFormatters.formatInr(inv.taxInr))
                    InvoiceLine("Total Paid", PrimeFormatters.formatInr(inv.totalInr))
                    InvoiceLine("Receipt Status", inv.status)
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedInvoice = null }) {
                    Text("Close Receipt", color = PrimeGold)
                }
            }
        )
    }
}

@Composable
private fun LedgerTabChip(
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
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = if (selected) ObsidianVoid else IvoryText,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun InvoiceLine(label: String, value: String) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = WarmSilver)
        Text(value, style = MaterialTheme.typography.bodySmall, color = IvoryText)
    }
}
