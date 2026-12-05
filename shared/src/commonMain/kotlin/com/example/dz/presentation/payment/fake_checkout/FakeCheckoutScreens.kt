package com.example.dz.presentation.payment.fake_checkout

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.data.billing.CardBrand
import com.example.dz.data.billing.CardProblem
import com.example.dz.data.billing.FakeCard
import com.example.dz.data.billing.FakeStoreBilling
import com.example.dz.data.billing.FakeStoreRequest
import com.example.dz.data.billing.FakeWallet
import com.example.dz.data.billing.TestCards
import com.example.dz.designsystem.components.icons.OrganicIcons
import com.example.dz.designsystem.components.organic.*
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.OrganicShape
import com.example.dz.designsystem.theme.organicBodyFontFamily
import com.example.dz.presentation.book.review.formatDate
import com.example.dz.presentation.common.SystemBackHandler
import com.example.dz.presentation.payment.common.*
import dz.shared.generated.resources.*
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/**
 * Debug builds only: where Apple's or Google's payment sheet will open, the test store shows the
 * designed checkout over the app, paid with test cards. Release builds never show it.
 */
@Composable
fun FakeCheckoutHost(store: FakeStoreBilling, wallet: FakeWallet) {
    val request by store.request.collectAsState()
    when (val shown = request) {
        is FakeStoreRequest.Payment -> {
            val checkout = remember(shown) { FakeCheckout(shown, wallet) }
            SystemBackHandler(enabled = true) { checkout.back() }
            FakeCheckoutScreen(checkout)
        }
        is FakeStoreRequest.SubscriptionSettings -> OrganicBottomSheet(
            title = stringResource(Res.string.debug_store_title),
            subtitle = stringResource(Res.string.debug_store_settings, shown.productId),
            onDismiss = store::dismiss,
        ) {
            OrganicSheetAction(stringResource(Res.string.checkout_close), OrganicIcons.Close, store::dismiss)
        }
        null -> Unit
    }
}

@Composable
fun FakeCheckoutScreen(checkout: FakeCheckout, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    // Covers the app, and keeps taps from reaching the screen underneath.
    Box(
        modifier
            .fillMaxSize()
            // Painted before the keyboard inset, so the app never shows through above the keyboard.
            .background(OrganicColors.bg)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
            .imePadding()
    ) {
        when (val step = checkout.step) {
            FakeCheckoutStep.Confirm -> ConfirmOrder(checkout) { scope.launch { checkout.pay() } }
            FakeCheckoutStep.Methods -> PaymentMethods(checkout)
            is FakeCheckoutStep.CardDetails -> CardDetails(checkout, step) { scope.launch { checkout.submitCard() } }
        }
    }
}

// ── Confirm order ────────────────────────────────────────────────────────────

@Composable
private fun ConfirmOrder(checkout: FakeCheckout, onPay: () -> Unit) {
    val product = checkout.product
    val period = product.billingPeriod
    val trial = product.freeTrial
    val every = period?.let { billingPeriodText(it) }
    CheckoutPage(
        stringResource(Res.string.fake_confirm_title), checkout::back,
        footer = {
            CheckoutText(
                stringResource(if (period == null) Res.string.fake_charged_once else Res.string.fake_renews),
                size = 12,
            )
            CheckoutAction(
                text = when {
                    trial != null -> stringResource(Res.string.fake_start_trial)
                    else -> stringResource(Res.string.fake_pay, listOfNotNull(product.displayPrice, every).joinToString(" "))
                },
                onClick = onPay,
                busy = checkout.isProcessing,
            )
        },
    ) {
        TestModeNote()
        OrganicCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(18.dp)) {
            if (period == null) {
                CheckoutBook(checkout.book?.title ?: product.title, checkout.book?.author.orEmpty())
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(14.dp)).background(OrganicColors.accent),
                        contentAlignment = Alignment.Center,
                    ) {
                        androidx.compose.material3.Icon(OrganicIcons.Star, null, tint = OrganicColors.bg, modifier = Modifier.size(22.dp))
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        OrganicTitle(stringResource(Res.string.premium_plan_name), fontSize = 20.sp)
                        CheckoutText(planNameText(period), size = 13)
                    }
                }
            }
        }
        if (period == null) {
            CheckoutAmount(checkout.book?.title ?: product.title, product.displayPrice)
            Divider()
            CheckoutAmount(stringResource(Res.string.fake_total), product.displayPrice, total = true)
        } else {
            CheckoutAmount(planNameText(period), "${product.displayPrice} $every")
            if (trial != null) {
                CheckoutAmount(stringResource(Res.string.fake_first_free, periodLengthText(trial)), stringResource(Res.string.fake_free))
                Divider()
                CheckoutAmount(stringResource(Res.string.fake_due_today), stringResource(Res.string.fake_free), total = true)
                checkout.trialEndsAtMillis?.let {
                    CheckoutText(stringResource(Res.string.fake_then, product.displayPrice, every.orEmpty(), formatDate(it)), size = 13)
                }
            } else {
                Divider()
                CheckoutAmount(stringResource(Res.string.fake_due_today), product.displayPrice, total = true)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OrganicKicker(stringResource(Res.string.fake_paying_with), OrganicColors.neutral600, fontSize = 12.sp)
            val card = checkout.selectedCard
            if (card != null) {
                OrganicCard(Modifier.fillMaxWidth(), onClick = checkout::openMethods, contentPadding = PaddingValues(18.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        BrandChip(card.brand)
                        CheckoutText("•••• ${card.last4}", Modifier.weight(1f), size = 15, bold = true, color = OrganicColors.text)
                        CheckoutText(stringResource(Res.string.fake_change), size = 13, bold = true, color = OrganicColors.accent700)
                    }
                }
            } else {
                AddCardTile { checkout.startAddingCard(payAfter = true) }
            }
        }
    }
}

// ── Payment methods ──────────────────────────────────────────────────────────

@Composable
private fun PaymentMethods(checkout: FakeCheckout) {
    CheckoutPage(stringResource(Res.string.fake_methods_title), checkout::back) {
        checkout.cards.forEach { card ->
            CardRow(
                card = card,
                isDefault = card.id == checkout.selectedCardId,
                onChoose = { checkout.choose(card.id) },
                onEdit = { checkout.startEditing(card) },
            )
        }
        AddCardTile { checkout.startAddingCard() }
        CheckoutNotice(stringResource(Res.string.fake_default_note))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CheckoutText(stringResource(Res.string.fake_receipts_by_email), Modifier.weight(1f), size = 15, color = OrganicColors.text)
            OrganicToggle(checked = checkout.receiptsByEmail, onCheckedChange = checkout::changeReceiptsByEmail)
        }
        TestModeNote()
    }
}

@Composable
private fun CardRow(card: FakeCard, isDefault: Boolean, onChoose: () -> Unit, onEdit: () -> Unit) {
    val shape = RoundedCornerShape(OrganicShape.radiusLg)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isDefault) OrganicColors.accent100 else OrganicColors.neutral100)
            .then(if (isDefault) Modifier.drawBehind {
                drawRoundRect(OrganicColors.accent, cornerRadius = CornerRadius(OrganicShape.radiusLg.toPx()), style = Stroke(2.dp.toPx()))
            } else Modifier)
            .clickable(role = Role.RadioButton, onClick = onChoose)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        BrandChip(card.brand)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            CheckoutText("•••• ${card.last4}", size = 16, bold = true, color = OrganicColors.text)
            CheckoutText(stringResource(Res.string.fake_card_line, card.holder, card.expiry), size = 12)
            CheckoutText(outcomeText(card), size = 11, color = OrganicColors.neutral600)
        }
        if (isDefault) {
            Text(
                stringResource(Res.string.fake_default).uppercase(),
                Modifier.clip(CircleShape).background(OrganicColors.accent).padding(horizontal = 12.dp, vertical = 6.dp),
                fontFamily = organicBodyFontFamily(), fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = Color.White,
            )
        }
        Text(
            stringResource(Res.string.fake_edit),
            Modifier.clickable(role = Role.Button, onClick = onEdit).padding(4.dp),
            fontFamily = organicBodyFontFamily(), fontWeight = FontWeight.Bold, fontSize = 13.sp, color = OrganicColors.accent700,
        )
    }
}

/** What this test card does when it pays, so the list says which one to pick for which path. */
@Composable
private fun outcomeText(card: FakeCard): String = stringResource(
    when (card.outcome) {
        com.example.dz.data.billing.FakeStoreAnswer.Decline -> Res.string.fake_outcome_declines
        com.example.dz.data.billing.FakeStoreAnswer.Wait -> Res.string.fake_outcome_waits
        else -> Res.string.fake_outcome_pays
    }
)

@Composable
private fun AddCardTile(onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OrganicShape.radiusLg))
            .drawBehind {
                drawRoundRect(
                    color = OrganicColors.accent400,
                    cornerRadius = CornerRadius(OrganicShape.radiusLg.toPx()),
                    style = Stroke(width = 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 6.dp.toPx()))),
                )
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(OrganicColors.accent200), contentAlignment = Alignment.Center) {
            androidx.compose.material3.Icon(OrganicIcons.Plus, null, tint = OrganicColors.accent800, modifier = Modifier.size(16.dp))
        }
        CheckoutText(stringResource(Res.string.fake_add_card), size = 15, bold = true, color = OrganicColors.accent900)
    }
}

// ── Card details ─────────────────────────────────────────────────────────────

@Composable
private fun CardDetails(checkout: FakeCheckout, step: FakeCheckoutStep.CardDetails, onSubmit: () -> Unit) {
    val focus = LocalFocusManager.current
    val next = KeyboardActions(onNext = { focus.moveFocus(FocusDirection.Next) })
    // With the keyboard up on a small phone, the footer's note would leave room for one field.
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val form = checkout.form
    val editing = step.editing
    val problems = checkout.problems
    val brand = if (editing != null) editing.brand else TestCards.brandOf(form.number)
    val needsCvc = editing == null && TestCards.needsCvc(form.number)
    val product = checkout.product
    CheckoutPage(
        stringResource(if (editing != null) Res.string.fake_edit_card_title else Res.string.fake_card_title), checkout::back,
        footer = {
            if (typing) {
                // Only the action, right above the keyboard.
            } else if (editing != null) {
                CheckoutLink(stringResource(Res.string.fake_remove_card), { checkout.removeCard(editing) }, Modifier.align(Alignment.CenterHorizontally))
            } else {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    androidx.compose.material3.Icon(OrganicIcons.Lock, null, tint = OrganicColors.neutral600, modifier = Modifier.size(14.dp))
                    CheckoutText(stringResource(Res.string.fake_kept_digits), size = 12)
                }
            }
            CheckoutAction(
                text = when {
                    editing != null -> stringResource(Res.string.fake_save_changes)
                    !step.payAfter -> stringResource(Res.string.fake_save_card)
                    product.freeTrial != null -> stringResource(Res.string.fake_start_trial)
                    else -> stringResource(Res.string.fake_pay, listOfNotNull(product.displayPrice, product.billingPeriod?.let { billingPeriodText(it) }).joinToString(" "))
                },
                onClick = onSubmit,
                busy = checkout.isProcessing,
            )
        },
    ) {
        OrganicField(
            value = if (editing != null) "•••• ${editing.last4}" else form.number,
            onValueChange = { checkout.updateForm(form.copy(number = it)) },
            placeholder = "4242 4242 4242 4242",
            label = stringResource(Res.string.fake_card_number),
            isError = CardProblem.Number in problems,
            errorMessage = stringResource(Res.string.fake_problem_number).takeIf { CardProblem.Number in problems },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
            keyboardActions = next,
            enabled = editing == null,
            leading = { Box(Modifier.padding(end = 10.dp)) { BrandChip(brand) } },
            startPadding = 14.dp,
            visualTransformation = if (editing == null) CardNumberFormat else androidx.compose.ui.text.input.VisualTransformation.None,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            OrganicField(
                value = form.expiry,
                onValueChange = { checkout.updateForm(form.copy(expiry = it)) },
                placeholder = "MM/YY",
                modifier = Modifier.weight(1f),
                label = stringResource(Res.string.fake_expiry),
                isError = CardProblem.Expiry in problems,
                errorMessage = stringResource(Res.string.fake_problem_expiry).takeIf { CardProblem.Expiry in problems },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                keyboardActions = next,
                visualTransformation = ExpiryFormat,
            )
            if (needsCvc) {
                OrganicField(
                    value = form.cvc,
                    onValueChange = { checkout.updateForm(form.copy(cvc = it)) },
                    placeholder = "123",
                    modifier = Modifier.weight(1f),
                    label = stringResource(Res.string.fake_cvc),
                    isPassword = true,
                    isError = CardProblem.Cvc in problems,
                    errorMessage = stringResource(Res.string.fake_problem_cvc).takeIf { CardProblem.Cvc in problems },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword, imeAction = ImeAction.Next),
                    keyboardActions = next,
                )
            }
        }
        if (editing == null && !needsCvc && form.number.isNotBlank()) {
            CheckoutText(stringResource(Res.string.fake_sms_note, brand.label), size = 12)
        }
        OrganicField(
            value = form.holder,
            onValueChange = { checkout.updateForm(form.copy(holder = it)) },
            placeholder = stringResource(Res.string.fake_name_placeholder),
            label = stringResource(Res.string.fake_name_on_card),
            isError = CardProblem.Holder in problems,
            errorMessage = stringResource(Res.string.fake_problem_name).takeIf { CardProblem.Holder in problems },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
        )
        if (editing == null) {
            Row(
                Modifier.clickable(role = Role.Checkbox) { checkout.saveCard = !checkout.saveCard },
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OrganicCheckbox(checked = checkout.saveCard, onCheckedChange = { checkout.saveCard = it })
                CheckoutText(stringResource(Res.string.fake_save_for_next_time), size = 15, color = OrganicColors.text)
            }
            TestCardPicker(checkout)
        }
    }
}

/** The test cards, one tap each, so every ending can be tried without typing a number. */
@Composable
private fun TestCardPicker(checkout: FakeCheckout) {
    OrganicCard(Modifier.fillMaxWidth(), background = OrganicColors.accent2_100, contentPadding = PaddingValues(16.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            OrganicKicker(stringResource(Res.string.fake_test_cards), OrganicColors.accent2_900)
            TestCardLine(TestCards.PAYS, stringResource(Res.string.fake_outcome_pays)) { checkout.fillTestCard(TestCards.PAYS) }
            TestCardLine(TestCards.DECLINED, stringResource(Res.string.fake_outcome_declines)) { checkout.fillTestCard(TestCards.DECLINED) }
            TestCardLine(TestCards.WAITS, stringResource(Res.string.fake_outcome_waits)) { checkout.fillTestCard(TestCards.WAITS) }
            TestCardLine(HUMO, stringResource(Res.string.fake_outcome_humo)) { checkout.fillTestCard(HUMO) }
            TestCardLine(UZCARD, stringResource(Res.string.fake_outcome_uzcard)) { checkout.fillTestCard(UZCARD) }
        }
    }
}

@Composable
private fun TestCardLine(number: String, outcome: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        BrandChip(TestCards.brandOf(number))
        Column(Modifier.weight(1f)) {
            CheckoutText(number, size = 14, bold = true, color = OrganicColors.accent2_900)
            CheckoutText(outcome, size = 12, color = OrganicColors.accent2_900)
        }
    }
}

// ── Shared pieces ────────────────────────────────────────────────────────────

@Composable
private fun BrandChip(brand: CardBrand) {
    val (label, color) = when (brand) {
        CardBrand.Visa -> "VISA" to OrganicColors.neutral900
        CardBrand.Mastercard -> "MC" to OrganicColors.accent700
        CardBrand.Humo -> "HUMO" to OrganicColors.accent2_700
        CardBrand.Uzcard -> "UZCARD" to OrganicColors.accent2_800
        CardBrand.Other -> "CARD" to OrganicColors.neutral600
    }
    Box(
        Modifier.height(27.dp).widthIn(min = 42.dp).clip(RoundedCornerShape(6.dp)).background(color).padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontFamily = organicBodyFontFamily(), fontWeight = FontWeight.Bold, fontSize = 9.sp, color = Color.White)
    }
}

@Composable
private fun TestModeNote() {
    CheckoutText(stringResource(Res.string.fake_test_mode), size = 12, color = OrganicColors.accent700)
}

@Composable
private fun Divider() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(OrganicColors.neutral300))
}

private const val HUMO = "9860 1234 5678 9012"
private const val UZCARD = "8600 1234 5678 9012"
