package com.gondroid.quoteanime.presentation.catalog

import androidx.compose.ui.graphics.Color
import com.gondroid.quoteanime.ui.theme.AccentPurple

/** Characteristic colour of each anime, by `animeSlug`. iOS keeps the same list. */
private val animeColors = mapOf(
    "assassination-classroom" to Color(0xFFFFD54F),
    "attack-on-titan" to Color(0xFFA1887F),
    "black-clover" to Color(0xFF4CAF50),
    "bleach" to Color(0xFFFF7A1A),
    "chainsaw-man" to Color(0xFFE53935),
    "code-geass" to Color(0xFFA45DE0),
    "death-note" to Color(0xFFB0B0B8),
    "demon-slayer" to Color(0xFF26A69A),
    "dragon-ball" to Color(0xFFFF9800),
    "fairy-tail" to Color(0xFFE84A6B),
    "fullmetal-alchemist" to Color(0xFFD4AF37),
    "haikyuu" to Color(0xFFFF6F3C),
    "hunter-x-hunter" to Color(0xFF66BB6A),
    "jujutsu-kaisen" to Color(0xFF5C6BC0),
    "my-hero-academia" to Color(0xFF26C281),
    "naruto" to Color(0xFFFF8F1F),
    "no-game-no-life" to Color(0xFFE05AC8),
    "one-piece" to Color(0xFFE5453B),
    "rurouni-kenshin" to Color(0xFFF48FB1),
    "spy-x-family" to Color(0xFF80CBC4),
    "sword-art-online" to Color(0xFF42A5F5),
    "tokyo-ghoul" to Color(0xFFC2353A),
    "vinland-saga" to Color(0xFF7FA3C7)
)

/** An anime added to the database after this build has no colour here: it gets the app's purple. */
internal fun animeColor(slug: String?): Color = animeColors[slug] ?: AccentPurple
