import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

// Адрес сервера для релизной сборки задаётся в gradle.properties или
// параметром: ./gradlew assembleRelease -PosnovaApiUrl=https://ваш-домен/
// Отладочная сборка ходит на localhost телефона, который пробрасывается на
// компьютер командой: adb reverse tcp:3000 tcp:3000 (эмулятор или телефон по USB).
val debugApiUrl: String = (findProperty("osnovaDebugApiUrl") as String?) ?: "http://localhost:3000/"
val releaseApiUrl: String = (findProperty("osnovaApiUrl") as String?) ?: "https://osnova-academy.ru/"

// Ключ подписи для RuStore: файл keystore.properties в корне проекта
// (storeFile, storePassword, keyAlias, keyPassword). В git он не попадает.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "ru.osnova.academy"
    compileSdk = 37

    defaultConfig {
        applicationId = "ru.osnova.academy"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "1.0.0"
        // Страница приложения в RuStore — туда ведёт кнопка «Обновить».
        // true только в демо-сборке: адрес сервера вводится на экране входа.
        buildConfigField("boolean", "CONFIGURABLE_SERVER", "false")
        buildConfigField("String", "STORE_URL", "\"https://www.rustore.ru/catalog/app/ru.osnova.academy\"")
    }

    signingConfigs {
        if (keystoreProps.isNotEmpty()) {
            create("release") {
                storeFile = rootProject.file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    // Проверка адреса сервера — только когда реально собирается релиз.
    gradle.taskGraph.whenReady {
        if (allTasks.any { it.name.contains("Release") }) {
            require(releaseApiUrl.startsWith("https://")) { "osnovaApiUrl должен начинаться с https://" }
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "API_URL", "\"$debugApiUrl\"")
            applicationIdSuffix = ".debug"
        }
        release {
            buildConfigField("String", "API_URL", "\"$releaseApiUrl\"")
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        // Как релиз (R8, без отладки), но ходит на локальный сервер — для проверки
        // минифицированной сборки на эмуляторе перед публикацией.
        create("qa") {
            initWith(getByName("release"))
            buildConfigField("String", "API_URL", "\"$debugApiUrl\"")
            applicationIdSuffix = ".qa"
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
        // Демо для защиты курсовой: как релиз, но адрес сервера вводится на экране
        // входа, и разрешён http в локальной сети (сервер на ноутбуке).
        create("demo") {
            initWith(getByName("release"))
            buildConfigField("String", "API_URL", "\"http://192.168.1.10:3000/\"")
            buildConfigField("boolean", "CONFIGURABLE_SERVER", "true")
            applicationIdSuffix = ".demo"
            versionNameSuffix = "-demo"
            matchingFallbacks += "release"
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

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    implementation(libs.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.androidx.work.runtime)
}
