package com.example.familytracker.ui.screens.onboarding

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
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.PrivacyTip
import androidx.compose.material.icons.rounded.Timeline
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.example.familytracker.ui.components.ScreenSkeletonList
import com.example.familytracker.ui.components.StatusBanner
import com.example.familytracker.ui.theme.BrandAccent
import com.example.familytracker.ui.theme.BrandPrimary
import com.example.familytracker.ui.theme.BrandPrimaryDeep
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.FamilyTrackerTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val repository: FamilyRepository
) : ViewModel() {
    val session = repository.sessionState

    fun acceptConsent(onAccepted: () -> Unit) {
        viewModelScope.launch {
            repository.completeOnboarding()
            onAccepted()
        }
    }

    fun resetPreviewState() {
        viewModelScope.launch {
            repository.setPreviewState(ScreenPreviewState.LIVE)
        }
    }
}

@Composable
fun OnboardingRoute(
    onNavigateToSignIn: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    OnboardingScreen(
        previewState = session.previewState,
        onResetPreviewState = viewModel::resetPreviewState,
        onContinue = { viewModel.acceptConsent(onNavigateToSignIn) }
    )
}

@Composable
fun OnboardingScreen(
    onContinue: () -> Unit,
    modifier: Modifier = Modifier,
    previewState: ScreenPreviewState = ScreenPreviewState.LIVE,
    onResetPreviewState: () -> Unit = {}
) {
    var hasConsented by rememberSaveable { mutableStateOf(false) }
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
            if (previewState == ScreenPreviewState.OFFLINE) {
                StatusBanner(
                    title = "No internet connection",
                    subtitle = "You can review privacy disclosures offline. Sign-in will connect once you are back online.",
                    tone = BannerTone.OFFLINE
                )
            }

            when (previewState) {
                ScreenPreviewState.LOADING -> {
                    Spacer(modifier = Modifier.height(16.dp))
                    ScreenSkeletonList(count = 3)
                }

                ScreenPreviewState.EMPTY -> {
                    Spacer(modifier = Modifier.height(32.dp))
                    EmptyState(
                        icon = Icons.Rounded.PrivacyTip,
                        title = "Privacy policy unavailable",
                        description = "Transparency summary could not be loaded right now.",
                        actionText = "Reload disclosures",
                        onActionClick = onResetPreviewState
                    )
                }

                ScreenPreviewState.ERROR -> {
                    Spacer(modifier = Modifier.height(32.dp))
                    ErrorStateCard(
                        title = "Unable to prepare setup",
                        description = "Local storage preferences could not be initialized on this device.",
                        onRetry = onResetPreviewState
                    )
                }

                ScreenPreviewState.LIVE, ScreenPreviewState.OFFLINE -> {
                    // Hero Emblem Card
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(28.dp))
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(BrandPrimaryDeep, BrandPrimary, BrandAccent)
                                )
                            )
                            .padding(24.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Box(
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(CircleShape)
                                    .background(Color.White.copy(alpha = 0.18f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = "Location sharing built on family trust.",
                                style = MaterialTheme.typography.headlineMedium,
                                color = Color.White
                            )
                            Text(
                                text = "Private, ad-free, and transparent. Before we begin, here is exactly what FamShare collects and who can see it.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.9f)
                            )
                        }
                    }

                    // Section 1: What is shared
                    DisclosureCard(
                        sectionTitle = "What is shared",
                        items = listOf(
                            DisclosureRowData(
                                icon = Icons.Rounded.MyLocation,
                                title = "Live coordinates & speed",
                                body = "Current street position, heading arrow, and speed in km/h while sharing is active."
                            ),
                            DisclosureRowData(
                                icon = Icons.Rounded.BatteryChargingFull,
                                title = "Device battery & status",
                                body = "Battery percentage and charging state so family knows if your phone is running low."
                            ),
                            DisclosureRowData(
                                icon = Icons.Rounded.Timeline,
                                title = "30-day route history",
                                body = "Daily trips and stops, automatically deleted after 30 days. Adults can hide their history anytime."
                            )
                        )
                    )

                    // Section 2: Who sees it & privacy rules
                    DisclosureCard(
                        sectionTitle = "Who sees it & your controls",
                        items = listOf(
                            DisclosureRowData(
                                icon = Icons.Rounded.Groups,
                                title = "Your invited family group only",
                                body = "Protected by database security rules. Never sold, shared with advertisers, or accessible outside your family."
                            ),
                            DisclosureRowData(
                                icon = Icons.Rounded.NotificationsActive,
                                title = "Always-visible sharing indicator",
                                body = "A persistent notification stays visible whenever location is shared. There is no hidden or stealth mode."
                            ),
                            DisclosureRowData(
                                icon = Icons.Rounded.CheckCircle,
                                title = "Pause anytime",
                                body = "Adults can pause live sharing or leave the family group with one tap in Settings."
                            )
                        )
                    )

                    // Consent toggle card (>= 48dp touch target)
                    val consentShape = RoundedCornerShape(20.dp)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 64.dp)
                            .clip(consentShape)
                            .background(
                                if (hasConsented) ext.accentContainer
                                else ext.elevatedCard
                            )
                            .border(
                                width = 1.5.dp,
                                color = if (hasConsented) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant,
                                shape = consentShape
                            )
                            .clickable { hasConsented = !hasConsented }
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Checkbox(
                            checked = hasConsented,
                            onCheckedChange = { hasConsented = it },
                            colors = CheckboxDefaults.colors(
                                checkedColor = MaterialTheme.colorScheme.primary
                            )
                        )
                        Text(
                            text = "I understand what location and battery data is shared with my family group and consent to transparent sharing.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (hasConsented) ext.onAccentContainer
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    PrimaryButton(
                        text = "Agree & Continue",
                        enabled = hasConsented,
                        onClick = onContinue
                    )
                }
            }
        }
    }
}

private data class DisclosureRowData(
    val icon: ImageVector,
    val title: String,
    val body: String
)

@Composable
private fun DisclosureCard(
    sectionTitle: String,
    items: List<DisclosureRowData>
) {
    val ext = FamTheme.colors
    val shape = RoundedCornerShape(24.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ext.elevatedCard)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f), shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        Text(
            text = sectionTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )

        items.forEach { item ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(ext.accentContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = ext.onAccentContainer,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = item.body,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Preview(name = "Onboarding - Light", showBackground = true)
@Composable
private fun OnboardingLightPreview() {
    FamilyTrackerTheme(darkTheme = false) {
        OnboardingScreen(onContinue = {})
    }
}

@Preview(name = "Onboarding - Dark", showBackground = true)
@Composable
private fun OnboardingDarkPreview() {
    FamilyTrackerTheme(darkTheme = true) {
        OnboardingScreen(onContinue = {})
    }
}
