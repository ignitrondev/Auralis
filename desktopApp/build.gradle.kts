import org.gradle.internal.os.OperatingSystem
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose.multiplatform)
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

val javafxPlatform = when {
    OperatingSystem.current().isWindows -> "win"
    OperatingSystem.current().isMacOsX -> "mac"
    else -> "linux"
}

dependencies {
    implementation(projects.domain)
    implementation(projects.provider.youtube)
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(compose.materialIconsExtended)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.coil.compose)
    implementation(libs.coil.network.ktor3)
    implementation(libs.ktor.client.java)
    implementation("org.openjfx:javafx-media:${libs.versions.javafx.get()}:$javafxPlatform")
    implementation("org.openjfx:javafx-graphics:${libs.versions.javafx.get()}:$javafxPlatform")
    implementation("org.openjfx:javafx-base:${libs.versions.javafx.get()}:$javafxPlatform")
}

compose.desktop {
    application {
        mainClass = "com.ignitrondev.auralis.desktop.MainKt"
        nativeDistributions {
            packageName = "Orbiters"
            packageVersion = providers.gradleProperty("auralisDesktopVersion").getOrElse("4.0.6")
            modules(
                "java.desktop",
                "java.logging",
                "java.naming",
                "java.net.http",
                "java.xml",
                "jdk.crypto.ec",
                "jdk.httpserver",
                "jdk.unsupported",
            )
            targetFormats(org.jetbrains.compose.desktop.application.dsl.TargetFormat.Msi)
            windows {
                iconFile.set(project.file("src/main/resources/orbiters.ico"))
                menuGroup = "Orbiters"
                upgradeUuid = "c87975fc-519a-4f7a-b93f-19d8a535cf53"
            }
        }
    }
}
