import org.jetbrains.kotlin.gradle.dsl.JvmTarget
apply(plugin = "org.jetbrains.kotlin.jvm")
apply(plugin = "org.jetbrains.kotlin.plugin.serialization")
configure<JavaPluginExtension> { sourceCompatibility = JavaVersion.VERSION_21; targetCompatibility = JavaVersion.VERSION_21 }
tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompile>().configureEach { compilerOptions { jvmTarget.set(JvmTarget.JVM_21) } }
dependencies {
    "api"("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    "api"("com.squareup.okhttp3:okhttp:4.12.0")
    "api"("fr.acinq.secp256k1:secp256k1-kmp:0.21.0")
    "testImplementation"("fr.acinq.secp256k1:secp256k1-kmp-jni-jvm:0.21.0")
    "testImplementation"("com.squareup.okhttp3:mockwebserver:4.12.0")
    "testImplementation"("junit:junit:4.13.2")
}
tasks.withType<Test>().configureEach { testLogging { showStandardStreams = true; events("passed", "failed") } }
