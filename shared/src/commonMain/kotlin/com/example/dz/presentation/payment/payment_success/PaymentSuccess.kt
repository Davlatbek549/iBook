package com.example.dz.presentation.payment.payment_success

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.dz.designsystem.components.icons.OrganicIcons
import com.example.dz.designsystem.components.organic.OrganicCard
import com.example.dz.domain.billing.StoreName
import com.example.dz.presentation.payment.common.*
import dz.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

@Composable
fun PurchaseSuccessScreen(
    uiState: PaymentSuccessUiState = PaymentSuccessUiState(),
    onEvent: (PaymentSuccessEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    if (uiState.isLoading || uiState.isMissing) {
        CheckoutPage(
            stringResource(Res.string.checkout_receipt), { onEvent(PaymentSuccessEvent.CloseClicked) }, modifier,
            isLoading = uiState.isLoading,
            error = stringResource(Res.string.checkout_purchase_missing).takeIf { uiState.isMissing },
        ) { }
        return
    }
    CheckoutResult(true, stringResource(Res.string.checkout_book_is_yours, uiState.title),
        stringResource(Res.string.checkout_success_body, uiState.price, storeText(uiState.store)), OrganicIcons.Check,
        { onEvent(PaymentSuccessEvent.CloseClicked) }, modifier,
        footer = {
            CheckoutAction(stringResource(Res.string.ps_start_reading), { onEvent(PaymentSuccessEvent.StartReadingClicked) })
            CheckoutAction(stringResource(Res.string.checkout_view_receipt), { onEvent(PaymentSuccessEvent.ViewReceiptClicked) }, secondary = true)
        }, detail = {
            OrganicCard(contentPadding = PaddingValues(18.dp)) { CheckoutBook(uiState.title, uiState.author, uiState.coverUrl, compact = true) }
        })
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PaymentSuccessPreview() {
    PurchaseSuccessScreen(
        PaymentSuccessUiState(
            orderId = "GPA.0000-0000", bookId = "preview", title = "Bestiary", author = "K-Ming Chang",
            price = "$4.99", store = StoreName.GooglePlay, isLoading = false,
        )
    )
}
