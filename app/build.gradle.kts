plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

val generatedLauncherRes = layout.buildDirectory.dir("generated/res/launcherIcon")

val generateLauncherIcon by tasks.registering {
    val encodedIcon = layout.projectDirectory.file("src/main/icon/ic_launcher.jpg.b64")
    inputs.file(encodedIcon)
    outputs.dir(generatedLauncherRes)
    doLast {
        val imageBytes = java.util.Base64.getDecoder().decode(encodedIcon.asFile.readText().trim())
        val resRoot = generatedLauncherRes.get().asFile
        val mipmapDir = resRoot.resolve("mipmap-nodpi").apply { mkdirs() }
        val foregroundDir = resRoot.resolve("drawable-nodpi").apply { mkdirs() }
        val xmlDir = resRoot.resolve("mipmap-anydpi-v26").apply { mkdirs() }
        val valuesDir = resRoot.resolve("values").apply { mkdirs() }

        mipmapDir.resolve("ic_launcher.jpg").writeBytes(imageBytes)
        foregroundDir.resolve("ic_launcher_foreground.jpg").writeBytes(imageBytes)
        xmlDir.resolve("ic_launcher.xml").writeText("""
            <adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
                <background android:drawable="@color/launcher_icon_background" />
                <foreground android:drawable="@drawable/ic_launcher_foreground" />
            </adaptive-icon>
        """.trimIndent())
        valuesDir.resolve("launcher_icon_colors.xml").writeText("""
            <resources>
                <color name="launcher_icon_background">#F4F6F8</color>
            </resources>
        """.trimIndent())
    }
}

android {
    sourceSets.getByName("main").res.srcDir(generatedLauncherRes)

    namespace = "com.whiteruby.midiqwerty"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.whiteruby.midiqwerty"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "0.1.0"
    }

    buildFeatures {
        compose = true
        aidl = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.03.00"))
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")

    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")

    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")

    debugImplementation("androidx.compose.ui:ui-tooling")
}

// Launcher resources are generated from the checked-in photo, without triggering Actions on push.
tasks.configureEach {
    if (name == "preBuild") dependsOn(generateLauncherIcon)
}
