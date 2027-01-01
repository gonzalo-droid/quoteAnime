package com.gondroid.quoteanime.presentation.catalog

import androidx.annotation.StringRes
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Nightlight
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SelfImprovement
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.tooling.preview.Preview
import com.gondroid.quoteanime.ui.theme.QuoteAnimeTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gondroid.quoteanime.R
import com.gondroid.quoteanime.domain.model.AnimeSummary
import com.gondroid.quoteanime.domain.model.Quote
import com.gondroid.quoteanime.presentation.components.BannerAd
import com.gondroid.quoteanime.presentation.components.DetailActionButton
import com.gondroid.quoteanime.presentation.components.QuoteCard
import com.gondroid.quoteanime.presentation.components.QuoteDetailContent
import com.gondroid.quoteanime.presentation.home.createShareBitmap
import com.gondroid.quoteanime.presentation.home.shareQuoteAsBitmap
import com.gondroid.quoteanime.ui.theme.AccentPurple
import com.gondroid.quoteanime.ui.theme.BgDark
import com.gondroid.quoteanime.ui.theme.HeartRed
import kotlinx.coroutines.launch

// ── Emotion catalog definitions ───────────────────────────────────────────────

/**
 * [categoryId] is the value stored in the Realtime Database, so it stays in Spanish whatever the
 * device language; only [label] is shown.
 */
private data class EmotionOption(
    val categoryId: String,
    @param:StringRes val label: Int,
    val icon: ImageVector,
    val color: Color
)

private val emotions = listOf(
    EmotionOption("motivación",  R.string.emotion_motivation, Icons.Default.Bolt,            Color(0xFFFF8F00)), // i18n-ignore: RTDB id
    EmotionOption("lucha",       R.string.emotion_fight,      Icons.Default.Shield,          Color(0xFFD32F2F)),
    EmotionOption("tristeza",    R.string.emotion_sadness,    Icons.Default.WaterDrop,       Color(0xFF546E7A)),
    EmotionOption("amor",        R.string.emotion_love,       Icons.Default.Favorite,        Color(0xFFE91E63)),
    EmotionOption("amistad",     R.string.emotion_friendship, Icons.Default.People,          Color(0xFF388E3C)),
    EmotionOption("reflexión",   R.string.emotion_reflection, Icons.Default.Psychology,      Color(0xFF4527A0)), // i18n-ignore: RTDB id
    EmotionOption("soledad",     R.string.emotion_loneliness, Icons.Default.Nightlight,      Color(0xFF37474F)),
    EmotionOption("sacrificio",  R.string.emotion_sacrifice,  Icons.Default.SelfImprovement, Color(0xFF880E4F)),
    EmotionOption("esperanza",   R.string.emotion_hope,       Icons.Default.WbSunny,         Color(0xFFF57F17)),
    EmotionOption("orgullo",     R.string.emotion_pride,      Icons.Default.EmojiEvents,     Color(0xFFAD8000))
)

// ── Root composable ───────────────────────────────────────────────────────────

@Composable
fun CatalogScreen(
    onNavigateBack: () -> Unit,
    viewModel: CatalogViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val activity = context as? android.app.Activity
    val scope = rememberCoroutineScope()
    val adManager = viewModel.shareInterstitialManager

    // Pre-cargar el interstitial al entrar al catálogo
    androidx.compose.runtime.LaunchedEffect(Unit) { adManager.preload(context) }

    // Held here so the anime list keeps its position after opening one and coming back
    val animesListState = rememberLazyListState()

    // Internal back navigation (Detail → List → Selector; an anime's list → Animes → Selector)
    BackHandler(enabled = uiState.selectedQuote != null) { viewModel.onBackFromDetail() }
    BackHandler(enabled = uiState.selectedQuote == null && uiState.selectedFilter != null) {
        viewModel.onBackFromList()
    }

    when {
        uiState.selectedQuote != null -> {
            val quote = uiState.selectedQuote!!
            val heartScale by animateFloatAsState(
                targetValue = if (quote.isFavorite) 1.25f else 1f,
                animationSpec = spring(dampingRatio = 0.4f, stiffness = 500f),
                label = "heartScale"
            )
            val heartTint by animateColorAsState(
                targetValue = if (quote.isFavorite) HeartRed else Color.White.copy(alpha = 0.75f),
                animationSpec = tween(durationMillis = 200),
                label = "heartTint"
            )
            QuoteDetailContent(
                quote = quote,
                onBack = { viewModel.onBackFromDetail() },
                onLike = { viewModel.onToggleFavorite(quote) },
                actions = {
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Row(
                            modifier = Modifier.padding(bottom = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(24.dp)
                        ) {
                            DetailActionButton(onClick = { viewModel.onToggleFavorite(quote) }) {
                                Icon(
                                    imageVector = if (quote.isFavorite) Icons.Default.Favorite
                                                  else Icons.Default.FavoriteBorder,
                                    contentDescription = if (quote.isFavorite) stringResource(R.string.remove_favorite) else stringResource(R.string.add_favorite),
                                    tint = heartTint,
                                    modifier = Modifier.size(24.dp).scale(heartScale)
                                )
                            }
                            DetailActionButton(onClick = {
                                val doShare = {
                                    scope.launch {
                                        val bitmap = createShareBitmap(quote, context)
                                        shareQuoteAsBitmap(context, bitmap)
                                    }
                                    Unit
                                }
                                if (activity != null) adManager.onShareRequested(activity, doShare)
                                else doShare()
                            }) {
                                Icon(
                                    imageVector = Icons.Outlined.Share,
                                    contentDescription = stringResource(R.string.action_shared),
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Banner solo en el detalle de frase abierto desde el Catálogo — Home se mantiene limpio.
                        // Premium hides it entirely, per the "no ads" benefit.
                        if (!uiState.isPremium) {
                            BannerAd(modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            )
        }

        uiState.selectedFilter == CatalogFilter.Animes -> {
            CatalogListScaffold(
                title = stringResource(R.string.catalog_animes),
                isLoading = uiState.isLoading,
                isEmpty = uiState.isEmpty,
                onBack = { viewModel.onBackFromList() }
            ) { padding ->
                AnimeList(
                    animes = uiState.animes,
                    listState = animesListState,
                    onAnimeSelected = { viewModel.onFilterSelected(CatalogFilter.ByAnime(it)) },
                    modifier = Modifier.padding(padding)
                )
            }
        }

        uiState.selectedFilter != null -> {
            val filter = uiState.selectedFilter!!
            CatalogListContent(
                filterLabel = when (filter) {
                    is CatalogFilter.Favorites -> stringResource(R.string.catalog_favorites)
                    is CatalogFilter.All -> stringResource(R.string.catalog_all)
                    is CatalogFilter.Animes -> stringResource(R.string.catalog_animes)
                    is CatalogFilter.ByAnime -> filter.anime
                    // Resolved here, not stored in the filter: the label must follow the
                    // device language, and a filter restored from navigation only has the id.
                    is CatalogFilter.ByEmotion ->
                        emotions.firstOrNull { it.categoryId == filter.categoryId }
                            ?.let { stringResource(it.label) }
                            ?: filter.emotionLabel
                },
                quotes = uiState.quotes,
                isLoading = uiState.isLoading,
                isEmpty = uiState.isEmpty,
                onBack = { viewModel.onBackFromList() },
                onQuoteSelected = { viewModel.onQuoteSelected(it) },
                onToggleFavorite = { viewModel.onToggleFavorite(it) }
            )
        }

        else -> {
            CatalogSelectorContent(
                onNavigateBack = onNavigateBack,
                onFilterSelected = { viewModel.onFilterSelected(it) }
            )
        }
    }
}

// ── 1. Selector (hub) ─────────────────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogSelectorContent(
    onNavigateBack: () -> Unit,
    onFilterSelected: (CatalogFilter) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        stringResource(R.string.explore),
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Primary actions row: solid colour, so they stand apart from the tinted emotions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                PrimaryFilterCard(
                    label = stringResource(R.string.catalog_favorites),
                    icon = Icons.Default.Favorite,
                    color = HeartRed,
                    modifier = Modifier.weight(1f),
                    onClick = { onFilterSelected(CatalogFilter.Favorites) }
                )
                PrimaryFilterCard(
                    label = stringResource(R.string.catalog_animes),
                    icon = Icons.Default.LiveTv,
                    color = Color(0xFFFFB74D),
                    modifier = Modifier.weight(1f),
                    onClick = { onFilterSelected(CatalogFilter.Animes) }
                )
                PrimaryFilterCard(
                    label = stringResource(R.string.catalog_all),
                    icon = Icons.Default.GridView,
                    color = AccentPurple,
                    modifier = Modifier.weight(1f),
                    onClick = { onFilterSelected(CatalogFilter.All) }
                )
            }

            // Section divider
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.catalog_by_emotion),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 4.dp)
            )

            // Emotion grid (2 columns)
            emotions.chunked(2).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    row.forEach { emotion ->
                        EmotionCard(
                            emotion = emotion,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                onFilterSelected(
                                    CatalogFilter.ByEmotion(emotion.categoryId, emotion.categoryId)
                                )
                            }
                        )
                    }
                    // Pad odd rows
                    if (row.size == 1) Spacer(modifier = Modifier.weight(1f))
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun PrimaryFilterCard(
    label: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        onClick = onClick,
        modifier = modifier.height(112.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = color, contentColor = BgDark)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(32.dp)
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = 16.sp),
                modifier = Modifier.padding(horizontal = 6.dp)
            )
        }
    }
}

@Composable
private fun EmotionCard(
    emotion: EmotionOption,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .height(88.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = emotion.color.copy(alpha = 0.11f)),
        border = BorderStroke(1.dp, emotion.color.copy(alpha = 0.28f))
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = emotion.icon,
                contentDescription = null,
                tint = emotion.color,
                modifier = Modifier.size(26.dp)
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = stringResource(emotion.label),
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
        }
    }
}

// ── 2. Lists: animes and quotes ───────────────────────────────────────────────

@Composable
internal fun AnimeList(
    animes: List<AnimeSummary>,
    onAnimeSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    listState: LazyListState = rememberLazyListState()
) {
    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(animes, key = { it.name }) { anime ->
            AnimeCard(anime = anime, onClick = { onAnimeSelected(anime.name) })
        }
    }
}

@Composable
private fun AnimeCard(anime: AnimeSummary, onClick: () -> Unit) {
    val color = animeColor(anime.slug)
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.22f)),
        border = BorderStroke(1.dp, color.copy(alpha = 0.55f))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 76.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(color = color, shape = CircleShape, modifier = Modifier.size(12.dp)) {}
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = anime.name,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = pluralStringResource(
                        R.plurals.catalog_anime_quotes, anime.quoteCount, anime.quoteCount
                    ),
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.75f)
            )
        }
    }
}

@Composable
private fun CatalogListContent(
    filterLabel: String,
    quotes: List<Quote>,
    isLoading: Boolean,
    isEmpty: Boolean,
    onBack: () -> Unit,
    onQuoteSelected: (Quote) -> Unit,
    onToggleFavorite: (Quote) -> Unit
) {
    CatalogListScaffold(
        title = filterLabel,
        isLoading = isLoading,
        isEmpty = isEmpty,
        onBack = onBack
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(quotes, key = { it.id }) { quote ->
                QuoteCard(
                    quote = quote,
                    onToggleFavorite = onToggleFavorite,
                    modifier = Modifier.clickable { onQuoteSelected(quote) }
                )
            }
        }
    }
}

/** Top bar plus the loading and empty states every catalogue list shares. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CatalogListScaffold(
    title: String,
    isLoading: Boolean,
    isEmpty: Boolean,
    onBack: () -> Unit,
    content: @Composable (PaddingValues) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        title,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        when {
            isLoading -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MaterialTheme.colorScheme.primary)
                }
            }

            isEmpty -> {
                Box(
                    Modifier
                        .fillMaxSize()
                        .padding(padding),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = stringResource(R.string.catalog_empty_state),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(32.dp)
                    )
                }
            }

            else -> content(padding)
        }
    }
}

// ── Previews ──────────────────────────────────────────────────────────────────

// Datos de muestra reutilizables en todos los previews
private val sampleQuote = Quote(
    id = "1",
    quote = "El que no arriesga no gana. Yo siempre seré el Rey de los Piratas.",
    author = "Monkey D. Luffy",
    anime = "One Piece",
    categories = listOf("motivación", "orgullo"),
    imageUrl = null,
    isFavorite = false
)

private val sampleQuotes = listOf(
    sampleQuote,
    Quote(
        id = "2",
        quote = "No mires atrás. Si lo haces ya has perdido.",
        author = "Levi Ackerman",
        anime = "Attack on Titan",
        categories = listOf("lucha"),
        isFavorite = true
    ),
    Quote(
        id = "3",
        quote = "La oscuridad no puede expulsar a la oscuridad. Solo la luz puede hacer eso.",
        author = "Naruto Uzumaki",
        anime = "Naruto",
        categories = listOf("esperanza"),
        isFavorite = false
    )
)

// ── Vista 1: Selector (hub) ───────────────────────────────────────────────────

@Preview(name = "Selector — hub de exploración", showBackground = true)
@Composable
private fun PreviewCatalogSelector() {
    QuoteAnimeTheme {
        CatalogSelectorContent(
            onNavigateBack = {},
            onFilterSelected = {}
        )
    }
}

@Preview(name = "Lista de animes", showBackground = true, backgroundColor = 0xFF0C0C1E)
@Composable
private fun PreviewAnimeList() {
    QuoteAnimeTheme {
        AnimeList(
            animes = listOf(
                AnimeSummary("Attack on Titan", "attack-on-titan", 31),
                AnimeSummary("Chainsaw Man", "chainsaw-man", 1),
                AnimeSummary("Naruto", "naruto", 32)
            ),
            onAnimeSelected = {}
        )
    }
}

// ── Vista 2: Lista de quotes ──────────────────────────────────────────────────

@Preview(name = "Lista — con frases", showBackground = true)
@Composable
private fun PreviewCatalogListWithQuotes() {
    QuoteAnimeTheme {
        CatalogListContent(
            filterLabel = "Motivación",
            quotes = sampleQuotes,
            isLoading = false,
            isEmpty = false,
            onBack = {},
            onQuoteSelected = {},
            onToggleFavorite = {}
        )
    }
}

@Preview(name = "Lista — cargando", showBackground = true)
@Composable
private fun PreviewCatalogListLoading() {
    QuoteAnimeTheme {
        CatalogListContent(
            filterLabel = "Amor",
            quotes = emptyList(),
            isLoading = true,
            isEmpty = false,
            onBack = {},
            onQuoteSelected = {},
            onToggleFavorite = {}
        )
    }
}

@Preview(name = "Lista — sin resultados", showBackground = true)
@Composable
private fun PreviewCatalogListEmpty() {
    QuoteAnimeTheme {
        CatalogListContent(
            filterLabel = "Soledad",
            quotes = emptyList(),
            isLoading = false,
            isEmpty = true,
            onBack = {},
            onQuoteSelected = {},
            onToggleFavorite = {}
        )
    }
}

@Preview(name = "Lista — Favoritos", showBackground = true)
@Composable
private fun PreviewCatalogListFavorites() {
    QuoteAnimeTheme {
        CatalogListContent(
            filterLabel = "Favoritos",
            quotes = sampleQuotes.filter { it.isFavorite },
            isLoading = false,
            isEmpty = false,
            onBack = {},
            onQuoteSelected = {},
            onToggleFavorite = {}
        )
    }
}

// ── Vista 3: Detalle full-screen ──────────────────────────────────────────────

@Preview(name = "Detail — sin favorito", showSystemUi = true)
@Composable
private fun PreviewQuoteDetail() {
    QuoteAnimeTheme {
        QuoteDetailContent(
            quote = sampleQuote,
            onBack = {}
        )
    }
}

@Preview(name = "Detail — con favorito activo", showSystemUi = true)
@Composable
private fun PreviewQuoteDetailFavorite() {
    QuoteAnimeTheme {
        QuoteDetailContent(
            quote = sampleQuote.copy(isFavorite = true),
            onBack = {}
        )
    }
}

// ── Componentes individuales ──────────────────────────────────────────────────

@Preview(name = "Card — Favoritos", showBackground = true, widthDp = 180, heightDp = 120)
@Composable
private fun PreviewPrimaryFilterCardFavorites() {
    QuoteAnimeTheme {
        PrimaryFilterCard(
            label = stringResource(R.string.catalog_favorites),
            icon = Icons.Default.Favorite,
            color = HeartRed,
            onClick = {}
        )
    }
}

@Preview(name = "Card — Emoción Amor", showBackground = true, widthDp = 180, heightDp = 110)
@Composable
private fun PreviewEmotionCardAmor() {
    QuoteAnimeTheme {
        EmotionCard(
            emotion = EmotionOption(
                categoryId = "amor",
                label = R.string.emotion_love,
                icon = Icons.Default.Favorite,
                color = Color(0xFFE91E63)
            ),
            onClick = {}
        )
    }
}
