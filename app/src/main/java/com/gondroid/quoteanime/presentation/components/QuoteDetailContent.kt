package com.gondroid.quoteanime.presentation.components

import com.gondroid.quoteanime.presentation.common.localizedText
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.tooling.preview.Preview
import com.gondroid.quoteanime.ui.theme.QuoteAnimeTheme
import com.gondroid.quoteanime.ui.theme.Didot
import com.gondroid.quoteanime.ui.theme.Fraunces
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.gondroid.quoteanime.R
import com.gondroid.quoteanime.domain.model.Quote
import com.gondroid.quoteanime.ui.theme.AccentPurple
import com.gondroid.quoteanime.ui.theme.HeartRed
import kotlinx.coroutines.delay

/**
 * Full-screen quote detail composable shared by HomeScreen and CatalogScreen.
 *
 * @param quote      The quote to display.
 * @param onBack     When non-null, a back arrow is shown in the top-start corner.
 *                   Pass null (default) to hide it (HomeScreen pager case).
 * @param onLike     Called on a double tap when the quote is not a favorite yet. A double tap
 *                   never removes the favorite; it only replays the heart.
 * @param modifier   Modifier applied to the root Box.
 * @param actions    Optional bottom-area slot rendered inside the Box at BottomCenter.
 *                   Use this to place action buttons (Favorite, Share, etc.).
 */
@Composable
fun QuoteDetailContent(
    quote: Quote,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
    onLike: () -> Unit = {},
    actions: @Composable (BoxScope.() -> Unit) = {}
) {
    val context = LocalContext.current
    var likeTaps by remember { mutableIntStateOf(0) }
    val currentOnDoubleTap by rememberUpdatedState {
        likeTaps++
        if (!quote.isFavorite) onLike()
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { currentOnDoubleTap() }) }
    ) {

        // ── Background: image from Cloudinary, or fallback drawable ──────────
        AsyncImage(
            model = ImageRequest.Builder(context)
                .data(
                    quote.imageUrl?.takeIf { it.isNotBlank() }?.optimizedForDisplay()
                        ?: R.drawable.onboarding_02
                )
                .crossfade(true)
                .build(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
            placeholder = painterResource(R.drawable.onboarding_02),
            error = painterResource(R.drawable.onboarding_02),
            fallback = painterResource(R.drawable.onboarding_02)
        )

        // ── Dark gradient overlay for text legibility ─────────────────────────
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Black.copy(alpha = 0.45f),
                            Color.Black.copy(alpha = 0.72f),
                            Color.Black.copy(alpha = 0.92f)
                        )
                    )
                )
        )

        // ── Optional back button (top-start) ──────────────────────────────────
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .statusBarsPadding()
                    .padding(8.dp)
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.cd_back),
                    tint = Color.White
                )
            }
        }

        // ── Quote text block (centered) ───────────────────────────────────────
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.Center)
                .padding(horizontal = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = quote.localizedText(),
                fontSize = 22.sp,
                lineHeight = 34.sp,
                fontFamily = Fraunces,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Normal,
                color = Color.White,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(32.dp))

            HorizontalDivider(
                modifier = Modifier.fillMaxWidth(0.2f),
                color = Color.White.copy(alpha = 0.35f),
                thickness = 1.dp
            )

            Spacer(modifier = Modifier.height(16.dp))

            Text(
                text = "— ${quote.author.orEmpty()}",
                fontSize = 14.sp,
                fontFamily = Didot,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.80f),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))

            val animeName = quote.anime?.uppercase().orEmpty()
            if (animeName.isNotBlank()) {
                Text(
                    text = animeName,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 2.sp,
                    color = AccentPurple.copy(alpha = 0.90f),
                    textAlign = TextAlign.Center
                )
            }
        }

        // ── Bottom actions slot ───────────────────────────────────────────────
        actions()

        LikeHeart(taps = likeTaps, modifier = Modifier.align(Alignment.Center))
    }
}

/** Big heart that pops and fades each time [taps] grows. Decorative: the button carries the state. */
@Composable
private fun LikeHeart(taps: Int, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(0f) }
    val alpha = remember { Animatable(0f) }

    LaunchedEffect(taps) {
        if (taps == 0) return@LaunchedEffect
        scale.snapTo(0.4f)
        alpha.snapTo(1f)
        scale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
        delay(250)
        alpha.animateTo(0f, tween(durationMillis = 250))
    }

    Icon(
        imageVector = Icons.Default.Favorite,
        contentDescription = null,
        tint = HeartRed,
        modifier = modifier
            .size(120.dp)
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
            }
    )
}

/**
 * Circular icon button used in the detail view actions row.
 * Shared between HomeScreen and CatalogScreen.
 */
@Composable
fun DetailActionButton(onClick: () -> Unit, content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .size(52.dp)
            .clip(CircleShape)
            .background(Color.White.copy(alpha = 0.15f)),
        contentAlignment = Alignment.Center
    ) {
        IconButton(onClick = onClick) { content() }
    }
}

// ── Previews ──────────────────────────────────────────────────────────────────

@Preview(name = "Detail — completa", showSystemUi = true)
@Composable
private fun PreviewQuoteDetailFull() {
    QuoteAnimeTheme {
        QuoteDetailContent(
            quote = Quote(
                id = "1",
                quote = "El poder no es nada si no tienes la voluntad de usarlo para proteger lo que amas.",
                author = "Roy Mustang",
                anime = "Fullmetal Alchemist: Brotherhood",
                isFavorite = false
            ),
            onBack = {}
        )
    }
}

@Preview(name = "Detail — favorita", showSystemUi = true)
@Composable
private fun PreviewQuoteDetailFavorite() {
    QuoteAnimeTheme {
        QuoteDetailContent(
            quote = Quote(
                id = "2",
                quote = "La gente muere cuando la matan.",
                author = "Shirō Emiya",
                anime = "Fate/stay night",
                isFavorite = true
            ),
            onBack = {}
        )
    }
}
