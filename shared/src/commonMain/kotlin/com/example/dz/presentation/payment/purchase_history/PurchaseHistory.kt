package com.example.dz.presentation.payment.purchase_history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.dz.designsystem.components.icons.OrganicIcons
import com.example.dz.designsystem.components.organic.OrganicBookCover
import com.example.dz.designsystem.components.organic.OrganicCard
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.model.PurchaseRecord
import com.example.dz.domain.model.PurchasedItem
import com.example.dz.presentation.book.review.formatDate
import com.example.dz.presentation.payment.common.*
import dz.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** Everything this account has paid for: books kept and Premium plans. Each opens its receipt. */
@Composable
fun PurchaseHistoryScreen(
    uiState: PurchaseHistoryUiState = PurchaseHistoryUiState(),
    onEvent: (PurchaseHistoryEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    CheckoutPage(
        stringResource(Res.string.pmem_billing_history), { onEvent(PurchaseHistoryEvent.BackClicked) }, modifier,
        uiState.isLoading, uiState.errorMessage, onRetry = { onEvent(PurchaseHistoryEvent.RetryClicked) },
    ) {
        if (uiState.purchases.isEmpty()) {
            CheckoutNotice(stringResource(Res.string.checkout_history_empty))
        }
        uiState.purchases.forEach { purchase ->
            PurchaseRow(purchase) { onEvent(PurchaseHistoryEvent.PurchaseClicked(purchase.orderId)) }
        }
    }
}

@Composable
private fun PurchaseRow(purchase: PurchaseRecord, onClick: () -> Unit) {
    OrganicCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            val title: String
            when (val item = purchase.item) {
                is PurchasedItem.Book -> {
                    title = item.title
                    OrganicBookCover(item.title, coverUrl = item.coverUrl, width = 40.dp, height = 58.dp, cornerRadius = 8.dp)
                }
                is PurchasedItem.Premium -> {
                    title = stringResource(Res.string.checkout_premium_item, planNameText(item.billingPeriod))
                    Box(
                        Modifier.size(40.dp, 58.dp).clip(RoundedCornerShape(8.dp)).background(OrganicColors.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(OrganicIcons.Star, null, tint = OrganicColors.bg, modifier = Modifier.size(18.dp))
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CheckoutText(title, size = 15, bold = true, color = OrganicColors.text)
                CheckoutText(formatDate(purchase.purchasedAtMillis), size = 12)
            }
            val startedTrial = (purchase.item as? PurchasedItem.Premium)?.freeTrial != null
            CheckoutText(
                if (startedTrial) stringResource(Res.string.checkout_free_trial) else purchase.price,
                size = 15, color = OrganicColors.text,
            )
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PurchaseHistoryPreview() {
    PurchaseHistoryScreen(
        PurchaseHistoryUiState(
            isLoading = false,
            purchases = listOf(
                PurchaseRecord("GPA.1", "dz.book.preview", PurchasedItem.Book("preview", "Bestiary", "K-Ming Chang", null),
                    "$4.99", 1_786_000_000_000, StoreName.GooglePlay),
                PurchaseRecord("GPA.2", "dz.premium.yearly",
                    PurchasedItem.Premium(StorePeriod(1, StorePeriod.PeriodUnit.Year), null),
                    "$69.00", 1_780_000_000_000, StoreName.GooglePlay),
            ),
        )
    )
}
