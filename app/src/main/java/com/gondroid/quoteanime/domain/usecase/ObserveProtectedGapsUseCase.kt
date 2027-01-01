package com.gondroid.quoteanime.domain.usecase

import com.gondroid.quoteanime.di.PremiumGate
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import javax.inject.Inject

/** Missed days per month the streak protector forgives right now (0 without Premium). */
class ObserveProtectedGapsUseCase @Inject constructor(
    private val premiumGate: PremiumGate,
    private val observePremiumStatus: ObservePremiumStatusUseCase
) {
    operator fun invoke(): Flow<Int> =
        observePremiumStatus().map(premiumGate::protectedGapsPerMonth).distinctUntilChanged()
}
