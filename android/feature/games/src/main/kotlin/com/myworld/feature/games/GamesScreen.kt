package com.myworld.feature.games

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.myworld.core.designsystem.components.StatePlaceholder

@Composable
fun GamesRoute(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        StatePlaceholder(
            title = "Couple Games Lobby",
            description = "Ludo, Chess, Snakes & Ladders, and Checkers with server-authoritative sync and in-game voice will be wired in Milestones 7–8.",
        )
    }
}
