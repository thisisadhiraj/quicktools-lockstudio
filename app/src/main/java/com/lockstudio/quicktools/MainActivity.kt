package com.lockstudio.quicktools

import android.Manifest
import android.app.KeyguardManager
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Calculate
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.lockstudio.quicktools.data.QuickToolsRepository
import com.lockstudio.quicktools.data.QuickToolsStateHolder
import com.lockstudio.quicktools.data.UserPreferences
import com.lockstudio.quicktools.service.QuickToolsForegroundService
import com.lockstudio.quicktools.ui.CalculatorScreen
import com.lockstudio.quicktools.ui.DashboardScreen
import com.lockstudio.quicktools.ui.RecordingsNotesScreen
import com.lockstudio.quicktools.ui.readPermissionSnapshot
import com.lockstudio.quicktools.widget.ClockGlanceWidget
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private var requestedTabState = mutableIntStateOf(TAB_DASHBOARD)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleShortcutIntent(intent)

        setContent {
            MaterialTheme {
                QuickToolsAppRoot(
                    selectedTab = requestedTabState.intValue,
                    onSelectTab = { requestedTabState.intValue = it },
                    onRequestKeyguardDismiss = { targetTab ->
                        dismissKeyguardAndSwitchTab(targetTab)
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShortcutIntent(intent)
    }

    private fun handleShortcutIntent(intent: Intent?) {
        if (intent == null) return
        val targetTab = intent.getIntExtra(EXTRA_TARGET_TAB, -1)
        if (targetTab in TAB_DASHBOARD..TAB_CALCULATOR) {
            dismissKeyguardAndSwitchTab(targetTab)
        }
    }

    private fun dismissKeyguardAndSwitchTab(targetTab: Int) {
        requestedTabState.intValue = targetTab
        val keyguardManager = getSystemService(KeyguardManager::class.java)
        if (keyguardManager.isKeyguardLocked) {
            keyguardManager.requestDismissKeyguard(
                this,
                object : KeyguardManager.KeyguardDismissCallback() {
                    override fun onDismissSucceeded() {
                        requestedTabState.intValue = targetTab
                    }
                }
            )
        }
    }

    companion object {
        const val EXTRA_TARGET_TAB = "extra_target_tab"
        const val TAB_DASHBOARD = 0
        const val TAB_NOTES = 1
        const val TAB_CALCULATOR = 2

        fun createShortcutIntent(context: Context, targetTab: Int): Intent {
            return Intent(context, MainActivity::class.java).apply {
                putExtra(EXTRA_TARGET_TAB, targetTab)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun QuickToolsAppRoot(
    selectedTab: Int,
    onSelectTab: (Int) -> Unit,
    onRequestKeyguardDismiss: (Int) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    val repository = remember { QuickToolsRepository(context) }

    val prefs by repository.preferencesFlow.collectAsState(initial = UserPreferences())
    val serviceState by QuickToolsStateHolder.state.collectAsState()

    var permissionSnapshot by remember { mutableStateOf(readPermissionSnapshot(context)) }
    var isApplyingWallpaper by remember { mutableStateOf(false) }
    var memos by remember { mutableStateOf(repository.loadVoiceMemos()) }
    var notes by remember { mutableStateOf(repository.loadNotes()) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        permissionSnapshot = readPermissionSnapshot(context)
    }

    val requestRuntimePermissions = {
        val perms = buildList {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
            add(Manifest.permission.RECORD_AUDIO)
        }.toTypedArray()
        permissionLauncher.launch(perms)
    }

    // Refresh permissions & recordings whenever returning from Lock Screen or Settings
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionSnapshot = readPermissionSnapshot(context)
                memos = repository.loadVoiceMemos()
                notes = repository.loadNotes()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Refresh memo list automatically when recording finishes
    LaunchedEffect(serviceState.isRecording) {
        if (!serviceState.isRecording) {
            memos = repository.loadVoiceMemos()
        }
    }

    LaunchedEffect(serviceState.lastError) {
        val err = serviceState.lastError
        if (!err.isNullOrBlank()) {
            snackbarHostState.showSnackbar(err)
        }
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = when (selectedTab) {
                            MainActivity.TAB_DASHBOARD -> "Lock Screen Studio"
                            MainActivity.TAB_NOTES -> "Recordings & Notes"
                            else -> "Quick Calculator"
                        }
                    )
                }
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = selectedTab == MainActivity.TAB_DASHBOARD,
                    onClick = { onSelectTab(MainActivity.TAB_DASHBOARD) },
                    icon = { Icon(Icons.Rounded.Wallpaper, contentDescription = null) },
                    label = { Text("Dashboard") }
                )
                NavigationBarItem(
                    selected = selectedTab == MainActivity.TAB_NOTES,
                    onClick = { onSelectTab(MainActivity.TAB_NOTES) },
                    icon = { Icon(Icons.Rounded.GraphicEq, contentDescription = null) },
                    label = { Text("Memos & Notes") }
                )
                NavigationBarItem(
                    selected = selectedTab == MainActivity.TAB_CALCULATOR,
                    onClick = { onSelectTab(MainActivity.TAB_CALCULATOR) },
                    icon = { Icon(Icons.Rounded.Calculate, contentDescription = null) },
                    label = { Text("Calculator") }
                )
            }
        }
    ) { innerPadding ->
        when (selectedTab) {
            MainActivity.TAB_DASHBOARD -> {
                DashboardScreen(
                    prefs = prefs,
                    serviceState = serviceState,
                    permissionSnapshot = permissionSnapshot,
                    isApplyingWallpaper = isApplyingWallpaper,
                    onRequestPermissions = requestRuntimePermissions,
                    onSelectPreset = { id -> scope.launch { repository.selectPreset(id) } },
                    onSelectCustomPhoto = { uri ->
                        scope.launch { repository.selectCustomPhoto(uri.toString()) }
                    },
                    onApplyWallpaper = {
                        scope.launch {
                            isApplyingWallpaper = true
                            val applied = withContext(Dispatchers.IO) {
                                val bmp = repository.buildWallpaperBitmap(prefs) ?: return@withContext false
                                try {
                                    val wm = WallpaperManager.getInstance(context)
                                    wm.setBitmap(bmp, null, true, WallpaperManager.FLAG_LOCK)
                                    true
                                } catch (_: Exception) {
                                    false
                                } finally {
                                    bmp.recycle()
                                }
                            }
                            isApplyingWallpaper = false
                            snackbarHostState.showSnackbar(
                                if (applied) "Lock screen wallpaper applied."
                                else "Unable to apply lock screen wallpaper."
                            )
                        }
                    },
                    onUpdateClockAppearance = { colorId, styleId, use24H ->
                        scope.launch {
                            repository.updateClockAppearance(colorId, styleId, use24H)
                            ClockGlanceWidget.pushUpdate(context, colorId, styleId, use24H)
                        }
                    },
                    onToggleLockBar = { enabled ->
                        scope.launch {
                            repository.setLockBarEnabled(enabled)
                            if (enabled) {
                                QuickToolsForegroundService.start(context)
                            } else {
                                QuickToolsForegroundService.stop(context)
                            }
                        }
                    },
                    onToggleStopwatch = {
                        QuickToolsForegroundService.sendAction(
                            context,
                            QuickToolsForegroundService.ACTION_TOGGLE_STOPWATCH
                        )
                    },
                    onResetStopwatch = {
                        QuickToolsForegroundService.sendAction(
                            context,
                            QuickToolsForegroundService.ACTION_RESET_STOPWATCH
                        )
                    },
                    onToggleRecord = {
                        if (!permissionSnapshot.recordAudioGranted) {
                            requestRuntimePermissions()
                        } else {
                            QuickToolsForegroundService.sendAction(
                                context,
                                QuickToolsForegroundService.ACTION_TOGGLE_RECORD
                            )
                        }
                    },
                    onOpenNotesShortcut = { onRequestKeyguardDismiss(MainActivity.TAB_NOTES) },
                    onOpenCalculatorShortcut = { onRequestKeyguardDismiss(MainActivity.TAB_CALCULATOR) },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            MainActivity.TAB_NOTES -> {
                RecordingsNotesScreen(
                    memos = memos,
                    notes = notes,
                    isRecordingActive = serviceState.isRecording,
                    recordingElapsedMs = serviceState.recordingElapsedMs,
                    onToggleRecord = {
                        if (!permissionSnapshot.recordAudioGranted) {
                            requestRuntimePermissions()
                        } else {
                            if (!serviceState.isServiceRunning) {
                                QuickToolsForegroundService.start(context)
                            }
                            QuickToolsForegroundService.sendAction(
                                context,
                                QuickToolsForegroundService.ACTION_TOGGLE_RECORD
                            )
                        }
                    },
                    onDeleteMemo = { memo ->
                        repository.deleteVoiceMemo(memo.filePath)
                        memos = repository.loadVoiceMemos()
                    },
                    onSaveNote = { title, body, existingId ->
                        notes = repository.saveNote(title, body, existingId)
                    },
                    onDeleteNote = { id ->
                        notes = repository.deleteNote(id)
                    },
                    modifier = Modifier.padding(innerPadding)
                )
            }
            else -> {
                CalculatorScreen(modifier = Modifier.padding(innerPadding))
            }
        }
    }
}
