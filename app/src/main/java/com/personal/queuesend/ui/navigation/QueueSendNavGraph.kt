package com.personal.queuesend.ui.navigation

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Chat
import androidx.compose.material.icons.rounded.FormatListBulleted
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.personal.queuesend.domain.model.UserPreferences
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.ui.editor.QueueEditorScreen
import com.personal.queuesend.ui.home.HomeScreen
import com.personal.queuesend.ui.onboarding.ConsentGateScreen
import com.personal.queuesend.ui.onboarding.OnboardingWizardScreen
import com.personal.queuesend.ui.sandbox.TestChatScreen
import com.personal.queuesend.ui.settings.SettingsScreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import javax.inject.Inject

@Serializable
object ConsentGateRoute

@Serializable
object OnboardingWizardRoute

@Serializable
object MainShellRoute

@Serializable
data class QueueEditorRoute(val presetId: Long? = null)

@HiltViewModel
class NavEntryViewModel @Inject constructor(
    preferencesRepository: PreferencesRepository
) : ViewModel() {
    val preferencesFlow: Flow<UserPreferences> = preferencesRepository.preferences
}

@Composable
fun QueueSendNavGraph(
    entryViewModel: NavEntryViewModel = hiltViewModel()
) {
    val prefsState = entryViewModel.preferencesFlow.collectAsState(initial = null)
    val prefs = prefsState.value ?: return

    val navController = rememberNavController()
    var mainTab by rememberSaveable { mutableIntStateOf(0) }
    var sandboxPreselectId by remember { mutableStateOf<Long?>(null) }

    val startDestination: Any = remember {
        when {
            !prefs.tosRiskAcknowledged -> ConsentGateRoute
            !prefs.onboardingCompleted -> OnboardingWizardRoute
            else -> MainShellRoute
        }
    }

    NavHost(navController = navController, startDestination = startDestination) {
        composable<ConsentGateRoute> {
            ConsentGateScreen(
                onAccepted = {
                    navController.navigate(OnboardingWizardRoute) {
                        popUpTo(ConsentGateRoute) { inclusive = true }
                    }
                }
            )
        }

        composable<OnboardingWizardRoute> {
            OnboardingWizardScreen(
                onFinishedToSandbox = {
                    mainTab = 1
                    navController.navigate(MainShellRoute) {
                        popUpTo(OnboardingWizardRoute) { inclusive = true }
                    }
                },
                onFinishedToPresets = {
                    mainTab = 0
                    navController.navigate(MainShellRoute) {
                        popUpTo(OnboardingWizardRoute) { inclusive = true }
                    }
                }
            )
        }

        composable<MainShellRoute> {
            Scaffold(
                bottomBar = {
                    NavigationBar {
                        NavigationBarItem(
                            selected = mainTab == 0,
                            onClick = { mainTab = 0 },
                            icon = { Icon(Icons.Rounded.FormatListBulleted, null) },
                            label = { Text("Presets") }
                        )
                        NavigationBarItem(
                            selected = mainTab == 1,
                            onClick = { mainTab = 1 },
                            icon = { Icon(Icons.Rounded.Chat, null) },
                            label = { Text("Test Chat") }
                        )
                        NavigationBarItem(
                            selected = mainTab == 2,
                            onClick = { mainTab = 2 },
                            icon = { Icon(Icons.Rounded.Settings, null) },
                            label = { Text("Safety") }
                        )
                    }
                }
            ) { innerPadding ->
                Box(modifier = Modifier.padding(innerPadding)) {
                    when (mainTab) {
                        0 -> HomeScreen(
                            onEditPreset = { id -> navController.navigate(QueueEditorRoute(id)) },
                            onCreatePreset = { navController.navigate(QueueEditorRoute(null)) },
                            onOpenWizard = { navController.navigate(OnboardingWizardRoute) },
                            onOpenSandboxWithPreset = { id ->
                                sandboxPreselectId = id
                                mainTab = 1
                            }
                        )
                        1 -> TestChatScreen(
                            preselectPresetId = sandboxPreselectId,
                            onPreselectConsumed = { sandboxPreselectId = null }
                        )
                        2 -> SettingsScreen(
                            onOpenWizard = { navController.navigate(OnboardingWizardRoute) }
                        )
                    }
                }
            }
        }

        composable<QueueEditorRoute> { backStackEntry ->
            val route = backStackEntry.toRoute<QueueEditorRoute>()
            QueueEditorScreen(
                presetId = route.presetId,
                onBack = { navController.popBackStack() },
                onTestInSandbox = { savedId ->
                    sandboxPreselectId = savedId
                    mainTab = 1
                    navController.popBackStack(MainShellRoute, inclusive = false)
                },
                onSavedAndGo = {
                    mainTab = 0
                    navController.popBackStack(MainShellRoute, inclusive = false)
                }
            )
        }
    }
}
