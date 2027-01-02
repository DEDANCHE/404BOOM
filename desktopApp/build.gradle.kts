import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import java.util.concurrent.TimeUnit

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.kotlin.compose)
}

kotlin {
    jvmToolchain(21)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

tasks.register<JavaExec>("runGuiThemePreview") {
    group = "application"
    description = "Runs the isolated desktop visual-theme preview without changing the production app layout."
    dependsOn("compileKotlin")
    mainClass.set("com.dedanche.sp404companion.desktop.GuiThemePreviewKt")
    classpath = sourceSets["main"].runtimeClasspath
    workingDir = rootProject.projectDir
}

tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":shared-ui"))
    implementation(project(":core:audio-dsp"))
    implementation(project(":core:storage"))
    implementation(project(":core:live-audio"))
    implementation(project(":core:trxs"))
    implementation(compose.desktop.currentOs)
    implementation("com.fazecast:jSerialComm:2.11.2")
    implementation(compose.material3)
    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.coroutines.swing)
    implementation("org.json:json:20240303")
    implementation("com.google.code.gson:gson:2.13.1")
    testImplementation(libs.junit)
}

compose.desktop {
    application {
        mainClass = "com.dedanche.sp404companion.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "404BOOM"
            packageVersion = "1.0.3"
            description = "404BOOM — SP-404MK2 Companion"
            vendor = "DEDANCHE"
            modules("java.desktop", "java.logging")
            windows {
                menuGroup = "404BOOM"
                shortcut = true
                perUserInstall = true
                iconFile.set(project.file("src/main/resources/404boom.ico"))
            }
            macOS {
                bundleID = "com.dedanche.sp404companion"
            }
            linux {
                menuGroup = "AudioVideo"
            }
        }
    }
}

tasks.register("buildDesktopNativeAudio") {
    group = "build"
    description = "Configures and builds the Desktop C++17 boom_audio JNI library via CMake."
    val cppDir = rootProject.file("app/src/main/cpp")
    val buildDir = layout.buildDirectory.dir("cmake-desktop").get().asFile
    val osName = System.getProperty("os.name").orEmpty().lowercase()
    val osArch = System.getProperty("os.arch").orEmpty().lowercase()
    val archTag = if (osArch.contains("aarch64") || osArch.contains("arm64")) "arm64" else "x64"
    val (osTag, libName) = when {
        osName.contains("win") -> "windows" to "boom_audio.dll"
        osName.contains("mac") || osName.contains("darwin") -> "macos" to "libboom_audio.dylib"
        else -> "linux" to "libboom_audio.so"
    }
    val generatedResDir = layout.buildDirectory.dir("generated-native-resources").get().asFile
    val outNativeDir = File(generatedResDir, "native/$osTag-$archTag")
    inputs.dir(cppDir)
    outputs.dir(generatedResDir)
    doLast {
        fun runCmd(vararg args: String) {
            val pb = ProcessBuilder(*args).redirectErrorStream(true)
            pb.environment()["VSLANG"] = "1033"
            pb.environment()["VSCMD_SKIP_SENDTELEMETRY"] = "1"
            val process = pb.start()
            runCatching { process.outputStream.close() }
            val reader = Thread {
                process.inputStream.bufferedReader().useLines { lines ->
                    lines.forEach { println(it) }
                }
            }.apply {
                isDaemon = true
                name = "CMakeOutputReader"
                start()
            }
            val finished = process.waitFor(5, TimeUnit.MINUTES)
            if (!finished) {
                process.destroyForcibly()
                reader.join(5000)
                throw GradleException("Command timed out after 5 minutes: ${args.joinToString(" ")}")
            }
            reader.join(5000)
            val exitCode = process.exitValue()
            if (exitCode != 0) {
                throw GradleException("Command failed with exit code $exitCode: ${args.joinToString(" ")}")
            }
        }
        runCmd("cmake", "-S", cppDir.absolutePath, "-B", buildDir.absolutePath, "-DCMAKE_BUILD_TYPE=Release", "-DBOOM_BUILD_DESKTOP_JNI=ON")
        val cacheFile = File(buildDir, "CMakeCache.txt")
        val isVisualStudio = osName.contains("win") && cacheFile.isFile &&
            cacheFile.readText().contains("CMAKE_GENERATOR:INTERNAL=Visual Studio")
        if (isVisualStudio) {
            runCmd("cmake", "--build", buildDir.absolutePath, "--config", "Release", "--target", "boom_audio", "--", "/p:TrackFileAccess=false", "/nr:false")
        } else {
            runCmd("cmake", "--build", buildDir.absolutePath, "--config", "Release", "--target", "boom_audio")
        }
        val builtLib = buildDir.walkTopDown()
            .filter { it.isFile && it.name == libName && !it.path.contains("${File.separator}Debug${File.separator}") }
            .firstOrNull()
            ?: buildDir.walkTopDown().firstOrNull { it.isFile && it.name == libName }
            ?: throw GradleException("Built native library '$libName' not found under ${buildDir.absolutePath}")
        outNativeDir.mkdirs()
        builtLib.copyTo(File(outNativeDir, libName), overwrite = true)
        println("Copied native library to ${outNativeDir.absolutePath}/$libName")
    }
}

sourceSets.named("main") {
    resources.srcDir(layout.buildDirectory.dir("generated-native-resources"))
}

tasks.named("processResources") {
    dependsOn("buildDesktopNativeAudio")
}
