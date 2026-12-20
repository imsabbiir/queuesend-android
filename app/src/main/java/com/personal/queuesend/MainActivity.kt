package com.personal.queuesend

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.personal.queuesend.domain.model.UserPreferences
import com.personal.queuesend.domain.repository.PreferencesRepository
import com.personal.queuesend.ui.navigation.QueueSendNavGraph
import com.personal.queuesend.ui.theme.QueueSendTheme
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var preferencesRepository: PreferencesRepository

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val prefs by preferencesRepository.preferences.collectAsState(initial = UserPreferences())
            QueueSendTheme(themeMode = prefs.themeMode) {
                QueueSendNavGraph()
            }
        }
    }
}
