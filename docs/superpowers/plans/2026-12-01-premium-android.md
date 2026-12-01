# Premium Android Implementation Plan

**Goal:** Premium con RevenueCat en Android, con los pagos todavía apagados.
**Architecture:** `BillingRepository` conserva su lugar y cambia de implementación; `PremiumGate` sigue siendo el único sitio con reglas de plan.
**Tech Stack:** purchases 11.5.0, Hilt, Room, Compose.
**Spec:** `docs/superpowers/specs/2026-12-01-premium-revenuecat-design.md`
**Ejecución:** en una sola sesión, tarea por tarea, en `feature/premium`.

## Global Constraints
- `PremiumGate.PAYMENTS_ENABLED` sigue en `false`. Room sigue en v6. Textos en `values` y `values-es`.

## Review Focus
- Sin red al arrancar: no se toca el entitlement.
- Pago pendiente: no da Premium y avisa.
- Mes que cambia entre dos huecos: cada mes tiene su cupo.
- Hábito creado a mitad del período: los días previos no cuentan como fallados.
- Período sin días esperados: 0 %, sin dividir entre cero.

### Task 1: RevenueCat
Interfaces: `BillingRepository.start()`, `queryOffers()`, `launchPurchaseFlow(activity, offer)`, `suspend restorePurchases(): RestoreResult`. `SubscriptionOffer(id, formattedPrice, billingPeriod, freeTrialDays)`.
- [ ] Tests de `BillingRepositoryImpl` sobre `RevenueCatClient` simulado; implementar.
- [ ] Borrar el reconocimiento manual de compras (lo hace RevenueCat) y sus tests.
- [ ] Paywall: período del plan, restaurar, beneficios.

### Task 2: Límites, temas y widget
Interfaces: `PremiumGate.canAddHabitWidget(isPremium)`, `hasPremiumFeatures(isPremium)`, `protectedGapsPerMonth(isPremium)`.
- [ ] Tests de `PremiumGate`; widget nuevo bloqueado, ya configurado permitido; temas sin candado.

### Task 3: Protector de racha
Interfaces: `CalculateStreakUseCase(dates, today, protectedGapsPerMonth = 0)`.
- [ ] Tests: 1 hueco, 2 huecos, tercer hueco, dos días seguidos, cambio de mes, ayer fallado.

### Task 4: Estadísticas
Interfaces: `GetRoutineStatsUseCase(period: StatsPeriod, today): Flow<RoutineStats>`.
- [ ] Tests: semana, hábito nuevo, rango vacío, comparación, mejor racha. Pantalla y entrada en Mi Rutina.
