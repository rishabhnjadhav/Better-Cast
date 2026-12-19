import java.util.Properties
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

fun requiredProp(name: String): String {
    val v = providers.gradleProperty(name).orNull
    check(!v.isNullOrBlank() && v != "REPLACE_ME") {
        "Set $name in gradle.properties (it must match the existing Local Cast release for upgrades to work)."
    }
    return v
}

val keystoreFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystoreFile.exists()) keystoreFile.inputStream().use { load(it) }
}

kotlin { compilerOptions { jvmTarget.set(JvmTarget.JVM_17) } }

android {
    namespace = "app.bettercast" // code package only; independent of applicationId
    compileSdk = 35

    defaultConfig {
        applicationId = requiredProp("APPLICATION_ID")
        minSdk = 26
        targetSdk = 35
        versionCode = requiredProp("VERSION_CODE").toInt()
        versionName = requiredProp("VERSION_NAME")
    }

    signingConfigs {
        if (keystoreFile.exists()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystoreFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true }
    testOptions { unitTests.isReturnDefaultValues = true }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
}

// Refuse to produce a release artifact with the placeholder debug versionCode.
gradle.taskGraph.whenReady {
    val releasing = allTasks.any { it.name.startsWith("assembleRelease") || it.name.startsWith("bundleRelease") }
    if (releasing) check(requiredProp("VERSION_CODE").toInt() > 1) {
        "Set VERSION_CODE above your last published release before building a release."
    }
}
