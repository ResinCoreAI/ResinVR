// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
        maven("https://maven.minecraftforge.net/") { name = "Forge" }
        maven("https://maven.architectury.dev/") { name = "Architectury" }
        maven("https://maven.parchmentmc.org") { name = "ParchmentMC" }
        gradlePluginPortal()
        mavenCentral()
    }
}

rootProject.name = "resinvr"

// Loader- and version-independent code. Java 8 bytecode, so the legacy Forge layers can use it too.
include("core")
include("runtime-openxr")

// mc/common holds the Minecraft code shared by every version and loader (Mojang names), with
// //#if lines for the differences. Each mc/<version>/<loader> folder is a thin layer around it.
// -Presinvr.noForge skips the Forge layers (their first setup downloads a lot from Forge's slow server).
val noForge = providers.gradleProperty("resinvr.noForge").isPresent
fun target(mc: String, loader: String) {
    if (noForge && loader == "forge") return
    val name = "mc-$mc-$loader"
    include(name)
    project(":$name").projectDir = file("mc/$mc/$loader")
}

target("1.21.1", "fabric")
target("1.21.1", "neoforge")
target("1.21.1", "forge")
target("1.21.4", "fabric")
target("1.21.4", "neoforge")
target("1.21.5", "fabric")
target("1.21.5", "neoforge")
target("1.21.8", "fabric")
target("1.21.8", "neoforge")
target("1.21.10", "fabric")
target("1.21.10", "neoforge")
target("1.21.11", "fabric")
target("1.21.11", "neoforge")
target("26.1", "fabric")
target("26.1", "neoforge")
target("26.2", "fabric")
target("26.2", "neoforge")
target("26.3", "fabric")
target("26.3", "neoforge")
target("26.4", "fabric")
target("26.4", "neoforge")
