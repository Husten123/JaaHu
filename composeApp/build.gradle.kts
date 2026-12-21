import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("org.jetbrains.kotlin.multiplatform")
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
    id("org.jetbrains.compose")
}

val appVersion = "0.4.0"
// Baunummer von GitHub (JAAHU_BUILD). Lokale Builds aus Android Studio bekommen eine kleine
// versionCode, damit jede GitHub-Version als Update erkannt wird.
val ciBuild: Int? = System.getenv("JAAHU_BUILD")?.toIntOrNull()
val mailDeps = listOf(
    "org.eclipse.angus:angus-mail:2.0.3",
    "org.eclipse.angus:angus-activation:2.0.2",
)

kotlin {
    androidTarget {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm("desktop") {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        val desktopMain by getting

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(compose.material3)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.materialIconsExtended)
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.10.2")
            implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.8.1")
        }

        // Gemeinsamer JVM-Code (Mail + Speicher) wird für Android und PC je einmal mitkompiliert.
        getByName("androidMain").kotlin.srcDir("src/jvmShared/kotlin")
        desktopMain.kotlin.srcDir("src/jvmShared/kotlin")

        androidMain.dependencies {
            implementation("androidx.activity:activity-compose:1.10.1")
            implementation("androidx.core:core:1.15.0")
            implementation("androidx.work:work-runtime-ktx:2.10.0")
            implementation("androidx.webkit:webkit:1.12.1")
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
            mailDeps.forEach { implementation(it) }
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            // JavaFX-WebView zur Anzeige von HTML-Mails (Linux)
            listOf("base", "graphics", "controls", "media", "web", "swing").forEach { module ->
                implementation("org.openjfx:javafx-$module:21.0.5:linux") { isTransitive = false }
            }
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.10.2")
            mailDeps.forEach { implementation(it) }
        }
    }
}

compose.resources {
    publicResClass = false
    packageOfResClass = "de.jaahu.mail.res"
}

android {
    namespace = "de.jaahu.mail"
    compileSdk = 35

    defaultConfig {
        applicationId = "de.jaahu.mail"
        minSdk = 26
        targetSdk = 35
        versionCode = if (ciBuild != null) 1000 + ciBuild else 3
        versionName = if (ciBuild != null) "$appVersion (Bau $ciBuild)" else appVersion
    }

    // Fester eigener Schlüssel, damit sich die App immer aktualisieren lässt.
    signingConfigs {
        create("jaahu") {
            // Bei GitHub kommt der Schlüssel geheim aus den Secrets (siehe Workflow).
            val secretFile = System.getenv("JAAHU_SIGNING_FILE")?.takeIf { it.isNotBlank() }
            if (secretFile != null) {
                storeFile = file(secretFile)
                storePassword = System.getenv("JAAHU_SIGNING_PASSWORD")
                keyPassword = System.getenv("JAAHU_SIGNING_PASSWORD")
            } else {
                storeFile = rootProject.file("keystore/jaahu.jks")
                storePassword = "jaahu-key-2026"
                keyPassword = "jaahu-key-2026"
            }
            keyAlias = "jaahu"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("jaahu")
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("jaahu")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE.md",
                "META-INF/NOTICE.md",
                "META-INF/LICENSE.txt",
                "META-INF/NOTICE.txt",
                "META-INF/{AL2.0,LGPL2.1}",
            )
        }
    }
}

compose.desktop {
    application {
        mainClass = "de.jaahu.mail.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Deb, TargetFormat.Rpm, TargetFormat.AppImage)
            packageName = "JaaHu"
            packageVersion = appVersion
            description = "JaaHu – E-Mail für Gmail und Infomaniak"
            vendor = "JaaHu"
            includeAllModules = true
            linux {
                iconFile.set(project.file("icons/jaahu.png"))
                appCategory = "Network"
            }
        }
    }
}
