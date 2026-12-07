package com.clotheme.core.model

import kotlinx.serialization.Serializable

@Serializable
enum class VtonSlot(val apiValue: String, val displayName: String, val layerOrder: Int) {
    LOWER_BODY("lower_body", "Bottom", 1),
    FULL_BODY("full_body", "Dress / Suit", 2),
    UPPER_BODY("upper_body", "Top", 3),
    OUTERWEAR("outerwear", "Outerwear", 4),
    FOOTWEAR("footwear", "Shoes", 5),
    ACCESSORY("accessory", "Accessories", 6),
}

@Serializable
enum class ClothingCategory(
    val apiValue: String,
    val displayName: String,
    val slot: VtonSlot,
) {
    TSHIRT("t_shirt", "T-Shirts", VtonSlot.UPPER_BODY),
    SHIRT("shirt", "Shirts", VtonSlot.UPPER_BODY),
    BLOUSE("blouse", "Blouses", VtonSlot.UPPER_BODY),
    TROUSERS("trousers", "Trousers", VtonSlot.LOWER_BODY),
    JEANS("jeans", "Jeans", VtonSlot.LOWER_BODY),
    SHORTS("shorts", "Shorts", VtonSlot.LOWER_BODY),
    SKIRT("skirt", "Skirts", VtonSlot.LOWER_BODY),
    DRESS("dress", "Dresses", VtonSlot.FULL_BODY),
    JACKET("jacket", "Jackets", VtonSlot.OUTERWEAR),
    COAT("coat", "Coats", VtonSlot.OUTERWEAR),
    SUIT("suit", "Suits", VtonSlot.FULL_BODY),
    SWEATER("sweater", "Sweaters", VtonSlot.UPPER_BODY),
    HOODIE("hoodie", "Hoodies", VtonSlot.UPPER_BODY),
    SHOES("shoes", "Shoes", VtonSlot.FOOTWEAR),
    ACCESSORIES("accessories", "Accessories", VtonSlot.ACCESSORY);

    companion object {
        fun fromApiValue(value: String): ClothingCategory =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: TSHIRT
    }
}

@Serializable
enum class FashionCollection(val displayName: String) {
    CASUAL("Casual"),
    FORMAL("Formal"),
    BUSINESS("Business"),
    SPORTSWEAR("Sportswear"),
    EVENING_WEAR("Evening Wear"),
    TRADITIONAL_WEAR("Traditional Wear"),
}

@Serializable
enum class CaptureMode(val apiValue: String, val displayName: String, val guidance: String) {
    FULL_BODY(
        apiValue = "full_body",
        displayName = "Full Body",
        guidance = "Stand upright facing the camera so your full body from head to shoes is visible.",
    ),
    UPPER_BODY(
        apiValue = "upper_body",
        displayName = "Upper Body",
        guidance = "Frame yourself from the waist up with shoulders level and arms relaxed.",
    ),
}

@Serializable
enum class TryOnJobStatus(val apiValue: String, val label: String) {
    QUEUED("queued", "Queued"),
    ANALYZING_PHOTO("analyzing_photo", "Analyzing photograph"),
    DETECTING_POSE("detecting_pose", "Detecting body position"),
    PROCESSING_GARMENTS("processing_garments", "Processing selected garments"),
    GENERATING_OUTFIT("generating_outfit", "Generating virtual outfit"),
    ENHANCING_IMAGE("enhancing_image", "Enhancing final image"),
    COMPLETED("completed", "Completed"),
    FAILED("failed", "Failed"),
    CANCELLED("cancelled", "Cancelled");

    val isTerminal: Boolean
        get() = this == COMPLETED || this == FAILED || this == CANCELLED

    companion object {
        fun fromApiValue(value: String): TryOnJobStatus =
            entries.firstOrNull { it.apiValue.equals(value, ignoreCase = true) } ?: QUEUED
    }
}
