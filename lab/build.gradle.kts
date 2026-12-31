import com.android.build.gradle.internal.dsl.BaseAppModuleExtension
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
apply(plugin = "com.android.application")
apply(plugin = "org.jetbrains.kotlin.android")
configure<BaseAppModuleExtension> {
    namespace = "caching.lab"
    compileSdk = 36
    defaultConfig { applicationId = "io.github.dropkicktommy.caching.lab"; minSdk = 31; targetSdk = 36; versionCode = 1; versionName = "phase0-1"; testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
    testOptions { unitTests.isIncludeAndroidResources = true }
}
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach { compilerOptions { jvmTarget.set(JvmTarget.JVM_21) } }
configurations.configureEach { exclude(group = "org.robolectric", module = "nativeruntime-dist-compat") } // graphics only, unused here
dependencies {
    "implementation"(project(":core"))
    "implementation"("fr.acinq.secp256k1:secp256k1-kmp-jni-android:0.21.0")
    "testImplementation"("fr.acinq.secp256k1:secp256k1-kmp-jni-jvm:0.21.0")
    "testImplementation"("org.robolectric:robolectric:4.16")
    "testImplementation"("junit:junit:4.13.2")
    "androidTestImplementation"("androidx.test.ext:junit:1.2.1")
    "androidTestImplementation"("androidx.test:runner:1.6.2")
}
tasks.withType<Test>().configureEach { systemProperty("robolectric.dependency.repo.url", "https://repo.maven.apache.org/maven2"); systemProperty("robolectric.dependency.repo.id", "central"); testLogging { showStandardStreams = true; events("passed", "failed"); exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL } }
