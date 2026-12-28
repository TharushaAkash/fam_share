package com.example.familytracker.ui.screens.permissions

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.LocationDisabled
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familytracker.data.device.DeviceStatusMonitor
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.domain.model.PermissionGrantStatus
import com.example.familytracker.domain.model.PermissionStepId
import com.example.familytracker.domain.model.PermissionStepItem
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.service.LocationServiceController
import com.example.familytracker.ui.components.BannerTone
import com.example.familytracker.ui.components.EmptyState
import com.example.familytracker.ui.components.ErrorStateCard
import com.example.familytracker.ui.components.PrimaryButton
import com.example.familytracker.ui.components.ScreenSkeletonList
import com.example.familytracker.ui.components.SecondaryButton
import com.example.familytracker.ui.components.StatusBanner
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.FamilyTrackerTheme
import com.example.familytracker.ui.theme.tabular
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class PermissionsViewModel @Inject constructor(
    private val repository: FamilyRepository,
    private val deviceStatusMonitor: DeviceStatusMonitor,
    private val serviceController: LocationServiceController
) : ViewModel() {
    val session = repository.sessionState

    private val _steps = MutableStateFlow(deviceStatusMonitor.buildRealPermissionSteps())
    val steps: StateFlow<List<PermissionStepItem>> = _steps.asStateFlow()

    fun refreshPermissions() {
        _steps.value = deviceStatusMonitor.buildRealPermissionSteps()
    }

    fun finishSetup(onNavigateHome: () -> Unit) {
        viewModelScope.launch {
            repository.completePermissionsSetup()
            if (deviceStatusMonitor.hasAnyLocationPermission() && !repository.sessionState.value.isSharingPaused) {
                serviceController.startTracking()
            }
            onNavigateHome()
        }
    }

    fun resetPreviewState() {
        viewModelScope.launch {
            repository.setPreviewState(ScreenPreviewState.LIVE)
        }
    }
}

@SuppressLint("BatteryLife")
@Composable
fun PermissionsRoute(
    onPermissionsComplete: () -> Unit,
    viewModel: PermissionsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val steps by viewModel.steps.collectAsStateWithLifecycle()

    // Automatically refresh real Android permission states when returning from system dialogs/settings
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshPermissions()
    }

    val fineLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshPermissions()
    }

    val backgroundLocationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshPermissions()
        if (!granted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            // Android 11+ often requires selecting "Allow all the time" in App Settings
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", context.packageName, null)
            )
            runCatching { context.startActivity(intent) }
        }
    }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        viewModel.refreshPermissions()
    }

    fun requestStepPermission(step: PermissionStepItem) {
        when (step.id) {
            PermissionStepId.FINE_LOCATION -> {
                if (step.status == PermissionGrantStatus.LOCATION_DISABLED) {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    }
                } else {
                    fineLocationLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_FINE_LOCATION,
                            Manifest.permission.ACCESS_COARSE_LOCATION
                        )
                    )
                }
            }

            PermissionStepId.BACKGROUND_LOCATION -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    backgroundLocationLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                } else {
                    viewModel.refreshPermissions()
                }
            }

            PermissionStepId.NOTIFICATIONS -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    viewModel.refreshPermissions()
                }
            }

            PermissionStepId.BATTERY_OPTIMIZATION -> {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:${context.packageName}")
                }
                runCatching {
                    context.startActivity(intent)
                }.onFailure {
                    runCatching {
                        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                    }
                }
            }
        }
    }

    PermissionsScreen(
        steps = steps,
        previewState = session.previewState,
        onRequestStep = ::requestStepPermission,
        onFinish = { viewModel.finishSetup(onPermissionsComplete) },
        onResetPreviewState = viewModel::resetPreviewState
    )
}

@Composable
fun PermissionsScreen(
    steps: List<PermissionStepItem>,
    onRequestStep: (PermissionStepItem) -> Unit,
    onFinish: () -> Unit,
    modifier: Modifier = Modifier,
    previewState: ScreenPreviewState = ScreenPreviewState.LIVE,
    onResetPreviewState: () -> Unit = {}
) {
    val initialIndex = steps.indexOfFirst { it.status != PermissionGrantStatus.GRANTED }
        .let { if (it == -1) 0 else it }
    var currentIndex by rememberSaveable { mutableIntStateOf(initialIndex) }
    val safeIndex = currentIndex.coerceIn(0, (steps.size - 1).coerceAtLeast(0))
    val ext = FamTheme.colors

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
                    text = "Device permissions",
                    style = MaterialTheme.typography.headlineLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "One clear step at a time. FamShare never forces location on and shows every permission's live status.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (previewState == ScreenPreviewState.OFFLINE) {
                StatusBanner(
                    title = "Offline — permissions still work locally",
                    subtitle = "Android permissions are configured on-device. Points recorded offline will upload once online.",
                    tone = BannerTone.OFFLINE
                )
            }

            when {
                previewState == ScreenPreviewState.LOADING -> ScreenSkeletonList(count = 2)

                previewState == ScreenPreviewState.EMPTY || steps.isEmpty() -> EmptyState(
                    icon = Icons.Rounded.CheckCircle,
                    title = "All permissions configured",
                    description = "Your phone is ready to share live family location updates.",
                    actionText = "Open Live Map",
                    onActionClick = onFinish
                )

                previewState == ScreenPreviewState.ERROR -> ErrorStateCard(
                    title = "Could not read permission state",
                    description = "Android PackageManager did not return location permission status. Retry or open system settings.",
                    onRetry = onResetPreviewState
                )

                else -> {
                    val activeStep = steps[safeIndex]
                    val grantedCount = steps.count { it.status == PermissionGrantStatus.GRANTED }
                    val allGranted = grantedCount == steps.size

                    // Step indicator bar (1 step per permission)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        steps.forEachIndexed { idx, step ->
                            val isCurrent = idx == safeIndex
                            val isGranted = step.status == PermissionGrantStatus.GRANTED
                            val pillShape = RoundedCornerShape(16.dp)
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .defaultMinSize(minHeight = 48.dp)
                                    .clip(pillShape)
                                    .background(
                                        when {
                                            isCurrent -> MaterialTheme.colorScheme.primary
                                            isGranted -> ext.liveContainer
                                            else -> MaterialTheme.colorScheme.surfaceContainerHigh
                                        }
                                    )
                                    .border(
                                        width = 1.dp,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.outlineVariant,
                                        shape = pillShape
                                    )
                                    .clickable { currentIndex = idx }
                                    .padding(horizontal = 8.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Icon(
                                    imageVector = if (isGranted) Icons.Rounded.CheckCircle else Icons.Rounded.Schedule,
                                    contentDescription = step.status.label,
                                    tint = when {
                                        isCurrent -> MaterialTheme.colorScheme.onPrimary
                                        isGranted -> ext.onLiveContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(modifier = Modifier.size(4.dp))
                                Text(
                                    text = "${step.stepNumber}/${steps.size}",
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = when {
                                        isCurrent -> MaterialTheme.colorScheme.onPrimary
                                        isGranted -> ext.onLiveContainer
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }

                    // Active single-permission focused card
                    AnimatedContent(
                        targetState = activeStep,
                        transitionSpec = { fadeIn() togetherWith fadeOut() },
                        label = "activePermissionStep"
                    ) { step ->
                        val shape = RoundedCornerShape(28.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(shape)
                                .background(ext.elevatedCard)
                                .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                                .padding(24.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(56.dp)
                                        .clip(CircleShape)
                                        .background(ext.accentContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = iconForStep(step.id),
                                        contentDescription = null,
                                        tint = ext.onAccentContainer,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }

                                PermissionStatusBadge(status = step.status)
                            }

                            Text(
                                text = "Step ${step.stepNumber} of ${steps.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )

                            Text(
                                text = step.title,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )

                            Text(
                                text = step.explanation,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(14.dp),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Shield,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = step.privacyNote,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            if (step.status != PermissionGrantStatus.GRANTED) {
                                PrimaryButton(
                                    text = step.actionLabel,
                                    onClick = { onRequestStep(step) }
                                )
                            } else if (safeIndex < steps.lastIndex) {
                                PrimaryButton(
                                    text = "Next Permission",
                                    onClick = { currentIndex = safeIndex + 1 }
                                )
                            }
                        }
                    }

                    if (allGranted) {
                        PrimaryButton(
                            text = "Start Sharing & Open Map",
                            onClick = onFinish
                        )
                    } else {
                        SecondaryButton(
                            text = "Continue to Map ($grantedCount/${steps.size} granted)",
                            onClick = onFinish
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusBadge(status: PermissionGrantStatus) {
    val ext = FamTheme.colors
    val (bg, fg, icon) = when (status) {
        PermissionGrantStatus.GRANTED -> Triple(ext.liveContainer, ext.onLiveContainer, Icons.Rounded.CheckCircle)
        PermissionGrantStatus.NEEDED -> Triple(ext.staleContainer, ext.onStaleContainer, Icons.Rounded.Schedule)
        PermissionGrantStatus.LOCATION_DISABLED -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.LocationDisabled
        )
    }

    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(16.dp)
        )
        Text(
            text = status.label,
            style = MaterialTheme.typography.labelMedium,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

private fun iconForStep(id: PermissionStepId): ImageVector = when (id) {
    PermissionStepId.FINE_LOCATION -> Icons.Rounded.MyLocation
    PermissionStepId.BACKGROUND_LOCATION -> Icons.Rounded.Explore
    PermissionStepId.NOTIFICATIONS -> Icons.Rounded.NotificationsActive
    PermissionStepId.BATTERY_OPTIMIZATION -> Icons.Rounded.BatterySaver
}

@Preview(name = "Permissions - Light", showBackground = true)
@Composable
private fun PermissionsLightPreview() {
    val sample = listOf(
        PermissionStepItem(
            id = PermissionStepId.FINE_LOCATION,
            stepNumber = 1,
            title = "Precise Location",
            explanation = "Lets your family see which street or school gate you are at.",
            privacyNote = "Shared exclusively with members in your family group.",
            actionLabel = "Allow precise location",
            status = PermissionGrantStatus.GRANTED
        ),
        PermissionStepItem(
            id = PermissionStepId.BACKGROUND_LOCATION,
            stepNumber = 2,
            title = "Background Location",
            explanation = "Updates your marker when your phone is locked during commutes.",
            privacyNote = "Always shows a persistent notification while active.",
            actionLabel = "Enable all-the-time access",
            status = PermissionGrantStatus.NEEDED
        )
    )
    FamilyTrackerTheme(darkTheme = false) {
        PermissionsScreen(steps = sample, onRequestStep = {}, onFinish = {})
    }
}

@Preview(name = "Permissions - Dark", showBackground = true)
@Composable
private fun PermissionsDarkPreview() {
    val sample = listOf(
        PermissionStepItem(
            id = PermissionStepId.BACKGROUND_LOCATION,
            stepNumber = 2,
            title = "Background Location",
            explanation = "Updates your marker when your phone is locked during commutes.",
            privacyNote = "Always shows a persistent notification while active.",
            actionLabel = "Enable all-the-time access",
            status = PermissionGrantStatus.NEEDED
        )
    )
    FamilyTrackerTheme(darkTheme = true) {
        PermissionsScreen(steps = sample, onRequestStep = {}, onFinish = {})
    }
}
