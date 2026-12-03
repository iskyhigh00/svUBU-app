plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

if (System.getenv("CAPTURAS") == "1") {
    apply(plugin = "app.cash.paparazzi")
}

android {
    namespace = "com.skyserver.panel"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.skyserver.panel"
        minSdk = 26
        targetSdk = 34

        val version = Regex("\"version\"\\s*:\\s*(\\d+)").find(rootProject.file("../app_version.json").readText())!!.groupValues[1].toInt()
        versionCode = version
        versionName = "1.0.$version"
    }

    val claveFirma = System.getenv("FIRMA_CLAVE")
    val archivoClave = file("skyserver.keystore")
    if (claveFirma != null && archivoClave.exists()) {
        signingConfigs {
            create("skyserver") {
                storeFile = archivoClave
                storePassword = claveFirma
                keyAlias = "skyserver"
                keyPassword = claveFirma
            }
        }
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true

        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfigs.findByName("skyserver")?.let { signingConfig = it }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
    testOptions { unitTests.isIncludeAndroidResources = true }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.03"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")

    testImplementation("org.robolectric:robolectric:4.13")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("com.squareup.okhttp3:mockwebserver:4.12.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.biometric:biometric:1.1.0")
    implementation("androidx.fragment:fragment-ktx:1.8.3")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}

tasks.withType<Test>().configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }

    if (System.getenv("CAPTURAS") == "1") filter { excludeTestsMatching("*TextosCortadosTest") }
}

if (System.getenv("CAPTURAS") == "1") {
    android.sourceSets.getByName("test").java.srcDir("src/testCapturas/java")
}
