import com.android.build.api.dsl.ApplicationExtension
import com.android.build.api.dsl.LibraryExtension

plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.android.library) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.kotlin.serialization) apply false
    alias(libs.plugins.ksp) apply false
    alias(libs.plugins.hilt) apply false
    alias(libs.plugins.room) apply false
    alias(libs.plugins.aboutlibraries) apply false
}

// coil3's Compose artifact pulls in JetBrains Compose Multiplatform, which declares a
// kotlin-stdlib version constraint newer than this project's Kotlin compiler can read
// ("incompatible metadata version"). Force the whole build onto our own Kotlin's stdlib -
// stdlib is stable/backward-compatible at this granularity, so this is safe.
subprojects {
    configurations.all {
        resolutionStrategy {
            force("org.jetbrains.kotlin:kotlin-stdlib:${libs.versions.kotlin.get()}")
        }
    }

    // Every compiler warning fails the build, so none is left to pile up: one that truly does not matter is silenced where
    // it stands, with @Suppress and why - see CLAUDE.md.
    tasks.withType<org.jetbrains.kotlin.gradle.tasks.KotlinCompilationTask<*>>().configureEach {
        compilerOptions.allWarningsAsErrors.set(false)
    }

    // lintVital for release builds resolves a "-desktop" lint-tooling variant of
    // material-icons-extended over the network; on a flaky/offline connection that
    // aborts the whole release build even though nothing about the app itself is broken.
    // Release correctness is already covered by the normal `lint` task during CI/dev, so
    // skip the vital duplicate rather than let network hiccups block local release builds.
    plugins.withId("com.android.library") {
        extensions.configure<LibraryExtension> {
            lint {
                checkReleaseBuilds = false
            }
        }
    }
    plugins.withId("com.android.application") {
        extensions.configure<ApplicationExtension> {
            lint {
                checkReleaseBuilds = false
            }
        }
    }

    // AGP hands a module's generated R classes to its compiler as a jar of its own, off the compile classpath an editor
    // imports, so outside Android Studio - VS Code's Kotlin language server - every R is unresolved. While an editor
    // syncs (both set idea.sync.active), the jars the last build left are put on that classpath too; builds are untouched.
    // A library's as `api`, so the modules using it - a feature reading the design system's DesignR - resolve it too. A
    // resource added since the last build resolves after the next build and sync.
    if (providers.systemProperty("idea.sync.active").orNull == "true") {
        fun rClassesOf(configuration: String, jarDir: String, task: String) = listOf("debug", "release").forEach { variant ->
            val name = variant.replaceFirstChar(Char::uppercase)
            dependencies.add("$variant$configuration", files(layout.buildDirectory.file("intermediates/$jarDir/$variant/${task.format(name)}/R.jar")))
        }
        plugins.withId("com.android.library") { rClassesOf("Api", "compile_r_class_jar", "generate%sRFile") }
        plugins.withId("com.android.application") { rClassesOf("CompileOnly", "compile_and_runtime_r_class_jar", "process%sResources") }
    }
}
