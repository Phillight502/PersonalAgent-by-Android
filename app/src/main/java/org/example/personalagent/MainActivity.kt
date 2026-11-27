package org.example.personalagent

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.example.personalagent.platform.AppContainer
import org.example.personalagent.platform.reminder.Notifications
import org.example.personalagent.ui.AppRoot
import org.example.personalagent.ui.theme.PersonalAgentTheme

class MainActivity : ComponentActivity() {
    private val tabRequest = MutableStateFlow<String?>(null)
    private val container: AppContainer by lazy {
        (application as PersonalAgentApp).container
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        tabRequest.value = intent?.getStringExtra(Notifications.EXTRA_TAB)
        setContent {
            PersonalAgentTheme {
                val request by tabRequest.collectAsState()
                AppRoot(
                    container = container,
                    tabRequest = request,
                    onTabRequestConsumed = { tabRequest.value = null }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { container.statusBarScheduler.refresh() }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        tabRequest.value = intent.getStringExtra(Notifications.EXTRA_TAB)
    }
}