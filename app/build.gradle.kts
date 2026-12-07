import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val versionPropsFile = rootProject.file("version.properties")
val versionProps = Properties().apply {
  if (versionPropsFile.exists()) {
    versionPropsFile.inputStream().use { load(it) }
  }
}

val appMajor = versionProps.getProperty("VERSION_MAJOR", "1").toInt()
val appMinor = versionProps.getProperty("VERSION_MINOR", "0").toInt()
val appPatch = versionProps.getProperty("VERSION_PATCH", "1").toInt()
val appVersionCode = versionProps.getProperty("VERSION_CODE", "1").toInt()
val appVersionName = "$appMajor.$appMinor.$appPatch"

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.audio.sondra"
    minSdk = 24
    targetSdk = 36
    versionCode = appVersionCode
    versionName = appVersionName

    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

    buildConfigField("String", "DEVELOPER_NAME", "\"Amir.Inc\"")
    buildConfigField("String", "APP_VERSION_NAME", "\"$appVersionName\"")
    buildConfigField("int", "APP_VERSION_CODE", "$appVersionCode")
  }

  // Do not remove or modify these signingConfigs. They are necessary for building, installing,
  // and updating Android apps in AI Studio.
  signingConfigs {
    create("release") {
      val keystorePath = System.getenv("KEYSTORE_PATH") ?: "${rootDir}/my-upload-key.jks"
      storeFile = file(keystorePath)
      storePassword = System.getenv("STORE_PASSWORD")
      keyAlias = "upload"
      keyPassword = System.getenv("KEY_PASSWORD")
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = false
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      // Do not remove or modify this signingConfig assignment. It is necessary for Android apps in
      // AI Studio.
      signingConfig = signingConfigs.getByName("debugConfig")
    }
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
  testOptions { unitTests { isIncludeAndroidResources = true } }
  dependenciesInfo {
    includeInApk = false
    includeInBundle = true
  }
  packaging {
    resources {
      excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
  }
}

tasks.register("incrementVersion") {
  group = "versioning"
  description = "Increments Sondra patch version by +0.0.1 and versionCode by +1 in version.properties"
  doLast {
    val props = Properties().apply {
      if (versionPropsFile.exists()) {
        versionPropsFile.inputStream().use { load(it) }
      }
    }
    val major = props.getProperty("VERSION_MAJOR", "1").toInt()
    val minor = props.getProperty("VERSION_MINOR", "0").toInt()
    val patch = props.getProperty("VERSION_PATCH", "1").toInt() + 1
    val code = props.getProperty("VERSION_CODE", "1").toInt() + 1
    props.setProperty("VERSION_MAJOR", major.toString())
    props.setProperty("VERSION_MINOR", minor.toString())
    props.setProperty("VERSION_PATCH", patch.toString())
    props.setProperty("VERSION_CODE", code.toString())
    versionPropsFile.writer().use { writer ->
      writer.write("VERSION_MAJOR=$major\n")
      writer.write("VERSION_MINOR=$minor\n")
      writer.write("VERSION_PATCH=$patch\n")
      writer.write("VERSION_CODE=$code\n")
    }
    println("Sondra version bumped to $major.$minor.$patch (code=$code)")
  }
}

tasks.register("exportReleaseArtifacts") {
  group = "publishing"
  description = "Copies signed release APK and AAB with versioned Sondra filenames and removes debug extras"
  doLast {
    val outDir = layout.buildDirectory.dir("release-artifacts").get().asFile
    outDir.mkdirs()
    val apkSrc = layout.buildDirectory.file("outputs/apk/release/app-release.apk").get().asFile
    val aabSrc = layout.buildDirectory.file("outputs/bundle/release/app-release.aab").get().asFile
    if (apkSrc.exists()) {
      apkSrc.copyTo(File(outDir, "Sondra $appVersionName.apk"), overwrite = true)
    }
    if (aabSrc.exists()) {
      aabSrc.copyTo(File(outDir, "Sondra $appVersionName.aab"), overwrite = true)
    }
  }
}

// Configure the Secrets Gradle Plugin to use .env and .env.example files
// to match the convention used in Web projects.
secrets {
  propertiesFileName = ".env"
  defaultPropertiesFileName = ".env.example"
  ignoreList.add("FIREBASE_APPCHECK_DEBUG_TOKEN")
}

googleServices { missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN }

// Unused network/Firebase/Room dependencies are commented out for 100% offline minimal APK footprint.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  // implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  // implementation(libs.androidx.room.ktx)
  // implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  // implementation(libs.converter.moshi)
  // implementation(libs.firebase.ai)
  // implementation(libs.firebase.firestore)
  // implementation(libs.firebase.auth)
  // implementation(libs.androidx.credentials)
  // implementation(libs.androidx.credentials.play.services)
  // implementation(libs.googleid)
  // implementation(libs.firebase.appcheck.recaptcha)
  // implementation(libs.firebase.appcheck.debug)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  // implementation(libs.logging.interceptor)
  // implementation(libs.moshi.kotlin)
  // implementation(libs.okhttp)
  // implementation(libs.play.services.location)
  // implementation(libs.retrofit)

  // Sondra Pro Audio Engine (Media3 + Nextlib FFmpeg All-Format Decoders)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.media3.common)
  implementation(libs.nextlib.media3ext)

  testImplementation(libs.androidx.compose.ui.test.junit4)
  testImplementation(libs.androidx.core)
  testImplementation(libs.androidx.junit)
  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.robolectric)
  androidTestImplementation(platform(libs.androidx.compose.bom))
  androidTestImplementation(libs.androidx.compose.ui.test.junit4)
  androidTestImplementation(libs.androidx.espresso.core)
  androidTestImplementation(libs.androidx.junit)
  androidTestImplementation(libs.androidx.runner)
  debugImplementation(libs.androidx.compose.ui.test.manifest)
  debugImplementation(libs.androidx.compose.ui.tooling)
  // "ksp"(libs.androidx.room.compiler)
  // "ksp"(libs.moshi.kotlin.codegen)
}
