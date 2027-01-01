# Premium con RevenueCat

Aprobado el 2026-12-01. Versión objetivo: 1.3.0, la próxima que se publica en ambas tiendas. La 1.2.1 (Android) y la 1.2.2 (iOS) no salen por separado: sus cambios van en la 1.3.0.

**Por qué:** vender una suscripción mensual o anual en ambas apps sin servidor propio.

## Enfoques
1. Todo nativo (Play Billing + StoreKit): sin terceros; validación en el teléfono y dos códigos.
2. **RevenueCat + paywall propio (elegido):** valida en servidor, panel único y conserva el diseño.
3. RevenueCat + su paywall: descartado, no respeta el diseño. El modo solo observador, también: obliga a mantener las compras actuales.

Costo: 0 hasta 2.500 USD/mes; al llegar, 1 % de todo el mes.

## Alcance
- **Planes:** mensual y anual, un entitlement `premium`. Precios y prueba salen de la tienda. Play: `premium_subscription` con dos base plans. Apple: `premium_subscription` y `premium_subscription_annual` en un grupo.
- **Sin red:** vale el último estado conocido; una consulta fallida nunca quita Premium.
- **Anuncios:** Premium no ve ninguno.
- **Rutinas:** 3 gratis. Quien tiene más las conserva, pero no crea otras.
- **Widgets:** resumen gratis, por hábito Premium. El ya puesto se conserva. iOS no puede impedir agregarlo: muestra un candado.
- **Temas:** todos gratis; salen del paywall.
- **Estadísticas:** semana, mes y año; días cumplidos, porcentaje, mejor racha y comparación. Sin migrar Room.
- **Protector de racha:** perdona hasta 2 días sueltos por mes y hábito; dos seguidos rompen. No marca el día. Sin Premium, la racha se recalcula sin él.
- **Paywall:** "Restaurar compras", privacidad y términos.

## Decisiones técnicas (propuestas por el implementador)
- Con pagos apagados RevenueCat no se configura, y estadísticas y protector quedan ocultos.
- La comparación usa el mismo tramo del período anterior (lunes a miércoles contra lunes a miércoles).
- Estadísticas: solo hábitos activos, porque un archivado no guarda cuándo se archivó. Semana de lunes a domingo.
- La racha global no se protege: el límite es por hábito y ninguna pantalla la muestra.
- Clave pública por propiedad de Gradle `QUOTEANIME_REVENUECAT_KEY`; sin ella no hay planes.

## Fuera de alcance
Tarjetas para compartir, personalizar el widget de frases, íconos, respaldo en la nube, compartir la suscripción entre Android y iPhone.
