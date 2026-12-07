import org.jetbrains.kotlin.gradle.tasks.Kotlin2JsCompile
import org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask
import org.jetbrains.kotlin.gradle.tasks.KotlinNativeCompile

plugins {
    alias(libs.plugins.kotlinMultiplatform) apply false
    alias(libs.plugins.kotlinJvm) apply false
    alias(libs.plugins.protobuf) apply false
    alias(libs.plugins.androidKotlinMultiplatformLibrary) apply false
    alias(libs.plugins.serialization) apply false
    alias(libs.plugins.vanniktech.mavenPublish) apply false
    alias(libs.plugins.diffplugSpotless)
}

allprojects {
    apply(plugin = "com.diffplug.spotless")

    spotless {
        kotlin {
            target("src/**/*.kt")

            ktlint("1.7.1")
            licenseHeaderFile(
                rootProject.file("spotless/copyright.kt"),
                "@file:|package|import|class|object|sealed|open|interface|abstract ",
            )
        }
    }
}

subprojects {
    afterEvaluate {
        try {
            tasks.named("preBuild") {
                dependsOn("spotlessApply")
            }
        } catch (_: UnknownTaskException) {
            tasks
                .matching {
                    it.name.startsWith("pre") && it.name.endsWith("Build")
                }.configureEach {
                    dependsOn("spotlessApply")
                }
        }
    }
}

tasks.register<Copy>("installGitHook") {
    from("git-hooks/pre-commit")
    from("git-hooks/pre-push")
    into(".git/hooks")
    filePermissions { unix("rwxrwxrwx") }
}

// Kotlin/Native and Kotlin/JS klibs record the path of every source file. Recording it relative to
// this repository instead of the checkout's absolute path keeps a klib rebuilt in any folder
// byte-identical to the released one.
subprojects {
    val klibPathBase = "-Xklib-relative-path-base=${rootDir.absolutePath}"
    tasks.withType<KotlinNativeCompile>().configureEach { compilerOptions.freeCompilerArgs.add(klibPathBase) }
    tasks.withType<Kotlin2JsCompile>().configureEach { compilerOptions.freeCompilerArgs.add(klibPathBase) }
}

// Compiler warnings are errors, on every target and test compilation, and javac's too.
// -PwarningsAsErrors=false turns it off while iterating locally; the pre-push hook forces it on.
val warningsAsErrors =
    providers
        .gradleProperty("warningsAsErrors")
        .map { it.toBoolean() }
        .orElse(true)
subprojects {
    tasks.withType<KotlinCompilationTask<*>>().configureEach {
        compilerOptions.allWarningsAsErrors.set(warningsAsErrors)
    }
    tasks.withType<JavaCompile>().configureEach {
        if (warningsAsErrors.get()) options.compilerArgs.add("-Werror")
    }
}
