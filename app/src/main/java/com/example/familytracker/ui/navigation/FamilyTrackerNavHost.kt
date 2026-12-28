package com.example.familytracker.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.FamilyRestroom
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.ui.components.FloatingStateInspector
import com.example.familytracker.ui.screens.family.FamilyRoute
import com.example.familytracker.ui.screens.familysetup.FamilySetupRoute
import com.example.familytracker.ui.screens.history.HistoryRoute
import com.example.familytracker.ui.screens.home.HomeRoute
import com.example.familytracker.ui.screens.memberdetail.MemberDetailRoute
import com.example.familytracker.ui.screens.onboarding.OnboardingRoute
import com.example.familytracker.ui.screens.permissions.PermissionsRoute
import com.example.familytracker.ui.screens.settings.SettingsRoute
import com.example.familytracker.ui.screens.signin.SignInRoute
import com.example.familytracker.ui.theme.FamMotion
import com.example.familytracker.ui.theme.rememberReducedMotion
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class RootNavViewModel @Inject constructor(
    private val repository: FamilyRepository
) : ViewModel() {
    val isSessionHydrated = repository.isSessionHydrated
    val session = repository.sessionState

    fun setPreviewState(state: ScreenPreviewState) {
        viewModelScope.launch { repository.setPreviewState(state) }
    }
}

@Composable
fun FamilyTrackerNavHost(
    modifier: Modifier = Modifier,
    viewModel: RootNavViewModel = hiltViewModel()
) {
    val isHydrated by viewModel.isSessionHydrated.collectAsStateWithLifecycle()
    val session by viewModel.session.collectAsStateWithLifecycle()

    // Wait ~20ms for DataStore hydration before mounting NavHost so cold starts never flash Setup/Sign-In
    if (!isHydrated) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.FamilyRestroom,
                    contentDescription = "Loading FamShare",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(36.dp)
                )
            }
        }
        return
    }

    val navController = rememberNavController()
    val reduceMotion = rememberReducedMotion()

    val startDestination: Any = remember {
        when {
            !session.hasCompletedOnboarding -> OnboardingDest
            !session.isSignedIn -> SignInDest
            !session.hasJoinedFamily -> FamilySetupDest
            !session.hasCompletedPermissions -> PermissionsDest
            else -> HomeDest
        }
    }

    val enterAnim: EnterTransition = if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(FamMotion.StandardMs)) + slideInHorizontally(
            animationSpec = tween(FamMotion.StandardMs),
            initialOffsetX = { fullWidth -> fullWidth / 14 }
        )
    }

    val exitAnim: ExitTransition = if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(FamMotion.QuickMs))
    }

    val popEnterAnim: EnterTransition = if (reduceMotion) {
        EnterTransition.None
    } else {
        fadeIn(tween(FamMotion.StandardMs))
    }

    val popExitAnim: ExitTransition = if (reduceMotion) {
        ExitTransition.None
    } else {
        fadeOut(tween(FamMotion.QuickMs)) + slideOutHorizontally(
            animationSpec = tween(FamMotion.QuickMs),
            targetOffsetX = { fullWidth -> fullWidth / 14 }
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        NavHost(
            navController = navController,
            startDestination = startDestination,
            enterTransition = { enterAnim },
            exitTransition = { exitAnim },
            popEnterTransition = { popEnterAnim },
            popExitTransition = { popExitAnim }
        ) {
            composable<OnboardingDest> {
                OnboardingRoute(
                    onNavigateToSignIn = {
                        navController.navigate(SignInDest) {
                            popUpTo(OnboardingDest) { inclusive = true }
                        }
                    }
                )
            }

            composable<SignInDest> {
                SignInRoute(
                    onSignedIn = { alreadyInFamily ->
                        val nextDest: Any = when {
                            alreadyInFamily && session.hasCompletedPermissions -> HomeDest
                            alreadyInFamily -> PermissionsDest
                            else -> FamilySetupDest
                        }
                        navController.navigate(nextDest) {
                            popUpTo(SignInDest) { inclusive = true }
                        }
                    }
                )
            }

            composable<FamilySetupDest> {
                FamilySetupRoute(
                    onFamilyReady = {
                        navController.navigate(PermissionsDest) {
                            popUpTo(FamilySetupDest) { inclusive = true }
                        }
                    }
                )
            }

            composable<PermissionsDest> {
                PermissionsRoute(
                    onPermissionsComplete = {
                        if (!navController.popBackStack(HomeDest, inclusive = false)) {
                            navController.navigate(HomeDest) {
                                popUpTo(PermissionsDest) { inclusive = true }
                            }
                        }
                    }
                )
            }

            composable<HomeDest> {
                HomeRoute(
                    onOpenMemberDetail = { uid ->
                        navController.navigate(MemberDetailDest(memberUid = uid))
                    },
                    onOpenFamily = {
                        navController.navigate(FamilyDest)
                    },
                    onOpenSettings = {
                        navController.navigate(SettingsDest)
                    },
                    onOpenPermissions = {
                        navController.navigate(PermissionsDest)
                    }
                )
            }

            composable<MemberDetailDest> { backStackEntry ->
                val args = backStackEntry.toRoute<MemberDetailDest>()
                MemberDetailRoute(
                    memberUid = args.memberUid,
                    onBack = { navController.popBackStack() },
                    onOpenHistory = { uid ->
                        navController.navigate(HistoryDest(memberUid = uid))
                    }
                )
            }

            composable<HistoryDest> { backStackEntry ->
                val args = backStackEntry.toRoute<HistoryDest>()
                HistoryRoute(
                    memberUid = args.memberUid,
                    onBack = { navController.popBackStack() }
                )
            }

            composable<FamilyDest> {
                FamilyRoute(
                    onBack = { navController.popBackStack() },
                    onOpenMemberDetail = { uid ->
                        navController.navigate(MemberDetailDest(memberUid = uid))
                    }
                )
            }

            composable<SettingsDest> {
                SettingsRoute(
                    onBack = { navController.popBackStack() },
                    onOpenPermissions = {
                        navController.navigate(PermissionsDest)
                    },
                    onSignedOut = {
                        navController.navigate(SignInDest) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onLeftFamily = {
                        navController.navigate(FamilySetupDest) {
                            popUpTo(0) { inclusive = true }
                        }
                    },
                    onReplayOnboarding = {
                        navController.navigate(OnboardingDest) {
                            popUpTo(0) { inclusive = true }
                        }
                    }
                )
            }
        }
    }
}
