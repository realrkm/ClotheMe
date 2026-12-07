package com.clotheme.core.ml

import com.clotheme.core.model.ClothingItem
import com.clotheme.core.model.FashionCollection
import com.clotheme.core.model.OutfitRecommendation
import com.clotheme.core.model.VtonSlot
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Pure-Kotlin color theory and outfit recommendation engine using extracted dominant hex colors.
 */
object ColorHarmonyEngine {

    data class Hsl(val h: Float, val s: Float, val l: Float) {
        val isNeutral: Boolean
            get() = s < 0.16f || l < 0.14f || l > 0.90f
    }

    fun hexToHsl(hex: String): Hsl? {
        val clean = hex.trim().removePrefix("#")
        if (clean.length != 6) return null
        val r = clean.substring(0, 2).toIntOrNull(16)?.div(255f) ?: return null
        val g = clean.substring(2, 4).toIntOrNull(16)?.div(255f) ?: return null
        val b = clean.substring(4, 6).toIntOrNull(16)?.div(255f) ?: return null

        val maxC = max(r, max(g, b))
        val minC = min(r, min(g, b))
        val delta = maxC - minC
        val l = (maxC + minC) / 2f
        val s = if (delta == 0f) 0f else delta / (1f - abs(2f * l - 1f))
        val h = when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }

        return Hsl(h, s, l)
    }

    /**
     * Returns a harmony score in [0.0, 1.0] and a human-readable fashion rationale.
     */
    fun scoreColorPair(hexA: String, hexB: String): Pair<Float, String> {
        val a = hexToHsl(hexA) ?: return 0.65f to "Classic pairing"
        val b = hexToHsl(hexB) ?: return 0.65f to "Classic pairing"

        if (a.isNeutral && b.isNeutral) {
            return 0.94f to "Timeless neutral monochrome"
        }
        if (a.isNeutral || b.isNeutral) {
            return 0.91f to "Balanced neutral anchor with statement tone"
        }

        val rawDiff = abs(a.h - b.h)
        val hueDiff = min(rawDiff, 360f - rawDiff)
        return when {
            hueDiff <= 22f -> 0.88f to "Refined tonal / monochromatic harmony"
            hueDiff in 23f..55f -> 0.84f to "Cohesive analogous palette"
            hueDiff in 150f..180f -> 0.86f to "Editorial complementary contrast"
            hueDiff in 110f..149f -> 0.78f to "Triadic editorial accent"
            else -> 0.62f to "Eclectic high-contrast pairing"
        }
    }

    fun recommendOutfits(wardrobe: List<ClothingItem>, maxResults: Int = 6): List<OutfitRecommendation> {
        val tops = wardrobe.filter { it.category.slot == VtonSlot.UPPER_BODY }
        val bottoms = wardrobe.filter { it.category.slot == VtonSlot.LOWER_BODY }
        val outerwear = wardrobe.filter { it.category.slot == VtonSlot.OUTERWEAR }
        val dresses = wardrobe.filter { it.category.slot == VtonSlot.FULL_BODY }
        val shoes = wardrobe.filter { it.category.slot == VtonSlot.FOOTWEAR }

        val candidates = mutableListOf<OutfitRecommendation>()

        for (top in tops) {
            for (bottom in bottoms) {
                val topHex = top.dominantColors.firstOrNull() ?: "#2C3E50"
                val bottomHex = bottom.dominantColors.firstOrNull() ?: "#1A1A1A"
                val (score, rationale) = scoreColorPair(topHex, bottomHex)

                val outfitItems = mutableListOf(bottom, top)
                val matchingOuter = outerwear.maxByOrNull { outer ->
                    scoreColorPair(topHex, outer.dominantColors.firstOrNull() ?: "#333333").first
                }
                if (matchingOuter != null && score >= 0.80f) {
                    outfitItems.add(matchingOuter)
                }
                val matchingShoe = shoes.firstOrNull()
                if (matchingShoe != null) {
                    outfitItems.add(matchingShoe)
                }

                val collection = top.collection
                candidates.add(
                    OutfitRecommendation(
                        title = "${top.itemName} & ${bottom.itemName}",
                        rationale = rationale,
                        collection = collection,
                        items = outfitItems,
                        harmonyScore = score,
                    ),
                )
            }
        }

        for (dress in dresses) {
            val outfitItems = mutableListOf(dress)
            shoes.firstOrNull()?.let { outfitItems.add(it) }
            candidates.add(
                OutfitRecommendation(
                    title = "${dress.itemName} Ensemble",
                    rationale = "Effortless single-piece silhouette",
                    collection = dress.collection,
                    items = outfitItems,
                    harmonyScore = 0.90f,
                ),
            )
        }

        return candidates
            .sortedByDescending { it.harmonyScore }
            .distinctBy { it.title }
            .take(maxResults)
    }

    fun suggestedMatchingHexes(baseHex: String): List<String> {
        val hsl = hexToHsl(baseHex) ?: return listOf("#191716", "#FAF7F2", "#B8955A")
        if (hsl.isNeutral) {
            return listOf("#1C2D52", "#9E5A47", "#3E6B52", "#B8955A")
        }
        return listOf("#FAF7F2", "#191716", "#D8CFC2", "#4A4642")
    }
}
