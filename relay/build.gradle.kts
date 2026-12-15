import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 하루 한 번 공공데이터포털에서 전체 목록을 받아, 앱이 받을 파일(GitHub Pages)로 씁니다.
plugins {
    kotlin("jvm")
    application
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

application {
    mainClass.set("com.delight.benefitalert.relay.MainKt")
}

dependencies {
    implementation(project(":core"))
    implementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}
