// ╭──────────────────────────────────────────────────────────────────╮
// │  ┌●───●───●───●───●───●───●───●───●───●───●───●───●───●───●───┐  │
// │  │                                                            │  │
// │  ●   ██╗  ██╗    ██╗    ██╗                                   ●  │
// │  │   ██║  ██║    ██║    ██║           herbiewalker            │  │
// │  │   ███████║    ██║ █╗ ██║──●──●──●──┐                       │  │
// │  │   ██╔══██║    ██║███╗██║           │                       │  │
// │  ●   ██║  ██║    ╚███╔███╔╝           ●───⏣  code · tools     ●  │
// │  │   ╚═╝  ╚═╝     ╚══╝╚══╝                    homelab         │  │
// │  │                                                            │  │
// │  └●───●───●───●───●───●───●───●───●───●───●───●───●───●───●───┘  │
// ╰──────────────────────────────────────────────────────────────────╯
import com.android.build.api.artifact.SingleArtifact

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
    alias(libs.plugins.detekt)
    alias(libs.plugins.ktlint)
}

android {
    namespace = "app.tryst"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.tryst"
        minSdk = 31
        targetSdk = 36
        versionCode = 30
        versionName = "0.7.7"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            // AGP stamps the current git commit into META-INF/version-control-info.textproto. It's
            // the only thing that made two builds differ, so drop it: the APK then depends only on
            // the source tree, not on repo state, which keeps release builds reproducible (issue #4).
            vcsInfo.include = false
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    // Make the exported Room schemas available to migration tests as assets.
    sourceSets.getByName("androidTest").assets.srcDir("$projectDir/schemas")
}

kotlin {
    compilerOptions {
        jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17
    }
}

ksp {
    // Export the Room schema so we can write migration tests (non-destructive migrations
    // are a hard requirement — see docs/DATA_MODEL.md). Schemas are committed under app/schemas.
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.generateKotlin", "true")
}

// Quality gates (O-5). Detekt runs AST-only (no type resolution) — the plain `detekt` task — so its
// Kotlin-2.0.21 frontend analyses our 2.2.10 source without a compiler-classpath mismatch. ktlint
// handles formatting (max line length etc.); detekt's MaxLineLength is disabled to avoid double-report.
detekt {
    config.setFrom("$rootDir/config/detekt/detekt.yml")
    buildUponDefaultConfig = true
    parallel = true
    // Analyse production code only — test sources legitimately carry helper smells (many-param
    // data builders etc.) and aren't shipped. ktlint still formats the test sources.
    source.setFrom(files("src/main/java"))
}

ktlint {
    android = true
    ignoreFailures = false
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.lifecycle.viewmodel.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.navigation.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    implementation(libs.androidx.biometric)
    implementation(libs.androidx.exifinterface)

    implementation(libs.hilt.android)
    implementation(libs.hilt.navigation.compose)
    ksp(libs.hilt.compiler)

    // M1: encrypted storage + media crypto
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.sqlcipher)
    implementation(libs.tink.android)
    implementation(libs.coroutines.android)

    testImplementation(libs.junit)

    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.coroutines.test)
    androidTestImplementation(libs.room.testing)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.ui.test.junit4)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}

// ---------------------------------------------------------------------------------------
// Anti-leak guard (see CLAUDE.md): an ALLOWLIST over the MERGED manifest, so it also catches
// what a dependency adds. Any permission not listed here fails the build, as does any other
// exported component. Wired into `check`, so it runs locally and in CI. This is the
// enforcement behind "the app cannot leak data".
// ---------------------------------------------------------------------------------------
abstract class CheckManifestPolicyTask : DefaultTask() {
    @get:org.gradle.api.tasks.InputFile
    abstract val mergedManifest: org.gradle.api.file.RegularFileProperty

    @get:org.gradle.api.tasks.Input
    abstract val debugBuild: org.gradle.api.provider.Property<Boolean>

    @org.gradle.api.tasks.TaskAction
    fun verify() {
        val allowedPermissions = setOf(
            "android.permission.HIDE_OVERLAY_WINDOWS", // keeps overlays off the PIN pad
            "android.permission.USE_BIOMETRIC", // fingerprint unlock (androidx.biometric)
            "android.permission.USE_FINGERPRINT", // same, merged in by androidx.biometric
            "app.tryst.DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", // androidx.core, private to this app
        )
        // Never allowed, even if someone adds one to the list above.
        val networkPermissions = setOf(
            "android.permission.INTERNET",
            "android.permission.ACCESS_NETWORK_STATE",
            "android.permission.ACCESS_WIFI_STATE",
            "android.permission.CHANGE_NETWORK_STATE",
            "android.permission.CHANGE_WIFI_STATE",
        )
        val allowedExported = mutableSetOf(
            "app.tryst.MainActivity",
            "androidx.profileinstaller.ProfileInstallReceiver", // guarded by the system-only DUMP permission
        )
        if (debugBuild.get()) {
            // Compose preview and UI-test hosts; debugImplementation only, never shipped.
            allowedExported += "androidx.compose.ui.tooling.PreviewActivity"
            allowedExported += "androidx.activity.ComponentActivity"
        }

        val document = javax.xml.parsers.DocumentBuilderFactory.newInstance()
            .newDocumentBuilder().parse(mergedManifest.get().asFile)
        val elements = document.getElementsByTagName("*").let { nodes ->
            (0 until nodes.length).map { nodes.item(it) as org.w3c.dom.Element }
        }
        val permissions = elements.filter { it.tagName.startsWith("uses-permission") }.map { it.getAttribute("android:name") }
        val components = setOf("activity", "activity-alias", "service", "receiver", "provider")
        val exported = elements.filter { it.tagName in components && it.getAttribute("android:exported") == "true" }
            .map { it.getAttribute("android:name") }

        val problems = permissions.filter { it in networkPermissions || it !in allowedPermissions }.map { "permission $it" } +
            exported.filter { it !in allowedExported }.map { "exported component $it" }
        if (problems.isNotEmpty()) {
            throw org.gradle.api.GradleException(
                "Anti-leak guard FAILED: the merged manifest has $problems. " +
                    "Tryst must have no network access and exposes nothing else (see CLAUDE.md).",
            )
        }
        logger.lifecycle("Anti-leak guard OK: no network permissions, nothing outside the allowlist.")
    }
}

androidComponents {
    onVariants { variant ->
        val suffix = variant.name.replaceFirstChar { it.uppercase() }
        val guard = tasks.register(
            "checkManifestPolicy$suffix",
            CheckManifestPolicyTask::class.java,
        ) {
            mergedManifest.set(variant.artifacts.get(SingleArtifact.MERGED_MANIFEST))
            debugBuild.set(variant.buildType == "debug")
        }
        // The older name, still used by release.ps1, CI and the docs.
        tasks.register("checkNoNetwork$suffix") { dependsOn(guard) }
        tasks.named("check").configure { dependsOn(guard) }
    }
}

// Safety guard: instrumented tests install the app on EVERY attached device and uninstall it again when
// they finish, which deletes the app's data.
// Refuse to run them unless they are pinned to an emulator (ANDROID_SERIAL=emulator-XXXX) or no
// physical device is attached. Android Studio's own test runner is unaffected.
val adbExecutable = androidComponents.sdkComponents.adb
val checkSafeTestDevice = tasks.register("checkSafeTestDevice") {
    doLast {
        val out = ProcessBuilder(adbExecutable.get().asFile.absolutePath, "devices")
            .redirectErrorStream(true).start().inputStream.bufferedReader().readText()
        val physical = out.lines().drop(1)
            .map { it.split("\t") }
            .filter { it.size == 2 && it[1].trim() == "device" && !it[0].startsWith("emulator-") }
            .map { it[0] }
        val pinned = System.getenv("ANDROID_SERIAL").orEmpty()
        if (physical.isNotEmpty() && !pinned.startsWith("emulator-")) {
            throw org.gradle.api.GradleException(
                "Refusing to run instrumented tests: physical device(s) attached $physical. Tests uninstall the app " +
                    "and DELETE its data on every attached device. Set ANDROID_SERIAL=emulator-5554 (or unplug the phone) and retry.",
            )
        }
        logger.lifecycle("Test-device guard OK: tests will not touch a physical device.")
    }
}
tasks.matching { it.name.startsWith("connected") && it.name.endsWith("AndroidTest") }
    .configureEach { dependsOn(checkSafeTestDevice) }

// ⏣ HW ⏣ · code · tools · homelab · ⏣ HW ⏣
