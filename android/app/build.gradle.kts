import java.util.Properties
import java.util.Base64

plugins {
    id("com.android.application")
    // START: FlutterFire Configuration
    id("com.google.gms.google-services")
    id("com.google.firebase.crashlytics")
    // END: FlutterFire Configuration
    id("kotlin-android")
    // The Flutter Gradle Plugin must be applied after the Android and Kotlin Gradle plugins.
    id("dev.flutter.flutter-gradle-plugin")
}

// 업로드 키와 비밀번호는 Git에서 제외된 로컬 파일로만 관리
val keystoreProperties = Properties()
val keystorePropertiesFile = rootProject.file("key.properties")
if (keystorePropertiesFile.exists()) {
    keystorePropertiesFile.inputStream().use { keystoreProperties.load(it) }
}

// 내부 개발 Release도 Dart의 개발 Firebase 선택과 네이티브 프로젝트를 일치
val usesDevelopmentFirebase = providers.gradleProperty("dart-defines").orNull
    ?.split(",")
    ?.map { String(Base64.getDecoder().decode(it), Charsets.UTF_8) }
    ?.contains("ENABLE_CRASHLYTICS_TEST=true") == true

// Dart와 같은 로컬 운영 파일에서 Android 광고 설정만 사용
val productionEnvironment = Properties().apply {
    rootProject.file("../.env.prod").takeIf { it.isFile }?.inputStream()?.use { load(it) }
}
fun androidAdMobValue(key: String) = productionEnvironment.getProperty(key, "")
    .trim().removeSurrounding("\"").removeSurrounding("'")
val productionAdMobAppId = androidAdMobValue("ADMOB_ANDROID_APP_ID")
val testAdMobAppId = "ca-app-pub-3940256099942544~3347511713"

android {
    namespace = "xyz.meochuri.app"
    compileSdk = flutter.compileSdkVersion
    ndkVersion = flutter.ndkVersion

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = if (usesDevelopmentFirebase) "xyz.meochuri.app.dev" else "xyz.meochuri.app"
        // You can update the following values to match your application needs.
        // For more information, see: https://flutter.dev/to/review-gradle-config.
        minSdk = flutter.minSdkVersion
        targetSdk = flutter.targetSdkVersion
        versionCode = flutter.versionCode
        versionName = flutter.versionName
        manifestPlaceholders["admobAppId"] = testAdMobAppId
    }

    signingConfigs {
        create("release") {
            keyAlias = keystoreProperties.getProperty("keyAlias")
            keyPassword = keystoreProperties.getProperty("keyPassword")
            storeFile = keystoreProperties.getProperty("storeFile")?.let { rootProject.file(it) }
            storePassword = keystoreProperties.getProperty("storePassword")
        }
    }

    buildTypes {
        debug {
            if (!usesDevelopmentFirebase) applicationIdSuffix = ".dev"
        }
        release {
            manifestPlaceholders["admobAppId"] =
                if (usesDevelopmentFirebase) testAdMobAppId else productionAdMobAppId
            // 설정 누락 시 서명 검증 실패, 디버그 키로 대체하지 않는 릴리스
            signingConfig = signingConfigs.getByName("release")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

if (usesDevelopmentFirebase) {
    androidComponents.onVariants { variant ->
        val variantName = variant.name.replaceFirstChar { it.uppercaseChar() }
        tasks.named<com.google.gms.googleservices.GoogleServicesTask>(
            "process${variantName}GoogleServices"
        ) {
            googleServicesJsonFiles.set(listOf(file("src/debug/google-services.json")))
        }
    }
}

flutter {
    source = "../.."
}

// 서명 설정 누락 시 AGP가 서명 태스크 자체를 생략하는 경우의 무서명 산출물 방지
gradle.taskGraph.whenReady {
    if (allTasks.any {
            it.project == project &&
                (it.name == "bundleRelease" || it.name == "assembleRelease" ||
                    it.name.startsWith("packageRelease"))
        }) {
        check(keystorePropertiesFile.isFile &&
            listOf("storeFile", "storePassword", "keyAlias", "keyPassword").all {
                !keystoreProperties.getProperty(it).isNullOrBlank()
            }) {
            "Android release requires storeFile, storePassword, keyAlias and keyPassword in android/key.properties."
        }
        check(rootProject.file(keystoreProperties.getProperty("storeFile")).isFile) {
            "Android release upload keystore was not found."
        }
        if (!usesDevelopmentFirebase) {
            val appPublisher = Regex("^ca-app-pub-(\\d{16})~\\d{10}$")
                .matchEntire(productionAdMobAppId)?.groupValues?.get(1)
            val banner = androidAdMobValue("ADMOB_ANDROID_BANNER_ID")
            val interstitial = androidAdMobValue("ADMOB_ANDROID_INTERSTITIAL_ID")
            check(appPublisher != null && appPublisher != "3940256099942544" &&
                banner != interstitial && listOf(banner, interstitial).all {
                    Regex("^ca-app-pub-${appPublisher}/\\d{10}$").matches(it)
                }) {
                "Android release requires matching production ADMOB_ANDROID_APP_ID, ADMOB_ANDROID_BANNER_ID and ADMOB_ANDROID_INTERSTITIAL_ID in .env.prod."
            }
        }
    }
}
