package com.example.familytracker.ui.screens.signin

import android.content.Context
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChildCare
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material.icons.rounded.PersonOff
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familytracker.data.auth.GoogleSignInHelper
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.ui.components.BannerTone
import com.example.familytracker.ui.components.EmptyState
import com.example.familytracker.ui.components.ErrorStateCard
import com.example.familytracker.ui.components.ScreenSkeletonList
import com.example.familytracker.ui.components.StatusBanner
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.FamilyTrackerTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SignInViewModel @Inject constructor(
    private val repository: FamilyRepository
) : ViewModel() {
    val session = repository.sessionState
    val isLiveCloud = repository.isLiveCloudBackend
    val isGoogleOAuthReady = GoogleSignInHelper.isGoogleOAuthConfigured()

    var busyMode by mutableStateOf<String?>(null)
        private set

    var authError by mutableStateOf<String?>(null)
        private set

    fun continueWithGoogle(activityContext: Context, onSuccess: (alreadyInFamily: Boolean) -> Unit) {
        viewModelScope.launch {
            busyMode = "google"
            authError = null

            val signInResult = if (repository.isLiveCloudBackend) {
                val tokenResult = GoogleSignInHelper.requestGoogleIdToken(activityContext)
                tokenResult.fold(
                    onSuccess = { tok ->
                        repository.signInWithGoogle(
                            idToken = tok.idToken,
                            rawNonce = tok.rawNonce,
                            displayName = tok.displayName,
                            photoUrl = tok.photoUrl
                        )
                    },
                    onFailure = { err -> Result.failure(err) }
                )
            } else {
                repository.signInWithGoogle()
            }

            busyMode = null
            signInResult.fold(
                onSuccess = { onSuccess(repository.sessionState.value.hasJoinedFamily) },
                onFailure = { err -> authError = err.message ?: "Google sign-in failed." }
            )
        }
    }

    fun continueAsAdultQuick(adultName: String, onSuccess: (alreadyInFamily: Boolean) -> Unit) {
        viewModelScope.launch {
            busyMode = "google"
            authError = null
            val result = repository.signInAsAdultAnonymous(adultName)
            busyMode = null
            result.fold(
                onSuccess = { onSuccess(repository.sessionState.value.hasJoinedFamily) },
                onFailure = { err -> authError = err.message ?: "Sign-in failed." }
            )
        }
    }

    fun joinAsChild(childName: String, onSuccess: (alreadyInFamily: Boolean) -> Unit) {
        viewModelScope.launch {
            busyMode = "child"
            authError = null
            val result = repository.signInAsChild(childName)
            busyMode = null
            result.fold(
                onSuccess = { onSuccess(repository.sessionState.value.hasJoinedFamily) },
                onFailure = { err -> authError = err.message ?: "Anonymous child sign-in failed." }
            )
        }
    }

    fun clearError() {
        authError = null
    }

    fun resetPreviewState() {
        viewModelScope.launch {
            repository.setPreviewState(ScreenPreviewState.LIVE)
        }
    }
}

@Composable
fun SignInRoute(
    onSignedIn: (alreadyInFamily: Boolean) -> Unit,
    viewModel: SignInViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val context = LocalContext.current

    SignInScreen(
        previewState = session.previewState,
        isLiveCloud = viewModel.isLiveCloud,
        isGoogleOAuthReady = viewModel.isGoogleOAuthReady,
        busyMode = viewModel.busyMode,
        authError = viewModel.authError,
        onContinueWithGoogle = { viewModel.continueWithGoogle(context, onSignedIn) },
        onContinueAsAdultQuick = { name -> viewModel.continueAsAdultQuick(name, onSignedIn) },
        onJoinAsChild = { childName -> viewModel.joinAsChild(childName, onSignedIn) },
        onDismissAuthError = viewModel::clearError,
        onResetPreviewState = viewModel::resetPreviewState
    )
}

@Composable
fun SignInScreen(
    onContinueWithGoogle: () -> Unit,
    onJoinAsChild: (String) -> Unit,
    modifier: Modifier = Modifier,
    previewState: ScreenPreviewState = ScreenPreviewState.LIVE,
    isLiveCloud: Boolean = false,
    isGoogleOAuthReady: Boolean = false,
    busyMode: String? = null,
    authError: String? = null,
    onContinueAsAdultQuick: (String) -> Unit = {},
    onDismissAuthError: () -> Unit = {},
    onResetPreviewState: () -> Unit = {}
) {
    val ext = FamTheme.colors
    val haptics = LocalHapticFeedback.current
    val isOffline = previewState == ScreenPreviewState.OFFLINE

    var showChildNameDialog by remember { mutableStateOf(false) }
    var childNameInput by rememberSaveable { mutableStateOf("") }
    var showAdultNameDialog by remember { mutableStateOf(false) }
    var adultNameInput by rememberSaveable { mutableStateOf("") }

    if (showAdultNameDialog) {
        AlertDialog(
            onDismissRequest = { showAdultNameDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Adult Display Name",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "GOOGLE_WEB_CLIENT_ID is not added in local.properties yet. Enter your name to sign in immediately via Supabase Auth for 2-phone testing.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = adultNameInput,
                        onValueChange = { adultNameInput = it },
                        label = { Text("Your name (e.g. Tharusha)") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showAdultNameDialog = false
                        onContinueAsAdultQuick(adultNameInput.trim().ifEmpty { "Parent" })
                    }
                ) {
                    Text("Continue", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = { showAdultNameDialog = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    if (showChildNameDialog) {
        AlertDialog(
            onDismissRequest = { showChildNameDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Child's first name",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "Enter the name shown on your family map. Next, you'll scan a parent's invite QR code.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = childNameInput,
                        onValueChange = { childNameInput = it },
                        label = { Text("Child's name (e.g. Maya)") },
                        singleLine = true,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showChildNameDialog = false
                        onJoinAsChild(childNameInput.trim().ifEmpty { "Child" })
                    }
                ) {
                    Text("Continue", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = { showChildNameDialog = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (isOffline) {
                    StatusBanner(
                        title = "Device is offline",
                        subtitle = "Connect to Wi-Fi or mobile data to authenticate with Firebase.",
                        tone = BannerTone.OFFLINE
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                if (authError != null) {
                    StatusBanner(
                        title = "Sign-in could not complete",
                        subtitle = authError,
                        tone = BannerTone.ERROR,
                        actionLabel = "Dismiss",
                        onActionClick = onDismissAuthError
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                }

                when (previewState) {
                    ScreenPreviewState.LOADING -> {
                        Spacer(modifier = Modifier.height(24.dp))
                        ScreenSkeletonList(count = 2)
                    }

                    ScreenPreviewState.EMPTY -> {
                        Spacer(modifier = Modifier.height(40.dp))
                        EmptyState(
                            icon = Icons.Rounded.PersonOff,
                            title = "No active account on device",
                            description = "Sign in with Google as an adult or join as a child using a parent's invite QR code.",
                            actionText = "Show sign-in options",
                            onActionClick = onResetPreviewState
                        )
                    }

                    ScreenPreviewState.ERROR -> {
                        Spacer(modifier = Modifier.height(40.dp))
                        ErrorStateCard(
                            title = "Authentication failed",
                            description = "Google Play Services could not complete the sign-in handshake. Check your connection and try again.",
                            onRetry = onResetPreviewState
                        )
                    }

                    ScreenPreviewState.LIVE, ScreenPreviewState.OFFLINE -> {
                        Spacer(modifier = Modifier.height(20.dp))

                        // Branded Family Radar Hero Emblem
                        Box(
                            modifier = Modifier.size(112.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(112.dp)
                                    .clip(CircleShape)
                                    .background(ext.accentContainer.copy(alpha = 0.65f))
                            )
                            Box(
                                modifier = Modifier
                                    .size(80.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FamilyRestroom,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(40.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(24.dp))

                        Text(
                            text = "Welcome to FamShare",
                            style = MaterialTheme.typography.headlineLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        Text(
                            text = "Choose how you are joining your family group. One private app for parents, relatives, and kids.",
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )

                        Spacer(modifier = Modifier.height(32.dp))

                        // Option 1: Continue with Google (Adults)
                        val cardShape = RoundedCornerShape(24.dp)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(6.dp, cardShape, ambientColor = ext.softShadow, spotColor = ext.softShadow)
                                .clip(cardShape)
                                .border(1.5.dp, MaterialTheme.colorScheme.primary, cardShape)
                                .clickable(enabled = !isOffline && busyMode == null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    if (isLiveCloud && !isGoogleOAuthReady) {
                                        showAdultNameDialog = true
                                    } else {
                                        onContinueWithGoogle()
                                    }
                                },
                            color = ext.elevatedCard,
                            shape = cardShape
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(Color.White)
                                        .border(1.dp, Color(0xFFE2E8F0), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (busyMode == "google") {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        GoogleGlyph(modifier = Modifier.size(24.dp))
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Continue with Google",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "For adults · Create a family or join as an adult member",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        // Option 2: Join as a child (Anonymous Auth + QR scan)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 88.dp)
                                .shadow(3.dp, cardShape, ambientColor = ext.softShadow, spotColor = ext.softShadow)
                                .clip(cardShape)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                                .clickable(enabled = !isOffline && busyMode == null) {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    showChildNameDialog = true
                                },
                            color = ext.elevatedCard,
                            shape = cardShape
                        ) {
                            Row(
                                modifier = Modifier.padding(20.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(CircleShape)
                                        .background(ext.accentContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (busyMode == "child") {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(22.dp),
                                            strokeWidth = 2.5.dp
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.ChildCare,
                                            contentDescription = null,
                                            tint = ext.onAccentContainer,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Join as a child",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Anonymous auth · Scan a parent's family QR code on the next step",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                Icon(
                                    imageVector = Icons.Rounded.QrCodeScanner,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(24.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.VerifiedUser,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = if (isLiveCloud) {
                        "Connected to Supabase Cloud (Auth, Postgres & Realtime)"
                    } else {
                        "Local Demo Mode · Add SUPABASE_URL & SUPABASE_ANON_KEY to local.properties"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun GoogleGlyph(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val stroke = size.minDimension * 0.19f
        val style = Stroke(width = stroke, cap = StrokeCap.Butt)
        drawArc(
            color = Color(0xFFEA4335),
            startAngle = 215f,
            sweepAngle = 100f,
            useCenter = false,
            style = style
        )
        drawArc(
            color = Color(0xFFFBBC05),
            startAngle = 145f,
            sweepAngle = 70f,
            useCenter = false,
            style = style
        )
        drawArc(
            color = Color(0xFF34A853),
            startAngle = 45f,
            sweepAngle = 100f,
            useCenter = false,
            style = style
        )
        drawArc(
            color = Color(0xFF4285F4),
            startAngle = -15f,
            sweepAngle = 60f,
            useCenter = false,
            style = style
        )
        drawLine(
            color = Color(0xFF4285F4),
            start = center,
            end = center.copy(x = size.width * 0.92f),
            strokeWidth = stroke
        )
    }
}

@Preview(name = "Sign In - Light", showBackground = true)
@Composable
private fun SignInLightPreview() {
    FamilyTrackerTheme(darkTheme = false) {
        SignInScreen(onContinueWithGoogle = {}, onJoinAsChild = {})
    }
}

@Preview(name = "Sign In - Dark", showBackground = true)
@Composable
private fun SignInDarkPreview() {
    FamilyTrackerTheme(darkTheme = true) {
        SignInScreen(onContinueWithGoogle = {}, onJoinAsChild = {})
    }
}
