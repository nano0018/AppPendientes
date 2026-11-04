import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose.multiplatform)
}

dependencies {
    implementation(project(":shared"))
    implementation(compose.desktop.currentOs)
    implementation(compose.material3)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.jna.platform)
}

compose.desktop {
    application {
        mainClass = "com.dacif.pendientes.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "Pendientes"
            packageVersion = "1.0.0"
            description = "Pendientes y recordatorios de trabajo"
            windows {
                menu = true
                shortcut = true
                perUserInstall = true
                upgradeUuid = "7d1f5b8e-3c2a-4f6e-9b0d-5a8c1e2f4b67"
            }
        }
    }
}
