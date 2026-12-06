package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

enum class FoodType(val label: String) {
    VEG("Veg"),
    NON_VEG("Non-Veg"),
    MIXED("Mixed");

    companion object {
        fun fromRaw(raw: String?): FoodType =
            entries.firstOrNull { it.name == raw } ?: VEG
    }
}

enum class DonationStatus(val label: String) {
    AVAILABLE("Available"),
    CLAIMED("Claimed"),
    PICKED_UP("Picked Up"),
    DELIVERED("Delivered"),
    EXPIRED("Expired");

    companion object {
        fun fromRaw(raw: String?): DonationStatus =
            entries.firstOrNull { it.name == raw } ?: AVAILABLE
    }
}

enum class CommunityRole(val label: String) {
    VOLUNTEER("Volunteer / NGO"),
    DONOR("Food Donor"),
    BOTH("Donor & Volunteer");

    companion object {
        fun fromRaw(raw: String?): CommunityRole =
            entries.firstOrNull { it.name == raw } ?: BOTH
    }
}

@Keep
@IgnoreExtraProperties
data class Donation(
    @DocumentId val id: String = "",
    val donorId: String = "",
    val donorName: String = "",
    val title: String = "",
    val description: String = "",
    val foodType: String = FoodType.VEG.name,
    val servingsCount: Long = 1L,
    val expiresAt: Timestamp? = null,
    val imageUrl: String? = null,
    val pickupAddress: String = "",
    val pickupLatitude: Double = 0.0,
    val pickupLongitude: Double = 0.0,
    val status: String = DonationStatus.AVAILABLE.name,
    val claimedBy: String? = null,
    val pickupOtp: String? = null,
    val deliveredAt: Timestamp? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val foodTypeEnum: FoodType
        get() = FoodType.fromRaw(foodType)

    val statusEnum: DonationStatus
        get() = DonationStatus.fromRaw(status)

    fun isExpiredAt(nowMillis: Long = System.currentTimeMillis()): Boolean {
        val expiryMillis = expiresAt?.toDate()?.time ?: return false
        return expiryMillis <= nowMillis
    }

    fun distanceKmFrom(userLat: Double, userLng: Double): Double {
        val earthRadiusKm = 6371.0
        val dLat = Math.toRadians(pickupLatitude - userLat)
        val dLon = Math.toRadians(pickupLongitude - userLng)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(userLat)) *
            cos(Math.toRadians(pickupLatitude)) *
            sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return earthRadiusKm * c
    }

    fun toCreateMap(): Map<String, Any> {
        val map = mutableMapOf<String, Any?>(
            "donorId" to donorId,
            "donorName" to donorName,
            "title" to title,
            "description" to description,
            "foodType" to foodType,
            "servingsCount" to servingsCount,
            "expiresAt" to expiresAt,
            "imageUrl" to imageUrl?.takeIf { it.isNotBlank() },
            "pickupAddress" to pickupAddress,
            "pickupLatitude" to pickupLatitude,
            "pickupLongitude" to pickupLongitude,
            "status" to DonationStatus.AVAILABLE.name,
            "createdAt" to FieldValue.serverTimestamp(),
            "updatedAt" to FieldValue.serverTimestamp()
        )
        @Suppress("UNCHECKED_CAST")
        return map.filterValues { it != null } as Map<String, Any>
    }
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val preferredRadiusKm: Long = 10L,
    val preferredRole: String = CommunityRole.BOTH.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val roleEnum: CommunityRole
        get() = CommunityRole.fromRaw(preferredRole)
}

data class NearbyDonationItem(
    val donation: Donation,
    val distanceKm: Double
)

data class ClaimResult(
    val donationId: String,
    val pickupOtp: String,
    val alreadyClaimedBySelf: Boolean
)

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
