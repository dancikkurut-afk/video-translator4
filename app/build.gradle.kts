plugins {
    id("com.android.application")
}

android {
    namespace = "com.videotranslator.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.videotranslator.app"
        minSdk = 23
        targetSdk = 35
        versionCode = 1
        versionName = "4.0"
    }
}

dependencies {
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}
