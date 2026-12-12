// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    // mc/common, preprocessed for this version and loader (see buildSrc).
    id("resinvr.mc")
    // ModDevGradle supports NeoForge 20.6 and newer only, so this layer builds with Architectury Loom
    // (loom.platform=neoforge in this folder's gradle.properties), like the Forge layers.
    id("dev.architectury.loom") version "1.13-SNAPSHOT"
}

val mc = "1.20.4"
val lwjgl = "3.3.2" // what Minecraft 1.20.3 and 1.20.4 ship

base { archivesName = "ResinVR-neoforge-$mc" }

java {
    toolchain.languageVersion = JavaLanguageVersion.of(17)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
}

resinvrMc { javaLevel = 17 }

loom {
    runs {
        named("client") {
            ideConfigGenerated(false)
            runDir = "run"
            providers.gradleProperty("resinvr.args").orNull?.split(" ")?.filter { it.isNotBlank() }?.forEach { vmArg(it) }
        }
        named("server") { ideConfigGenerated(false) }
    }
}

repositories {
    maven("https://maven.parchmentmc.org") { name = "ParchmentMC" }
    maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
}

dependencies {
    minecraft("com.mojang:minecraft:$mc")
    mappings(loom.layered {
        officialMojangMappings()
        parchment("org.parchmentmc.data:parchment-$mc:2024.04.14@zip")
    })
    "neoForge"("net.neoforged:neoforge:20.4.237")

    implementation(project(":core"))
    include(project(":core"))
    implementation(project(":runtime-openxr"))
    include(project(":runtime-openxr"))
    implementation("org.lwjgl:lwjgl-openxr:$lwjgl")
    include("org.lwjgl:lwjgl-openxr:$lwjgl")

    // The mixins use MixinExtras (WrapOperation, Local); nested so it is there on every NeoForge 20.4 build.
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.0")
    annotationProcessor("io.github.llamalad7:mixinextras-common:0.5.0")
    implementation("io.github.llamalad7:mixinextras-neoforge:0.5.0")
    include("io.github.llamalad7:mixinextras-neoforge:0.5.0")

    // Dev runs: plain (non-mod) libraries must be on the game's classpath to be visible to the mod.
    "forgeRuntimeLibrary"(project(":core"))
    "forgeRuntimeLibrary"(project(":runtime-openxr"))
    "forgeRuntimeLibrary"("org.lwjgl:lwjgl-openxr:$lwjgl")
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("META-INF/mods.toml") { expand(props) }
}

configurations.all {
    exclude(group = "net.fabricmc", module = "fabric-log4j-util")
}

// Resin Launcher installs only files ending in -quest.jar on a Meta Quest, and never those on a PC.
// The same jar runs on both, so the Quest file is a renamed copy.
val questJar by tasks.registering(Copy::class) {
    from(tasks.remapJar)
    into(layout.buildDirectory.dir("quest"))
    rename { it.removeSuffix(".jar") + "-quest.jar" }
}

// The release file names every Minecraft version the jar runs on (Resin Launcher matches files by name).
val mcList = "1.20.4"
val releaseJar by tasks.registering(Copy::class) {
    from(tasks.remapJar)
    into(rootProject.layout.buildDirectory.dir("release"))
    rename { "ResinVR-${project.version}-neoforge-$mcList.jar" }
}
tasks.build { dependsOn(questJar, releaseJar) }
