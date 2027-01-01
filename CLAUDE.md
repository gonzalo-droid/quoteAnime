# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Build Commands

```bash
./gradlew build                  # Full build
./gradlew assembleDebug          # Debug APK
./gradlew assembleRelease        # Release APK
./gradlew test                   # Unit tests
./gradlew connectedAndroidTest   # Instrumented tests (requires device/emulator)
./gradlew test --tests "com.gondroid.quoteanime.data.repository.QuoteRepositoryImplTest"  # Single test class
```

## Project Overview

Motivational anime quotes Android app. Quotes come from **Firebase Realtime Database** (not Firestore). Users save quotes to **favorites**, stored locally in **Room**. It also ships **Mi Rutina**, a habit tracker (Room), and a **Premium** subscription sold through Google Play Billing. Notifications via WorkManager, three home-screen widgets via Glance, ads via AdMob.

- **Language**: Kotlin | **UI**: Jetpack Compose + Material3
- **minSdk**: 24, **targetSdk**: 36, **compileSdk**: 36
- **Package**: `com.gondroid.quoteanime`
- **DI**: Hilt | **DB**: Room v6 (favorites + habits) | **Remote**: Firebase RTDB | **Preferences**: DataStore | **Widgets**: Glance | **Billing**: RevenueCat `purchases` 11.5.0 (brings Play Billing 9.1.0) | **Ads**: AdMob

> **Firebase**: `google-services.json` lives in `app/src/` (not `app/`) and **is committed**. Realtime Database must be enabled in the Firebase project.

## Realtime Database Schema

```
/quotes/{index}        → id: Long, quote: String (español), quoteEn?: String (inglés), author: String, anime: String, categories: [String] (emociones), animeSlug?, size?
/habitTemplates/{id}   → title (string-resource key), iconKey, order, themeColorIndex?, themeKey?, isPremiumOnly
/imagenes              → fetched once by QuoteRemoteDataSource
```

A quote is classified two ways, and they must not be mixed (a build did, and the Settings "Animes" selector listed emotions):

- **Anime** (`anime`): the Settings anime list is **derived** from the distinct `anime` values (`GetAnimesUseCase`, sorted like iOS) — there is no `/animes` or `/categories` node. The selection (`UserPreferences.selectedCategoryIds`, a legacy name kept for the DataStore key and iOS parity) holds **anime names** and filters Home, notifications and the widget via `Quote.isFromAnimes` / `pickRandomFromAnimes` (`domain/model/AnimeSelection.kt`). Saved values that name no anime are dropped and saved back (`ReconcileAnimeSelectionUseCase`); if none survive, the selection becomes empty = every anime.
- **Emotion** (`categories`): every production quote carries a list like `["motivación", "reflexión"]` (Spanish RTDB ids). Only the Catalogue's `ByEmotion` filter reads it (`GetQuotesByCategoryUseCase` → `Quote.hasEmotion`); the emotion chips are a fixed list in `CatalogScreen`.

**Quote text by language**: `Quote.textFor(locale)` shows `quote` in Spanish and `quoteEn` in any other language, falling back to `quote` when `quoteEn` is null or blank. Read the language from the configuration (`presentation/common/QuoteText.kt`: `localizedText()` in Compose, `Context.quoteText()` elsewhere), never from `quote` directly. Favorites keep only the Spanish text in Room; `getFavorites` takes `quoteEn` from RTDB by id (no Room migration). The quote widget stores both texts (`QUOTE_TEXT`, `QUOTE_TEXT_EN`) and picks one when it draws.

If `/habitTemplates` is empty or missing, the habit editor falls back to the local `DefaultHabitTemplates.ALL`.

## Architecture

Single-module, Clean Architecture with MVVM in the presentation layer.

```
com.gondroid.quoteanime/
├── data/
│   ├── local/db/                  # Room v6: dao/ (FavoriteQuote, Habit, HabitCompletion), entity/, migrations
│   ├── local/datastore/           # UserPreferencesDataStore — prefs, onboarding flags, IS_PREMIUM
│   ├── remote/                    # Quote + HabitTemplate RTDB sources (callbackFlow), RevenueCatClient, dto/
│   └── repository/                # Quote, UserPreferences, Habit, Billing implementations
├── domain/                        # model/, repository/ (interfaces), usecase/
├── presentation/
│   ├── navigation/                # AppNavGraph, Screen sealed class
│   ├── splash/ onboarding/ home/ catalog/ settings/
│   ├── routine/                   # Mi Rutina
│   ├── subscription/              # Paywall
│   ├── widget/                    # HabitWidgetConfigureActivity
│   └── ads/ components/ common/ web/
├── worker/                        # 5 workers — see Notification & Widget sections
├── widget/                        # 3 Glance widgets
├── notification/                  # NotificationHelper, schedulers, HabitReminderReceiver
├── analytics/                     # RoutineAnalytics (Firebase Analytics)
└── di/                            # AppModule, DatabaseModule, RepositoryModule, PremiumGate
```

`PremiumGate` lives in `di/`, not `domain/` — it holds the plan limits.

## Domain Use Cases

| Use Case | Description |
|---|---|
| `GetAnimesUseCase` | Flow of distinct anime names (`anime` field), sorted — the Settings selector |
| `ReconcileAnimeSelectionUseCase` | Drops saved selection values that name no anime and saves the result (Home and Settings) |
| `GetQuotesByCategoryUseCase` | Flow of quotes tagged with an **emotion** (`categories`), with `isFavorite` merged from Room — Catalogue |
| `GetRandomQuoteUseCase` | Suspend — random quote of the anime selection (stale selection = all); used by the notification and widget workers |
| `GetFavoriteQuotesUseCase` | Flow of locally saved favorites |
| `ToggleFavoriteUseCase` | Adds or removes favorite based on `quote.isFavorite` |
| `GetAllQuotesUseCase` | Flow of every quote, `isFavorite` merged from Room — feeds Home |
| `UpdateUserPreferencesUseCase` | Writes the anime selection (`setSelectedAnimes`), time window, frequency, enabled flag, widget settings to DataStore |

33 use cases in total. Beyond quotes: habits (`Create/Update/Archive/Unarchive/Delete`, `ToggleHabitCompletion`, `CalculateStreak`, `GetGlobalStreak`, `GetHabitTemplates`), billing (`GetSubscriptionOffers`, `LaunchSubscriptionPurchase`, `ObservePurchaseEvents`, `RestorePurchases`, `SyncEntitlement`, `GetManageSubscriptionUrl`), premium (`Observe/SetPremiumStatus`) and flags (`Get/SetOnboardingCompleted`, `IsRoutineIntroSeen`/`SetRoutineIntroSeen`).

## Key Wiring

- **`isFavorite` merging**: `QuoteRepositoryImpl.getAllQuotes` uses `combine()` (and `getQuotesByCategory` filters its output by emotion) to merge the RTDB Flow with `FavoriteQuoteDao.getFavoriteIds()`, so the UI always has an up-to-date favorite state without extra calls.
- **Application class**: `QuoteAnimeApplication` — `@HiltAndroidApp`, implements `Configuration.Provider` to inject `HiltWorkerFactory` into WorkManager (manual init). The `WorkManagerInitializer` startup provider is removed in the manifest to avoid double-init.
- **Hilt + WorkManager**: Workers must use `@HiltWorker` + `@AssistedInject`.
- **Navigation**: `AppNavGraph` uses a `sealed class Screen(route)` pattern. Screens receive navigation lambdas, not the NavController directly.
- **Repository binding**: `RepositoryModule` uses `@Binds` (abstract module) — keep it abstract, not `object`.
- **Startup** (`QuoteAnimeApplication.onCreate`): ads start only if a saved consent allows it (`AdsConsentManager.startAdsIfAllowed` → `AdsInitializer`, off the main thread), widget update scheduling, routine widget daily refresh, then `syncPremiumEntitlement()` → `SyncEntitlementUseCase`. The Premium entitlement is re-synced from Play on **every** start.
- **Startup routing**: `SplashViewModel` reads `GetOnboardingCompletedUseCase` and routes to `Onboarding` or `Home`.
- **Deep links (widgets, notifications)**: `MainActivity` is `launchMode="singleTop"` and every intent to it uses `AppDeepLink.LAUNCH_FLAGS` (`NEW_TASK | CLEAR_TOP | SINGLE_TOP`, never `CLEAR_TASK`) — a tap with the app open arrives via `onNewIntent` → `DeepLinkRouter`. `AppDeepLink.fromLaunch` ignores intents flagged `FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY` (reopen from Recents). Free-text route args go through `encodeRouteArg`; Navigation decodes them, so destinations must **not** decode again. `MainActivityLaunchTest` pins the manifest and the flags.
- **App language** (`presentation/settings/AppLanguage.kt`): Settings › Language (Android 13+ only) sets the per-app locale through `LocaleManager`; `res/xml/locales_config.xml` (wired as `android:localeConfig`) must list the same languages as the `values-*` folders — `AppLanguageTest` checks it. No AppCompat: below 13 the section is hidden. `QuoteAnimeApplication.onConfigurationChanged` redraws the three Glance widgets when the locale changes, since a widget keeps its last-drawn views. `Locale.getDefault()` follows the app locale on 13+.
- **Ad consent (UMP)**: `AdsConsentManager` (`presentation/ads/`) runs Google's User Messaging Platform from `MainActivity.onCreate`: it refreshes the consent status, shows the form where the law requires it (configured in AdMob → Privacy & messaging) and only then starts the ads SDK. The banner and the interstitial wait for `AdsInitializer`, so no ad is requested before consent allows it. Settings shows "Ad privacy options" when UMP says the user must be able to change their choice.
- **Crashlytics**: collects in release only (`firebase_crashlytics_collection_enabled` manifest placeholder; `-PquoteAnime.crashlytics=true` turns it on in debug). Non-fatals go through `CrashReporter` (`data/analytics/`, tag `source`): billing, the quote notification worker's `attempt { }` and RTDB `onCancelled`. The release build uploads the R8 mapping (`uploadCrashlyticsMappingFileRelease`).
- **Premium gating**: `PremiumGate.maxActiveHabits(isPremium)` — `FREE_HABIT_LIMIT = 3`. The entitlement flag is `IS_PREMIUM` in DataStore; ads are hidden when it is set.
- **Payments are switched off** (`PremiumGate.PAYMENTS_ENABLED = false`) until `premium_subscription` exists in Play Console: the Settings premium row and the Mi Rutina upgrade button are hidden, habits are unlimited and `GetHabitTemplatesUseCase` strips `isPremiumOnly`. `isPremium` itself is untouched, so ads still show. iOS has the same switch (`PremiumConfig.paymentsEnabled`). Tests that exercise the paid plan build `PremiumGate(paymentsEnabled = true)`.

## HomeScreen & CatalogScreen

### HomeScreen
- Feed full-screen con `VerticalPager`, una frase por página, alimentado por `GetAllQuotesUseCase` (con `isFavorite` ya mergeado desde Room) y **filtrado por los animes elegidos en Ajustes** (`selectedCategoryIds` = nombres de anime, vacío = todos; regla `Quote.isFromAnimes` sobre el campo `anime`, igual que iOS; valores guardados que no son un anime se descartan con `ReconcileAnimeSelectionUseCase`). El pager se reinicia al cambiar la selección
- El toggle de favorito usa `ToggleFavoriteUseCase`; Room emite y el flow lo propaga al UI sin setState manual
- `Screen.Home` acepta `home?quoteId={quoteId}`: el widget de frase abre el feed posicionado en esa frase
- Recibe `onNavigateToCatalog: (categoryId: String?) -> Unit` (no el NavController)

### CatalogScreen
- Filtros: `CatalogFilter` sealed class — `Favorites`, `All`, `Animes` (la lista de animes), `ByAnime(anime)`, `ByEmotion(categoryId)`
- `CatalogViewModel` usa `flatMapLatest` sobre `_selectedFilter: CatalogFilter?`: `Favorites` → `getFavoriteQuotes()` (Room), `All`/`ByAnime` → `getAllQuotes()`, `ByEmotion` → `getQuotesByCategory()` (RTDB), y `null`/`Animes` → **lista vacía** (ya no significa "favoritos"; los animes llegan por `animesFlow`, `null` = aún cargando). El cambio de filtro es instantáneo porque Kotlin Flows cancelan el anterior
- Explorar por anime no toca la selección de Ajustes. El selector muestra las portadas de los 10 animes con más frases (`featured()`, imagen de `/imagenes`) y "Ver todos" abre `Animes`. Volver desde `ByAnime` lleva a donde se abrió (`animeOrigin`). El color de cada anime sale de `AnimeColors.kt` por `animeSlug` (morado si falta); iOS repite la lista en `AnimeSummary.swift`
- El filtro inicial viene de `SavedStateHandle` — permite navegar desde Home con categoría preseleccionada
- `key = { it.id }` en `LazyColumn` evita recomposiciones innecesarias al hacer toggle de favorito

### Componentes compartidos
- `QuoteCard` (`presentation/components/`) — card reutilizable con texto, autor e `IconButton` de favorito; `maxLines` configurable

### Navegación actualizada
- `Screen.Catalog` tiene `routeWithArg = "catalog?categoryId={categoryId}"` con argumento nullable
- `Screen.Home` tiene `routeWithArg = "home?quoteId={quoteId}"` (deep link desde el widget)
- Destinos: `Splash`, `Onboarding`, `Home`, `Catalog`, `Settings`, `WidgetTutorial`, `Routine`, `HabitEditor`, `HabitDetail`, `Paywall`, `WebView`
- `HomeScreen` recibe `onNavigateToCatalog: (categoryId: String?) -> Unit` (no el NavController directamente)

## Settings Screen (Personalización)

**Estado**: `SettingsUiState` — data class con todas las preferencias + `toUserPreferences()` helper + `allAnimesSelected` computed property.

**ViewModel** (`SettingsViewModel`): combina `GetAnimesUseCase` + `GetUserPreferencesUseCase` + `ObservePremiumStatusUseCase` con `combine()` y limpia la selección guardada con `ReconcileAnimeSelectionUseCase` cuando llega la lista. Cada acción escribe en DataStore **y** reprograma el scheduler con el estado nuevo (no espera al flow reactivo para evitar race conditions).

| Acción ViewModel | Comportamiento |
|---|---|
| `onAnimeToggled(anime)` | Toggle en `selectedAnimes` (se guarda como `selectedCategoryIds`), reschedula si notificaciones ON |
| `onSelectAllAnimes()` | Vacía la selección (= todos los animes) |
| `onNotificationsEnabled()` | Persiste + schedula — llamado desde la Screen tras confirmar el permiso |
| `onNotificationsDisabled()` | Persiste + cancela worker |
| `onTimeRangeChanged(startH, startM, endH, endM)` | Persiste la ventana horaria + reschedula |
| `onFrequencyChanged(timesPerDay)` | Persiste + reschedula con nueva frecuencia (1–10 por día) |
| `onWidgetSizeChanged(size)` | Persiste + `widgetScheduler.triggerImmediateUpdate()` |
| `onWidgetUpdateTimesChanged(times)` | Persiste + `widgetScheduler.schedule(times)` |
| `onTestNotification()` | Encola `QuoteNotificationWorker` una vez. Ninguna pantalla lo llama hoy |
| `onPermissionDeniedPermanently()` | Marca flag en UiState para deshabilitar el switch |

**Flujo de permiso `POST_NOTIFICATIONS` (API 33+)**: la Screen gestiona el `rememberLauncherForActivityResult` y solo llama a `viewModel.onNotificationsEnabled()` si el permiso es concedido. Si es denegado definitivamente, muestra un `Snackbar` con acción que abre los ajustes del sistema.

**UI**:
- Animes: `FilterChip`s en un `FlowRow` con "Todos los animes"; selección múltiple de **nombres de anime** (campo `anime`, nunca las emociones de `categories`), vacía = todos (`allAnimesSelected`). Afecta feed de Inicio, notificaciones y widget. La lista carga aparte (`animesLoading`): el resto de Ajustes no la espera (sin red el listener de RTDB no responde)
- Notificaciones: `Switch` en `ListItem`; cuando ON aparecen ventana horaria y frecuencia
- Ventana horaria: inicio y fin, cada uno con Material3 `TimePicker`
- Frecuencia: `Slider` de 1 a 10 (veces por día). Refrescos del widget: `Slider` de 1 a 8
- El enum `NotificationFrequency` (3 valores) es **código muerto**: nada lo usa, la preferencia es un `Int`

## Widget (Glance API)

| Clase | Responsabilidad |
|---|---|
| `QuoteWidget` | `GlanceAppWidget` — UI declarativa con Glance Composables; lee estado de `PreferencesGlanceStateDefinition`; 3 estados: loading / error / quote |
| `QuoteWidgetReceiver` | `GlanceAppWidgetReceiver` — recibe `APPWIDGET_UPDATE` del sistema; encola `UpdateQuoteWidgetWorker` |
| `RefreshQuoteAction` | `ActionCallback` — ejecutado al tocar el botón refresh; muestra loading y encola el worker |
| `UpdateQuoteWidgetWorker` | `CoroutineWorker + @HiltWorker` — obtiene frase con `GetRandomQuoteUseCase` (RTDB, filtrada por la selección de animes); actualiza estado de **todas** las instancias del widget; marca error si falla |
| `QuoteWidgetState` | Claves `Preferences`: `QUOTE_TEXT`, `QUOTE_AUTHOR`, `QUOTE_ID`, `QUOTE_ANIME`, `IS_LOADING`, `HAS_ERROR`, `BACKGROUND_IMAGE_URI` |

**Flujo de actualización**: `onUpdate / RefreshQuoteAction` → `UpdateQuoteWidgetWorker` → `updateAppWidgetState()` → `QuoteWidget().update()` → recomposición de Glance

**Múltiples instancias**: `UpdateQuoteWidgetWorker` itera sobre todos los `glanceIds` de `GlanceAppWidgetManager` para actualizar cada widget independientemente.

**Nota sobre lock screen**: Los widgets de pantalla de bloqueo fueron eliminados en Android 5.0 (API 21). Con minSdk 24, no son posibles. Las notificaciones cubren ese caso de uso. `widgetCategory="home_screen"` en el XML es correcto.

**Widgets de Mi Rutina**: `RoutineSummaryWidget` (todos los hábitos activos) y `HabitWidget` (uno por instancia). El hábito de cada `HabitWidget` se elige en `HabitWidgetConfigureActivity` al agregarlo — la única Activity de configuración de widget de la app. Se actualizan con `UpdateRoutineSummaryWidgetWorker` y `UpdateHabitWidgetWorker`; `RoutineWidgetScheduler` agenda el refresco diario.

## Notification & WorkManager System

| Clase | Responsabilidad |
|---|---|
| `NotificationHelper` | Crea los canales (`quote_notifications`, `habit_reminders`), construye y muestra la notificación con `BigTextStyle` |
| `NotificationScheduler` | Encola **un** `OneTimeWorkRequest` único (`quote_notification_next`, `REPLACE`) con delay hasta el próximo horario de `QuoteNotificationSlotCalculator`, con red requerida. Cada `schedule()` cancela además el periódico viejo (`quote_notification_work`) — así migran solas las instalaciones anteriores |
| `HabitReminderScheduler` | Un `OneTimeWorkRequest` único por hábito (`ExistingWorkPolicy.REPLACE`) → `HabitReminderWorker`; `NextReminderCalculator` calcula el próximo disparo |
| `HabitReminderReceiver` | Maneja la acción "Done" de la notificación de recordatorio |
| `QuoteNotificationWorker` | `CoroutineWorker` + `@HiltWorker`; muestra la notificación si está dentro de la ventana (con 30 min de gracia al final) y **encadena el próximo horario** llamando a `NotificationScheduler.schedule()` como último paso — también al fallar, nunca al reintentar. Reintenta hasta 3 veces |

**Flujo de scheduling**: `SettingsViewModel` → `NotificationScheduler.schedule(prefs)` → `enqueueUniqueWork(REPLACE)` → `QuoteNotificationWorker.doWork()` → `NotificationHelper.showQuoteNotification()` → `NotificationScheduler.schedule(prefs)` (próximo horario)

**Reparto de horarios**: `QuoteNotificationSlotCalculator` (puro, con tests) reparte N notificaciones de punta a punta en la ventana — 3 por día en 08:00–22:00 → 08:00, 15:00, 22:00. Soporta ventanas que cruzan la medianoche (22:00–02:00) e interpreta inicio == fin como 24 h.

**No usar `runCatching` en el worker**: atrapa también la cancelación, y un worker cancelado porque el usuario apagó las notificaciones seguiría y encadenaría el próximo horario. Por eso existe `attempt { }`, que relanza `CancellationException`.

**Por qué NO se usa `SCHEDULE_EXACT_ALARM`**: WorkManager (vía `JobScheduler`/`AlarmManager`) nunca adelanta, solo atrasa; para frases motivacionales ese margen es aceptable y evita el diálogo de permiso especial de Android 12+. El margen de gracia de 30 min del worker existe justamente por esos atrasos.

**WorkManager y reinicios**: WorkManager registra su propio `BroadcastReceiver` para `BOOT_COMPLETED` internamente. El permiso `RECEIVE_BOOT_COMPLETED` en el manifest es suficiente — no hace falta un `BootReceiver` propio.

## Permissions (AndroidManifest)

| Permission | Why |
|---|---|
| `POST_NOTIFICATIONS` | Requerido en API 33+ para mostrar notificaciones |
| `RECEIVE_BOOT_COMPLETED` | WorkManager lo usa internamente para reprogramar tras reinicio |

## Mi Rutina (habit tracker)

- Room: `HabitEntity` + `HabitCompletionEntity`; las completions tienen `ForeignKey` a hábitos con `onDelete = CASCADE` — borrar un hábito borra su historial
- Hábitos archivables y restaurables; los activos están limitados por `PremiumGate` (3 en plan gratis)
- Plantillas temáticas desde `/habitTemplates` en RTDB, con fallback local `DefaultHabitTemplates.ALL`; todas gratis (`isPremiumOnly` sigue soportado para las remotas)
- Rachas: `CalculateStreakUseCase` (por hábito) y `GetGlobalStreakUseCase`

## Premium & Billing

- Producto de suscripción: `premium_subscription` (declarado en `BillingRepository`). Debe existir en Play Console con al menos un base plan, si no el paywall queda sin planes
- `BillingRepositoryImpl` usa RevenueCat a través de `RevenueCatClient` (entitlement `premium`); RevenueCat valida y reconoce las compras. Una consulta fallida nunca escribe `IS_PREMIUM`
- El SDK no arranca con los pagos apagados ni sin clave. Claves públicas en `~/.gradle/gradle.properties`: `QUOTEANIME_REVENUECAT_KEY` (Play, release; el build falla si es una `test_`) y `QUOTEANIME_REVENUECAT_TEST_KEY` (Test Store, solo debug)
- Probar compras sin Play: `./gradlew installDebug -PquoteAnime.payments=true` enciende los pagos en debug (`PremiumGate.PAYMENTS_ON`) contra la Test Store de RevenueCat (proyecto AnimeQuotes). `PAYMENTS_ENABLED` sigue siendo el interruptor publicado
- Premium: sin anuncios, hábitos ilimitados, agregar widgets por hábito, estadísticas (`presentation/stats`, `GetRoutineStatsUseCase`) y protector de racha (`ObserveProtectedGapsUseCase`)
- El entitlement se guarda en DataStore (`IS_PREMIUM`) y se re-sincroniza con RevenueCat en cada arranque y al volver al frente

## Zonas peligrosas

- **Migraciones de Room**: la DB es v6 con `exportSchema = true` (schemas en `app/schemas/`). `DatabaseModule` registra `MIGRATION_4_5` y `MIGRATION_5_6`, y solo permite reset destructivo desde las versiones 1–3. **Subir la versión exige escribir `MIGRATION_6_7`**: sin ella, los usuarios en v6 no tienen camino y la app crashea al abrir la DB. La 4→5 existe para no borrar los favoritos de usuarios reales.
- **AdMob**: los ad unit IDs son `buildConfigField` por build type en `app/build.gradle.kts` (debug = IDs de prueba de Google, release = producción). El application ID es `meta-data` en el manifest. Para capturas de tienda, `./gradlew installDebug -PquoteAnime.showAds=false` apaga todos los anuncios en debug (`BuildConfig.SHOW_ADS`, siempre `true` en release): no arranca el SDK ni se pide el consentimiento.

## Convenciones

- Commits: Conventional Commits con ámbito cuando aplica (`feat(routine):`, `fix(billing):`, `docs:`)
- `CHANGELOG.md` es el historial de versiones; el README solo enlaza a él
- Versión en `app/build.gradle.kts` (`versionName` / `versionCode`)

<!-- project-memory: rev=caff5b2 date=2026-09-18 -->
