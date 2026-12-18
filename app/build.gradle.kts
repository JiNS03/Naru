import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
}

// 프록시 주소와 앱 토큰은 저장소에 올리지 않는 local.properties 에서 읽는다.
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.daejeontransit.app"
    // Compose 1.13(BOM 2026.12)이 API 37.1 이상으로 컴파일하기를 요구한다. 실행 동작은 targetSdk 가 정한다.
    compileSdk {
        version = release(37) { minorApiLevel = 1 }
    }

    defaultConfig {
        // 플레이스토어 앱 ID. 한 번 올리면 바꿀 수 없다 (코드 패키지 namespace 는 그대로 둔다).
        applicationId = "com.naru.transit"
        minSdk = 26
        // Google Play: 2026-08-31 부터 새 앱·업데이트는 Android 16(API 36) 이상을 대상으로 해야 한다.
        targetSdk = 36
        versionCode = 22
        versionName = "1.0.12"

        val proxyUrl = localProps.getProperty("proxy.baseUrl", "https://example.invalid/").let { if (it.endsWith("/")) it else "$it/" }
        require(proxyUrl.startsWith("https://")) { "proxy.baseUrl 은 https:// 로 시작해야 해요" }
        buildConfigField("String", "PROXY_BASE_URL", "\"$proxyUrl\"")
        buildConfigField("String", "PROXY_APP_TOKEN", "\"${localProps.getProperty("proxy.appToken", "")}\"")
        // 카카오맵 네이티브 앱 키. 패키지명과 서명 키 해시로 제한되는 공개용 키지만 저장소에는 넣지 않는다. 비어 있으면 지도 없이 목록만 보여 준다.
        val kakaoKey = localProps.getProperty("kakao.nativeAppKey", "").trim()
        require(kakaoKey.matches(Regex("^[0-9a-fA-F]{0,64}$"))) { "kakao.nativeAppKey 형식이 이상해요" }
        buildConfigField("String", "KAKAO_NATIVE_APP_KEY", "\"$kakaoKey\"")
    }

    // 플레이스토어 업로드 키. 키 파일과 비밀번호는 저장소 밖(local.properties)에서만 읽는다.
    // 없으면 서명하지 않은 릴리스가 만들어진다 (tools/make_upload_key.ps1 로 만든다).
    val releaseStore = localProps.getProperty("release.storeFile", "").trim()
    if (releaseStore.isNotEmpty()) {
        signingConfigs {
            create("upload") {
                storeFile = file(releaseStore)
                storePassword = localProps.getProperty("release.storePassword", "")
                keyAlias = localProps.getProperty("release.keyAlias", "upload")
                keyPassword = localProps.getProperty("release.keyPassword", "")
            }
        }
    }

    buildTypes {
        release {
            if (releaseStore.isNotEmpty()) signingConfig = signingConfigs.getByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kakao.map)
    debugImplementation(libs.androidx.compose.ui.tooling)
    testImplementation(libs.junit)
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}
