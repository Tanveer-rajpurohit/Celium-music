import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlinJvm)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
}

kotlin {
    jvmToolchain(libs.versions.jvmToolchain.get().toInt())
}

dependencies {
    implementation(projects.shared)
    implementation(compose.desktop.currentOs)
    implementation(libs.kotlinx.coroutines.swing)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.vlcj)
    implementation(libs.ktor.server.cio)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.kotlin.test)
}

// Pass -Pcelium.debugNetwork=true or -Pcelium.dataDir=/path to ./gradlew :apps:desktop:run.
tasks.withType<JavaExec>().configureEach {
    systemProperty("celium.version", providers.gradleProperty("VERSION").get())
    listOf("celium.debugNetwork", "celium.dataDir").forEach { key ->
        providers.gradleProperty(key).orNull?.let { systemProperty(key, it) }
    }
}

compose.desktop {
    application {
        mainClass = "app.celium.music.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "Sona"
            packageVersion = providers.gradleProperty("VERSION").get()
            vendor = "Celium"
            windows { iconFile.set(project.file("icons/sona.ico")); menuGroup = "Sona"; shortcut = true }
            linux { iconFile.set(project.file("icons/sona.png")) }
        }
    }
}
