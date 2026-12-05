package com.example.dz.presentation.payment.purchase_details

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.dz.designsystem.components.organic.OrganicCard
import com.example.dz.domain.billing.StoreName
import com.example.dz.presentation.payment.common.*
import dz.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Buying one book to keep. There is no card to choose: the store's own payment sheet opens on
 * "Buy", using whatever the reader keeps with Apple or Google.
 */
@Composable
fun PurchaseDetailsScreen(
    uiState: PurchaseDetailsUiState = PurchaseDetailsUiState(),
    onEvent: (PurchaseDetailsEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    CheckoutPage(
        stringResource(Res.string.checkout_buy_title), { onEvent(PurchaseDetailsEvent.BackClicked) },
        modifier, uiState.isLoading, uiState.errorMessage,
        onRetry = { onEvent(PurchaseDetailsEvent.RetryClicked) },
        footer = {
            when {
                uiState.owned -> CheckoutAction(stringResource(Res.string.ps_start_reading), { onEvent(PurchaseDetailsEvent.ReadClicked) })
                uiState.canBuy -> CheckoutAction(
                    stringResource(Res.string.checkout_buy_for, uiState.price.orEmpty()),
                    { onEvent(PurchaseDetailsEvent.BuyClicked) },
                    busy = uiState.isPurchasing,
                )
            }
            if (!uiState.owned) {
                CheckoutLink(
                    stringResource(Res.string.checkout_or_premium),
                    { onEvent(PurchaseDetailsEvent.PremiumClicked) },
                    Modifier.align(Alignment.CenterHorizontally),
                )
            }
        },
    ) {
        OrganicCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
            CheckoutBook(uiState.title, uiState.author, uiState.coverUrl)
        }
        when {
            uiState.owned -> CheckoutNotice(stringResource(Res.string.checkout_owned))
            uiState.store == null -> CheckoutNotice(stringResource(Res.string.store_failure_unavailable))
            uiState.price == null -> CheckoutNotice(stringResource(Res.string.store_failure_not_for_sale))
            else -> {
                CheckoutAmount(stringResource(Res.string.checkout_price), uiState.price, total = true)
                CheckoutNotice(stringResource(Res.string.checkout_keep_note))
                CheckoutText(stringResource(Res.string.checkout_paid_through, storeText(uiState.store)), size = 13)
            }
        }
        when (val notice = uiState.notice) {
            PurchaseDetailsNotice.Pending ->
                CheckoutNotice(stringResource(Res.string.checkout_pending, storeText(uiState.store)))
            is PurchaseDetailsNotice.Refused -> CheckoutNotice(storeFailureText(notice.reason, uiState.store), isError = true)
            null -> Unit
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PurchaseDetailsPreview() {
    PurchaseDetailsScreen(
        PurchaseDetailsUiState(
            bookId = "preview", title = "Bestiary", author = "K-Ming Chang", price = "$4.99", store = StoreName.GooglePlay,
        )
    )
}
