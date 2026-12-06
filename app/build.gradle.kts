import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
    id("com.google.dagger.hilt.android")
    id("kotlin-parcelize")
}

/** Short hash of the current commit, with "+zmiany" when the working tree has uncommitted changes. */
fun gitCommit(): String = runCatching {
    fun git(vararg args: String) = providers.exec { commandLine("git", *args) }.standardOutput.asText.get().trim()
    val hash = git("rev-parse", "--short", "HEAD")
    if (git("status", "--porcelain", "--untracked-files=no").isEmpty()) hash else "$hash+zmiany"
}.getOrDefault("?")

/** When this build was made, e.g. "13.11.2026 21:50". */
fun buildTime(): String = LocalDateTime.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm"))

android {
    namespace = "com.wizytowki"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.wizytowki"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables.useSupportLibrary = true

        // Shown on the home screen, so the owner can tell which build is installed on the phone.
        buildConfigField("String", "GIT_COMMIT", "\"${gitCommit()}\"")
        buildConfigField("String", "BUILD_TIME", "\"${buildTime()}\"")
    }

    // Release signing (#145): the owner's upload key. The path and passwords are read only from
    // ~/.gradle/gradle.properties (never from this repository), see SETUP.md. Without them the
    // release build is unsigned – CI and debug builds need no key.
    val keyFile = providers.gradleProperty("WIZYTOWKI_UPLOAD_STORE_FILE").orNull
    val signingProperties = listOf("WIZYTOWKI_UPLOAD_STORE_PASSWORD", "WIZYTOWKI_UPLOAD_KEY_ALIAS", "WIZYTOWKI_UPLOAD_KEY_PASSWORD")
        .associateWith { providers.gradleProperty(it).orNull }
    if (keyFile != null) {
        val missing = signingProperties.filterValues { it.isNullOrEmpty() }.keys
        require(missing.isEmpty()) { "Podpis wydania: brak w ~/.gradle/gradle.properties: ${missing.joinToString()}" }
        require(file(keyFile).isFile) { "Podpis wydania: nie ma pliku klucza $keyFile" }
        signingConfigs.create("upload") {
            storeFile = file(keyFile)
            storePassword = signingProperties.getValue("WIZYTOWKI_UPLOAD_STORE_PASSWORD")
            keyAlias = signingProperties.getValue("WIZYTOWKI_UPLOAD_KEY_ALIAS")
            keyPassword = signingProperties.getValue("WIZYTOWKI_UPLOAD_KEY_PASSWORD")
        }
    }

    // `-Pwizytowki.testBuildType=release` runs the instrumented tests against the R8 build (#145).
    testBuildType = providers.gradleProperty("wizytowki.testBuildType").getOrElse("debug")
    val testsOnRelease = testBuildType == "release"

    buildTypes {
        release {
            // R8: smaller app, obfuscated code; the mapping file goes into the AAB for Play crash reports.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            testProguardFiles("proguard-test-rules.pro")
            if (testsOnRelease) proguardFile("proguard-release-tests.pro")
            signingConfig = signingConfigs.findByName("upload")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.14"
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    sourceSets {
        // Accuracy scoring (#19) is shared by JVM tests and the on-device OCR accuracy test.
        getByName("test").java.srcDir("src/sharedTest/java")
        getByName("androidTest").java.srcDir("src/sharedTest/java")
        // Saved Room schemas (exportSchema = true) for migration tests on real schemas.
        getByName("androidTest").assets.srcDir("$projectDir/schemas")
    }
}

// Room writes each database version's schema to app/schemas (kept in git).
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

/**
 * Copies the OCR accuracy sets (#19) into the test APK assets: test-data/{cards,expected} and the
 * git-ignored test-data/private/{cards,expected} with real cards. test-data/samples/ is left out.
 */
abstract class CopyTestDataAssets : DefaultTask() {
    @get:Internal
    abstract val root: DirectoryProperty

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    val sources: FileTree
        get() = root.asFileTree.matching { include(SETS.map { "$it/**" }) }

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @TaskAction
    fun copy() {
        val out = output.get().asFile
        out.deleteRecursively()
        val base = root.get().asFile
        SETS.map { File(base, it) }.filter { it.isDirectory }
            .forEach { it.copyRecursively(File(out, "test-data/" + it.relativeTo(base).invariantSeparatorsPath), overwrite = true) }
    }

    private companion object {
        val SETS = listOf("cards", "expected", "private/cards", "private/expected")
    }
}

val copyTestDataAssets = tasks.register<CopyTestDataAssets>("copyTestDataAssets") {
    root.set(rootProject.layout.projectDirectory.dir("test-data"))
}

// Test APK only – the app itself never contains test cards.
androidComponents {
    onVariants { variant ->
        variant.androidTest?.sources?.assets?.addGeneratedSourceDirectory(copyTestDataAssets, CopyTestDataAssets::output)
    }
}

dependencies {
    // AndroidX Core
    implementation("androidx.core:core-ktx:1.12.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.7.0")

    // Jetpack Compose
    implementation("androidx.activity:activity-compose:1.8.1")
    implementation(platform("androidx.compose:compose-bom:2024.02.02"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3:1.2.1")
    implementation("androidx.compose.material:material-icons-extended:1.6.4")

    // Navigation
    implementation("androidx.navigation:navigation-compose:2.7.7")

    // Hilt
    implementation("com.google.dagger:hilt-android:2.51.1")
    ksp("com.google.dagger:hilt-compiler:2.51.1")
    implementation("androidx.hilt:hilt-navigation-compose:1.1.0")

    // Room Database
    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    // SQLCipher for encryption
    // SQLCipher (#147): the successor of android-database-sqlcipher, with 16 KB aligned native
    // libraries (Google Play, targetSdk 35+); the same SQLCipher 4 database format. 4.12.0 is the
    // newest that needs no Kotlin 2.2 (later ones bring kotlin-stdlib 2.2, too new for Kotlin 1.9).
    implementation("net.zetetic:sqlcipher-android:4.12.0@aar")
    implementation("androidx.sqlite:sqlite:2.4.0")

    // Coroutines & Flow
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")

    // Skaner: ML Kit Document Scanner przez Google Play services (decyzja w PR #82, wyjątek w AGENTS.md).
    implementation("com.google.android.gms:play-services-mlkit-document-scanner:16.0.0")

    // OCR: ML Kit Text Recognition v2 (alfabet łaciński) z modelem wbudowanym w APK – działa offline
    // od pierwszego uruchomienia, bez pobierania modułu (WF-10, WNF-01).
    implementation("com.google.mlkit:text-recognition:16.0.1")
    // Język fragmentów: ML Kit Language Identification, model wbudowany w APK (WF-11, offline).
    implementation("com.google.mlkit:language-id:17.0.6")
    // SpeechRecognizer jest częścią frameworka Androida (android.speech) – nie wymaga zależności.

    // Kod QR "Mojej wizytówki" (#151): ZXing core, czysta Java, generuje kod offline – bez sieci i uprawnień.
    implementation("com.google.zxing:core:3.5.4")

    // Testing
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.7.3")
    testImplementation("androidx.arch.core:core-testing:2.2.0")
    testImplementation("io.mockk:mockk:1.13.10")

    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation("androidx.room:room-testing:2.6.1")
    androidTestImplementation(platform("androidx.compose:compose-bom:2024.02.02"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    // Compose UI tests on the R8 build need the test activity in the tested APK. Only for those runs:
    // the real release never declares it.
    if (android.testBuildType == "release") releaseImplementation("androidx.compose.ui:ui-test-manifest")
}
