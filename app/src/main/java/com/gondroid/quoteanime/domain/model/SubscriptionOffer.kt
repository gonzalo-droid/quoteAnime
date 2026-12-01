package com.gondroid.quoteanime.domain.model

/**
 * One plan of the current RevenueCat offering. Which plans exist, their prices and their trials
 * come from the stores — nothing is hardcoded client-side.
 */
data class SubscriptionOffer(
    /** RevenueCat package identifier. */
    val id: String,
    val formattedPrice: String,
    /** ISO 8601 duration, e.g. "P1M" (monthly) or "P1Y" (annual). */
    val billingPeriod: String,
    val freeTrialDays: Int?
)
