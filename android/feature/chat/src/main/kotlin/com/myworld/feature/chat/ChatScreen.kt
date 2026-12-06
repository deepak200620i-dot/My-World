package com.myworld.feature.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.myworld.core.designsystem.components.StatePlaceholder

@Composable
fun ChatRoute(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        StatePlaceholder(
            title = "Private Couple Chat",
            description = "Durable offline-first chat, receipts, voice notes, 200 MB media, and stickers will be wired in Milestones 3–4.",
        )
    }
}
