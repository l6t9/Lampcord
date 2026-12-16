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
import androidx.compose.ui.graphics.drawscope.scale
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

        val trayIcon = remember {
            object : Painter() {
                override val intrinsicSize = Size(108f, 108f)
                override fun DrawScope.onDraw() {
                    val path = androidx.compose.ui.graphics.vector.PathParser().parsePathString(
                        "M69.55,39.73C66.69,38.42 63.63,37.45 60.42,36.9 60.36,36.89 60.3,36.91 60.27,36.97 59.88,37.67 59.44,38.58 59.13,39.3 55.68,38.79 52.25,38.79 48.87,39.3 48.57,38.57 48.11,37.67 47.72,36.97 47.69,36.91 47.63,36.89 47.57,36.9 44.36,37.45 41.3,38.42 38.43,39.73 38.41,39.74 38.39,39.76 38.37,39.78 32.56,48.48 30.96,56.95 31.74,65.33c0,0.04 0.03,0.08 0.06,0.11 3.84,2.82 7.56,4.53 11.21,5.67 0.06,0.02 0.12,-0 0.16,-0.05 0.86,-1.18 1.63,-2.42 2.29,-3.73 0.04,-0.08 0,-0.17 -0.08,-0.2 -1.22,-0.46 -2.38,-1.03 -3.5,-1.67 -0.09,-0.05 -0.1,-0.18 -0.01,-0.24 0.24,-0.18 0.47,-0.36 0.7,-0.54 0.04,-0.03 0.1,-0.04 0.15,-0.02 7.35,3.35 15.3,3.35 22.56,0 0.05,-0.02 0.1,-0.02 0.15,0.02 0.22,0.19 0.46,0.37 0.7,0.55 0.08,0.06 0.08,0.19 -0.01,0.24 -1.12,0.65 -2.28,1.21 -3.5,1.67 -0.08,0.03 -0.11,0.12 -0.08,0.2 0.67,1.31 1.44,2.55 2.29,3.73 0.04,0.05 0.1,0.07 0.16,0.05 3.67,-1.13 7.39,-2.85 11.23,-5.67 0.03,-0.02 0.05,-0.06 0.06,-0.1C77.18,55.65 74.68,47.24 69.61,39.78 69.6,39.76 69.58,39.74 69.55,39.73ZM46.56,60.23c-2.21,0 -4.03,-2.03 -4.03,-4.52 0,-2.49 1.79,-4.52 4.03,-4.52 2.26,0 4.07,2.05 4.03,4.52 0,2.49 -1.79,4.52 -4.03,4.52zM61.47,60.23c-2.21,0 -4.03,-2.03 -4.03,-4.52 0,-2.49 1.79,-4.52 4.03,-4.52 2.26,0 4.07,2.05 4.03,4.52 0,2.49 -1.77,4.52 -4.03,4.52z"
                    ).toPath()
                    val s = minOf(size.width / 108f, size.height / 108f)
                    val dx = (size.width - 108f * s) / 2f
                    val dy = (size.height - 108f * s) / 2f
                    translate(dx, dy) {
                        scale(s, s, pivot = Offset.Zero) {
                            drawPath(path = path, color = Color.White)
                        }
                    }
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
        var windowVisible by remember { mutableStateOf(true) }

        fun showWindow() {
            windowState.isMinimized = false
            windowVisible = true
        }

        fun hideWindow() {
            windowVisible = false
        }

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
                onDispose {
                    if (getPlatformName() == "macos" && Desktop.isDesktopSupported()) {
                        val desktop = Desktop.getDesktop()
                        if (desktop.isSupported(Desktop.Action.APP_QUIT_HANDLER)) {
                            desktop.setQuitHandler(null)
                        }
                    }
                }
            }

            Tray(
                icon = trayIcon,
                tooltip = "Lampcord",
                primaryAction = {
                    if (Settings.shared.desktopTrayToggleOnClick) {
                        if (windowVisible) hideWindow() else showWindow()
                    } else {
                        showWindow()
                    }
                }
            ) {
                Item(if (windowVisible) "Hide Lampcord" else "Show Lampcord") {
                    if (windowVisible) hideWindow() else showWindow()
                }
                Item("Settings") {
                    showWindow()
                    navigationStore.isSettingsVisible = true
                }
                Divider()
                Item("Quit") { exitApplication() }
            }

            Window(
                onCloseRequest = {
                    if (Settings.shared.minimizeToTrayOnClose) {
                        hideWindow()
                    } else {
                        exitApplication()
                    }
                },
                visible = windowVisible,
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
                                hideWindow()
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
