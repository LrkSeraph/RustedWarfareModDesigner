import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlinMultiplatform)
}

group = "lrk.lib"
version = "internal"

kotlin {
    jvm {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_21)
        }
    }

    jvmToolchain(21)

    sourceSets {
        commonMain.dependencies {
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmTest.dependencies {
            implementation(kotlin("test-junit5"))
            runtimeOnly(libs.junit.jupiter.engine)
            runtimeOnly(libs.junit.platform.launcher)
        }
    }
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}

/**
 * Prints the renderable content of one unit file or a directory tree.
 *
 *   ./gradlew :ModCore:unitVisualReport -Punit=units/tanks/tank.ini
 *   ./gradlew :ModCore:unitVisualReport -Punit=units -Pjson=true
 */
tasks.register<JavaExec>("unitVisualReport") {
    group = "verification"
    description = "Report body, turrets, movement, attack and effects of unit files."
    val mainCompilation = kotlin.jvm().compilations.getByName("main")
    classpath = mainCompilation.output.allOutputs + mainCompilation.runtimeDependencyFiles
    mainClass.set("lrk.lib.mod_core.preview.UnitRenderReportMain")
    workingDir = rootProject.projectDir
    doFirst {
        val unit = project.findProperty("unit")?.toString()
            ?: throw GradleException("Pass -Punit=<file-or-directory>")
        args = listOf(unit) + if (project.findProperty("json")?.toString() == "true") listOf("--json") else emptyList()
    }
}
