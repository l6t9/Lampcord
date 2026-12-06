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
private fun runCoreBenchIfRequested() {
    if (System.getProperty("lampcord.benchCore") != "true") return
    val ok = me.lampu.lampcord.core.NativeCore.load()
    println("lampcord.core.loaded=$ok")
    if (!ok) {
        kotlin.system.exitProcess(2)
    }
    println("lampcord.core.ping=${me.lampu.lampcord.core.NativeCore.ping()}")
    val msg = """{"id":"123456789012345678","channel_id":"1","author":{"id":"2","username":"u","discriminator":"0","avatar":null},"content":"hello world","timestamp":"2024-01-01T00:00:00.000000+00:00","edited_timestamp":null,"tts":false,"mention_everyone":false,"mentions":[],"mention_roles":[],"attachments":[],"embeds":[],"pinned":false,"type":0}"""
    val batch = buildString { append('['); repeat(1000) { i -> if (i>0) append(','); append(msg) }; append(']') }
    val unread = buildString { append('['); repeat(5000) { i -> if (i>0) append(','); append("{\"c\":${100000+i},\"l\":${2000+i},\"a\":${1990+i},\"m\":${if (i%3==0) 1 else 0}}") }; append(']') }
    repeat(200) { me.lampu.lampcord.core.NativeCore.parseMessageId(msg); me.lampu.lampcord.core.NativeCore.parseMessagesBatch(batch); me.lampu.lampcord.core.NativeCore.computeUnreadJson(unread) }
    val iters = 5000
    var sink = 0L
    val t0 = System.nanoTime()
    repeat(iters) { sink += javaParseMessageId(msg) }
    val t1 = System.nanoTime()
    repeat(iters) { sink += me.lampu.lampcord.core.NativeCore.parseMessageId(msg) }
    val t2 = System.nanoTime()
    val batchIters = 200
    val t3 = System.nanoTime()
    repeat(batchIters) { sink += me.lampu.lampcord.core.NativeCore.parseMessagesBatch(batch) }
    val t4 = System.nanoTime()
    val unreadIters = 500
    val t5 = System.nanoTime()
    repeat(unreadIters) { sink += me.lampu.lampcord.core.NativeCore.computeUnreadJson(unread) }
    val t6 = System.nanoTime()
    println("java_parseMessageId_us=${(t1-t0)/1000.0/iters}")
    println("rust_jni_parseMessageId_us=${(t2-t1)/1000.0/iters}")
    println("rust_jni_parseMessagesBatch_1000_us=${(t4-t3)/1000.0/batchIters}")
    println("rust_jni_computeUnreadJson_5000_us=${(t6-t5)/1000.0/unreadIters}")
    println("sink=$sink")
    kotlin.system.exitProcess(0)
}

private fun javaParseMessageId(json: String): Long {
    val i = json.indexOf("\"id\"")
    if (i < 0) return 0
    val c = json.indexOf(':', i)
    val q1 = json.indexOf('"', c + 1)
    val q2 = json.indexOf('"', q1 + 1)
    if (q1 < 0 || q2 < 0) return 0
    return json.substring(q1 + 1, q2).toLongOrNull() ?: 0
}

fun main() {
    preloadSkiko()
    runCoreBenchIfRequested()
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
                    if (event.type == KeyEventType.KeyDown &&
                        (event.isCtrlPressed || event.isMetaPressed) &&
                        (event.key == Key.K || event.key == Key.F)
                    ) {
                        navigationStore.isFloatingSearchVisible =
                            !navigationStore.isFloatingSearchVisible
                        true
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
