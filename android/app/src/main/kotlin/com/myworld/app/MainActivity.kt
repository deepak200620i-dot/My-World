package com.myworld.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChatBubbleOutline
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Games
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.myworld.core.designsystem.theme.MyWorldTheme
import com.myworld.core.model.AppSessionState
import com.myworld.core.model.CallPhase
import com.myworld.core.model.CallType
import com.myworld.feature.auth.AuthRoute
import com.myworld.feature.auth.CoupleLinkingRoute
import com.myworld.feature.calling.ActiveCallOverlay
import com.myworld.feature.chat.ChatRoute
import com.myworld.feature.games.GamesRoute
import com.myworld.feature.home.HomeRoute
import com.myworld.feature.settings.SettingsRoute
import com.myworld.feature.together.TogetherRoute
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MyWorldTheme {
                MyWorldRoot()
            }
        }
    }
}

@Composable
private fun MyWorldRoot(
    sessionViewModel: SessionViewModel = hiltViewModel(),
) {
    val session by sessionViewModel.sessionState.collectAsStateWithLifecycle()
    val callState by sessionViewModel.callState.collectAsStateWithLifecycle()

    when (val current = session) {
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
                MyWorldShell(sessionViewModel = sessionViewModel)
                if (callState.phase != CallPhase.IDLE) {
                    ActiveCallOverlay(
                        callState = callState,
                        eglContextProvider = sessionViewModel.callController::getEglContext,
                        onAttachSinks = sessionViewModel.callController::attachVideoSinks,
                        onAccept = sessionViewModel.callController::acceptIncomingCall,
                        onReject = sessionViewModel.callController::rejectIncomingCall,
                        onEnd = sessionViewModel.callController::endActiveCall,
                        onToggleMute = sessionViewModel.callController::toggleMute,
                        onToggleSpeaker = sessionViewModel.callController::toggleSpeaker,
                        onToggleCamera = sessionViewModel.callController::toggleCamera,
                        onSwitchCamera = sessionViewModel.callController::switchCamera,
                    )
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
    val icon: ImageVector,
) {
    HOME("home", "Home", Icons.Outlined.FavoriteBorder),
    CHAT("chat", "Chat", Icons.Outlined.ChatBubbleOutline),
    GAMES("games", "Games", Icons.Outlined.Games),
    TOGETHER("together", "Together", Icons.Outlined.Event),
    SETTINGS("settings", "Settings", Icons.Outlined.Settings),
}

@Composable
private fun MyWorldShell(
    sessionViewModel: SessionViewModel,
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val context = LocalContext.current

    var pendingCallType by remember { mutableStateOf<CallType?>(null) }
    val callPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
        onResult = { results ->
            val target = pendingCallType ?: CallType.AUDIO
            pendingCallType = null
            val hasAudio = results[Manifest.permission.RECORD_AUDIO] == true ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
            if (hasAudio) {
                sessionViewModel.callController.startOutgoingCall(target)
            }
        },
    )

    fun launchCallWithPermissions(callType: CallType) {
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
            sessionViewModel.callController.startOutgoingCall(callType)
        } else {
            pendingCallType = callType
            callPermLauncher.launch(needed.toTypedArray())
        }
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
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
                        icon = { Icon(imageVector = dest.icon, contentDescription = dest.label) },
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
            composable(TopDestination.GAMES.route) { GamesRoute() }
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
