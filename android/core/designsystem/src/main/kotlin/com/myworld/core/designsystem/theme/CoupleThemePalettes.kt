package com.myworld.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import com.myworld.core.model.LoveClockThemeId
import com.myworld.core.model.SharedChatThemeId

@Immutable
data class LoveClockPalette(
    val container: Color,
    val onContainer: Color,
    val accent: Color,
    val onAccent: Color,
    val chipBackground: Color,
)

@Immutable
data class ChatThemePalette(
    val headerContainer: Color,
    val onHeader: Color,
    val chatBackground: Color,
    val sentBubble: Color,
    val onSentBubble: Color,
    val receivedBubble: Color,
    val onReceivedBubble: Color,
)

object CoupleThemePalettes {

    fun loveClockPalette(id: LoveClockThemeId, darkTheme: Boolean): LoveClockPalette = when (id) {
        LoveClockThemeId.PASTEL_DREAM -> if (!darkTheme) {
            LoveClockPalette(Color(0xFFFFDCE5), Color(0xFF420D21), Color(0xFFC85A78), Color.White, Color(0xFFFFF0F4))
        } else {
            LoveClockPalette(Color(0xFF4B1E2E), Color(0xFFFFD9E2), Color(0xFFFFB1C4), Color(0xFF4A0D23), Color(0xFF361420))
        }
        LoveClockThemeId.MIDNIGHT_VELVET -> if (!darkTheme) {
            LoveClockPalette(Color(0xFF231F3A), Color(0xFFF3EEFF), Color(0xFFB59CFF), Color(0xFF1D133A), Color(0xFF332D54))
        } else {
            LoveClockPalette(Color(0xFF19162B), Color(0xFFEBE4FF), Color(0xFFC5B3FF), Color(0xFF1B1236), Color(0xFF272242))
        }
        LoveClockThemeId.MINIMAL_IVORY -> if (!darkTheme) {
            LoveClockPalette(Color(0xFFF4EFEA), Color(0xFF2B2623), Color(0xFF6B5B53), Color.White, Color(0xFFFFFFFF))
        } else {
            LoveClockPalette(Color(0xFF2B2724), Color(0xFFF2ECE6), Color(0xFFD6C7BC), Color(0xFF28221E), Color(0xFF3A3430))
        }
        LoveClockThemeId.FLORAL_BLOOM -> if (!darkTheme) {
            LoveClockPalette(Color(0xFFE7F3E8), Color(0xFF183620), Color(0xFFD96B8A), Color.White, Color(0xFFF7FBF7))
        } else {
            LoveClockPalette(Color(0xFF1E3524), Color(0xFFD8F3DC), Color(0xFFFF9BB7), Color(0xFF420B1E), Color(0xFF284730))
        }
        LoveClockThemeId.STARLIGHT -> if (!darkTheme) {
            LoveClockPalette(Color(0xFF162742), Color(0xFFEAF2FF), Color(0xFFF6C85F), Color(0xFF261A00), Color(0xFF22395E))
        } else {
            LoveClockPalette(Color(0xFF0F1C30), Color(0xFFE5EEFF), Color(0xFFFFD678), Color(0xFF241800), Color(0xFF1B2E4C))
        }
        LoveClockThemeId.PLAYFUL_CORAL -> if (!darkTheme) {
            LoveClockPalette(Color(0xFFFFE5D9), Color(0xFF4A1D0D), Color(0xFFE76F51), Color.White, Color(0xFFFFF4EE))
        } else {
            LoveClockPalette(Color(0xFF4E2316), Color(0xFFFFE2D6), Color(0xFFFF9E80), Color(0xFF421509), Color(0xFF3B1A10))
        }
    }

    fun chatPalette(id: SharedChatThemeId, darkTheme: Boolean): ChatThemePalette = when (id) {
        SharedChatThemeId.PASTEL_ROSE -> if (!darkTheme) {
            ChatThemePalette(Color(0xFFFFE4EC), Color(0xFF420D21), Color(0xFFFFF8FA), Color(0xFFC85A78), Color.White, Color(0xFFF5E9ED), Color(0xFF261A1E))
        } else {
            ChatThemePalette(Color(0xFF3E1826), Color(0xFFFFD9E2), Color(0xFF191114), Color(0xFF9E3B58), Color.White, Color(0xFF2C2024), Color(0xFFF0DEE2))
        }
        SharedChatThemeId.MIDNIGHT_INK -> if (!darkTheme) {
            ChatThemePalette(Color(0xFF232946), Color(0xFFEEF1FF), Color(0xFFF4F6FB), Color(0xFF394675), Color.White, Color(0xFFE4E8F4), Color(0xFF1A1F36))
        } else {
            ChatThemePalette(Color(0xFF161B30), Color(0xFFE6EBFF), Color(0xFF0F1322), Color(0xFF485A94), Color.White, Color(0xFF202742), Color(0xFFE6EBFF))
        }
        SharedChatThemeId.SAGE_GARDEN -> if (!darkTheme) {
            ChatThemePalette(Color(0xFFDCEEE2), Color(0xFF163321), Color(0xFFF7FBF8), Color(0xFF3E7B56), Color.White, Color(0xFFE6F0E9), Color(0xFF1B2E22))
        } else {
            ChatThemePalette(Color(0xFF1B3325), Color(0xFFD5F0DF), Color(0xFF111C16), Color(0xFF356B4A), Color.White, Color(0xFF21362A), Color(0xFFDCEEE2))
        }
        SharedChatThemeId.WARM_AMBER -> if (!darkTheme) {
            ChatThemePalette(Color(0xFFFFEBD6), Color(0xFF462506), Color(0xFFFFFAF4), Color(0xFFC96F28), Color.White, Color(0xFFF7ECE0), Color(0xFF2F1E0E))
        } else {
            ChatThemePalette(Color(0xFF402510), Color(0xFFFFE5CC), Color(0xFF1C130C), Color(0xFFB35D1C), Color.White, Color(0xFF2E2015), Color(0xFFF5E4D4))
        }
        SharedChatThemeId.LAVENDER_MIST -> if (!darkTheme) {
            ChatThemePalette(Color(0xFFECE4FA), Color(0xFF2B1B4D), Color(0xFFFAF8FF), Color(0xFF7B57B5), Color.White, Color(0xFFEDE8F7), Color(0xFF261D3A))
        } else {
            ChatThemePalette(Color(0xFF2D2047), Color(0xFFEBE2FF), Color(0xFF161221), Color(0xFF6B4AA3), Color.White, Color(0xFF251E38), Color(0xFFEBE2FF))
        }
    }
}
