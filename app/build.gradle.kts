import com.android.build.gradle.internal.dsl.BaseAppModuleExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
apply(plugin = "com.android.application")
apply(plugin = "org.jetbrains.kotlin.android")
apply(plugin = "org.jetbrains.kotlin.plugin.compose")
apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
configure<BaseAppModuleExtension> {
    namespace = "caching.app"
    compileSdk = 36
    defaultConfig { applicationId = "io.github.dropkicktommy.spotquest"; minSdk = 31; targetSdk = 36; versionCode = 12; versionName = "phase3-6"; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    buildFeatures { compose = true; buildConfig = true }
    sourceSets.getByName("main").res.srcDirs("src/main/res", "../design/icon/res")
    compileOptions { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
}
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach { compilerOptions { jvmTarget.set(JvmTarget.JVM_21) } }
dependencies {
    "implementation"(project(":core"))
    "implementation"("fr.acinq.secp256k1:secp256k1-kmp-jni-android:0.21.0")
    "implementation"(platform("androidx.compose:compose-bom:2025.09.00"))
    "implementation"("androidx.compose.ui:ui")
    "implementation"("androidx.compose.foundation:foundation")
    "implementation"("androidx.compose.material3:material3")
    "implementation"("androidx.activity:activity-compose:1.11.0")
    "androidTestImplementation"(platform("androidx.compose:compose-bom:2025.09.00"))
    "androidTestImplementation"("androidx.compose.ui:ui-test-junit4")
    "androidTestImplementation"("androidx.test.ext:junit:1.2.1")
    "androidTestImplementation"("androidx.test:runner:1.6.2")
    "debugImplementation"("androidx.compose.ui:ui-test-manifest")
}
dependencies { "implementation"("com.google.android.gms:play-services-code-scanner:16.1.0") }
