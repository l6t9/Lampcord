plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.android.kmp.library)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.ksp)
}

compose.resources {
    publicResClass = true
    packageOfResClass = "me.lampu.lampcord.shared.generated.resources"
}

val voiceDesktopDir = rootProject.layout.buildDirectory.dir("voice-desktop")
val configureVoiceDesktop = tasks.register<Exec>("configureVoiceDesktop") {
    inputs.file(rootProject.file("native/voice/CMakeLists.txt"))
    outputs.file(voiceDesktopDir.map { it.file("CMakeCache.txt") })
    environment("JAVA_HOME", System.getProperty("java.home"))
    commandLine("cmake", "-S", rootProject.file("native/voice"), "-B", voiceDesktopDir.get().asFile,
        "-DCMAKE_BUILD_TYPE=Release", "-DFETCHCONTENT_BASE_DIR=${rootProject.layout.buildDirectory.get()}/voice-deps")
}
val buildVoiceDesktop = tasks.register<Exec>("buildVoiceDesktop") {
    dependsOn(configureVoiceDesktop)
    inputs.dir(rootProject.file("native/voice"))
    outputs.dir(voiceDesktopDir.map { it.dir("out") })
    commandLine("cmake", "--build", voiceDesktopDir.get().asFile, "--config", "Release", "--target", "lampcord_voice", "--parallel", "2")
}
val packageVoiceDesktop = tasks.register<Sync>("packageVoiceDesktop") {
    dependsOn(buildVoiceDesktop)
    from(voiceDesktopDir.map { it.dir("out") }) { include("*.so", "*.dll", "*.dylib"); into("voice") }
    into(layout.buildDirectory.dir("generated/voiceResources"))
}

val generatedUpdateDir = layout.buildDirectory.dir("generated/update")

val generateAppVersion = tasks.register("generateAppVersion") {
    val appVersion = providers.gradleProperty("appVersion").get()
    val nightlyBuild = providers.gradleProperty("nightlyBuild").orNull?.toIntOrNull() ?: 0
    val nightlyCommit = providers.gradleProperty("nightlyCommit").orNull
        ?.trim()
        ?.takeIf { it.isNotBlank() && it.all { c -> c.isDigit() || c.lowercaseChar() in 'a'..'f' } }
    val version = when {
        nightlyCommit != null -> "$appVersion+$nightlyCommit"
        nightlyBuild > 0 -> "$appVersion-nightly.$nightlyBuild"
        else -> appVersion
    }
    val output = generatedUpdateDir.map { it.file("me/lampu/lampcord/shared/update/AppVersion.kt") }
    inputs.property("version", version)
    inputs.property("nightlyBuild", nightlyBuild.toString())
    inputs.property("nightlyCommit", nightlyCommit ?: "")
    outputs.file(output)
    doLast {
        val file = output.get().asFile
        file.parentFile.mkdirs()
        file.writeText(
            """
            package me.lampu.lampcord.shared.update

            const val APP_VERSION: String = "$version"

            const val NIGHTLY_BUILD: Int = $nightlyBuild
            """.trimIndent() + "\n"
        )
    }
}

kotlin {
    targets.all {
        compilations.all {
            compileTaskProvider.configure {
                compilerOptions {
                    freeCompilerArgs.add("-Xexpect-actual-classes")
                }
            }
        }
    }

    android {
        namespace = "me.lampu.lampcord.shared"
        compileSdk {
        version = release(37) {
            minorApiLevel = 1
        }
    }
        minSdk = 24

        androidResources {
            enable = true
        }
    }

    jvm("desktop")

    listOf(
        iosArm64(),
        iosSimulatorArm64()
    ).forEach {
        it.compilations.all {
            compilerOptions.configure {
                freeCompilerArgs.add(
                    "-Xdisable-phases=DevirtualizationAnalysis,DCEPhase,RemoveRedundantCallsToStaticInitializersPhase"
                )
            }
        }
        it.binaries.framework {
            baseName = "Shared"

            isStatic = false
            binaryOption("bundleId", "me.lampcord.shared")
        }
    }

    applyDefaultHierarchyTemplate()

    listOf("iosArm64", "iosSimulatorArm64").forEach { target ->
        configurations.matching { it.name == "${target}Implementation" }.configureEach {
            exclude(group = "org.jetbrains.skiko", module = "skiko")
        }
    }

    sourceSets {
        val jvmSharedMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                implementation(libs.slf4j.simple)
                implementation(libs.ktor.client.cio)
                implementation(libs.ktor.client.okhttp)
            }
        }
        getByName("androidMain").dependsOn(jvmSharedMain)
        getByName("desktopMain").dependsOn(jvmSharedMain)
        getByName("desktopMain").resources.srcDir(packageVoiceDesktop)

        commonMain {
            kotlin.srcDir(files(generatedUpdateDir).builtBy(generateAppVersion))
        }

        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.material3.adaptive)
            implementation(libs.compose.material3.adaptive.navigation.suite)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)

            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.kotlinx.datetime)

            implementation(libs.ktor.client.core)
            implementation(libs.ktor.client.content.negotiation)
            implementation(libs.ktor.serialization.kotlinx.json)
            implementation(libs.ktor.client.websockets)
            implementation(libs.ktor.client.logging)

            api(libs.koin.core)
            implementation(libs.koin.compose)

            implementation(libs.multiplatform.settings)
            implementation(libs.multiplatform.settings.no.arg)

            api(libs.androidx.navigation3.runtime)
            api(libs.androidx.navigationevent.compose)

            implementation(libs.room.runtime)
            implementation(libs.sqlite.bundled)

            implementation(libs.materialKolor)
            implementation(libs.qrcode.kotlin)

            implementation(libs.coil.compose)
            implementation(libs.coil.network.ktor3)
            implementation(libs.coil.svg)
            implementation(libs.composeWebview)
        }

        getByName("desktopTest") {
            dependencies {
                implementation(kotlin("test-junit"))
                implementation(libs.ktor.client.mock)
            }
        }

        getByName("iosMain") {
            dependencies {
                implementation(libs.ktor.client.darwin)
                implementation(libs.sqlite.bundled)
                implementation(libs.coil.network.ktor3)
            }
        }

        getByName("androidMain") {
            dependencies {
                implementation(libs.androidx.appcompat)
                implementation(libs.androidx.activity.compose)
                implementation(libs.androidx.media3.exoplayer)
                implementation(libs.androidx.media3.ui)
                implementation(libs.androidx.camera.camera2)
                implementation(libs.androidx.camera.lifecycle)
                implementation(libs.androidx.camera.view)
                implementation(libs.mlkit.barcode.scanning)
                implementation(libs.androidx.security.crypto)
                implementation(libs.androidx.core.ktx)
                implementation(libs.androidx.credentials)
                implementation(libs.androidx.credentials.play.services)
                implementation(libs.coil.gif)
                implementation(libs.shizuku.api)
                implementation(libs.shizuku.provider)

                implementation(libs.androidx.navigation3.ui)
            }
        }

        getByName("desktopMain") {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.tianscar.imageio.apng)
                implementation("dev.nucleusframework:nucleus.system-color:${libs.versions.nucleus.get()}")

                implementation("io.ktor:ktor-server-core:${libs.versions.ktor.get()}")
                implementation("io.ktor:ktor-server-netty:${libs.versions.ktor.get()}")
                implementation("io.ktor:ktor-server-websockets:${libs.versions.ktor.get()}")

                val javacppPlatform = System.getProperty("org.bytedeco.javacpp.platform") ?: run {
                    val osName = System.getProperty("os.name").lowercase()
                    val osArch = System.getProperty("os.arch").lowercase()
                    when {
                        osName.contains("mac") -> if (osArch == "aarch64" || osArch == "arm64") "macosx-arm64" else "macosx-x86_64"
                        osName.contains("win") -> "windows-x86_64"
                        else -> if (osArch == "aarch64" || osArch == "arm64") "linux-arm64" else "linux-x86_64"
                    }
                }
                implementation("org.bytedeco:ffmpeg:${libs.versions.ffmpegPlatform.get()}")
                implementation("org.bytedeco:ffmpeg:${libs.versions.ffmpegPlatform.get()}:$javacppPlatform")

                implementation(libs.jna)
                implementation(libs.jna.platform)
            }
        }
    }
}

dependencies {
    add("kspAndroid", libs.room.compiler)
    add("kspDesktop", libs.room.compiler)
    add("kspIosArm64", libs.room.compiler)
    add("kspIosSimulatorArm64", libs.room.compiler)
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}
