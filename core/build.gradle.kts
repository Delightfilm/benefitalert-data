import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// 앱과 중계 작업이 함께 쓰는 순수 Kotlin 코드: 지원사업 모델, 맞춤 판정, 저장·중계 파일 형식.
// 안드로이드에 의존하지 않습니다. 앱(BenefitAlert)의 빌드에도 이 폴더가 그대로 들어갑니다.
plugins {
    kotlin("jvm")
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}

dependencies {
    // 안드로이드에는 org.json 이 들어 있으므로 여기서는 컴파일에만 씁니다. 실행할 때 넣는 것은 쓰는 쪽(중계 작업)입니다.
    compileOnly("org.json:json:20240303")
    testImplementation("org.json:json:20240303")
    testImplementation("junit:junit:4.13.2")
}
