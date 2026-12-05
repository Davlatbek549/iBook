package com.example.dz.presentation.payment.common

import androidx.compose.runtime.Composable
import com.example.dz.domain.billing.StoreFailure
import com.example.dz.domain.billing.StoreName
import com.example.dz.domain.billing.StorePeriod
import com.example.dz.domain.billing.StorePeriod.PeriodUnit
import dz.shared.generated.resources.*
import org.jetbrains.compose.resources.stringResource

/** "Google Play", "the App Store": who takes the money, as a sentence names it. */
@Composable
internal fun storeText(store: StoreName?): String = stringResource(
    when (store) {
        StoreName.AppStore -> Res.string.store_app_store
        StoreName.GooglePlay -> Res.string.store_google_play
        StoreName.Fake -> Res.string.store_fake
        null -> Res.string.store_none
    }
)

/** How often a plan bills, after its price: "a month", "every 3 months". */
@Composable
internal fun billingPeriodText(period: StorePeriod): String =
    if (period.count == 1) {
        stringResource(
            when (period.unit) {
                PeriodUnit.Day -> Res.string.billing_every_day
                PeriodUnit.Week -> Res.string.billing_every_week
                PeriodUnit.Month -> Res.string.billing_every_month
                PeriodUnit.Year -> Res.string.billing_every_year
            }
        )
    } else {
        stringResource(
            when (period.unit) {
                PeriodUnit.Day -> Res.string.billing_every_days
                PeriodUnit.Week -> Res.string.billing_every_weeks
                PeriodUnit.Month -> Res.string.billing_every_months
                PeriodUnit.Year -> Res.string.billing_every_years
            },
            period.count,
        )
    }

/** A length of time on its own: "1 month", "7 days". */
@Composable
internal fun periodLengthText(period: StorePeriod): String =
    if (period.count == 1) {
        stringResource(
            when (period.unit) {
                PeriodUnit.Day -> Res.string.length_day
                PeriodUnit.Week -> Res.string.length_week
                PeriodUnit.Month -> Res.string.length_month
                PeriodUnit.Year -> Res.string.length_year
            }
        )
    } else {
        stringResource(
            when (period.unit) {
                PeriodUnit.Day -> Res.string.length_days
                PeriodUnit.Week -> Res.string.length_weeks
                PeriodUnit.Month -> Res.string.length_months
                PeriodUnit.Year -> Res.string.length_years
            },
            period.count,
        )
    }

/** The plan's name on a card: "Yearly", "Monthly". */
@Composable
internal fun planNameText(period: StorePeriod): String = stringResource(
    when (period.unit) {
        PeriodUnit.Day -> Res.string.plan_daily
        PeriodUnit.Week -> Res.string.plan_weekly
        PeriodUnit.Month -> Res.string.plan_monthly
        PeriodUnit.Year -> Res.string.plan_yearly
    }
)

/** Why the store did not take a payment, said once and plainly. */
@Composable
internal fun storeFailureText(reason: StoreFailure, store: StoreName?): String = when (reason) {
    StoreFailure.Unavailable -> stringResource(Res.string.store_failure_unavailable)
    StoreFailure.NotForSale -> stringResource(Res.string.store_failure_not_for_sale)
    StoreFailure.PaymentDeclined -> stringResource(Res.string.store_failure_declined, storeText(store))
    StoreFailure.AlreadyOwned -> stringResource(Res.string.store_failure_already_owned, storeText(store))
    StoreFailure.Network -> stringResource(Res.string.store_failure_network, storeText(store))
    StoreFailure.Unknown -> stringResource(Res.string.store_failure_unknown, storeText(store))
}
