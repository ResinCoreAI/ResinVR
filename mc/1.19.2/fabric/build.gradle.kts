// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    // mc/common, preprocessed for this version and loader (see buildSrc).
    id("resinvr.mc")
    id("net.fabricmc.fabric-loom-remap") version "1.19.7"
}

val mc = "1.19.2"
// -Presinvr.mc.1.19.2=<version> builds and runs this layer against another Minecraft version.
val game = providers.gradleProperty("resinvr.mc.1.19.2").getOrElse(mc)
val lwjgl = "3.3.1" // what Minecraft 1.19 to 1.20.1 ship; the oldest LWJGL with an OpenXR binding

base { archivesName = "ResinVR-fabric-$mc" }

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
            // Pass -Presinvr.args="-Dresinvr.preview=true ..." to try things without editing this file.
            providers.gradleProperty("resinvr.args").orNull?.split(" ")?.filter { it.isNotBlank() }?.forEach { vmArg(it) }
        }
        named("server") {
            ideConfigGenerated(false)
            runDir = "run-server"
        }
        configureEach {
            if (providers.gradleProperty("resinvr.quilt").isPresent) {
                // Quilt reads its own names for Loom's development settings.
                property("loader.development", "true")
                property("loader.remapClasspathFile", rootProject.file(".gradle/loom-cache/projects/${project.name}/remapClasspath.txt").path)
            }
        }
    }
}

repositories {
    maven("https://maven.parchmentmc.org") { name = "ParchmentMC" }
    maven("https://maven.quiltmc.org/repository/release/") { name = "Quilt" }
}

dependencies {
    minecraft("com.mojang:minecraft:$game")
    mappings(loom.layered {
        officialMojangMappings()
        parchment("org.parchmentmc.data:parchment-$mc:2022.11.27@zip")
    })
    // -Presinvr.quilt runs the same mod on Quilt's loader instead (the Fabric jar is the Quilt jar).
    if (providers.gradleProperty("resinvr.quilt").isPresent) {
        modImplementation("org.quiltmc:quilt-loader:0.30.2")
        // Loom sets up only Fabric's loader libraries; these are Quilt's (from its quilt_installer.json).
        listOf("net.fabricmc:sponge-mixin:0.17.4+mixin.0.8.7", "org.quiltmc:quilt-json5:1.0.4+final",
            "org.ow2.asm:asm:9.10.1", "org.ow2.asm:asm-analysis:9.10.1", "org.ow2.asm:asm-commons:9.10.1",
            "org.ow2.asm:asm-tree:9.10.1", "org.ow2.asm:asm-util:9.10.1", "org.quiltmc:quilt-config:1.3.3",
            "io.github.llamalad7:mixinextras-fabric:0.5.5").forEach { implementation(it) }
    } else {
        // -Presinvr.fabricLoader=<version> runs on a newer loader, for add-ons that need one (the jar still asks for >=0.15).
        modImplementation("net.fabricmc:fabric-loader:${providers.gradleProperty("resinvr.fabricLoader").getOrElse("0.16.14")}")
    }

    implementation(project(":core"))
    include(project(":core"))
    implementation(project(":runtime-openxr"))
    include(project(":runtime-openxr"))

    // OpenXR binding, matching the LWJGL version Minecraft ships. The loader natives ship in runtime-openxr.
    implementation("org.lwjgl:lwjgl-openxr:$lwjgl")
    include("org.lwjgl:lwjgl-openxr:$lwjgl")
    // Minecraft moved to JOML in 1.19.3; before that the mod brings its own copy for its maths.
    implementation("org.joml:joml:1.10.5")
    include("org.joml:joml:1.10.5")
}

tasks.processResources {
    val props = mapOf("version" to project.version, "mc" to mc)
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
}

// Resin Launcher installs only files ending in -quest.jar on a Meta Quest, and never those on a PC.
// The same jar runs on both, so the Quest file is a renamed copy.
val questJar by tasks.registering(Copy::class) {
    from(tasks.remapJar)
    into(layout.buildDirectory.dir("quest"))
    rename { it.removeSuffix(".jar") + "-quest.jar" }
}
tasks.build { dependsOn(questJar, releaseJar) }

// The release file names every Minecraft version the jar runs on (Resin Launcher matches files by name).
val mcList = "1.19-1.19.1-1.19.2"
val releaseJar by tasks.registering(Copy::class) {
    from(tasks.remapJar)
    into(rootProject.layout.buildDirectory.dir("release"))
    rename { "ResinVR-${project.version}-fabric-$mcList.jar" }
}
