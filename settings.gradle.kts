// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
        maven("https://maven.parchmentmc.org") { name = "ParchmentMC" }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "resinvr"

// Loader- and version-independent code. Java 8 bytecode, so the legacy Forge layers can use it too.
include("core")
include("runtime-openxr")

// One folder per Minecraft version: common/ holds the shared Mojang-mapped code,
// each loader folder is a thin layer around it.
fun target(mc: String, loader: String) {
    val name = "mc-$mc-$loader"
    include(name)
    project(":$name").projectDir = file("mc/$mc/$loader")
}

target("1.21.1", "fabric")
target("1.21.1", "neoforge")
