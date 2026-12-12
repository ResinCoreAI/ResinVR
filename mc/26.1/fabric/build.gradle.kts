// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    // mc/common, preprocessed for this version and loader (see buildSrc).
    id("resinvr.mc")
    // Minecraft 26.x ships unobfuscated: no mappings, no remapping.
    id("net.fabricmc.fabric-loom") version "1.19.7"
}

val mc = "26.1.2"
val lwjgl = "3.4.1" // the LWJGL this Minecraft ships

base { archivesName = "ResinVR-fabric-26.1" } // covers 26.1 - 26.1.2

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
}

resinvrMc { javaLevel = 25 }

loom {
    runs {
        named("client") {
            ideConfigGenerated(false)
            runDir = "run"
            // Pass -Presinvr.args="-Dresinvr.preview=true ..." to try things without editing this file.
            providers.gradleProperty("resinvr.args").orNull?.split(" ")?.filter { it.isNotBlank() }?.forEach { vmArg(it) }
        }
        named("server") {
            ideConfigGenerated(false)
            runDir = "run-server"
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$mc")
    implementation("net.fabricmc:fabric-loader:0.20.1")

    implementation(project(":core"))
    include(project(":core"))
    implementation(project(":runtime-openxr"))
    include(project(":runtime-openxr"))

    // OpenXR binding, matching the LWJGL version Minecraft ships. The loader natives ship in runtime-openxr.
    implementation("org.lwjgl:lwjgl-openxr:$lwjgl")
    include("org.lwjgl:lwjgl-openxr:$lwjgl")
}

tasks.processResources {
    val props = mapOf("version" to project.version, "mc" to mc)
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
}

// Resin Launcher installs only files ending in -quest.jar on a Meta Quest, and never those on a PC.
// The same jar runs on both, so the Quest file is a renamed copy.
val questJar = tasks.register<Copy>("questJar") {
    from(tasks.jar)
    into(layout.buildDirectory.dir("quest"))
    rename { it.removeSuffix(".jar") + "-quest.jar" }
}
tasks.build { dependsOn(questJar, releaseJar) }

// The release file names every Minecraft version the jar runs on (Resin Launcher matches files by name).
val mcList = "26.1"
val releaseJar by tasks.registering(Copy::class) {
    from(tasks.jar)
    into(rootProject.layout.buildDirectory.dir("release"))
    rename { "ResinVR-${project.version}-fabric-$mcList.jar" }
}
