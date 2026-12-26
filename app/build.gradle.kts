import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

plugins {
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

abstract class BuildFpsHookDex : DefaultTask() {
    @get:InputFile
    abstract val sourceFile: RegularFileProperty

    @get:Input
    abstract val sdkDirPath: Property<String>

    @get:Input
    abstract val compileSdkVersion: Property<Int>

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @get:Inject
    abstract val execOps: ExecOperations

    @TaskAction
    fun compileDex() {
        val sdkDir = File(sdkDirPath.get())
        val preferredPlatform = File(sdkDir, "platforms/android-${compileSdkVersion.get()}/android.jar")
        val androidJar = if (preferredPlatform.isFile) {
            preferredPlatform
        } else {
            File(sdkDir, "platforms").listFiles().orEmpty()
                .filter { it.isDirectory && File(it, "android.jar").isFile }
                .sortedByDescending { it.name.removePrefix("android-").toIntOrNull() ?: 0 }
                .firstOrNull()?.let { File(it, "android.jar") }
                ?: error("android.jar not found in ${sdkDir.absolutePath}/platforms")
        }
        val d8Jar = File(sdkDir, "build-tools").listFiles().orEmpty()
            .filter { it.isDirectory && File(it, "lib/d8.jar").isFile }
            .sortedByDescending { dir ->
                dir.name.split('.').map { it.toIntOrNull() ?: 0 }
                    .fold(0L) { acc, n -> acc * 1000L + n }
            }
            .firstOrNull()?.let { File(it, "lib/d8.jar") }
            ?: error("d8.jar not found in ${sdkDir.absolutePath}/build-tools")

        val isWindows = System.getProperty("os.name").lowercase().contains("win")
        val exe = if (isWindows) ".exe" else ""
        val javaHome = File(System.getProperty("java.home"))
        val javacBin = File(javaHome, "bin/javac$exe").takeIf { it.isFile }?.absolutePath ?: "javac"
        val javaBin = File(javaHome, "bin/java$exe").takeIf { it.isFile }?.absolutePath ?: "java"

        val work = temporaryDir.apply {
            deleteRecursively()
            mkdirs()
        }
        val classesDir = File(work, "classes").apply { mkdirs() }
        val dexDir = File(work, "dex").apply { mkdirs() }

        execOps.exec {
            commandLine(
                javacBin,
                "-source", "8",
                "-target", "8",
                "-Xlint:-options",
                "-encoding", "UTF-8",
                "-bootclasspath", androidJar.absolutePath,
                "-d", classesDir.absolutePath,
                sourceFile.get().asFile.absolutePath
            )
        }

        val classFiles = classesDir.walkTopDown()
            .filter { it.isFile && it.extension == "class" }
            .map { it.absolutePath }
            .toList()
        check(classFiles.isNotEmpty()) { "No compiled classes produced for FpsCapProvider" }

        execOps.exec {
            commandLine(
                listOf(
                    javaBin,
                    "-cp", d8Jar.absolutePath,
                    "com.android.tools.r8.D8",
                    "--min-api", "24",
                    "--lib", androidJar.absolutePath,
                    "--output", dexDir.absolutePath
                ) + classFiles
            )
        }

        val builtDex = File(dexDir, "classes.dex")
        check(builtDex.isFile) { "d8 did not produce classes.dex" }
        val out = outputDir.get().asFile
        out.deleteRecursively()
        out.mkdirs()
        builtDex.copyTo(File(out, "fps_hook.dex"), overwrite = true)
    }
}

android {
    namespace = "com.flowstrap.mobile"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.flowstrap.mobile"
        minSdk = 24
        targetSdk = 36
        versionCode = providers.gradleProperty("flowstrapVersionCode").map(String::toInt).orElse(1).get()
        versionName = providers.gradleProperty("flowstrapVersionName").orElse("0.1.1").get() // x-release-please-version
        val repo = providers.gradleProperty("flowstrapRepo").orElse("Flowstrap/Flowstrap-Mobile").get()
        require(repo.matches(Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")))
        buildConfigField("String", "UPDATE_REPO", "\"$repo\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    val keystorePath = System.getenv("FLOWSTRAP_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
    val hasReleaseSigning = keystorePath != null &&
        !System.getenv("FLOWSTRAP_KEYSTORE_PASSWORD").isNullOrBlank() &&
        !System.getenv("FLOWSTRAP_KEY_ALIAS").isNullOrBlank() &&
        !System.getenv("FLOWSTRAP_KEY_PASSWORD").isNullOrBlank()

    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = file(keystorePath!!)
                storePassword = System.getenv("FLOWSTRAP_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("FLOWSTRAP_KEY_ALIAS")
                keyPassword = System.getenv("FLOWSTRAP_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = if (hasReleaseSigning) {
                signingConfigs.getByName("release")
            } else {
                signingConfigs.getByName("debug")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        isCoreLibraryDesugaringEnabled = true
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        aidl = true
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

val buildFpsHookDex = tasks.register<BuildFpsHookDex>("buildFpsHookDex") {
    sourceFile.set(layout.projectDirectory.file("src/fpshook/java/com/flowstrap/fpshook/FpsCapProvider.java"))
    sdkDirPath.set(androidComponents.sdkComponents.sdkDirectory.map { it.asFile.absolutePath })
    compileSdkVersion.set(36)
    outputDir.set(layout.buildDirectory.dir("generated/fpshookAssets"))
}

androidComponents {
    onVariants { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(buildFpsHookDex, BuildFpsHookDex::outputDir)
    }
}

dependencies {
    coreLibraryDesugaring(libs.desugar)
    implementation(libs.serialization.json)
    implementation(libs.shizuku.api)
    implementation(libs.shizuku.provider)
    implementation(libs.compress)
    implementation(libs.xz)
    implementation(libs.apksig)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.kotlinx.coroutines.android)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material.icons.extended)
    implementation(libs.androidx.compose.material3)
    implementation(libs.material.kolor)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
