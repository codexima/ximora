plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }

android {
    namespace = "id.paimon.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "id.paimon.app"; minSdk = 29; targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt(); versionName = "0.2.$versionCode"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    // A fixed key comes from GitHub secrets, if they exist. Without them the build machine's own debug key is used. No key lives in the repository.
    val keystore = System.getenv("PAIMON_KEYSTORE")
    if (keystore != null) signingConfigs.getByName("debug") { storeFile = file(keystore); storePassword = System.getenv("PAIMON_KEYSTORE_PASSWORD"); keyAlias = System.getenv("PAIMON_KEY_ALIAS"); keyPassword = System.getenv("PAIMON_KEYSTORE_PASSWORD") }
    buildFeatures { compose = true; buildConfig = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets.named("main") { assets.directories += listOf("../../shared/frame", "../../shared/art") }
    packaging { resources.excludes += setOf("META-INF/{AL2.0,LGPL2.1}", "META-INF/versions/9/previous-compilation-data.bin") }
    lint { warningsAsErrors = false; abortOnError = true; disable += setOf("OldTargetApi", "GradleDependency") }
}

dependencies {
    implementation(project(":core"))
    val compose = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(compose); androidTestImplementation(compose)
    implementation("androidx.compose.material3:material3")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
