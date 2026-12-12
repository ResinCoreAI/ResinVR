// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    // mc/common, preprocessed for this version and loader (see buildSrc).
    id("resinvr.mc")
    id("net.neoforged.moddev")
}

val mc = "1.21.4"
val lwjgl = providers.gradleProperty("lwjgl_version").get()

base { archivesName = "ResinVR-neoforge-$mc" }

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
}

neoForge {
    // -Presinvr.neoforge.1.21.4=21.3.100 runs this layer on 1.21.3 instead.
    version = providers.gradleProperty("resinvr.neoforge.1.21.4").getOrElse("21.4.161")
    parchment {
        minecraftVersion = mc
        mappingsVersion = "2025.03.23"
    }
    runs {
        create("client") {
            client()
            gameDirectory = file("run")
            providers.gradleProperty("resinvr.args").orNull?.split(" ")?.filter { it.isNotBlank() }?.let { jvmArguments.addAll(it) }
        }
    }
    mods {
        create("resinvr") {
            sourceSet(sourceSets.main.get())
        }
    }
}

dependencies {
    implementation(project(":core"))
    jarJar(project(":core"))
    implementation(project(":runtime-openxr"))
    jarJar(project(":runtime-openxr"))

    implementation("org.lwjgl:lwjgl-openxr:$lwjgl")
    jarJar("org.lwjgl:lwjgl-openxr:$lwjgl")

    // Dev runs: plain (non-mod) libraries must be on NeoForge's legacy classpath to be visible to the game.
    "additionalRuntimeClasspath"(project(":core"))
    "additionalRuntimeClasspath"(project(":runtime-openxr"))
    "additionalRuntimeClasspath"("org.lwjgl:lwjgl-openxr:$lwjgl")
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("META-INF/neoforge.mods.toml") { expand(props) }
}

// Resin Launcher installs only files ending in -quest.jar on a Meta Quest, and never those on a PC.
// The same jar runs on both, so the Quest file is a renamed copy.
val questJar by tasks.registering(Copy::class) {
    from(tasks.jar)
    into(layout.buildDirectory.dir("quest"))
    rename { it.removeSuffix(".jar") + "-quest.jar" }
}
tasks.build { dependsOn(questJar, releaseJar) }

// The release file names every Minecraft version the jar runs on (Resin Launcher matches files by name).
val mcList = "1.21.3-1.21.4"
val releaseJar by tasks.registering(Copy::class) {
    from(tasks.jar)
    into(rootProject.layout.buildDirectory.dir("release"))
    rename { "ResinVR-${project.version}-neoforge-$mcList.jar" }
}
