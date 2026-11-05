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
        // Ajustes para una app pequeña que vive en la bandeja: heap acotado que se devuelve al SO,
        // GC simple (sin las estructuras de G1) y solo el compilador C1 (menos code cache e hilos).
        jvmArgs += listOf(
            "-XX:+UseSerialGC",
            "-Xms16m",
            "-Xmx256m",
            "-XX:MinHeapFreeRatio=10",
            "-XX:MaxHeapFreeRatio=30",
            "-XX:TieredStopAtLevel=1",
            "-XX:ReservedCodeCacheSize=48m",
            "-Xss512k",
            // Skia dibuja en CPU: evita los buffers de Direct3D (~80 MB). Para esta UI no se nota en fluidez.
            "-Dskiko.renderApi=SOFTWARE",
        )
        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            // Sugeridos por :desktopApp:suggestRuntimeModules; jdk.unsupported lo necesita JNA (DPAPI).
            modules("java.instrument", "jdk.unsupported")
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
