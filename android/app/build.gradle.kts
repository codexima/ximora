import groovy.json.JsonSlurper

plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }

// Every folder in brands/ with a files/brand.json is one app: its name, its application id, its icon and its drawings.
// A brand called "mine" is built with :app:assembleMineDebug.
val brands = rootDir.resolve("../brands").listFiles()!!.filter { it.resolve("files/brand.json").isFile }.sortedBy { it.name }
@Suppress("UNCHECKED_CAST") fun settingsOf(brand: File) = JsonSlurper().parse(brand.resolve("files/brand.json")) as Map<String, Any>

android {
    namespace = "ximora.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        minSdk = 29; targetSdk = 36
        versionCode = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt(); versionName = "0.2.$versionCode"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    flavorDimensions += "brand"
    productFlavors {
        brands.forEach { brand ->
            val settings = settingsOf(brand); val android = settings["android"] as Map<*, *>
            create(brand.name) { dimension = "brand"; isDefault = brand.name == "ximora"; applicationId = android["applicationId"] as String; resValue("string", "app_name", (settings["name"] as String).replace("'", "\\'")) }
        }
    }
    // A fixed key comes from GitHub secrets, if they exist. Without them the build machine's own debug key is used. No key lives in the repository.
    val keystore = System.getenv("APP_KEYSTORE")
    if (keystore != null) signingConfigs.getByName("debug") { storeFile = file(keystore); storePassword = System.getenv("APP_KEYSTORE_PASSWORD"); keyAlias = System.getenv("APP_KEY_ALIAS"); keyPassword = System.getenv("APP_KEYSTORE_PASSWORD") }
    buildFeatures { compose = true; buildConfig = true; resValues = true }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    sourceSets.named("main") { assets.directories += listOf("../../shared/frame", "../../shared/art", "../../shared/words") }
    brands.forEach { brand ->
        sourceSets.named(brand.name) {
            assets.directories += "$brand/files"
            // A brand without its own launcher icon gets the default one.
            res.directories += if (brand.resolve("android").isDirectory) "$brand/android" else "$rootDir/../brands/ximora/android"
        }
    }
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
