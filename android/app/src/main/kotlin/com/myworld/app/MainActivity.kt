package com.myworld.app

import android.Manifest
import android.app.AppOpsManager
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SportsEsports
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.myworld.core.designsystem.theme.MyWorldTheme
import com.myworld.core.model.ActiveCallState
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CallDisplayMode
import com.myworld.core.model.CallPhase
import com.myworld.core.model.CallPipPolicy
import com.myworld.core.model.CallType
import com.myworld.core.notifications.InAppSoundEffectPlayer
import com.myworld.feature.auth.AuthRoute
import com.myworld.feature.auth.CoupleLinkingRoute
import com.myworld.feature.calling.ActiveCallOverlay
import com.myworld.feature.calling.CallNotificationHelper
import com.myworld.feature.chat.ChatRoute
import com.myworld.feature.games.GamesRoute
import com.myworld.feature.home.HomeRoute
import com.myworld.feature.settings.SettingsRoute
import com.myworld.feature.together.TogetherRoute
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val sessionViewModel: SessionViewModel by viewModels()
    private val pendingOpenTab = mutableStateOf<String?>(null)
    private val pendingAnswerFromNotification = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        consumeIntentExtras(intent)
        val supportsPip = supportsSystemPip()
        setContent {
            MyWorldTheme {
                MyWorldRoot(
                    sessionViewModel = sessionViewModel,
                    supportsSystemPip = supportsPip,
                    pendingOpenTab = pendingOpenTab.value,
                    onOpenTabConsumed = { pendingOpenTab.value = null },
                    pendingAnswerFromNotification = pendingAnswerFromNotification.value,
                    onAnswerFromNotificationConsumed = { pendingAnswerFromNotification.value = false },
                    onEnterSystemPip = ::enterSystemPipIfEligible,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeIntentExtras(intent)
    }

    private fun consumeIntentExtras(intent: Intent?) {
        intent ?: return
        intent.getStringExtra(InAppSoundEffectPlayer.EXTRA_OPEN_TAB)?.takeIf { it.isNotBlank() }?.let { tab ->
            pendingOpenTab.value = tab
            intent.removeExtra(InAppSoundEffectPlayer.EXTRA_OPEN_TAB)
        }
        if (intent.getStringExtra(CallNotificationHelper.EXTRA_CALL_ACTION) == CallNotificationHelper.EXTRA_CALL_ACTION_ANSWER) {
            pendingAnswerFromNotification.value = true
            intent.removeExtra(CallNotificationHelper.EXTRA_CALL_ACTION)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (CallPipPolicy.shouldEnterSystemPipOnLeave(
                state = sessionViewModel.callState.value,
                deviceSupportsSystemPip = supportsSystemPip(),
                isPipPermissionAllowed = isPipPermissionAllowed(),
            )
        ) {
            enterSystemPipIfEligible()
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        val current = sessionViewModel.callState.value
        if (current.phase != CallPhase.IDLE) {
            sessionViewModel.callController.setDisplayMode(
                if (isInPictureInPictureMode) CallDisplayMode.SYSTEM_PIP else CallDisplayMode.IN_APP_FLOATING,
            )
        }
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        sessionViewModel.callController.onMemoryPressure(level)
    }

    private fun supportsSystemPip(): Boolean =
        packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

    @Suppress("DEPRECATION")
    private fun isPipPermissionAllowed(): Boolean {
        val appOps = getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_PICTURE_IN_PICTURE, Process.myUid(), packageName)
        } else {
            AppOpsManager.MODE_ALLOWED
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }

    private fun enterSystemPipIfEligible() {
        if (!supportsSystemPip() || !isPipPermissionAllowed()) {
            sessionViewModel.callController.setDisplayMode(CallDisplayMode.IN_APP_FLOATING)
            return
        }
        val params = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(9, 16))
            .build()
        val entered = runCatching { enterPictureInPictureMode(params) }.getOrDefault(false)
        if (entered) {
            sessionViewModel.callController.setDisplayMode(CallDisplayMode.SYSTEM_PIP)
        } else {
            sessionViewModel.callController.setDisplayMode(CallDisplayMode.IN_APP_FLOATING)
        }
    }
}

@Composable
private fun MyWorldRoot(
    sessionViewModel: SessionViewModel,
    supportsSystemPip: Boolean,
    pendingOpenTab: String?,
    onOpenTabConsumed: () -> Unit,
    pendingAnswerFromNotification: Boolean,
    onAnswerFromNotificationConsumed: () -> Unit,
    onEnterSystemPip: () -> Unit,
) {
    val session by sessionViewModel.sessionState.collectAsStateWithLifecycle()
    val callState by sessionViewModel.callState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var awaitingIncomingAcceptPermission by remember { mutableStateOf(false) }
    val incomingAcceptPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { results ->
            if (!awaitingIncomingAcceptPermission) return@rememberLauncherForActivityResult
            awaitingIncomingAcceptPermission = false
            val hasAudio = results[Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (hasAudio) {
                sessionViewModel.callController.acceptIncomingCall()
            }
        },
    )

    fun launchAcceptCallWithPermissions(state: ActiveCallState) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (state.isVideoEnabled &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            sessionViewModel.callController.acceptIncomingCall()
        } else {
            awaitingIncomingAcceptPermission = true
            incomingAcceptPermLauncher.launch(needed.toTypedArray())
        }
    }

    LaunchedEffect(pendingAnswerFromNotification, callState.phase) {
        if (pendingAnswerFromNotification && callState.phase == CallPhase.INCOMING_RINGING) {
            onAnswerFromNotificationConsumed()
            launchAcceptCallWithPermissions(callState)
        } else if (pendingAnswerFromNotification && callState.phase != CallPhase.IDLE) {
            onAnswerFromNotificationConsumed()
        }
    }

    AnimatedContent(
        targetState = session,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "session_root_transition",
    ) { current ->
        when (current) {
            AppSessionState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            AppSessionState.SignedOut -> AuthRoute()
            is AppSessionState.NeedsCoupleLinking -> CoupleLinkingRoute(session = current)
            is AppSessionState.Linked -> {
                RequestNotificationPermissionOnce()
                Box(modifier = Modifier.fillMaxSize()) {
                    if (callState.displayMode != CallDisplayMode.SYSTEM_PIP || callState.phase == CallPhase.IDLE) {
                        MyWorldShell(
                            sessionViewModel = sessionViewModel,
                            supportsSystemPip = supportsSystemPip,
                            pendingOpenTab = pendingOpenTab,
                            onOpenTabConsumed = onOpenTabConsumed,
                            onEnterSystemPip = onEnterSystemPip,
                        )
                    }
                    if (callState.phase != CallPhase.IDLE) {
                        ActiveCallOverlay(
                            callState = callState,
                            eglContextProvider = sessionViewModel.callController::getEglContext,
                            onAttachSinks = sessionViewModel.callController::attachVideoSinks,
                            onAccept = { launchAcceptCallWithPermissions(callState) },
                            onReject = sessionViewModel.callController::rejectIncomingCall,
                            onEnd = sessionViewModel.callController::endActiveCall,
                            onToggleMute = sessionViewModel.callController::toggleMute,
                            onToggleSpeaker = sessionViewModel.callController::toggleSpeaker,
                            onToggleCamera = sessionViewModel.callController::toggleCamera,
                            onSwitchCamera = sessionViewModel.callController::switchCamera,
                            onMinimizeToFloating = {
                                sessionViewModel.callController.setDisplayMode(CallDisplayMode.IN_APP_FLOATING)
                            },
                            onExpandFromFloating = {
                                sessionViewModel.callController.setDisplayMode(CallDisplayMode.FULL_SCREEN)
                            },
                            onEnterSystemPip = onEnterSystemPip,
                            supportsSystemPip = supportsSystemPip,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RequestNotificationPermissionOnce() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val context = LocalContext.current
    var asked by remember { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
        onResult = {},
    )
    LaunchedEffect(Unit) {
        if (!asked) {
            asked = true
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                launcher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
}

private enum class TopDestination(
    val route: String,
    val label: String,
    val unselectedIcon: ImageVector,
    val selectedIcon: ImageVector,
) {
    HOME("home", "Home", Icons.Outlined.FavoriteBorder, Icons.Filled.Favorite),
    CHAT("chat", "Chat", Icons.Outlined.ChatBubbleOutline, Icons.Filled.ChatBubble),
    GAMES("games", "Games", Icons.Outlined.SportsEsports, Icons.Filled.SportsEsports),
    TOGETHER("together", "Together", Icons.Outlined.Event, Icons.Filled.Event),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings, Icons.Filled.Settings),
}

@Composable
private fun MyWorldShell(
    sessionViewModel: SessionViewModel,
    supportsSystemPip: Boolean,
    pendingOpenTab: String?,
    onOpenTabConsumed: () -> Unit,
    onEnterSystemPip: () -> Unit,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val context = LocalContext.current
    val callState by sessionViewModel.callState.collectAsStateWithLifecycle()

    LaunchedEffect(pendingOpenTab) {
        val target = TopDestination.entries.firstOrNull { it.route.equals(pendingOpenTab, ignoreCase = true) }
        if (target != null) {
            navController.navigate(target.route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
            onOpenTabConsumed()
        }
    }

    var pendingCallRequest by remember { mutableStateOf<Pair<CallType, CallDisplayMode>?>(null) }
    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { results ->
            val pending = pendingCallRequest ?: return@rememberLauncherForActivityResult
            pendingCallRequest = null
            val hasAudio = results[Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (hasAudio) {
                sessionViewModel.callController.startOutgoingCall(pending.first, pending.second)
            }
        },
    )

    fun launchCallWithPermissions(
        callType: CallType,
        displayMode: CallDisplayMode = CallDisplayMode.FULL_SCREEN,
    ) {
        val needed = buildList {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
                add(Manifest.permission.RECORD_AUDIO)
            }
            if (callType == CallType.VIDEO &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED
            ) {
                add(Manifest.permission.CAMERA)
            }
        }
        if (needed.isEmpty()) {
            sessionViewModel.callController.startOutgoingCall(callType, displayMode)
        } else {
            pendingCallRequest = callType to displayMode
            callPermLauncher.launch(needed.toTypedArray())
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar(
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                TopDestination.entries.forEach { dest ->
                    val selected = currentDestination?.hierarchy?.any { it.route == dest.route } == true
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            navController.navigate(dest.route) {
                                popUpTo(navController.graph.findStartDestination().id) {
                                    saveState = true
                                }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                contentDescription = dest.label,
                            )
                        },
                        label = { Text(dest.label) },
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = TopDestination.HOME.route,
            modifier = Modifier.padding(innerPadding),
            enterTransition = { fadeIn() },
            exitTransition = { fadeOut() },
        ) {
            composable(TopDestination.HOME.route) {
                HomeRoute(
                    onOpenTogether = {
                        navController.navigate(TopDestination.TOGETHER.route) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                )
            }
            composable(TopDestination.CHAT.route) {
                ChatRoute(
                    onStartAudioCall = { launchCallWithPermissions(CallType.AUDIO) },
                    onStartVideoCall = { launchCallWithPermissions(CallType.VIDEO) },
                )
            }
            composable(TopDestination.GAMES.route) {
                GamesRoute(
                    callState = callState,
                    supportsSystemPip = supportsSystemPip,
                    onStartGameAudioCall = {
                        launchCallWithPermissions(CallType.AUDIO, CallDisplayMode.IN_APP_FLOATING)
                    },
                    onStartGameVideoCall = {
                        launchCallWithPermissions(CallType.VIDEO, CallDisplayMode.IN_APP_FLOATING)
                    },
                    onToggleMuteCall = sessionViewModel.callController::toggleMute,
                    onToggleSpeakerCall = sessionViewModel.callController::toggleSpeaker,
                    onToggleFloatingCall = {
                        val next = if (callState.displayMode == CallDisplayMode.IN_APP_FLOATING) {
                            CallDisplayMode.FULL_SCREEN
                        } else {
                            CallDisplayMode.IN_APP_FLOATING
                        }
                        sessionViewModel.callController.setDisplayMode(next)
                    },
                    onEnterSystemPip = onEnterSystemPip,
                    onEndCall = sessionViewModel.callController::endActiveCall,
                )
            }
            composable(TopDestination.TOGETHER.route) {
                TogetherRoute(
                    onStartAudioCall = { launchCallWithPermissions(CallType.AUDIO) },
                    onStartVideoCall = { launchCallWithPermissions(CallType.VIDEO) },
                )
            }
            composable(TopDestination.SETTINGS.route) { SettingsRoute() }
        }
    }
}
