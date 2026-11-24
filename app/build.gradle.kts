import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}
fun readAmapKey(path: String): String? {
    val file = rootProject.layout.projectDirectory.file(path)
    val contents = providers.fileContents(file).asText.orNull ?: return null
    val properties = Properties().apply { contents.reader().use { load(it) } }
    return properties.getProperty("AMAP_WEB_SERVICE_KEY")?.trim()
        ?.takeIf { it.matches(Regex("[a-zA-Z0-9]+")) }
}

val privateAmapKey = readAmapKey(gradle.gradleUserHomeDir.resolve("decisionmate.properties").absolutePath)
val amapKey = privateAmapKey ?: readAmapKey("local.properties").orEmpty()

if (privateAmapKey != null) {
    // 调试包会包含 Key，将构建产物也保存在本机的 Gradle 用户目录。
    layout.buildDirectory.set(gradle.gradleUserHomeDir.resolve("decisionmate/android-app"))
}

android {
    namespace = "com.decisionmate.app"
    compileSdk { version = release(37) { minorApiLevel = 0 } }
    defaultConfig {
        applicationId = "com.decisionmate.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 4
        versionName = "0.4.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    buildTypes {
        debug { buildConfigField("String", "AMAP_WEB_SERVICE_KEY", "\"$amapKey\"") }
        release { buildConfigField("String", "AMAP_WEB_SERVICE_KEY", "\"\"") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.02.01"))
    implementation("androidx.core:core-splashscreen:1.2.0")
    implementation("androidx.core:core-ktx:1.10.1")
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
    androidTestImplementation(platform("androidx.compose:compose-bom:2026.02.01"))
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
