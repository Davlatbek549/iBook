package com.example.dz.presentation.payment.purchase_receipt

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.organic.OrganicKicker
import com.example.dz.designsystem.theme.*
import com.example.dz.domain.billing.StoreName
import com.example.dz.presentation.payment.common.*
import dz.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun PurchaseReceiptScreen(
    uiState: PurchaseReceiptUiState = PurchaseReceiptUiState(),
    onEvent: (PurchaseReceiptEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    CheckoutPage(stringResource(Res.string.checkout_receipt), { onEvent(PurchaseReceiptEvent.BackClicked) }, modifier,
        uiState.isLoading, uiState.errorMessage,
        footer = {
            if (uiState.bookId != null) {
                CheckoutAction(stringResource(Res.string.ps_start_reading), { onEvent(PurchaseReceiptEvent.ReadNowClicked) }, secondary = true)
            }
        }) {
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(OrganicColors.neutral100)) {
            Column(Modifier.fillMaxWidth().background(OrganicColors.accent2_200).padding(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val trial = uiState.freeTrial
                OrganicKicker(
                    stringResource(if (trial != null) Res.string.checkout_free_trial else Res.string.checkout_paid),
                    OrganicColors.accent2_900,
                )
                Text(
                    if (trial != null) stringResource(Res.string.premium_trial_badge, periodLengthText(trial)) else uiState.price,
                    fontFamily = organicHeadingFontFamily(), fontSize = 30.sp, color = OrganicColors.accent2_900,
                )
                CheckoutText(uiState.dateLabel, size = 13, color = OrganicColors.accent2_900)
            }
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
                val period = uiState.premiumPeriod
                if (period != null) {
                    CheckoutAmount(
                        stringResource(Res.string.checkout_premium_item, planNameText(period)),
                        if (uiState.freeTrial != null) {
                            stringResource(Res.string.checkout_trial_then, uiState.price, billingPeriodText(period))
                        } else {
                            "${uiState.price} ${billingPeriodText(period)}"
                        },
                    )
                } else {
                    CheckoutBook(uiState.title, uiState.author, uiState.coverUrl, compact = true, trailing = uiState.price)
                }
            }
        }
        CheckoutAmount(stringResource(Res.string.checkout_order), uiState.orderId)
        uiState.paymentLabel?.let { CheckoutAmount(stringResource(Res.string.checkout_method), it) }
        CheckoutAmount(stringResource(Res.string.checkout_paid_via), storeText(uiState.store))
        CheckoutText(stringResource(Res.string.checkout_refunds, storeText(uiState.store)), size = 13)
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun ReceiptPreview() {
    PurchaseReceiptScreen(PurchaseReceiptUiState(orderId = "GPA.3301-4417-9921", bookId = "preview", title = "Bestiary",
        author = "K-Ming Chang", price = "$4.99", dateLabel = "15 Aug 2026", store = StoreName.GooglePlay))
}
