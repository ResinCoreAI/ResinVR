// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    // mc/common, preprocessed for this version and loader (see buildSrc).
    id("resinvr.mc")
    // Minecraft 26.x ships unobfuscated: Architectury Loom without remapping; loom.platform=forge is in gradle.properties.
    id("dev.architectury.loom-no-remap") version "1.17.495"
}

val mc = "26.3"
val forge = "66.1.11"
val lwjgl = "3.4.3" // the LWJGL this Minecraft ships (26.1: 3.4.1)

base { archivesName = "ResinVR-forge-$mc" }

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
}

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
    "forge"("net.minecraftforge:forge:$mc-$forge")

    implementation(project(":core"))
    include(project(":core"))
    implementation(project(":runtime-openxr"))
    include(project(":runtime-openxr"))
    implementation("org.lwjgl:lwjgl-openxr:$lwjgl") { isTransitive = false }
    include("org.lwjgl:lwjgl-openxr:$lwjgl") { isTransitive = false }

    // The mixins use MixinExtras (WrapOperation, Local); Forge does not ship it.
    compileOnly("io.github.llamalad7:mixinextras-common:0.5.0")
    annotationProcessor("io.github.llamalad7:mixinextras-common:0.5.0")
    implementation("io.github.llamalad7:mixinextras-forge:0.5.0")
    include("io.github.llamalad7:mixinextras-forge:0.5.0")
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
    from(tasks.jar)
    into(layout.buildDirectory.dir("quest"))
    rename { it.removeSuffix(".jar") + "-quest.jar" }
}

// The release file names every Minecraft version the jar runs on (Resin Launcher matches files by name).
val mcList = "26.3"
val releaseJar by tasks.registering(Copy::class) {
    from(tasks.jar)
    into(rootProject.layout.buildDirectory.dir("release"))
    rename { "ResinVR-${project.version}-forge-$mcList.jar" }
}
tasks.build { dependsOn(questJar, releaseJar) }
