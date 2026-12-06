package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.location.CommunityHubPresets
import com.example.data.location.GeoPointSnapshot
import com.example.data.model.ClaimResult
import com.example.data.model.Donation
import com.example.data.model.FoodType
import com.example.data.model.NearbyDonationItem
import com.example.data.model.UiState
import com.example.data.repository.DonationRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface AppEvent {
    data class Banner(val message: String, val isError: Boolean = false) : AppEvent
    data class ClaimConfirmed(val claimResult: ClaimResult) : AppEvent
}

class ShareFoodViewModel(
    private val repository: DonationRepository,
    val currentUserId: String,
    val currentUserName: String
) : ViewModel() {

    private val _userLocation = MutableStateFlow(CommunityHubPresets.first())
    val userLocation: StateFlow<GeoPointSnapshot> = _userLocation.asStateFlow()

    private val _radiusKm = MutableStateFlow(15f)
    val radiusKm: StateFlow<Float> = _radiusKm.asStateFlow()

    private val _selectedFoodType = MutableStateFlow<FoodType?>(null)
    val selectedFoodType: StateFlow<FoodType?> = _selectedFoodType.asStateFlow()

    private val _busyDonationId = MutableStateFlow<String?>(null)
    val busyDonationId: StateFlow<String?> = _busyDonationId.asStateFlow()

    private val _isSubmittingDonation = MutableStateFlow(false)
    val isSubmittingDonation: StateFlow<Boolean> = _isSubmittingDonation.asStateFlow()

    private val _events = MutableSharedFlow<AppEvent>()
    val events = _events.asSharedFlow()

    init {
        viewModelScope.launch {
            repository.ensureUserProfile(currentUserName, _radiusKm.value.toLong())
        }
    }

    private val availableDonationsState: StateFlow<UiState<List<Donation>>> =
        repository.observeAvailableDonations()
            .map<List<Donation>, UiState<List<Donation>>> { UiState.Success(it) }
            .catch { error ->
                emit(unwrapFirestoreStreamError(error, "observeAvailableDonations"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val nearbyDonationsState: StateFlow<UiState<List<NearbyDonationItem>>> = combine(
        availableDonationsState,
        _userLocation,
        _radiusKm,
        _selectedFoodType
    ) { availableState, location, radius, foodFilter ->
        when (availableState) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> availableState
            is UiState.Success -> {
                val now = System.currentTimeMillis()
                val filtered = availableState.data
                    .filter { !it.isExpiredAt(now) }
                    .filter { foodFilter == null || it.foodTypeEnum == foodFilter }
                    .map { donation ->
                        NearbyDonationItem(
                            donation = donation,
                            distanceKm = donation.distanceKmFrom(location.latitude, location.longitude)
                        )
                    }
                    .filter { it.distanceKm <= radius.toDouble() }
                    .sortedBy { it.distanceKm }
                UiState.Success(filtered)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    val myDonationsState: StateFlow<UiState<List<Donation>>> =
        repository.observeMyDonations(currentUserId)
            .map<List<Donation>, UiState<List<Donation>>> { UiState.Success(it) }
            .catch { error ->
                emit(unwrapFirestoreStreamError(error, "observeMyDonations"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    val myClaimedPickupsState: StateFlow<UiState<List<Donation>>> =
        repository.observeMyClaimedPickups(currentUserId)
            .map<List<Donation>, UiState<List<Donation>>> { UiState.Success(it) }
            .catch { error ->
                emit(unwrapFirestoreStreamError(error, "observeMyClaimedPickups"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )

    fun updateLocation(snapshot: GeoPointSnapshot) {
        _userLocation.value = snapshot
    }

    fun updateRadiusKm(newRadius: Float) {
        _radiusKm.value = newRadius.coerceIn(1f, 50f)
    }

    fun updateFoodFilter(foodType: FoodType?) {
        _selectedFoodType.value = foodType
    }

    fun createDonation(
        title: String,
        description: String,
        foodType: FoodType,
        servingsCount: Int,
        expiresInHours: Int,
        pickupAddress: String,
        latitude: Double,
        longitude: Double,
        imageUrl: String?,
        onSuccess: () -> Unit
    ) {
        viewModelScope.launch {
            _isSubmittingDonation.value = true
            val result = repository.createDonation(
                donorName = currentUserName,
                title = title,
                description = description,
                foodType = foodType,
                servingsCount = servingsCount,
                expiresInHours = expiresInHours,
                pickupAddress = pickupAddress,
                latitude = latitude,
                longitude = longitude,
                imageUrl = imageUrl
            )
            _isSubmittingDonation.value = false
            result.onSuccess {
                _events.emit(AppEvent.Banner("Surplus food listing published for nearby volunteers!"))
                onSuccess()
            }.onFailure { err ->
                _events.emit(AppEvent.Banner(err.message ?: "Failed to publish listing", isError = true))
            }
        }
    }

    fun claimDonation(donationId: String) {
        viewModelScope.launch {
            _busyDonationId.value = donationId
            val result = repository.claimDonation(donationId)
            _busyDonationId.value = null
            result.onSuccess { claimResult ->
                _events.emit(AppEvent.ClaimConfirmed(claimResult))
            }.onFailure { err ->
                _events.emit(AppEvent.Banner(err.message ?: "Unable to claim donation", isError = true))
            }
        }
    }

    fun verifyPickupWithOtp(donationId: String, otp: String, onVerified: () -> Unit) {
        viewModelScope.launch {
            _busyDonationId.value = donationId
            val result = repository.verifyPickupWithOtp(donationId, otp)
            _busyDonationId.value = null
            result.onSuccess { alreadyVerified ->
                val msg = if (alreadyVerified) {
                    "Pickup already verified (idempotent)"
                } else {
                    "4-digit OTP verified! Status updated to PICKED_UP."
                }
                _events.emit(AppEvent.Banner(msg))
                onVerified()
            }.onFailure { err ->
                _events.emit(AppEvent.Banner(err.message ?: "OTP verification failed", isError = true))
            }
        }
    }

    fun markDelivered(donationId: String) {
        viewModelScope.launch {
            _busyDonationId.value = donationId
            val result = repository.markDelivered(donationId)
            _busyDonationId.value = null
            result.onSuccess {
                _events.emit(AppEvent.Banner("Marked as DELIVERED. Thank you for sharing love!"))
            }.onFailure { err ->
                _events.emit(AppEvent.Banner(err.message ?: "Could not mark delivered", isError = true))
            }
        }
    }

    fun deleteDonation(donationId: String) {
        viewModelScope.launch {
            _busyDonationId.value = donationId
            val result = repository.deleteDonation(donationId)
            _busyDonationId.value = null
            result.onSuccess {
                _events.emit(AppEvent.Banner("Listing removed"))
            }.onFailure { err ->
                _events.emit(AppEvent.Banner(err.message ?: "Unable to delete listing", isError = true))
            }
        }
    }

    private fun unwrapFirestoreStreamError(error: Throwable, tag: String): UiState.Error {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val rootError = firestoreError ?: error
        Log.w(TAG, "Error in $tag", rootError)
        return UiState.Error(rootError.message ?: "Unable to load community donations")
    }

    private companion object {
        const val TAG = "ShareFoodVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
