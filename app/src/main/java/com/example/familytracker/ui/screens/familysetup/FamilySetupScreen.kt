package com.example.familytracker.ui.screens.familysetup

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddHome
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.ui.components.BannerTone
import com.example.familytracker.ui.components.EmptyState
import com.example.familytracker.ui.components.ErrorStateCard
import com.example.familytracker.ui.components.PrimaryButton
import com.example.familytracker.ui.components.QrCameraScanner
import com.example.familytracker.ui.components.ScreenSkeletonList
import com.example.familytracker.ui.components.SecondaryButton
import com.example.familytracker.ui.components.StatusBanner
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.FamilyTrackerTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class SetupTab {
    CREATE_FAMILY,
    SCAN_QR
}

@HiltViewModel
class FamilySetupViewModel @Inject constructor(
    private val repository: FamilyRepository
) : ViewModel() {
    val session = repository.sessionState
    val isLiveCloud = repository.isLiveCloudBackend

    var isSubmitting by mutableStateOf(false)
        private set

    var inviteError by mutableStateOf<String?>(null)
        private set

    fun createFamily(name: String, onComplete: () -> Unit) {
        viewModelScope.launch {
            isSubmitting = true
            inviteError = null
            val result = repository.createFamily(name)
            isSubmitting = false
            result.fold(
                onSuccess = { onComplete() },
                onFailure = { err -> inviteError = err.message ?: "Could not create family group." }
            )
        }
    }

    fun joinWithCode(code: String, onComplete: () -> Unit) {
        if (isSubmitting) return
        viewModelScope.launch {
            isSubmitting = true
            inviteError = null
            val result = repository.joinFamilyWithCode(code)
            isSubmitting = false
            result.fold(
                onSuccess = { onComplete() },
                onFailure = { err -> inviteError = err.message ?: "Could not join with that invite code." }
            )
        }
    }

    fun clearError() {
        inviteError = null
    }

    fun resetPreviewState() {
        viewModelScope.launch {
            repository.setPreviewState(ScreenPreviewState.LIVE)
        }
    }
}

@Composable
fun FamilySetupRoute(
    onFamilyReady: () -> Unit,
    viewModel: FamilySetupViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    FamilySetupScreen(
        isChildAccount = session.isChildSession,
        isLiveCloud = viewModel.isLiveCloud,
        previewState = session.previewState,
        isSubmitting = viewModel.isSubmitting,
        inviteError = viewModel.inviteError,
        onCreateFamily = { name -> viewModel.createFamily(name, onFamilyReady) },
        onJoinWithCode = { code -> viewModel.joinWithCode(code, onFamilyReady) },
        onClearInviteError = viewModel::clearError,
        onResetPreviewState = viewModel::resetPreviewState
    )
}

@Composable
fun FamilySetupScreen(
    onCreateFamily: (String) -> Unit,
    onJoinWithCode: (String) -> Unit,
    modifier: Modifier = Modifier,
    isChildAccount: Boolean = false,
    isLiveCloud: Boolean = false,
    previewState: ScreenPreviewState = ScreenPreviewState.LIVE,
    isSubmitting: Boolean = false,
    inviteError: String? = null,
    onClearInviteError: () -> Unit = {},
    onResetPreviewState: () -> Unit = {}
) {
    var activeTab by rememberSaveable {
        mutableStateOf(if (isChildAccount) SetupTab.SCAN_QR else SetupTab.CREATE_FAMILY)
    }
    LaunchedEffect(isChildAccount) {
        if (isChildAccount) activeTab = SetupTab.SCAN_QR
    }

    var familyName by rememberSaveable { mutableStateOf("Silva Family") }
    var manualCode by rememberSaveable { mutableStateOf("") }

    val ext = FamTheme.colors
    val isOffline = previewState == ScreenPreviewState.OFFLINE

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
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = if (isChildAccount) "Join your parent's family" else "Set up your family group",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = if (isChildAccount) {
                        "Ask your parent to open FamShare -> Family and show their short-lived invite QR code."
                    } else {
                        "Create a new private family as Admin, or scan an unexpired QR code from another family Admin."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (isOffline) {
                StatusBanner(
                    title = "Offline — cannot verify invite code",
                    subtitle = "Creating or joining a family requires a brief connection to Firebase Realtime Database.",
                    tone = BannerTone.OFFLINE
                )
            }

            if (inviteError != null) {
                StatusBanner(
                    title = "Could not complete family setup",
                    subtitle = inviteError,
                    tone = BannerTone.ERROR,
                    actionLabel = "Dismiss",
                    onActionClick = onClearInviteError
                )
            }

            when (previewState) {
                ScreenPreviewState.LOADING -> ScreenSkeletonList(count = 2)

                ScreenPreviewState.EMPTY -> EmptyState(
                    icon = Icons.Rounded.GroupAdd,
                    title = "Not part of a family yet",
                    description = "You are signed in, but have not created or joined a family circle yet.",
                    actionText = "Set up family",
                    onActionClick = onResetPreviewState
                )

                ScreenPreviewState.ERROR -> ErrorStateCard(
                    title = "Invite verification unavailable",
                    description = "Realtime Database rules rejected the request or timed out. Verify your network clock and retry.",
                    onRetry = onResetPreviewState
                )

                ScreenPreviewState.LIVE, ScreenPreviewState.OFFLINE -> {
                    if (!isChildAccount) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(20.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            SetupSegmentButton(
                                selected = activeTab == SetupTab.CREATE_FAMILY,
                                label = "Create family",
                                onClick = { activeTab = SetupTab.CREATE_FAMILY },
                                modifier = Modifier.weight(1f)
                            )
                            SetupSegmentButton(
                                selected = activeTab == SetupTab.SCAN_QR,
                                label = "Scan invite QR",
                                onClick = { activeTab = SetupTab.SCAN_QR },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    if (activeTab == SetupTab.CREATE_FAMILY && !isChildAccount) {
                        val cardShape = RoundedCornerShape(24.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(ext.elevatedCard)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(ext.accentContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AddHome,
                                        contentDescription = null,
                                        tint = ext.onAccentContainer
                                    )
                                }
                                Column {
                                    Text(
                                        text = "New family group",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "You will be the family Admin",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            OutlinedTextField(
                                value = familyName,
                                onValueChange = { familyName = it },
                                label = { Text("Family group name") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            Text(
                                text = "After creating the group, open the Family screen anytime to show a 10-minute invite QR code for adults and children.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            PrimaryButton(
                                text = "Create Family & Continue",
                                enabled = familyName.isNotBlank() && !isOffline,
                                isLoading = isSubmitting,
                                onClick = { onCreateFamily(familyName) }
                            )
                        }
                    } else {
                        val cardShape = RoundedCornerShape(24.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(cardShape)
                                .background(ext.elevatedCard)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                                .padding(20.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            QrCameraScanner(
                                isProcessing = isSubmitting,
                                onQrCodeDetected = { rawQr ->
                                    if (!isOffline) {
                                        onJoinWithCode(rawQr)
                                    }
                                }
                            )

                            if (!isLiveCloud) {
                                PrimaryButton(
                                    text = "Simulate QR Scan (Demo)",
                                    leadingIcon = Icons.Rounded.QrCodeScanner,
                                    enabled = !isOffline,
                                    isLoading = isSubmitting,
                                    onClick = { onJoinWithCode("K7P-94M") }
                                )
                            }

                            OutlinedTextField(
                                value = manualCode,
                                onValueChange = { manualCode = it.uppercase() },
                                label = { Text("Or enter 6-character invite code (e.g. K7P-94M)") },
                                singleLine = true,
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier.fillMaxWidth()
                            )

                            SecondaryButton(
                                text = "Join with Invite Code",
                                enabled = manualCode.isNotBlank() && !isOffline && !isSubmitting,
                                onClick = { onJoinWithCode(manualCode) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupSegmentButton(
    selected: Boolean,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .defaultMinSize(minHeight = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primary
                else Color.Transparent
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.titleSmall,
            color = if (selected) MaterialTheme.colorScheme.onPrimary
            else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Preview(name = "Family Setup - Light", showBackground = true)
@Composable
private fun FamilySetupLightPreview() {
    FamilyTrackerTheme(darkTheme = false) {
        FamilySetupScreen(onCreateFamily = {}, onJoinWithCode = {})
    }
}

@Preview(name = "Family Setup - Dark", showBackground = true)
@Composable
private fun FamilySetupDarkPreview() {
    FamilyTrackerTheme(darkTheme = true) {
        FamilySetupScreen(isChildAccount = true, onCreateFamily = {}, onJoinWithCode = {})
    }
}
