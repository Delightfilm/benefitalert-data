// 중계 작업만 따로 빌드할 때 쓰는 설정입니다(GitHub Actions).
// core 모듈은 앱(BenefitAlert)의 빌드에도 함께 들어갑니다. 앱 쪽 settings.gradle.kts 를 보세요.
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "benefitalert-data"
include(":core", ":relay")
