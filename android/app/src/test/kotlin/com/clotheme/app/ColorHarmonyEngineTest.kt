package com.clotheme.app

import com.clotheme.core.ml.ColorHarmonyEngine
import com.clotheme.core.model.ClothingCategory
import com.clotheme.core.model.ClothingItem
import com.clotheme.core.model.FashionCollection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorHarmonyEngineTest {

    @Test
    fun neutralPairingScoresHigh() {
        val (score, rationale) = ColorHarmonyEngine.scoreColorPair("#191716", "#FAF7F2")
        assertTrue("Expected high score for neutral monochrome, got $score", score >= 0.90f)
        assertTrue(rationale.isNotBlank())
    }

    @Test
    fun recommendsCompleteLayeredOutfitsFromWardrobe() {
        val wardrobe = listOf(
            ClothingItem(
                clothingId = "1",
                userId = "u1",
                itemName = "Ivory Linen Shirt",
                category = ClothingCategory.SHIRT,
                imagePath = "/tmp/shirt.png",
                dominantColors = listOf("#F5EFE6"),
                collection = FashionCollection.BUSINESS,
            ),
            ClothingItem(
                clothingId = "2",
                userId = "u1",
                itemName = "Navy Tailored Trousers",
                category = ClothingCategory.TROUSERS,
                imagePath = "/tmp/trousers.png",
                dominantColors = listOf("#1C2D52"),
                collection = FashionCollection.BUSINESS,
            ),
            ClothingItem(
                clothingId = "3",
                userId = "u1",
                itemName = "Charcoal Blazer",
                category = ClothingCategory.JACKET,
                imagePath = "/tmp/jacket.png",
                dominantColors = listOf("#2E2E30"),
                collection = FashionCollection.BUSINESS,
            ),
        )

        val recs = ColorHarmonyEngine.recommendOutfits(wardrobe)
        assertEquals(1, recs.size)
        assertEquals(3, recs.first().items.size)
        assertTrue(recs.first().harmonyScore >= 0.85f)
    }
}
