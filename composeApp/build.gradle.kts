import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.kotlinSerialization)
}

kotlin {
    jvm("desktop")
    
    sourceSets {
        val desktopMain by getting

        commonMain.dependencies {
            implementation(compose.runtime)
            implementation(compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.material.icons.extended)
            implementation(compose.ui)
            implementation(compose.components.resources)
            implementation(compose.components.uiToolingPreview)
            implementation(libs.androidx.lifecycle.viewmodel)
            implementation(libs.androidx.lifecycle.runtime.compose)
            implementation(project(":ModCore"))
            implementation(libs.kotlinx.serialization.json)
	        implementation(libs.navigation.compose)
	        implementation(libs.navigation3.ui)
	        implementation(libs.lifecycle.viewmodel.compose)
	        implementation(libs.lifecycle.viewmodel.navigation3)
        }
        val desktopTest by getting
        desktopTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlin.test.junit)
            implementation(libs.junit)
        }
        desktopMain.dependencies {
            implementation(compose.desktop.currentOs)
            implementation(libs.kotlinx.coroutines.swing)
            api(project(":ModCore"))
            api(libs.kotlinx.serialization.json)
	        api(libs.navigation.compose)
	        api(libs.lifecycle.viewmodel.compose)
        }
    }
}


tasks.withType<Test>().configureEach {
    useJUnit()
    // Skia extracts its native library below user.home; keep test runs writable
    // even when the host home directory is read-only.
    systemProperty("user.home", layout.buildDirectory.dir("test-home").get().asFile.absolutePath)
}

compose.desktop {
    application {
        mainClass = "lrk.app.rw.mod.designer.Main"

        buildTypes {
            release {
                // Navigation 3 / kotlinx.serialization rely on generated
                // serializers; keep the release app-image unobfuscated until
                // the required ProGuard keep rules are added.
                proguard {
                    isEnabled.set(false)
                }
            }
        }

        nativeDistributions {
            targetFormats(TargetFormat.Dmg, TargetFormat.Exe)
            packageName = "lrk.app.rw.mod.designer"
            packageVersion = "0.0.1"
            description = "Rusted Warfare mod designer"
            vendor = "SeraphLRK"
            copyright = "Copyright \u00a9 2026 SeraphLRK"
        }
    }
}
