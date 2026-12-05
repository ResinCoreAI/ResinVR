// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    id("net.neoforged.moddev")
}

val mc = "1.21.1"
val lwjgl = providers.gradleProperty("lwjgl_version").get()

base { archivesName = "ResinVR-neoforge-$mc" }

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
}

sourceSets.main {
    java.srcDir("../common/src/main/java")
    resources.srcDir("../common/src/main/resources")
}

neoForge {
    version = "21.1.97"
    parchment {
        minecraftVersion = mc
        mappingsVersion = "2024.11.17"
    }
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

    implementation("org.lwjgl:lwjgl-openxr:$lwjgl")
    jarJar("org.lwjgl:lwjgl-openxr:$lwjgl")

    // Dev runs: plain (non-mod) libraries must be on NeoForge's legacy classpath to be visible to the game.
    "additionalRuntimeClasspath"(project(":core"))
    "additionalRuntimeClasspath"(project(":runtime-openxr"))
    "additionalRuntimeClasspath"("org.lwjgl:lwjgl-openxr:$lwjgl")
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
tasks.build { dependsOn(questJar) }
