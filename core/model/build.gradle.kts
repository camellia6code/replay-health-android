plugins {
    alias(libs.plugins.android.library)
}

android {
    namespace = "com.hill2play.replayhealth.core.model"
    compileSdk {
        version = release(37)
    }
    defaultConfig {
        minSdk = 29
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {

}
