// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    // mc/common, preprocessed for this version and loader (see buildSrc).
    id("resinvr.mc")
    id("net.neoforged.moddev")
}

val mc = "26.4"
val lwjgl = "3.4.3" // the LWJGL this Minecraft ships

base { archivesName = "ResinVR-neoforge-$mc" }

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
}

resinvrMc { javaLevel = 25 }

neoForge {
    // Minecraft 26.x ships unobfuscated, so no Parchment names are needed.
    version = "26.4.0.21-beta"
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

    // 26.4 pins its own LWJGL build (3.4.3-mojang); the binding only needs the game's LWJGL core.
    implementation("org.lwjgl:lwjgl-openxr:$lwjgl") { isTransitive = false }
    jarJar("org.lwjgl:lwjgl-openxr:$lwjgl") { isTransitive = false }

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
val mcList = "26.4"
val releaseJar by tasks.registering(Copy::class) {
    from(tasks.jar)
    into(rootProject.layout.buildDirectory.dir("release"))
    rename { "ResinVR-${project.version}-neoforge-$mcList.jar" }
}
