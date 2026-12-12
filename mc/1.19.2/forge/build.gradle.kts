// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    // mc/common, preprocessed for this version and loader (see buildSrc).
    id("resinvr.mc")
    // Architectury Loom builds Forge mods with Mojang names; loom.platform=forge is in this folder's gradle.properties.
    // (ForgeGradle's own first setup kept timing out on Forge's Maven server.)
    id("dev.architectury.loom") version "1.13-SNAPSHOT"
}

val mc = "1.19.2"
val forge = "43.4.12"
val lwjgl = "3.3.1" // what Minecraft 1.19 to 1.20.1 ship; the oldest LWJGL with an OpenXR binding

base { archivesName = "ResinVR-forge-$mc" }

java {
    toolchain.languageVersion = JavaLanguageVersion.of(17)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 17
}

// Forge 43 ships a Mixin that knows compatibility levels only up to JAVA_17.
resinvrMc { javaLevel = 17 }

loom {
    forge {
        mixinConfig("resinvr.mixins.json")
    }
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
    maven("https://maven.minecraftforge.net/") { name = "Forge" }
}

dependencies {
    minecraft("com.mojang:minecraft:$mc")
    mappings(loom.layered {
        officialMojangMappings()
        parchment("org.parchmentmc.data:parchment-$mc:2022.11.27@zip")
    })
    "forge"("net.minecraftforge:forge:$mc-$forge")

    implementation(project(":core"))
    include(project(":core"))
    implementation(project(":runtime-openxr"))
    include(project(":runtime-openxr"))
    implementation("org.lwjgl:lwjgl-openxr:$lwjgl")
    include("org.lwjgl:lwjgl-openxr:$lwjgl")
    // Minecraft moved to JOML in 1.19.3; before that the mod brings its own copy for its maths.
    implementation("org.joml:joml:1.10.5")
    include("org.joml:joml:1.10.5")
    "forgeRuntimeLibrary"("org.joml:joml:1.10.5")

    // The mixins use MixinExtras (WrapOperation, Local); this Forge does not ship it.
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.0")
    annotationProcessor("io.github.llamalad7:mixinextras-common:0.5.0")
    implementation("io.github.llamalad7:mixinextras-forge:0.5.0")
    include("io.github.llamalad7:mixinextras-forge:0.5.0")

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

// Something on the classpath asks for jopt-simple 6.0-alpha-3, whose module name Forge's launcher doesn't know;
// Forge itself needs 5.0.4. Loom's own log4j helper exports the same package as Forge's console appender,
// which Forge's module layer refuses.
configurations.all {
    resolutionStrategy.force("net.sf.jopt-simple:jopt-simple:5.0.4")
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
val mcList = "1.19.2"
val releaseJar by tasks.registering(Copy::class) {
    from(tasks.remapJar)
    into(rootProject.layout.buildDirectory.dir("release"))
    rename { "ResinVR-${project.version}-forge-$mcList.jar" }
}
tasks.build { dependsOn(questJar, releaseJar) }
