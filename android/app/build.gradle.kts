import groovy.json.JsonSlurper

plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }

// Every folder in brands/ with a files/brand.json is one app: its name, its application id, its icon and its drawings.
// A brand called "mine" is built with :app:assembleMineDebug.
val brands = rootDir.resolve("../brands").listFiles()!!.filter { it.resolve("files/brand.json").isFile }.sortedBy { it.name }
@Suppress("UNCHECKED_CAST") fun settingsOf(brand: File) = JsonSlurper().parse(brand.resolve("files/brand.json")) as Map<String, Any>

// The version number is the number of commits without merge commits: the same commit gets the same number here and on GitHub,
// it rises with every ordinary commit on a branch, and main and dev with the same ordinary commits give the same number.
// Without git or the full history the build stops: a number that is too low is refused by the phone.
fun git(vararg arguments: String): String {
    val (code, output, error) = try {
        val run = providers.exec { workingDir = rootDir; commandLine("git", *arguments); isIgnoreExitValue = true }
        Triple(run.result.get().exitValue, run.standardOutput.asText.get().trim(), run.standardError.asText.get().trim())
    } catch (e: Exception) {
        throw GradleException("The version number needs git, and git did not start.", e)
    }
    if (code != 0) throw GradleException("The version number needs git, and \"git ${arguments.joinToString(" ")}\" failed: $error")
    return output
}
if (git("rev-parse", "--is-shallow-repository") != "false") throw GradleException("This is a shallow clone, so the number of commits, and with it the version number, would be too low. Fetch the full history first: git fetch --unshallow")
val commits = git("rev-list", "--count", "--no-merges", "HEAD").toInt()

android {
    namespace = "ximora.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        minSdk = 29; targetSdk = 36
        versionCode = commits; versionName = "0.2.$commits"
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
