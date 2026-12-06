package com.myworld.feature.together

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.myworld.core.designsystem.components.StatePlaceholder

@Composable
fun TogetherRoute(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        StatePlaceholder(
            title = "Love Calendar & Virtual Dates",
            description = "Recurring milestones, timezone-safe all-day events, and Virtual Dates will be wired in Milestone 6.",
        )
    }
}
