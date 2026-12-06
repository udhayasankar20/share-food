package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ReceiptLong
import androidx.compose.material.icons.automirrored.rounded.ReceiptLong
import androidx.compose.material.icons.outlined.AddCircleOutline
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.rounded.AddCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.model.ClaimResult
import com.example.data.repository.DonationRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.screens.ActivityScreen
import com.example.ui.screens.DonateFoodScreen
import com.example.ui.screens.NearbyDiscoveryScreen
import com.example.ui.screens.TechStackScreen
import com.example.ui.theme.OtpDisplayTextStyle
import com.example.ui.theme.ShareFoodTheme
import com.example.ui.viewmodel.AppEvent
import com.example.ui.viewmodel.ShareFoodViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            ShareFoodTheme {
                AppContent()
            }
        }
    }
}

private enum class AppTab(
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val tag: String
) {
    NEARBY(R.string.nav_nearby, Icons.Rounded.Explore, Icons.Outlined.Explore, "nav_nearby"),
    DONATE(R.string.nav_donate, Icons.Rounded.AddCircle, Icons.Outlined.AddCircleOutline, "nav_donate"),
    ACTIVITY(R.string.nav_activity, Icons.AutoMirrored.Rounded.ReceiptLong, Icons.AutoMirrored.Outlined.ReceiptLong, "nav_activity"),
    STACK(R.string.nav_stack, Icons.Rounded.Code, Icons.Outlined.Code, "nav_stack")
}

@Composable
fun AppContent() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = { currentUser = Firebase.auth.currentUser }
        )
    } else {
        key(user.uid) {
            AuthenticatedShell(
                currentUserId = user.uid,
                userName = user.displayName ?: "Community Neighbor",
                userEmail = user.email
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AuthenticatedShell(
    currentUserId: String,
    userName: String,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: ShareFoodViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                ShareFoodViewModel(
                    repository = DonationRepository(db),
                    currentUserId = currentUserId,
                    currentUserName = userName
                )
            }
        }
    )

    var activeTab by remember { mutableStateOf(AppTab.NEARBY) }
    var claimModalResult by remember { mutableStateOf<ClaimResult?>(null) }
    val snackbarHostState = remember { SnackbarHostState() }

    val nearbyState by viewModel.nearbyDonationsState.collectAsStateWithLifecycle()
    val myDonationsState by viewModel.myDonationsState.collectAsStateWithLifecycle()
    val claimedPickupsState by viewModel.myClaimedPickupsState.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val radiusKm by viewModel.radiusKm.collectAsStateWithLifecycle()
    val selectedFoodType by viewModel.selectedFoodType.collectAsStateWithLifecycle()
    val busyDonationId by viewModel.busyDonationId.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmittingDonation.collectAsStateWithLifecycle()

    BackHandler(enabled = activeTab != AppTab.NEARBY) {
        activeTab = AppTab.NEARBY
    }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is AppEvent.Banner -> {
                    snackbarHostState.showSnackbar(event.message)
                }
                is AppEvent.ClaimConfirmed -> {
                    claimModalResult = event.claimResult
                }
            }
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.img_brand_emblem),
                                contentDescription = "Share Food Share Love logo",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(32.dp)
                                    .clip(CircleShape)
                            )
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleLarge
                            )
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        AppTab.entries.forEach { tab ->
                            val selected = activeTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { activeTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = stringResource(tab.labelRes)
                                    )
                                },
                                label = { Text(stringResource(tab.labelRes)) },
                                modifier = Modifier.testTag(tab.tag)
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                    contentAlignment = Alignment.TopCenter
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp)
                    ) {
                        when (activeTab) {
                            AppTab.NEARBY -> NearbyDiscoveryScreen(
                                nearbyState = nearbyState,
                                userLocation = userLocation,
                                radiusKm = radiusKm,
                                selectedFoodType = selectedFoodType,
                                busyDonationId = busyDonationId,
                                currentUserId = currentUserId,
                                onLocationSelected = viewModel::updateLocation,
                                onRadiusChange = viewModel::updateRadiusKm,
                                onFoodTypeSelected = viewModel::updateFoodFilter,
                                onClaimDonation = viewModel::claimDonation,
                                onNavigateToDonate = { activeTab = AppTab.DONATE }
                            )

                            AppTab.DONATE -> DonateFoodScreen(
                                currentLocation = userLocation,
                                isSubmitting = isSubmitting,
                                onSubmitDonation = { title, desc, foodType, servings, expiresIn, address, lat, lng, imageUri ->
                                    viewModel.createDonation(
                                        title = title,
                                        description = desc,
                                        foodType = foodType,
                                        servingsCount = servings,
                                        expiresInHours = expiresIn,
                                        pickupAddress = address,
                                        latitude = lat,
                                        longitude = lng,
                                        imageUrl = imageUri,
                                        onSuccess = { activeTab = AppTab.ACTIVITY }
                                    )
                                }
                            )

                            AppTab.ACTIVITY -> ActivityScreen(
                                claimedPickupsState = claimedPickupsState,
                                myDonationsState = myDonationsState,
                                busyDonationId = busyDonationId,
                                onVerifyOtp = viewModel::verifyPickupWithOtp,
                                onMarkDelivered = viewModel::markDelivered,
                                onDeleteDonation = viewModel::deleteDonation
                            )

                            AppTab.STACK -> TechStackScreen(
                                userName = userName,
                                userEmail = userEmail,
                                onCopiedSnippet = { msg ->
                                    scope.launch { snackbarHostState.showSnackbar(msg) }
                                },
                                onSignOutClick = {
                                    signOutUser(credentialManager, scope)
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    claimModalResult?.let { result ->
        AlertDialog(
            onDismissRequest = { claimModalResult = null },
            title = {
                Text(
                    if (result.alreadyClaimedBySelf) "Claim Already Locked" else "Pickup Atomically Locked!"
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "This listing is now reserved exclusively for you. Head to the pickup address and verify the donor's 4-digit OTP under Activity -> Claimed Pickups.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "GENERATED 4-DIGIT PICKUP OTP",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                text = result.pickupOtp,
                                style = OtpDisplayTextStyle,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        claimModalResult = null
                        activeTab = AppTab.ACTIVITY
                    },
                    modifier = Modifier.testTag("go_to_claimed_pickups_button")
                ) {
                    Text("Go to Claimed Pickups")
                }
            }
        )
    }
}
