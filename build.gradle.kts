// AGP 9.0~9.5는 KSP 버전을 Kotlin(2.2.10)에 맞춰 고정하려 한다. AGP 9 내장 Kotlin을 지원하는
// KSP 2.3.x를 쓰려면 공식 안내대로 buildscript 클래스패스로 올려 준다 (모듈에서는 버전 없이 적용).
buildscript {
    dependencies {
        classpath(libs.ksp.gradle.plugin)
    }
}

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.hilt) apply false
}
