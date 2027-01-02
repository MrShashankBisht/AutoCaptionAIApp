import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.targets.js.webpack.KotlinWebpackConfig

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

val vakeditVersionName: String =
    (findProperty("vakedit.versionName") as? String)?.takeIf { it.isNotBlank() } ?: "1.0.0"
val vakeditVersionCode: Int =
    (findProperty("vakedit.versionCode") as? String)?.toIntOrNull() ?: 1
val requireReleaseSigning: Boolean =
    (findProperty("vakedit.requireReleaseSigning") as? String)?.toBooleanStrictOrNull() == true

fun resolveOptionalSetting(propName: String, envName: String): String? =
    (findProperty(propName) as? String)?.takeIf { it.isNotBlank() }
        ?: System.getenv(envName)?.takeIf { it.isNotBlank() }

val releaseKeystorePath: String? = resolveOptionalSetting("vakedit.keystorePath", "ANDROID_KEYSTORE_PATH")
val releaseKeystorePassword: String? = resolveOptionalSetting("vakedit.keystorePassword", "ANDROID_KEYSTORE_PASSWORD")
val releaseKeyAlias: String? = resolveOptionalSetting("vakedit.keyAlias", "ANDROID_KEY_ALIAS")
val releaseKeyPassword: String? = resolveOptionalSetting("vakedit.keyPassword", "ANDROID_KEY_PASSWORD")
val releaseKeystoreFile = releaseKeystorePath?.let { raw ->
    rootProject.file(raw)
}?.takeIf { it.isFile }
val hasReleaseSigning: Boolean = releaseKeystoreFile != null &&
    !releaseKeystorePassword.isNullOrBlank() &&
    !releaseKeyAlias.isNullOrBlank() &&
    !releaseKeyPassword.isNullOrBlank()

if (requireReleaseSigning && !hasReleaseSigning) {
    throw GradleException(
        "Missing Android release signing configuration. Provide ANDROID_KEYSTORE_PATH, " +
            "ANDROID_KEYSTORE_PASSWORD, ANDROID_KEY_ALIAS, and ANDROID_KEY_PASSWORD (or vakedit.* properties)."
    )
}

val generateVakEditBuildVersion by tasks.registering {
    val outDir = layout.buildDirectory.dir("generated/vakedit/commonMain/kotlin")
    inputs.property("versionName", vakeditVersionName)
    inputs.property("versionCode", vakeditVersionCode)
    outputs.dir(outDir)
    doLast {
        val pkgDir = outDir.get().asFile.resolve("com/vakedit/app")
        pkgDir.mkdirs()
        pkgDir.resolve("VakEditBuildVersion.kt").writeText(
            """
            package com.vakedit.app

            object VakEditBuildVersion {
                const val NAME: String = "$vakeditVersionName"
                const val CODE: Long = ${vakeditVersionCode}L
            }
            """.trimIndent()
        )
    }
}

kotlin {
    androidTarget {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    jvm("desktop") {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }

    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName = "vakeditApp"
        browser {
            val rootDirPath = project.rootDir.path
            val projectDirPath = project.projectDir.path
            commonWebpackConfig {
                outputFileName = "vakeditApp.js"
                devServer = (devServer ?: KotlinWebpackConfig.DevServer()).apply {
                    static = (static ?: mutableListOf()).apply {
                        add(rootDirPath)
                        add(projectDirPath)
                    }
                }
            }
            testTask {
                useKarma {
                    useChromeHeadless()
                }
            }
        }
        binaries.executable()
    }

    listOf(
        iosX64(),
        iosArm64(),
        iosSimulatorArm64()
    ).forEach { iosTarget ->
        iosTarget.binaries.framework {
            baseName = "ComposeApp"
            isStatic = true
        }
    }

    sourceSets {
        androidMain.dependencies {
            implementation(libs.androidx.activity.compose)
            implementation(libs.koin.android)
            implementation(compose.uiTooling)
        }
        val desktopMain by getting {
            dependencies {
                implementation(compose.desktop.currentOs)
                implementation(libs.kotlinx.coroutines.swing)
            }
        }
        wasmJsMain.dependencies {
            implementation(libs.kotlinx.browser)
            implementation(libs.lucide.icons)
        }
        commonMain {
            kotlin.srcDir(generateVakEditBuildVersion)
            dependencies {
            implementation(projects.core.domain)
            implementation(projects.core.designsystem)
            implementation(projects.core.database)
            implementation(projects.core.network)
            implementation(projects.core.mediaEngine)
            implementation(projects.feature.projects)
            implementation(projects.feature.editor)
            implementation(projects.previewCatalog)
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(libs.androidx.navigation.compose)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.koin.core)
            implementation(libs.koin.compose)
            implementation(libs.koin.compose.viewmodel)
            }
        }
        commonTest.dependencies {
            implementation(libs.kotlin.test)
            implementation(libs.kotlinx.coroutines.test)
        }
        val desktopTest by getting {
            @OptIn(org.jetbrains.compose.ExperimentalComposeLibrary::class)
            dependencies {
                implementation(compose.uiTest)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

android {
    namespace = "com.vakedit.app"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    defaultConfig {
        applicationId = "com.vakedit.app"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        versionCode = vakeditVersionCode
        versionName = vakeditVersionName
    }
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
    buildFeatures {
        buildConfig = true
    }
    flavorDimensions += "env"
    productFlavors {
        create("development") {
            dimension = "env"
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
            resValue("string", "app_name", "VakEdit Dev")
            manifestPlaceholders["oauthCallbackPath"] = "/callback/development"
            buildConfigField("String", "API_BASE_URL", "\"https://dev.vakedit.com\"")
            buildConfigField("String", "ENV_NAME", "\"development\"")
        }
        create("staging") {
            dimension = "env"
            applicationIdSuffix = ".staging"
            versionNameSuffix = "-staging"
            resValue("string", "app_name", "VakEdit Staging")
            manifestPlaceholders["oauthCallbackPath"] = "/callback/staging"
            buildConfigField("String", "API_BASE_URL", "\"https://staging.vakedit.com\"")
            buildConfigField("String", "ENV_NAME", "\"staging\"")
        }
        create("production") {
            dimension = "env"
            resValue("string", "app_name", "VakEdit")
            manifestPlaceholders["oauthCallbackPath"] = "/callback"
            buildConfigField("String", "API_BASE_URL", "\"https://vakedit.com\"")
            buildConfigField("String", "ENV_NAME", "\"production\"")
        }
    }
    sourceSets {
        getByName("development").manifest.srcFile("src/androidDevelopment/AndroidManifest.xml")
        getByName("staging").manifest.srcFile("src/androidStaging/AndroidManifest.xml")
    }
    signingConfigs {
        if (hasReleaseSigning) {
            create("release") {
                storeFile = releaseKeystoreFile
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

compose.desktop {
    application {
        mainClass = "com.vakedit.app.MainKt"
        val currentJavaHome = file(System.getProperty("java.home"))
        if (!file("$currentJavaHome/bin/jpackage").exists() && !file("$currentJavaHome/bin/jpackage.exe").exists()) {
            val envJavaHome = System.getenv("JAVA_HOME")?.let { file(it) }
            val temurinHome = file("/Library/Java/JavaVirtualMachines/temurin-21.jdk/Contents/Home")
            when {
                envJavaHome != null && file("$envJavaHome/bin/jpackage").exists() -> javaHome = envJavaHome.absolutePath
                file("$temurinHome/bin/jpackage").exists() -> javaHome = temurinHome.absolutePath
            }
        }
        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Msi, TargetFormat.Deb)
            packageName = "VakEdit"
            packageVersion = vakeditVersionName
            description = "VakEdit Offline Video Editor"
            vendor = "VakEdit"

            macOS {
                bundleID = "com.vakedit.app"
                dockName = "VakEdit"
                iconFile.set(project.file("src/desktopMain/resources/icons/vakedit.icns"))
            }
            windows {
                menuGroup = "VakEdit"
                shortcut = true
                perUserInstall = true
                iconFile.set(project.file("src/desktopMain/resources/icons/vakedit.ico"))
            }
        }
    }
}
