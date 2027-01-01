import java.util.Properties

plugins { id("com.android.application") }

// A signing key is optional: local.properties may name a file with storeFile, storePassword, keyAlias and keyPassword.
fun read(path: Any) = Properties().apply { file(path).takeIf { it.exists() }?.inputStream()?.use { load(it) } }
val mine = read(rootProject.file("local.properties"))
val key = mine.getProperty("signing.file")?.let { read(it) }

// The app comes without channels. A build with -Plocal starts with the list named in local.properties, and uses the debug key.
val local = providers.gradleProperty("local").isPresent
fun starter(name: String) = "\"${if (local) mine.getProperty(name) ?: "" else ""}\""

android {
    namespace = "com.td.tappytv"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.td.tappytv"
        minSdk = 26
        targetSdk = 34
        versionCode = 6
        versionName = "1.5.0"
        buildConfigField("String", "STARTER_URL", starter("starter.url"))
        buildConfigField("String", "STARTER_NAME", starter("starter.name"))
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86_64") }
    }
    buildFeatures { buildConfig = true }
    signingConfigs {
        if (key != null) create("release") {
            storeFile = file(key.getProperty("storeFile"))
            storePassword = key.getProperty("storePassword")
            keyAlias = key.getProperty("keyAlias")
            keyPassword = key.getProperty("keyPassword")
        }
    }
    buildTypes {
        release {
            signingConfig = signingConfigs.getByName(if (key != null && !local) "release" else "debug")
            vcsInfo.include = false      // the app holds no note of the commit it was built from
        }
    }
    sourceSets.getByName("main").assets.srcDir("../licenses")      // the licenses travel with the app
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}

val media3 = "1.9.0"

dependencies {
    implementation("androidx.media3:media3-exoplayer:$media3")
    implementation("androidx.media3:media3-exoplayer-hls:$media3")
    implementation("androidx.media3:media3-exoplayer-dash:$media3")
    implementation("androidx.media3:media3-ui:$media3")
    implementation("org.jellyfin.media3:media3-ffmpeg-decoder:$media3+1")   // MP2 and AC-3 sound, which many TV boxes cannot decode themselves
    implementation("androidx.leanback:leanback:1.0.0")                      // remote-control grid
    implementation("com.github.bumptech.glide:glide:4.16.0")                // channel logos
    testImplementation("junit:junit:4.13.2")
}
