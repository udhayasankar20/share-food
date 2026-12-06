package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.LocalShipping
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.Donation
import com.example.data.model.DonationStatus
import com.example.data.model.UiState
import com.example.ui.components.DonationStatusBadge
import com.example.ui.components.FoodTypeBadge
import com.example.ui.theme.OtpDisplayTextStyle

@Composable
fun ActivityScreen(
    claimedPickupsState: UiState<List<Donation>>,
    myDonationsState: UiState<List<Donation>>,
    busyDonationId: String?,
    onVerifyOtp: (donationId: String, otp: String, onSuccess: () -> Unit) -> Unit,
    onMarkDelivered: (String) -> Unit,
    onDeleteDonation: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSegment by remember { mutableIntStateOf(0) }
    var otpTargetDonation by remember { mutableStateOf<Donation?>(null) }
    var otpInput by remember { mutableStateOf("") }

    Column(modifier = modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            SegmentedButton(
                selected = selectedSegment == 0,
                onClick = { selectedSegment = 0 },
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                modifier = Modifier.testTag("tab_claimed_pickups")
            ) {
                Text("Claimed Pickups")
            }
            SegmentedButton(
                selected = selectedSegment == 1,
                onClick = { selectedSegment = 1 },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                modifier = Modifier.testTag("tab_my_donations")
            ) {
                Text("My Donations")
            }
        }

        val activeState = if (selectedSegment == 0) claimedPickupsState else myDonationsState
        when (activeState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }

            is UiState.Error -> {
                Box(modifier = Modifier.padding(16.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.errorContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = activeState.message,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            }

            is UiState.Success -> {
                val list = activeState.data
                if (list.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            shape = RoundedCornerShape(22.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = if (selectedSegment == 0) "No claimed pickups yet" else "No posted donations yet",
                                    style = MaterialTheme.typography.titleLarge
                                )
                                Text(
                                    text = if (selectedSegment == 0) {
                                        "Claim an available meal from the Nearby tab to lock it and verify pickup with a 4-digit OTP."
                                    } else {
                                        "Use the Donate tab to share surplus meals with volunteers in your community."
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        items(list, key = { it.id }) { donation ->
                            if (selectedSegment == 0) {
                                VolunteerPickupCard(
                                    donation = donation,
                                    isBusy = busyDonationId == donation.id,
                                    onOpenOtpVerify = {
                                        otpInput = ""
                                        otpTargetDonation = donation
                                    },
                                    onMarkDelivered = { onMarkDelivered(donation.id) }
                                )
                            } else {
                                DonorListingCard(
                                    donation = donation,
                                    isBusy = busyDonationId == donation.id,
                                    onDelete = { onDeleteDonation(donation.id) }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    otpTargetDonation?.let { target ->
        AlertDialog(
            onDismissRequest = { otpTargetDonation = null },
            title = { Text("Enter 4-Digit Pickup OTP") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Ask ${target.donorName} for the 4-digit pickup code shown on their donation card for \"${target.title}\".",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    OutlinedTextField(
                        value = otpInput,
                        onValueChange = { input ->
                            otpInput = input.filter { it.isDigit() }.take(4)
                        },
                        label = { Text("4-Digit OTP") },
                        placeholder = { Text("e.g. 4829") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("otp_verify_input")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onVerifyOtp(target.id, otpInput) {
                            otpTargetDonation = null
                        }
                    },
                    enabled = otpInput.length == 4 && busyDonationId != target.id,
                    modifier = Modifier.testTag("confirm_otp_button")
                ) {
                    Text("Verify Pickup")
                }
            },
            dismissButton = {
                TextButton(onClick = { otpTargetDonation = null }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun VolunteerPickupCard(
    donation: Donation,
    isBusy: Boolean,
    onOpenOtpVerify: () -> Unit,
    onMarkDelivered: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FoodTypeBadge(foodType = donation.foodTypeEnum)
                DonationStatusBadge(status = donation.statusEnum)
            }

            Text(text = donation.title, style = MaterialTheme.typography.titleLarge)

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.LocationOn,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = donation.pickupAddress,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            when (donation.statusEnum) {
                DonationStatus.CLAIMED -> {
                    Button(
                        onClick = onOpenOtpVerify,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("verify_otp_button_${donation.id}")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.Key, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.verify_otp))
                        }
                    }
                }

                DonationStatus.PICKED_UP -> {
                    Button(
                        onClick = onMarkDelivered,
                        enabled = !isBusy,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("mark_delivered_button_${donation.id}")
                    ) {
                        if (isBusy) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = MaterialTheme.colorScheme.onPrimary,
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Rounded.LocalShipping, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.mark_delivered))
                        }
                    }
                }

                DonationStatus.DELIVERED -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "Delivered to community recipients",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }

                else -> Unit
            }
        }
    }
}

@Composable
private fun DonorListingCard(
    donation: Donation,
    isBusy: Boolean,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FoodTypeBadge(foodType = donation.foodTypeEnum)
                    DonationStatusBadge(status = donation.statusEnum)
                }
                if (donation.statusEnum == DonationStatus.AVAILABLE || donation.statusEnum == DonationStatus.EXPIRED) {
                    IconButton(
                        onClick = onDelete,
                        enabled = !isBusy,
                        modifier = Modifier.testTag("delete_donation_${donation.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete listing",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }

            Text(text = donation.title, style = MaterialTheme.typography.titleLarge)
            Text(
                text = "${donation.servingsCount} servings • ${donation.pickupAddress}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            // Display 4-digit Pickup OTP prominently to donor once claimed
            if (donation.statusEnum == DonationStatus.CLAIMED && !donation.pickupOtp.isNullOrBlank()) {
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "SHARE THIS PICKUP OTP WITH VOLUNTEER",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                        Text(
                            text = donation.pickupOtp,
                            style = OtpDisplayTextStyle,
                            color = MaterialTheme.colorScheme.onTertiaryContainer
                        )
                    }
                }
            }
        }
    }
}
