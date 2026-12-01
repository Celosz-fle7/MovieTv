plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.nobuzero.stream.core.data"
    compileSdk = 35
    defaultConfig { minSdk = 23 }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    api(project(":core:domain"))
    api(project(":core:api-contract"))
    implementation(project(":core:cache"))
    implementation(project(":core:native-bridge"))
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
}
