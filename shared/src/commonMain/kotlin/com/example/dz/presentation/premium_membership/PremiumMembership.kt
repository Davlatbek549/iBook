package com.example.dz.presentation.premium_membership

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.dz.designsystem.components.icons.OrganicIcons
import com.example.dz.designsystem.components.organic.ORGANIC_GUTTER
import com.example.dz.designsystem.components.organic.OrganicButton
import com.example.dz.designsystem.components.organic.OrganicCard
import com.example.dz.designsystem.components.organic.OrganicCircleIconButton
import com.example.dz.designsystem.components.organic.OrganicKicker
import com.example.dz.designsystem.components.organic.OrganicScreen
import com.example.dz.designsystem.components.organic.OrganicScreenHeader
import com.example.dz.designsystem.theme.OrganicColors
import com.example.dz.designsystem.theme.OrganicShape
import com.example.dz.designsystem.theme.organicBodyFontFamily
import com.example.dz.designsystem.theme.organicHeadingFontFamily
import com.example.dz.domain.billing.DzProducts
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.billing.StoreProduct
import com.example.dz.domain.model.PremiumMembership
import com.example.dz.presentation.book.review.formatDate
import com.example.dz.presentation.payment.common.CheckoutLoading
import com.example.dz.presentation.payment.common.CheckoutNotice
import com.example.dz.presentation.payment.common.billingPeriodText
import com.example.dz.presentation.payment.common.periodLengthText
import com.example.dz.presentation.payment.common.planNameText
import com.example.dz.presentation.payment.common.storeFailureText
import com.example.dz.presentation.payment.common.storeText
import dz.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/**
 * Premium. On the free plan it is the offer from the handoff's "premium upgrade" frame; once the
 * reader has a plan it is the "membership" frame. Either way the store takes the money and keeps
 * the card, so there is no card here to show or change.
 */
@Composable
fun PremiumMembershipScreen(
    uiState: PremiumMembershipUiState = PremiumMembershipUiState(),
    onEvent: (PremiumMembershipEvent) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    when {
        uiState.isLoading || uiState.errorMessage != null -> PremiumPlainPage(uiState, onEvent, modifier)
        uiState.membership != null -> PremiumMemberPage(uiState, uiState.membership, onEvent, modifier)
        else -> PremiumOfferPage(uiState, onEvent, modifier)
    }
}

/** Loading, or a failure to load: the header and one line, with a way to try again. */
@Composable
private fun PremiumPlainPage(
    uiState: PremiumMembershipUiState,
    onEvent: (PremiumMembershipEvent) -> Unit,
    modifier: Modifier,
) {
    OrganicScreen(modifier) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            MembershipHeader(onBack = { onEvent(PremiumMembershipEvent.BackClicked) })
            Column(
                Modifier.padding(horizontal = ORGANIC_GUTTER),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                if (uiState.isLoading) {
                    CheckoutLoading()
                } else {
                    CheckoutNotice(uiState.errorMessage.orEmpty(), isError = true)
                    OrganicButton(
                        text = stringResource(Res.string.pf_try_again),
                        onClick = { onEvent(PremiumMembershipEvent.RetryClicked) },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
    }
}

// ── Free plan: the offer ─────────────────────────────────────────────────────

@Composable
private fun PremiumOfferPage(
    uiState: PremiumMembershipUiState,
    onEvent: (PremiumMembershipEvent) -> Unit,
    modifier: Modifier,
) {
    val selected = uiState.selectedPlan
    val trial = selected?.product?.freeTrial
    OrganicScreen(modifier) {
        Column(Modifier.fillMaxSize().navigationBarsPadding()) {
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(22.dp),
            ) {
                OfferHero(
                    trial = uiState.plans.firstNotNullOfOrNull { it.product.freeTrial },
                    onClose = { onEvent(PremiumMembershipEvent.BackClicked) },
                )
                // Plans before benefits: on a small phone the price has to be in view above the button.
                if (uiState.canBuy) {
                    Row(
                        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = ORGANIC_GUTTER),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        uiState.plans.forEach { plan ->
                            PlanChoice(
                                plan = plan,
                                isSelected = plan.id == uiState.selectedPlanId,
                                enabled = !uiState.isPurchasing,
                                onClick = { onEvent(PremiumMembershipEvent.PlanSelected(plan.id)) },
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                            )
                        }
                    }
                } else {
                    Column(Modifier.padding(horizontal = ORGANIC_GUTTER)) {
                        CheckoutNotice(stringResource(Res.string.premium_not_on_sale))
                    }
                }
                Benefits(uiState.store, Modifier.padding(horizontal = ORGANIC_GUTTER))
            }
            if (uiState.canBuy && selected != null) {
                Column(
                    Modifier.fillMaxWidth().padding(horizontal = ORGANIC_GUTTER).padding(top = 14.dp, bottom = 18.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    // Beside the button that caused it: in the scrolling part it could land out of view.
                    uiState.notice?.let { PremiumNoticeCard(it, uiState.store) }
                    val price = selected.product.displayPrice
                    val every = selected.product.billingPeriod?.let { billingPeriodText(it) }.orEmpty()
                    OrganicButton(
                        text = if (trial != null) {
                            stringResource(Res.string.premium_start_trial, periodLengthText(trial))
                        } else {
                            stringResource(Res.string.premium_subscribe, price, every)
                        },
                        onClick = { onEvent(PremiumMembershipEvent.SubscribeClicked) },
                        modifier = Modifier.fillMaxWidth(),
                        isBusy = uiState.isPurchasing,
                        enabled = !uiState.isRestoring,
                    )
                    val terms = if (trial != null && selected.trialEndsAtMillis != null) {
                        stringResource(
                            Res.string.premium_trial_terms,
                            formatDate(selected.trialEndsAtMillis), price, every, storeText(uiState.store),
                        )
                    } else {
                        stringResource(Res.string.premium_terms, price, every, storeText(uiState.store))
                    }
                    SmallText(terms, centered = true)
                    TextLink(
                        text = stringResource(Res.string.premium_restore),
                        enabled = !uiState.isRestoring && !uiState.isPurchasing,
                        onClick = { onEvent(PremiumMembershipEvent.RestoreClicked) },
                    )
                }
            }
        }
    }
}

/** The dark sage band at the top of the offer, with a pale circle bleeding off its corner. */
@Composable
private fun OfferHero(trial: StorePeriod?, onClose: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(bottomStart = 32.dp, bottomEnd = 32.dp))
            .background(OrganicColors.accent2_800)
            .drawBehind {
                drawCircle(
                    color = OrganicColors.accent2_600.copy(alpha = 0.55f),
                    radius = 92.dp.toPx(),
                    center = Offset(size.width - 20.dp.toPx(), 34.dp.toPx()),
                )
            }
            .padding(start = ORGANIC_GUTTER, end = 16.dp, top = 10.dp, bottom = 22.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            OrganicCircleIconButton(
                icon = OrganicIcons.Close,
                onClick = onClose,
                contentDescription = stringResource(Res.string.checkout_close),
                modifier = Modifier.align(Alignment.End),
                size = 40.dp,
                iconSize = 16.dp,
                background = Color.White.copy(alpha = 0.14f),
                tint = Color.White,
            )
            if (trial != null) {
                Pill(
                    text = stringResource(Res.string.premium_trial_badge, periodLengthText(trial)).uppercase(),
                    background = OrganicColors.accent,
                    color = Color.White,
                )
            }
            Text(
                text = stringResource(Res.string.premium_offer_title),
                fontFamily = organicHeadingFontFamily(),
                fontSize = 32.sp,
                lineHeight = 34.sp,
                color = OrganicColors.bg,
                modifier = Modifier.padding(end = 8.dp),
            )
            Text(
                text = stringResource(Res.string.premium_offer_body),
                fontFamily = organicBodyFontFamily(),
                fontSize = 15.sp,
                lineHeight = 22.sp,
                color = OrganicColors.bg.copy(alpha = 0.9f),
                modifier = Modifier.padding(end = 8.dp),
            )
        }
    }
}

@Composable
private fun PlanChoice(
    plan: PremiumPlanUi,
    isSelected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(OrganicShape.radiusLg)
    val period = plan.product.billingPeriod
    Column(
        modifier
            .clip(shape)
            .then(if (isSelected) Modifier.border(2.dp, OrganicColors.accent, shape) else Modifier)
            .background(if (isSelected) OrganicColors.accent100 else OrganicColors.neutral100)
            .semantics { selected = isSelected }
            .clickable(enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (plan.savingsPercent != null) {
            Pill(stringResource(Res.string.premium_best_value).uppercase(), OrganicColors.accent, Color.White)
        }
        if (period != null) {
            Text(
                planNameText(period),
                fontFamily = organicBodyFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = OrganicColors.text,
            )
        }
        Text(
            plan.product.displayPrice,
            fontFamily = organicHeadingFontFamily(),
            fontSize = 26.sp,
            color = OrganicColors.text,
        )
        SmallText(
            buildString {
                if (period != null) append(billingPeriodText(period))
                plan.savingsPercent?.let { append(" · "); append(stringResource(Res.string.premium_save_percent, it)) }
            }
        )
    }
}

// ── Member: the plan ─────────────────────────────────────────────────────────

@Composable
private fun PremiumMemberPage(
    uiState: PremiumMembershipUiState,
    membership: PremiumMembership,
    onEvent: (PremiumMembershipEvent) -> Unit,
    modifier: Modifier,
) {
    OrganicScreen(modifier) {
        Column(
            Modifier.fillMaxSize().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            MembershipHeader(onBack = { onEvent(PremiumMembershipEvent.BackClicked) })
            PlanCard(membership, onManage = { onEvent(PremiumMembershipEvent.ManageClicked) })
            uiState.notice?.let { notice ->
                Column(Modifier.padding(horizontal = ORGANIC_GUTTER)) { PremiumNoticeCard(notice, uiState.store) }
            }
            Section(stringResource(Res.string.pmem_what_you_get)) { Benefits(membership.store) }
            uiState.otherPlan?.let { other ->
                Section(stringResource(Res.string.pmem_switch_plan)) {
                    SwitchPlanCard(
                        plan = other,
                        busy = uiState.isPurchasing,
                        onClick = { onEvent(PremiumMembershipEvent.SwitchPlanClicked) },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button) { onEvent(PremiumMembershipEvent.BillingHistoryClicked) }
                    .padding(horizontal = ORGANIC_GUTTER, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(Res.string.pmem_billing_history),
                    fontFamily = organicBodyFontFamily(),
                    fontSize = 14.sp,
                    color = OrganicColors.neutral800,
                )
                Icon(OrganicIcons.ChevronRight, null, tint = OrganicColors.neutral600, modifier = Modifier.size(15.dp))
            }
            Column(
                Modifier.padding(horizontal = ORGANIC_GUTTER),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                TextLink(
                    text = stringResource(Res.string.pmem_cancel),
                    onClick = { onEvent(PremiumMembershipEvent.ManageClicked) },
                )
                SmallText(stringResource(Res.string.premium_cancel_where, storeText(membership.store)))
            }
        }
    }
}

/** The terracotta hero: the plan, its price, and the next day the store charges. */
@Composable
private fun PlanCard(membership: PremiumMembership, onManage: () -> Unit) {
    OrganicCard(
        modifier = Modifier.fillMaxWidth().padding(horizontal = ORGANIC_GUTTER),
        background = OrganicColors.accent,
        contentPadding = PaddingValues(22.dp),
        decoration = {
            drawCircle(
                color = OrganicColors.accent600.copy(alpha = 0.5f),
                radius = 65.dp.toPx(),
                center = Offset(size.width - 31.dp.toPx(), 31.dp.toPx()),
            )
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    OrganicKicker(stringResource(Res.string.pmem_your_plan), Color.White.copy(alpha = 0.75f))
                    Text(
                        stringResource(Res.string.premium_plan_name),
                        fontFamily = organicHeadingFontFamily(),
                        fontSize = 28.sp,
                        lineHeight = 30.sp,
                        color = Color.White,
                    )
                }
                Pill(
                    text = stringResource(
                        if (membership.inFreeTrial) Res.string.premium_trial_active else Res.string.pmem_active_badge
                    ).uppercase(),
                    background = Color.White,
                    color = OrganicColors.accent900,
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    membership.price,
                    fontFamily = organicHeadingFontFamily(),
                    fontSize = 30.sp,
                    color = Color.White,
                )
                Text(
                    stringResource(
                        if (membership.inFreeTrial) Res.string.premium_free_until else Res.string.premium_renews_on,
                        billingPeriodText(membership.billingPeriod),
                        formatDate(membership.renewsAtMillis),
                    ),
                    fontFamily = organicBodyFontFamily(),
                    fontSize = 13.sp,
                    color = Color.White.copy(alpha = 0.9f),
                )
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha = 0.28f)))
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(Res.string.premium_billed_through, storeText(membership.store)),
                    modifier = Modifier.weight(1f),
                    fontFamily = organicBodyFontFamily(),
                    fontSize = 14.sp,
                    color = Color.White,
                )
                Text(
                    stringResource(Res.string.premium_manage),
                    modifier = Modifier.clickable(role = Role.Button, onClick = onManage),
                    fontFamily = organicBodyFontFamily(),
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = Color.White,
                    textDecoration = TextDecoration.Underline,
                )
            }
        }
    }
}

@Composable
private fun SwitchPlanCard(plan: PremiumPlanUi, busy: Boolean, onClick: () -> Unit) {
    val period = plan.product.billingPeriod
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(OrganicShape.radiusLg))
            .border(2.dp, OrganicColors.accent2_500, RoundedCornerShape(OrganicShape.radiusLg))
            .background(OrganicColors.accent2_100)
            .clickable(enabled = !busy, role = Role.Button, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                listOfNotNull(period?.let { planNameText(it) }, plan.product.displayPrice).joinToString(" · "),
                fontFamily = organicBodyFontFamily(),
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = OrganicColors.accent2_900,
            )
            Text(
                stringResource(Res.string.premium_switch_body),
                fontFamily = organicBodyFontFamily(),
                fontSize = 12.sp,
                color = OrganicColors.accent2_900.copy(alpha = 0.85f),
            )
        }
        plan.savingsPercent?.let {
            Pill(stringResource(Res.string.premium_save_percent, it), OrganicColors.accent2_700, Color.White)
        }
    }
}

// ── Shared pieces ────────────────────────────────────────────────────────────

@Composable
private fun MembershipHeader(onBack: () -> Unit) {
    OrganicScreenHeader(
        title = stringResource(Res.string.pmem_title),
        modifier = Modifier.padding(start = ORGANIC_GUTTER, end = ORGANIC_GUTTER, top = 16.dp),
        leading = {
            OrganicCircleIconButton(
                icon = OrganicIcons.ChevronLeft,
                onClick = onBack,
                contentDescription = stringResource(Res.string.nav_back),
                size = 38.dp,
                iconSize = 18.dp,
            )
        },
    )
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.padding(horizontal = ORGANIC_GUTTER),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OrganicKicker(title, OrganicColors.neutral600)
        content()
    }
}

/**
 * What Premium is. Only what is true today is listed: every book in dz while the plan lasts, and
 * that cancelling is the reader's to do in the store. Premium features join this list as they ship.
 */
@Composable
private fun Benefits(store: StoreName?, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Benefit(stringResource(Res.string.premium_benefit_books_title), stringResource(Res.string.premium_benefit_books_body))
        Benefit(
            stringResource(Res.string.premium_benefit_cancel_title),
            stringResource(Res.string.premium_benefit_cancel_body, storeText(store)),
        )
    }
}

@Composable
private fun Benefit(title: String, body: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.Top) {
        Box(
            Modifier.size(28.dp).clip(CircleShape).background(OrganicColors.accent2_200),
            contentAlignment = Alignment.Center,
        ) {
            Icon(OrganicIcons.Check, null, tint = OrganicColors.accent2_900, modifier = Modifier.size(14.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, fontFamily = organicBodyFontFamily(), fontWeight = FontWeight.Bold, fontSize = 15.sp, color = OrganicColors.text)
            SmallText(body)
        }
    }
}

@Composable
private fun PremiumNoticeCard(notice: PremiumNotice, store: StoreName?) {
    val text = when (notice) {
        PremiumNotice.Welcome -> stringResource(Res.string.premium_notice_welcome)
        PremiumNotice.Pending -> stringResource(Res.string.premium_notice_pending, storeText(store))
        is PremiumNotice.Failed -> storeFailureText(notice.reason, store)
        is PremiumNotice.Restored ->
            if (notice.count > 0) stringResource(Res.string.premium_notice_restored, notice.count)
            else stringResource(Res.string.premium_notice_nothing_restored, storeText(store))
    }
    CheckoutNotice(text, isError = notice is PremiumNotice.Failed)
}

@Composable
private fun Pill(text: String, background: Color, color: Color) {
    Text(
        text = text,
        modifier = Modifier
            .clip(RoundedCornerShape(OrganicShape.pill))
            .background(background)
            .padding(horizontal = 11.dp, vertical = 5.dp),
        fontFamily = organicBodyFontFamily(),
        fontWeight = FontWeight.ExtraBold,
        fontSize = 11.sp,
        letterSpacing = 0.5.sp,
        color = color,
    )
}

@Composable
private fun SmallText(text: String, centered: Boolean = false) {
    Text(
        text,
        fontFamily = organicBodyFontFamily(),
        fontSize = 13.sp,
        lineHeight = 19.sp,
        color = OrganicColors.neutral700,
        textAlign = if (centered) TextAlign.Center else TextAlign.Start,
    )
}

@Composable
private fun TextLink(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Text(
        text,
        modifier = Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick).padding(vertical = 4.dp),
        fontFamily = organicBodyFontFamily(),
        fontSize = 13.sp,
        color = if (enabled) OrganicColors.neutral800 else OrganicColors.neutral500,
        textDecoration = TextDecoration.Underline,
    )
}

// ── Previews ─────────────────────────────────────────────────────────────────

private val previewMonthly = StoreProduct(
    DzProducts.PREMIUM_MONTHLY, "$7.99", 7_990_000,
    StorePeriod(1, StorePeriod.PeriodUnit.Month), StorePeriod(1, StorePeriod.PeriodUnit.Month),
)
private val previewYearly = StoreProduct(
    DzProducts.PREMIUM_YEARLY, "$69.00", 69_000_000,
    StorePeriod(1, StorePeriod.PeriodUnit.Year), StorePeriod(1, StorePeriod.PeriodUnit.Month),
)

/** Fixture states for previews and the debug design preview; never shown to a reader. */
fun premiumPreviewState(member: Boolean = false, trial: Boolean = true, onSale: Boolean = true): PremiumMembershipUiState {
    val plans = listOf(previewYearly, previewMonthly)
        .map { if (trial) it else it.copy(freeTrial = null) }
        .toPlanUi(nowMillis = 1_786_000_000_000)
    return PremiumMembershipUiState(
        isLoading = false,
        store = if (onSale) StoreName.GooglePlay else null,
        plans = if (onSale) plans else emptyList(),
        selectedPlanId = plans.first().id.takeIf { onSale },
        membership = if (member) {
            PremiumMembership(
                productId = DzProducts.PREMIUM_MONTHLY,
                billingPeriod = StorePeriod(1, StorePeriod.PeriodUnit.Month),
                price = "$7.99",
                store = StoreName.GooglePlay,
                renewsAtMillis = 1_789_000_000_000,
                inFreeTrial = trial,
            )
        } else null,
    )
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PremiumOfferPreview() {
    PremiumMembershipScreen(premiumPreviewState())
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun PremiumMemberPreview() {
    PremiumMembershipScreen(premiumPreviewState(member = true, trial = false))
}
