import org.jetbrains.kotlin.gradle.tasks.KotlinCompile
import java.net.URI
import java.security.MessageDigest

plugins {
    id("rikkahub.android.library.compose")
    alias(libs.plugins.kotlin.serialization)
}

val sherpaOnnxVersion = "1.13.4"
val sherpaOnnxSha256 = "03f9c4df965f21c71269365a7951a7f23b5696fddd093fa318c80d65550ab780"

// Provider stored outside task action so config cache only serializes values
val sherpaOnnxAar: Provider<RegularFile> =
    layout.buildDirectory.file("sherpa/sherpa-onnx-$sherpaOnnxVersion.aar")

val downloadSherpaOnnxAar by tasks.registering {
    group = "build setup"
    description = "Downloads the pinned official sherpa-onnx Android AAR"
    val targetProvider = sherpaOnnxAar
    val expectedSha = sherpaOnnxSha256
    val version = sherpaOnnxVersion
    outputs.file(targetProvider)
    doLast {
        val target = targetProvider.get().asFile
        fun sha256(file: File): String {
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().buffered().use { input ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        if (target.exists() && sha256(target) == expectedSha) return@doLast
        target.parentFile.mkdirs()
        val partial = File(target.parentFile, "${target.name}.part")
        partial.delete()
        URI(
            "https://github.com/k2-fsa/sherpa-onnx/releases/download/" +
                "v$version/sherpa-onnx-$version.aar"
        ).toURL().openStream().buffered().use { input ->
            partial.outputStream().buffered().use(input::copyTo)
        }
        check(sha256(partial) == expectedSha) { "Downloaded sherpa-onnx AAR checksum mismatch" }
        check(partial.renameTo(target)) { "Unable to install sherpa-onnx AAR at $target" }
    }
}

android {
    namespace = "me.rerere.speech"
    tasks.withType<KotlinCompile>().configureEach {
        compilerOptions.optIn.add("androidx.compose.material3.ExperimentalMaterial3Api")
        compilerOptions.optIn.add("androidx.compose.material3.ExperimentalMaterial3ExpressiveApi")
        compilerOptions.optIn.add("androidx.compose.animation.ExperimentalAnimationApi")
        compilerOptions.optIn.add("androidx.compose.animation.ExperimentalSharedTransitionApi")
        compilerOptions.optIn.add("androidx.compose.foundation.ExperimentalFoundationApi")
        compilerOptions.optIn.add("androidx.compose.foundation.layout.ExperimentalLayoutApi")
        compilerOptions.optIn.add("kotlin.uuid.ExperimentalUuidApi")
        compilerOptions.optIn.add("kotlin.time.ExperimentalTime")
        compilerOptions.optIn.add("kotlinx.coroutines.ExperimentalCoroutinesApi")
    }
}

tasks.named("preBuild").configure { dependsOn(downloadSherpaOnnxAar) }

dependencies {
    implementation(project(":common"))
    implementation(project(":ai"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.okhttp)
    compileOnly(files(sherpaOnnxAar))
    implementation(libs.commons.compress)
    implementation(libs.androidx.datastore.preferences)
    implementation(platform(libs.koin.bom))
    implementation(libs.koin.android)

    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.core)

    implementation(libs.androidx.media3.exoplayer)
    implementation(libs.androidx.media3.ui)
    implementation(libs.androidx.media3.common)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.material3)

    testImplementation(libs.junit)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
}
