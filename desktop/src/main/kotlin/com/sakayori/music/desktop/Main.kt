package com.sakayori.music.desktop

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.sakayori.music.desktop.player.DesktopAudioPlayer
import com.sakayori.music.desktop.ui.DesktopApp
import java.awt.Dimension
import javax.imageio.ImageIO

fun main() {
    val osName = System.getProperty("os.name").orEmpty().lowercase()
    val isMac = osName.contains("mac")
    if (isMac) {
        // Enable macOS dark Aqua chrome & transparent unified titlebar
        System.setProperty("apple.awt.application.name", "Aura Music")
        System.setProperty("apple.awt.application.appearance", "NSAppearanceNameDarkAqua")
    }

    application {
        val windowState = rememberWindowState(
            width = 1280.dp,
            height = 820.dp,
            position = WindowPosition.Aligned(Alignment.Center),
        )
        val searchFocusRequester = remember { FocusRequester() }
        var activePlayer by remember { mutableStateOf<DesktopAudioPlayer?>(null) }

        Window(
            onCloseRequest = {
                activePlayer?.shutdown()
                exitApplication()
            },
            title = "Aura Music",
            state = windowState,
            onKeyEvent = { event ->
                val modPressed = if (isMac) event.isMetaPressed else event.isCtrlPressed
                if (event.type == KeyEventType.KeyDown && modPressed) {
                    when (event.key) {
                        Key.K -> {
                            searchFocusRequester.requestFocus()
                            true
                        }
                        Key.DirectionRight -> {
                            activePlayer?.next()
                            true
                        }
                        Key.DirectionLeft -> {
                            activePlayer?.previous()
                            true
                        }
                        else -> false
                    }
                } else {
                    false
                }
            },
        ) {
            LaunchedEffect(window) {
                window.minimumSize = Dimension(1020, 680)
                if (isMac) {
                    window.rootPane.putClientProperty("apple.awt.fullWindowContent", true)
                    window.rootPane.putClientProperty("apple.awt.transparentTitleBar", true)
                    window.rootPane.putClientProperty("apple.awt.windowTitleVisible", false)
                } else {
                    runCatching {
                        DesktopAudioPlayer::class.java.getResourceAsStream("/icon.png")?.use { stream ->
                            window.iconImage = ImageIO.read(stream)
                        }
                    }
                }
            }

            DesktopApp(
                searchFocusRequester = searchFocusRequester,
                onPlayerReady = { activePlayer = it },
                onExitApp = {
                    activePlayer?.shutdown()
                    exitApplication()
                },
            )
        }
    }
}
