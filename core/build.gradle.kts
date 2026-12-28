plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.oficial.gemini.core"
    compileSdk {
        version = release(36) {
            minorApiLevel = 1
        }
    }

    defaultConfig {
        minSdk = 30
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation(libs.kotlinx.coroutines.android)
    // Solo el estado observable de Idioma: aquí no se dibuja nada.
    implementation(platform(libs.androidx.compose.bom))
    implementation("androidx.compose.runtime:runtime")
    testImplementation(libs.junit)
    testImplementation(libs.json)
}
