package com.myworld.feature.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.myworld.core.designsystem.components.StatePlaceholder

@Composable
fun SettingsRoute(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        StatePlaceholder(
            title = "Profile & Couple Settings",
            description = "Google Sign-In, couple linking/unlinking, privacy controls, and notification diagnostics will be wired in Milestone 1.",
        )
    }
}
