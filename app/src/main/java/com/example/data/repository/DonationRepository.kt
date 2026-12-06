package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.ClaimResult
import com.example.data.model.CommunityRole
import com.example.data.model.Donation
import com.example.data.model.DonationStatus
import com.example.data.model.FoodType
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.security.SecureRandom
import java.util.Date

class DonationRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private val secureRandom = SecureRandom()

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Please sign in with Google before accessing Share Food Share Love.")

    fun observeAvailableDonations(): Flow<List<Donation>> = flow {
        val uid = requireUserId()
        val path = "donations"
        emitAll(
            db.collection(path)
                .whereEqualTo("status", DonationStatus.AVAILABLE.name)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Donation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeMyDonations(userId: String): Flow<List<Donation>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "donations"
        emitAll(
            db.collection(path)
                .whereEqualTo("donorId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Donation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeMyClaimedPickups(userId: String): Flow<List<Donation>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "donations"
        emitAll(
            db.collection(path)
                .whereEqualTo("claimedBy", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Donation::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.updatedAt ?: it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, uid, OperationType.LIST, path)
                    throw error
                }
        )
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Signed-in user mismatch" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    logStreamErrorIfAuthenticated(error, uid, OperationType.GET, path)
                    throw error
                }
        )
    }

    suspend fun ensureUserProfile(displayName: String, radiusKm: Long = 10L): Result<Unit> {
        var path = "users/unknown"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("users").document(uid)
            path = docRef.path
            val existing = docRef.get().await()
            val cleanName = displayName.trim().ifBlank { "Community Member" }.take(80)
            val safeRadius = radiusKm.coerceIn(1L, 50L)

            if (!existing.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to cleanName,
                    "preferredRadiusKm" to safeRadius,
                    "preferredRole" to CommunityRole.BOTH.name,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            } else {
                docRef.update(
                    mapOf(
                        "preferredRadiusKm" to safeRadius,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun createDonation(
        donorName: String,
        title: String,
        description: String,
        foodType: FoodType,
        servingsCount: Int,
        expiresInHours: Int,
        pickupAddress: String,
        latitude: Double,
        longitude: Double,
        imageUrl: String?
    ): Result<String> {
        var path = "donations"
        return try {
            val uid = requireUserId()
            val cleanTitle = title.trim()
            val cleanDescription = description.trim()
            val cleanAddress = pickupAddress.trim()
            val cleanDonorName = donorName.trim().ifBlank { "Community Kitchen" }.take(80)

            require(cleanTitle.length in 3..120) { "Title must be between 3 and 120 characters." }
            require(cleanDescription.length <= 600) { "Description cannot exceed 600 characters." }
            require(servingsCount in 1..1000) { "Servings count must be between 1 and 1000." }
            require(cleanAddress.length in 3..250) { "Pickup address must be between 3 and 250 characters." }
            require(latitude in -90.0..90.0 && longitude in -180.0..180.0) {
                "Pickup GPS coordinates are out of range."
            }
            require(expiresInHours in 1..72) { "Expiry window must be between 1 and 72 hours." }

            val expiryDate = Date(System.currentTimeMillis() + expiresInHours * 3600L * 1000L)
            val docRef = db.collection("donations").document()
            path = docRef.path

            val donation = Donation(
                donorId = uid,
                donorName = cleanDonorName,
                title = cleanTitle,
                description = cleanDescription,
                foodType = foodType.name,
                servingsCount = servingsCount.toLong(),
                expiresAt = Timestamp(expiryDate),
                imageUrl = imageUrl?.trim()?.take(1000),
                pickupAddress = cleanAddress,
                pickupLatitude = latitude,
                pickupLongitude = longitude,
                status = DonationStatus.AVAILABLE.name
            )

            docRef.set(donation.toCreateMap()).await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically locks an AVAILABLE, unexpired donation in Firestore via transaction,
     * assigns claimedBy = currentUser.uid, and generates a 4-digit pickupOtp.
     * Idempotent if the same volunteer retries their claim.
     */
    suspend fun claimDonation(donationId: String): Result<ClaimResult> {
        val path = "donations/$donationId"
        return try {
            val uid = requireUserId()
            require(donationId.isNotBlank()) { "Donation ID cannot be blank." }
            val docRef = db.collection("donations").document(donationId)

            val result = db.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (!snapshot.exists()) {
                    throw IllegalStateException("This donation listing no longer exists.")
                }

                val currentStatus = snapshot.getString("status") ?: DonationStatus.AVAILABLE.name
                val currentClaimedBy = snapshot.getString("claimedBy")
                val existingOtp = snapshot.getString("pickupOtp")

                if (currentStatus == DonationStatus.CLAIMED.name && currentClaimedBy == uid) {
                    return@runTransaction ClaimResult(
                        donationId = donationId,
                        pickupOtp = existingOtp ?: "",
                        alreadyClaimedBySelf = true
                    )
                }

                if (currentStatus != DonationStatus.AVAILABLE.name) {
                    throw IllegalStateException("Already claimed by another volunteer.")
                }

                val expiresAt = snapshot.getTimestamp("expiresAt")
                if (expiresAt != null && expiresAt.toDate().time <= System.currentTimeMillis()) {
                    throw IllegalStateException("This food listing has expired.")
                }

                val otp = (1000 + secureRandom.nextInt(9000)).toString()
                transaction.update(
                    docRef,
                    mapOf(
                        "status" to DonationStatus.CLAIMED.name,
                        "claimedBy" to uid,
                        "pickupOtp" to otp,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                ClaimResult(
                    donationId = donationId,
                    pickupOtp = otp,
                    alreadyClaimedBySelf = false
                )
            }.await()

            Result.success(result)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    /**
     * Verifies the 4-digit pickup OTP and atomically transitions CLAIMED -> PICKED_UP.
     * Idempotent if already PICKED_UP or DELIVERED by the same volunteer.
     */
    suspend fun verifyPickupWithOtp(donationId: String, enteredOtp: String): Result<Boolean> {
        val path = "donations/$donationId"
        return try {
            val uid = requireUserId()
            val cleanOtp = enteredOtp.trim()
            require(cleanOtp.matches(Regex("^\\d{4}$"))) {
                "Please enter the 4-digit numeric pickup OTP."
            }
            val docRef = db.collection("donations").document(donationId)

            val alreadyVerified = db.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (!snapshot.exists()) {
                    throw IllegalStateException("Donation listing not found.")
                }

                val status = snapshot.getString("status") ?: ""
                val claimedBy = snapshot.getString("claimedBy")
                val storedOtp = snapshot.getString("pickupOtp")

                if ((status == DonationStatus.PICKED_UP.name || status == DonationStatus.DELIVERED.name) &&
                    claimedBy == uid
                ) {
                    return@runTransaction true
                }

                if (claimedBy != uid) {
                    throw IllegalStateException("Only the claiming volunteer can verify pickup.")
                }
                if (status != DonationStatus.CLAIMED.name) {
                    throw IllegalStateException("Cannot verify pickup from status $status.")
                }
                if (storedOtp != cleanOtp) {
                    throw IllegalArgumentException("Incorrect 4-digit OTP. Ask the donor for the code shown on their screen.")
                }

                transaction.update(
                    docRef,
                    mapOf(
                        "status" to DonationStatus.PICKED_UP.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                false
            }.await()

            Result.success(alreadyVerified)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markDelivered(donationId: String): Result<Unit> {
        val path = "donations/$donationId"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("donations").document(donationId)

            db.runTransaction { transaction ->
                val snapshot = transaction.get(docRef)
                if (!snapshot.exists()) {
                    throw IllegalStateException("Donation listing not found.")
                }
                val status = snapshot.getString("status") ?: ""
                val claimedBy = snapshot.getString("claimedBy")
                val donorId = snapshot.getString("donorId")

                if (status == DonationStatus.DELIVERED.name) {
                    return@runTransaction
                }
                if (claimedBy != uid && donorId != uid) {
                    throw IllegalStateException("Only the volunteer or donor can confirm delivery.")
                }
                if (status != DonationStatus.PICKED_UP.name) {
                    throw IllegalStateException("Verify pickup OTP before marking delivered.")
                }

                transaction.update(
                    docRef,
                    mapOf(
                        "status" to DonationStatus.DELIVERED.name,
                        "deliveredAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteDonation(donationId: String): Result<Unit> {
        val path = "donations/$donationId"
        return try {
            val uid = requireUserId()
            require(donationId.isNotBlank()) { "Donation ID cannot be blank." }
            val docRef = db.collection("donations").document(donationId)
            val snapshot = docRef.get().await()
            if (snapshot.exists()) {
                val donorId = snapshot.getString("donorId")
                val status = snapshot.getString("status")
                check(donorId == uid) { "Only the donor can delete this listing." }
                check(status == DonationStatus.AVAILABLE.name || status == DonationStatus.EXPIRED.name) {
                    "Claimed or active pickups cannot be deleted."
                }
                docRef.delete().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun logStreamErrorIfAuthenticated(
        error: Throwable,
        uid: String,
        operationType: OperationType,
        path: String
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, operationType, path)
        }
    }
}
