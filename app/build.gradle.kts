import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.io.StringReader
import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.TaskAction

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.secrets)
  alias(libs.plugins.google.services)
}

val versionPropsFile = rootProject.layout.projectDirectory.file("version.properties")
val versionPropsText = providers.fileContents(versionPropsFile).asText.orElse("")
val versionProps = Properties().apply {
  val text = versionPropsText.get()
  if (text.isNotEmpty()) {
    load(StringReader(text))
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

abstract class IncrementVersionTask : DefaultTask() {
  @get:Internal
  abstract val versionFile: RegularFileProperty

  @TaskAction
  fun increment() {
    val file = versionFile.get().asFile
    val props = Properties().apply {
      if (file.exists()) {
        file.inputStream().use { load(it) }
      }
    }
    val major = props.getProperty("VERSION_MAJOR", "1").toInt()
    val minor = props.getProperty("VERSION_MINOR", "0").toInt()
    val patch = props.getProperty("VERSION_PATCH", "1").toInt() + 1
    val code = props.getProperty("VERSION_CODE", "1").toInt() + 1
    file.writer().use { writer ->
      writer.write("VERSION_MAJOR=$major\n")
      writer.write("VERSION_MINOR=$minor\n")
      writer.write("VERSION_PATCH=$patch\n")
      writer.write("VERSION_CODE=$code\n")
    }
    println("Sondra version bumped to $major.$minor.$patch (code=$code)")
  }
}

abstract class ExportReleaseArtifactsTask : DefaultTask() {
  @get:Input
  abstract val versionName: Property<String>

  @get:Internal
  abstract val buildDirProp: DirectoryProperty

  @TaskAction
  fun exportArtifacts() {
    val buildDir = buildDirProp.get().asFile
    val outDir = buildDir.resolve("release-artifacts")
    outDir.mkdirs()
    val ver = versionName.get()
    val apkSrc = buildDir.resolve("outputs/apk/release/app-release.apk")
    val aabSrc = buildDir.resolve("outputs/bundle/release/app-release.aab")
    if (apkSrc.exists()) {
      apkSrc.copyTo(outDir.resolve("Sondra $ver.apk"), overwrite = true)
    }
    if (aabSrc.exists()) {
      aabSrc.copyTo(outDir.resolve("Sondra $ver.aab"), overwrite = true)
    }
  }
}

tasks.register<IncrementVersionTask>("incrementVersion") {
  group = "versioning"
  description = "Increments Sondra patch version by +0.0.1 and versionCode by +1 in version.properties"
  versionFile.set(versionPropsFile)
}

tasks.register<ExportReleaseArtifactsTask>("exportReleaseArtifacts") {
  group = "publishing"
  description = "Copies signed release APK and AAB with versioned Sondra filenames and removes debug extras"
  versionName.set(appVersionName)
  buildDirProp.set(layout.buildDirectory)
  mustRunAfter("assembleRelease", "bundleRelease")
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
