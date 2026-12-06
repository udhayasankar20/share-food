package com.example.ui.screens

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Publish
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.location.GeoPointSnapshot
import com.example.data.location.fetchCurrentLocationOrNull
import com.example.data.location.hasLocationPermission
import com.example.data.model.FoodType
import com.example.ui.theme.CodeMonoTextStyle
import kotlinx.coroutines.launch

@Composable
fun DonateFoodScreen(
    currentLocation: GeoPointSnapshot,
    isSubmitting: Boolean,
    onSubmitDonation: (
        title: String,
        description: String,
        foodType: FoodType,
        servingsCount: Int,
        expiresInHours: Int,
        pickupAddress: String,
        latitude: Double,
        longitude: Double,
        imageUrl: String?
    ) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var title by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var foodType by remember { mutableStateOf(FoodType.VEG) }
    var servingsText by remember { mutableStateOf("12") }
    var expiresInHours by remember { mutableIntStateOf(4) }
    var pickupAddress by remember { mutableStateOf(currentLocation.label) }
    var latitude by remember { mutableStateOf(currentLocation.latitude) }
    var longitude by remember { mutableStateOf(currentLocation.longitude) }
    var selectedPhotoUri by remember { mutableStateOf<String?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    // Zero-permission Android Photo Picker
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            selectedPhotoUri = uri.toString()
        }
    }

    val gpsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        if (grants.values.any { it }) {
            scope.launch {
                val gps = fetchCurrentLocationOrNull(context)
                if (gps != null) {
                    latitude = gps.latitude
                    longitude = gps.longitude
                    pickupAddress = gps.label
                }
            }
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Share Surplus Meals",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Post fresh extra food with GPS pickup coordinates so nearby NGOs and volunteers can claim it atomically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Quick-Fill Templates for Rapid Testing
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AssistChip(
                    onClick = {
                        title = "Warm Vegetable Biryani Trays"
                        description = "Freshly cooked basmati biryani with raita in sealed foil containers."
                        foodType = FoodType.VEG
                        servingsText = "20"
                        expiresInHours = 4
                        pickupAddress = "420 Market St, San Francisco"
                        latitude = currentLocation.latitude + 0.008
                        longitude = currentLocation.longitude - 0.006
                    },
                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Quick Fill: Veg Biryani") },
                    modifier = Modifier.testTag("quick_fill_veg")
                )
                AssistChip(
                    onClick = {
                        title = "Artisan Bakery Sourdough & Sandwiches"
                        description = "Assorted freshly baked loaves and chicken/veggie wraps from evening service."
                        foodType = FoodType.MIXED
                        servingsText = "15"
                        expiresInHours = 6
                        pickupAddress = "785 Valencia St, San Francisco"
                        latitude = currentLocation.latitude - 0.011
                        longitude = currentLocation.longitude + 0.009
                    },
                    leadingIcon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp)) },
                    label = { Text("Quick Fill: Bakery Box") },
                    modifier = Modifier.testTag("quick_fill_mixed")
                )
            }
        }

        // Photo Picker Card
        item {
            Surface(
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (!selectedPhotoUri.isNullOrBlank()) {
                        AsyncImage(
                            model = selectedPhotoUri,
                            contentDescription = "Selected surplus food photo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    }
                    OutlinedButton(
                        onClick = {
                            photoPickerLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("pick_food_photo_button")
                    ) {
                        Icon(Icons.Rounded.AddPhotoAlternate, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(
                            if (selectedPhotoUri == null) "Attach Food Photo (Photo Picker)"
                            else "Change Food Photo"
                        )
                    }
                }
            }
        }

        // Form Fields Card
        item {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 1.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedTextField(
                        value = title,
                        onValueChange = {
                            title = it
                            validationError = null
                        },
                        label = { Text("Food Title *") },
                        placeholder = { Text("e.g. Fresh Pasta & Roasted Veggies") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("donate_title_input")
                    )

                    OutlinedTextField(
                        value = description,
                        onValueChange = { description = it },
                        label = { Text("Description & Packaging Notes") },
                        placeholder = { Text("Containers provided, allergens, buzzer code...") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("donate_description_input")
                    )

                    Text("Food Type", style = MaterialTheme.typography.labelLarge)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FoodType.entries.forEach { type ->
                            FilterChip(
                                selected = foodType == type,
                                onClick = { foodType = type },
                                label = { Text(type.label) },
                                modifier = Modifier.testTag("donate_type_${type.name.lowercase()}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = servingsText,
                            onValueChange = { input ->
                                servingsText = input.filter { it.isDigit() }.take(4)
                                validationError = null
                            },
                            label = { Text("Servings *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("donate_servings_input")
                        )

                        Column(modifier = Modifier.weight(1.4f)) {
                            Text("Expires In", style = MaterialTheme.typography.labelMedium)
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                listOf(2, 4, 8, 12).forEach { hrs ->
                                    FilterChip(
                                        selected = expiresInHours == hrs,
                                        onClick = { expiresInHours = hrs },
                                        label = { Text("${hrs}h") },
                                        modifier = Modifier.testTag("expiry_${hrs}h")
                                    )
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = pickupAddress,
                        onValueChange = {
                            pickupAddress = it
                            validationError = null
                        },
                        label = { Text("Pickup Address *") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("donate_address_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "GeoPoint: [${String.format("%.4f", longitude)}, ${String.format("%.4f", latitude)}]",
                            style = CodeMonoTextStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        OutlinedButton(
                            onClick = {
                                if (hasLocationPermission(context)) {
                                    scope.launch {
                                        val gps = fetchCurrentLocationOrNull(context)
                                        if (gps != null) {
                                            latitude = gps.latitude
                                            longitude = gps.longitude
                                            pickupAddress = gps.label
                                        }
                                    }
                                } else {
                                    gpsLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_FINE_LOCATION,
                                            Manifest.permission.ACCESS_COARSE_LOCATION
                                        )
                                    )
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("donate_gps_button")
                        ) {
                            Icon(Icons.Rounded.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Use GPS", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
        }

        if (validationError != null) {
            item {
                Surface(
                    color = MaterialTheme.colorScheme.errorContainer,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = validationError ?: "",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        }

        item {
            Button(
                onClick = {
                    val servings = servingsText.toIntOrNull() ?: 0
                    when {
                        title.trim().length < 3 -> validationError = "Please enter a food title (at least 3 characters)."
                        servings !in 1..1000 -> validationError = "Servings must be between 1 and 1000."
                        pickupAddress.trim().length < 3 -> validationError = "Please enter a valid pickup address."
                        else -> {
                            validationError = null
                            onSubmitDonation(
                                title.trim(),
                                description.trim(),
                                foodType,
                                servings,
                                expiresInHours,
                                pickupAddress.trim(),
                                latitude,
                                longitude,
                                selectedPhotoUri
                            )
                        }
                    }
                },
                enabled = !isSubmitting,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("publish_donation_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        color = MaterialTheme.colorScheme.onPrimary,
                        strokeWidth = 2.dp
                    )
                } else {
                    Icon(Icons.Rounded.Publish, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = stringResource(R.string.donate_submit),
                        style = MaterialTheme.typography.titleMedium
                    )
                }
            }
        }
    }
}
