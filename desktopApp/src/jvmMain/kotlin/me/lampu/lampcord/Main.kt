package me.lampu.lampcord

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.*
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.WindowPlacement
import androidx.compose.ui.window.WindowPosition
import androidx.compose.ui.window.rememberWindowState
import dev.nucleusframework.application.LocalNucleusWindow
import dev.nucleusframework.application.Window
import dev.nucleusframework.application.nucleusApplication
import dev.nucleusframework.composenativetray.tray.api.Tray
import dev.nucleusframework.energymanager.EnergyManager
import dev.nucleusframework.window.windowDragArea
import me.lampu.lampcord.shared.ui.components.DesktopWindowChromeActions
import me.lampu.lampcord.shared.ui.components.LocalDesktopWindowChrome
import me.lampu.lampcord.shared.ui.components.LocalDesktopWindowDragModifier
import dev.nucleusframework.notification.common.NotificationManager
import dev.nucleusframework.systemcolor.systemAccentColor
import me.lampu.lampcord.shared.di.appModule
import me.lampu.lampcord.shared.gateway.GatewayManager
import me.lampu.lampcord.shared.oauth.OAuthAuthorizationHandler
import me.lampu.lampcord.shared.rpc.DesktopRPCServer
import me.lampu.lampcord.shared.state.AppVisibilityStore
import me.lampu.lampcord.shared.state.NavigationStore
import me.lampu.lampcord.shared.state.SessionManager
import me.lampu.lampcord.shared.state.SettingsStore
import me.lampu.lampcord.shared.settings.Settings
import me.lampu.lampcord.shared.settings.ThemeMode
import me.lampu.lampcord.shared.ui.App
import me.lampu.lampcord.shared.ui.icons.Icons
import me.lampu.lampcord.shared.utils.Logging
import java.awt.Desktop
import java.awt.desktop.QuitHandler
import javax.swing.SwingUtilities
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import me.lampu.lampcord.shared.utils.getPlatformName
import me.lampu.lampcord.shared.utils.reloadTrigger
import org.koin.compose.koinInject
import org.koin.core.context.GlobalContext.get
import org.koin.core.context.GlobalContext.getOrNull
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin

@OptIn(FlowPreview::class)

private fun isGraalNativeImage(): Boolean =
    System.getProperty("org.graalvm.nativeimage.imagecode") != null

private fun preloadSkiko() {
    if (isGraalNativeImage()) return
    val log = java.io.File(System.getProperty("java.io.tmpdir"), "lampcord-skiko-preload.log")
    fun dbg(msg: String) { runCatching { log.appendText(msg + "\n") } }
    try {
        dbg("start")
        val libName = "libskiko-linux-x64.so"
        val tmp = java.nio.file.Files.createTempDirectory("lampcord-skiko")
        tmp.toFile().deleteOnExit()
        val target = tmp.resolve(libName)

        // Try classloader resource
        var stream = Thread.currentThread().contextClassLoader?.getResourceAsStream(libName)
            ?: ClassLoader.getSystemResourceAsStream(libName)

        // Try scanning classpath jars
        if (stream == null) {
            val cp = System.getProperty("java.class.path", "")
            for (entry in cp.split(java.io.File.pathSeparator)) {
                if (entry.endsWith(".jar") && entry.contains("skiko")) {
                    runCatching {
                        java.util.zip.ZipFile(entry).use { z ->
                            val e = z.getEntry(libName) ?: return@use
                            stream = z.getInputStream(e).readBytes().inputStream()
                        }
                    }
                }
                if (stream != null) break
            }
        }

        val s = stream
        if (s != null) {
            s.use { input -> java.nio.file.Files.copy(input, target, java.nio.file.StandardCopyOption.REPLACE_EXISTING) }
            System.setProperty("skiko.library.path", tmp.toString())
            dbg("ok $target")
        } else {
            dbg("not found; cp=${System.getProperty("java.class.path")}")
        }
    } catch (t: Throwable) {
        dbg("err ${t.stackTraceToString()}")
    }
}
fun main() {
    preloadSkiko()
    Logging.debugEnabled = Settings.shared.verboseLogging

    fun initApp() {
        runCatching { getOrNull()?.getOrNull<SessionManager>()?.shutdown() }
        stopKoin()
        startKoin {
            modules(appModule, me.lampu.lampcord.shared.di.desktopNotificationModule)
        }
    }

    initApp()

    NotificationManager.initialize()

    val koin = get()
    val navigationStore = koin.get<NavigationStore>()
    val rpcServer = DesktopRPCServer(
        gatewayManager = koin.get<GatewayManager>(),
        oauthAuthorizationHandler = koin.get<OAuthAuthorizationHandler>(),
    )

    nucleusApplication {
        LaunchedEffect(Unit) {
            rpcServer.start()
        }

        val reloadKey by reloadTrigger.collectAsState()

        LaunchedEffect(reloadKey) {
            if (reloadKey > 0) {
                initApp()
            }
        }

        val settingsStore: SettingsStore = koinInject()

        val seedColorString = settingsStore.accentColor
        val systemAccent = systemAccentColor()
        val targetSeedColor = remember(seedColorString, systemAccent) {
            try {
                if (seedColorString.isNotBlank() && seedColorString != "#6750A4") {
                    Color(seedColorString.removePrefix("#").toLong(16) or 0xFF000000)
                } else {
                    systemAccent ?: Color(0xFF6750A4)
                }
            } catch (_: Exception) {
                systemAccent ?: Color(0xFF6750A4)
            }
        }

        val seedColor by animateColorAsState(
            targetValue = targetSeedColor,
            animationSpec = if (Settings.shared.reduceMotion) snap() else androidx.compose.animation.core.spring()
        )

        val dynamicIcon = remember {
            object : androidx.compose.ui.graphics.painter.Painter() {
                private var delegate: androidx.compose.ui.graphics.painter.Painter? = null
                override val intrinsicSize: androidx.compose.ui.geometry.Size
                    get() = delegate?.intrinsicSize ?: androidx.compose.ui.geometry.Size(512f, 512f)
                override fun androidx.compose.ui.graphics.drawscope.DrawScope.onDraw() {
                    val p = delegate ?: run {
                        val loaded = try {
                            val bytes = Thread.currentThread().contextClassLoader.getResourceAsStream("logo.png")?.use { it.readBytes() }
                            if (bytes != null) androidx.compose.ui.graphics.painter.BitmapPainter(
                                org.jetbrains.skia.Image.makeFromEncoded(bytes).toComposeImageBitmap()
                            ) else null
                        } catch (_: Throwable) { null }
                        delegate = loaded
                        loaded
                    }
                    with(p ?: return) { draw(size) }
                }
            }
        }

        val savedWidth = Settings.shared.windowWidth
        val savedHeight = Settings.shared.windowHeight

        val windowPlacement = when (Settings.shared.windowPlacement) {
            "maximized" -> WindowPlacement.Maximized
            "fullscreen" -> WindowPlacement.Fullscreen
            else -> WindowPlacement.Floating
        }
        val windowState =
            rememberWindowState(
                placement = windowPlacement,
                position = WindowPosition.PlatformDefault,
                size = DpSize(savedWidth.dp, savedHeight.dp),
            )

        LaunchedEffect(windowState) {
            snapshotFlow {
                Triple(windowState.size.width.value, windowState.size.height.value, windowState.placement)
            }
                .debounce(500)
                .collect { (width, height, placement) ->
                    if (placement == WindowPlacement.Floating) {
                        Settings.shared.windowWidth = width.toInt().coerceAtLeast(640)
                        Settings.shared.windowHeight = height.toInt().coerceAtLeast(480)
                    }
                    Settings.shared.windowPlacement = when (placement) {
                        WindowPlacement.Maximized -> "maximized"
                        WindowPlacement.Fullscreen -> "fullscreen"
                        else -> "floating"
                    }
                }
        }

        val isDark = when (settingsStore.themeMode) {
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
            ThemeMode.AUTO -> isSystemInDarkTheme()
        }

        MaterialTheme(
            colorScheme = if (isDark) MaterialTheme.colorScheme.copy(
                background = Color(0xFF121212),
                surface = Color(0xFF121212)
            ) else MaterialTheme.colorScheme
        ) {
            val scope = rememberCoroutineScope()
            val windowColorScheme = MaterialTheme.colorScheme
            val windowTypography = MaterialTheme.typography
            val windowShapes = MaterialTheme.shapes

            DisposableEffect(Unit) {
                if (getPlatformName() == "macos" && Desktop.isDesktopSupported()) {
                    val desktop = Desktop.getDesktop()
                    if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
                        desktop.setQuitHandler(QuitHandler { _, response ->
                            SwingUtilities.invokeLater { exitApplication() }
                            response.cancelQuit()
                        })
                    }
                }
                val keyDispatcher = java.awt.KeyEventDispatcher { e ->
                    if (e.id == java.awt.event.KeyEvent.KEY_PRESSED &&
                        e.keyCode == java.awt.event.KeyEvent.VK_Q &&
                        (e.isMetaDown || e.isControlDown)
                    ) {
                        SwingUtilities.invokeLater { exitApplication() }
                        true
                    } else {
                        false
                    }
                }
                java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().addKeyEventDispatcher(keyDispatcher)
                onDispose {
                    if (getPlatformName() == "macos" && Desktop.isDesktopSupported()) {
                        val desktop = Desktop.getDesktop()
                        if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
                            desktop.setQuitHandler(null)
                        }
                    }
                    java.awt.KeyboardFocusManager.getCurrentKeyboardFocusManager().removeKeyEventDispatcher(keyDispatcher)
                }
            }

            Tray(
                icon = dynamicIcon,
                tooltip = "Lampcord",
                primaryAction = {
                    if (Settings.shared.desktopTrayToggleOnClick) {
                        windowState.isMinimized = !windowState.isMinimized
                    } else {
                        windowState.isMinimized = false
                    }
                }
            ) {
                Item(if (windowState.isMinimized) "Show Lampcord" else "Hide Lampcord") {
                    windowState.isMinimized = !windowState.isMinimized
                }
                Item("Settings") {
                    windowState.isMinimized = false
                    navigationStore.isSettingsVisible = true
                }
                Divider()
                Item("Quit") { exitApplication() }
            }

            Window(
                onCloseRequest = {
                    if (Settings.shared.minimizeToTrayOnClose) {
                        windowState.isMinimized = true
                    } else {
                        exitApplication()
                    }
                },
                title = "Lampcord",
                icon = dynamicIcon,
                state = windowState,
                undecorated = !Settings.shared.enableSystemWindowFrame && getPlatformName() != "macos",
                onPreviewKeyEvent = { event ->
                    if (event.type == KeyEventType.KeyDown) {
                        val isMac = getPlatformName() == "macos"
                        when {
                            (isMac && event.isMetaPressed && event.key == Key.Q) ||
                                (!isMac && event.isMetaPressed && event.key == Key.Q) ||
                                (!isMac && event.isCtrlPressed && event.key == Key.Q) -> {
                                exitApplication()
                                true
                            }
                            isMac && event.isMetaPressed && (event.key == Key.W || event.key == Key.M) -> {
                                windowState.isMinimized = true
                                true
                            }
                            (event.isCtrlPressed || event.isMetaPressed) &&
                                (event.key == Key.K || event.key == Key.F) -> {
                                navigationStore.isFloatingSearchVisible =
                                    !navigationStore.isFloatingSearchVisible
                                true
                            }
                            else -> false
                        }
                    } else {
                        false
                    }
                },
            ) {
                val nucleusWindow = LocalNucleusWindow.current
                val maximized by nucleusWindow.maximizedFlow.collectAsState()
                val fullscreen by nucleusWindow.fullscreenFlow.collectAsState()
                LaunchedEffect(nucleusWindow) {
                    nucleusWindow.focusFlow.collect { AppVisibilityStore.setVisible(it) }
                }
                MaterialTheme(
                    colorScheme = windowColorScheme,
                    typography = windowTypography,
                    shapes = windowShapes,
                ) {
                    CompositionLocalProvider(
                        LocalDesktopWindowChrome provides DesktopWindowChromeActions(
                            minimize = { nucleusWindow.setMinimized(true) },
                            toggleMaximize = { nucleusWindow.setMaximized(!maximized) },
                            close = { nucleusWindow.close() },
                            isMaximized = maximized,
                            isFullscreen = fullscreen
                        ),
                        LocalDesktopWindowDragModifier provides Modifier.windowDragArea()
                    ) {
                        DisposableEffect(Unit) {
                            EnergyManager.keepAwake()
                            onDispose { EnergyManager.releaseAwake() }
                        }
                        App()
                    }
                }
            }
        }
    }
}
