package com.clotheme.app

import com.clotheme.core.model.ClothingCategory
import com.clotheme.core.model.TryOnJobStatus
import com.clotheme.core.model.VtonSlot
import com.clotheme.core.network.SettingsRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SettingsAndLayeringTest {

    @Test
    fun normalizeBaseUrlAppendsTrailingSlashAndScheme() {
        assertEquals("https://api.clotheme.ai/", SettingsRepository.normalizeBaseUrl("api.clotheme.ai"))
        assertEquals("http://10.0.2.2:8000/", SettingsRepository.normalizeBaseUrl("http://10.0.2.2:8000"))
    }

    @Test
    fun outerwearAlwaysLayersAfterInnerTopAndBottoms() {
        val slots = listOf(
            ClothingCategory.JACKET.slot,
            ClothingCategory.SHIRT.slot,
            ClothingCategory.TROUSERS.slot,
        ).sortedBy { it.layerOrder }

        assertEquals(listOf(VtonSlot.LOWER_BODY, VtonSlot.UPPER_BODY, VtonSlot.OUTERWEAR), slots)
    }

    @Test
    fun terminalJobStatusesAreCorrectlyIdentified() {
        assertTrue(TryOnJobStatus.COMPLETED.isTerminal)
        assertTrue(TryOnJobStatus.FAILED.isTerminal)
        assertTrue(TryOnJobStatus.CANCELLED.isTerminal)
        assertFalse(TryOnJobStatus.GENERATING_OUTFIT.isTerminal)
        assertFalse(TryOnJobStatus.ANALYZING_PHOTO.isTerminal)
    }
}
