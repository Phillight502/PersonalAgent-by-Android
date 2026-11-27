package org.example.personalagent.ui

import android.Manifest

import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.example.personalagent.R
import org.example.personalagent.domain.chat.ConversationController
import org.example.personalagent.domain.model.Entry
import org.example.personalagent.domain.model.Settings
import org.example.personalagent.domain.model.time.EntryDate
import org.example.personalagent.platform.AppContainer
import org.example.personalagent.ui.agenda.AgendaScreen
import org.example.personalagent.ui.archive.ArchivedScreen
import org.example.personalagent.ui.conversation.ConversationScreen
import org.example.personalagent.ui.entry.EntryEditorScreen
import org.example.personalagent.ui.memory.MemoryEditorScreen
import org.example.personalagent.ui.screen.MemoryScreen
import org.example.personalagent.ui.settings.SettingsScreen

private enum class AppTab(val labelRes: Int, val icon: ImageVector) {
    Conversation(R.string.tab_conversation, Icons.Filled.MailOutline),
    Agenda(R.string.tab_agenda, Icons.Filled.DateRange),
    Memory(R.string.tab_memory, Icons.Filled.Favorite),
    Settings(R.string.tab_settings, Icons.Filled.Settings)
}

@Composable
fun AppRoot(
    container: AppContainer,
    tabRequest: String? = null,
    onTabRequestConsumed: () -> Unit = {}
) {
    var selectedTab by rememberSaveable {
        mutableStateOf(tabRequest ?: AppTab.Conversation.name)
    }
    var editorOpen by rememberSaveable { mutableStateOf(false) }
    var editorEntryId by rememberSaveable { mutableStateOf<String?>(null) }
    var editorDateEpochDay by rememberSaveable {
        mutableStateOf(container.clockProvider.today().toEpochDay())
    }
    var archiveOpen by rememberSaveable { mutableStateOf(false) }
    var memoryEditorOpen by rememberSaveable { mutableStateOf(false) }
    var memoryEditorId by rememberSaveable { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val entries by container.entryRepository.observeAll()
        .collectAsState(initial = emptyList<Entry>())
    val settings by container.settingsRepository.settings
        .collectAsState(initial = Settings.defaults())
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {}
    val conversationController = remember(container) {
        ConversationController(
            scope = scope,
            clock = container.clockProvider,
            messageRepository = container.messageRepository,
            entryRepository = container.entryRepository,
            memoryRepository = container.memoryRepository,
            providerProfileRepository = container.providerProfileRepository,
            settingsRepository = container.settingsRepository,
            rejectedFingerprintRepository = container.rejectedFingerprintRepository,
            modelGateway = container.modelClient
        )
    }

    LaunchedEffect(tabRequest) {
        if (tabRequest != null) {
            selectedTab = tabRequest
            onTabRequestConsumed()
        }
    }

    LaunchedEffect(entries, settings.notificationPermissionRequested) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !settings.notificationPermissionRequested &&
            entries.any { it.isRemindable } &&
            !container.reminderScheduler.canPostNotifications()
        ) {
            container.settingsRepository.update(
                settings.copy(notificationPermissionRequested = true)
            )
            permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    when {
        memoryEditorOpen -> MemoryEditorScreen(
            memoryId = memoryEditorId,
            memoryRepository = container.memoryRepository,
            clock = container.clockProvider,
            onDone = {
                memoryEditorOpen = false
                memoryEditorId = null
            },
            onCancel = {
                memoryEditorOpen = false
                memoryEditorId = null
            }
        )

        editorOpen -> EntryEditorScreen(
            entryId = editorEntryId,
            initialDate = EntryDate.ofEpochDay(editorDateEpochDay),
            entryRepository = container.entryRepository,
            settingsRepository = container.settingsRepository,
            clock = container.clockProvider,
            onDone = {
                editorOpen = false
                editorEntryId = null
            },
            onCancel = {
                editorOpen = false
                editorEntryId = null
            }
        )

        archiveOpen -> ArchivedScreen(
            entryRepository = container.entryRepository,

            onBack = { archiveOpen = false }
        )

        else -> MainScaffold(
            container = container,
            conversationController = conversationController,
            selectedTab = selectedTab,
            onSelectTab = { selectedTab = it },
            onOpenEditor = { entryId, date ->
                editorEntryId = entryId
                editorDateEpochDay = date.epochDay
                editorOpen = true
            },
            onOpenArchive = { archiveOpen = true },
            onOpenMemoryEditor = { memoryId ->
                memoryEditorId = memoryId
                memoryEditorOpen = true
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MainScaffold(
    container: AppContainer,
    conversationController: ConversationController,
    selectedTab: String,
    onSelectTab: (String) -> Unit,
    onOpenEditor: (String?, EntryDate) -> Unit,
    onOpenArchive: () -> Unit,
    onOpenMemoryEditor: (String?) -> Unit
) {
    val scope = rememberCoroutineScope()

    val currentTab = AppTab.entries.firstOrNull { it.name == selectedTab } ?: AppTab.Conversation
    val imeVisible = WindowInsets.isImeVisible
    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!imeVisible) {
                Column {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 0.dp
                    ) {
                        AppTab.entries.forEach { tab ->
                            NavigationBarItem(
                                selected = currentTab == tab,
                                onClick = { onSelectTab(tab.name) },
                                icon = { Icon(imageVector = tab.icon, contentDescription = null) },
                                label = { Text(text = stringResource(tab.labelRes)) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.primary,
                                    selectedTextColor = MaterialTheme.colorScheme.primary,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            )
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(
                    PaddingValues(bottom = innerPadding.calculateBottomPadding())
                )
                .imePadding()
        ) {
            when (currentTab) {
                AppTab.Conversation -> ConversationScreen(
                    controller = conversationController,
                    onOpenSettings = { onSelectTab(AppTab.Settings.name) },
                    clock = container.clockProvider
                )
                AppTab.Agenda -> AgendaScreen(
                    entryRepository = container.entryRepository,
                    settingsRepository = container.settingsRepository,
                    clock = container.clockProvider,
                    onOpenEditor = onOpenEditor,
                    onOpenArchive = onOpenArchive
                )
                AppTab.Memory -> MemoryScreen(
                    memoryRepository = container.memoryRepository,
                    onOpenEditor = onOpenMemoryEditor
                )
                AppTab.Settings -> SettingsScreen(
                    providerProfileRepository = container.providerProfileRepository,
                    settingsRepository = container.settingsRepository,
                    conversationController = conversationController,
                    onSendTestNotification = { container.reminderScheduler.sendTestNotification() },
                    onRemindersEnabledChange = { enabled ->
                        scope.launch {
                            val current = container.settingsRepository.read()
                            container.settingsRepository.update(
                                current.copy(remindersEnabled = enabled)
                            )
                            if (enabled) {
                                val entries = container.entryRepository.observeAll().first()
                                container.reminderScheduler.rescheduleAll(entries)
                            } else {
                                container.reminderScheduler.cancelAll()
                            }
                        }
                    },
                    onStatusBarEnabledChange = { enabled ->
                        scope.launch {
                            val current = container.settingsRepository.read()
                            container.settingsRepository.update(
                                current.copy(statusBarEnabled = enabled)
                            )
                            if (enabled) {
                                container.statusBarScheduler.refresh()
                            } else {
                                container.statusBarScheduler.cancel()
                            }
                        }
                    }
                )
            }
        }
    }
}