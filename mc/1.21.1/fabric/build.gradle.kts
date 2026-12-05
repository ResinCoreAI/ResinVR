// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    id("net.fabricmc.fabric-loom-remap")
}

val mc = "1.21.1"
val lwjgl = providers.gradleProperty("lwjgl_version").get()

base { archivesName = "ResinVR-fabric-$mc" }

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
}

// The Minecraft code shared by every loader of this version.
sourceSets.main {
    java.srcDir("../common/src/main/java")
    resources.srcDir("../common/src/main/resources")
}

loom {
    mixin {
        defaultRefmapName = "resinvr.refmap.json"
    }
    runs {
        named("client") {
            ideConfigGenerated(false)
            runDir = "run"
            // Pass -Presinvr.args="-Dresinvr.preview=true ..." to try things without editing this file.
            providers.gradleProperty("resinvr.args").orNull?.split(" ")?.filter { it.isNotBlank() }?.forEach { vmArg(it) }
        }
        named("server") { ideConfigGenerated(false) }
    }
}

repositories {
    maven("https://maven.parchmentmc.org") { name = "ParchmentMC" }
}

dependencies {
    minecraft("com.mojang:minecraft:$mc")
    mappings(loom.layered {
        officialMojangMappings()
        parchment("org.parchmentmc.data:parchment-$mc:2024.11.17@zip")
    })
    modImplementation("net.fabricmc:fabric-loader:0.16.14")

    implementation(project(":core"))
    include(project(":core"))
    implementation(project(":runtime-openxr"))
    include(project(":runtime-openxr"))

    // OpenXR binding and the Khronos loader, matching the LWJGL version Minecraft ships.
    implementation("org.lwjgl:lwjgl-openxr:$lwjgl")
    include("org.lwjgl:lwjgl-openxr:$lwjgl")
    for (natives in listOf("natives-windows", "natives-linux")) {
        runtimeOnly("org.lwjgl:lwjgl-openxr:$lwjgl:$natives")
        include("org.lwjgl:lwjgl-openxr:$lwjgl:$natives")
    }
}

tasks.processResources {
    val props = mapOf("version" to project.version, "mc" to mc)
    inputs.properties(props)
    filesMatching("fabric.mod.json") { expand(props) }
}
