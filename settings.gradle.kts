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
// -Presinvr.targets=26.4,1.21.11-fabric configures only layers whose "<mc>-<loader>" starts with one of
// the given prefixes, so a slow first setup (or a failed download) in another layer doesn't hold up the build.
val only = providers.gradleProperty("resinvr.targets").orNull?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }
fun target(mc: String, loader: String) {
    if (noForge && loader == "forge") return
    if (only != null && only.none { "$mc-$loader".startsWith(it) }) return
    val name = "mc-$mc-$loader"
    include(name)
    project(":$name").projectDir = file("mc/$mc/$loader")
}

target("1.19.2", "fabric")
target("1.19.2", "forge")
target("1.19.3", "fabric")
target("1.19.3", "forge")
target("1.19.4", "fabric")
target("1.19.4", "forge")
target("1.20.1", "fabric")
target("1.20.1", "forge")
target("1.20.2", "fabric")
target("1.20.2", "neoforge")
target("1.20.2", "forge")
target("1.20.4", "fabric")
target("1.20.4", "neoforge")
target("1.20.4", "forge")
target("1.20.6", "fabric")
target("1.20.6", "neoforge")
target("1.20.6", "forge")
target("1.21.1", "fabric")
target("1.21.1", "neoforge")
target("1.21.1", "forge")
target("1.21.4", "fabric")
target("1.21.4", "neoforge")
target("1.21.4", "forge")
target("1.21.5", "fabric")
target("1.21.5", "neoforge")
target("1.21.5", "forge")
target("1.21.8", "fabric")
target("1.21.8", "neoforge")
target("1.21.8", "forge")
target("1.21.10", "fabric")
target("1.21.10", "neoforge")
target("1.21.10", "forge")
target("1.21.11", "fabric")
target("1.21.11", "neoforge")
target("1.21.11", "forge")
target("26.1", "fabric")
target("26.1", "neoforge")
target("26.1", "forge")
target("26.2", "fabric")
target("26.2", "neoforge")
target("26.2", "forge")
target("26.3", "fabric")
target("26.3", "neoforge")
target("26.3", "forge")
target("26.4", "fabric")
target("26.4", "neoforge")
target("26.4", "forge")
