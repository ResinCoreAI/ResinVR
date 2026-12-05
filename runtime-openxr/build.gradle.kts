// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    `java-library`
}

base { archivesName = "resinvr-openxr" }

tasks.withType<JavaCompile>().configureEach {
    options.release = 8
    options.compilerArgs.add("-Xlint:-options")
}

val lwjgl = providers.gradleProperty("lwjgl_version").get()

dependencies {
    api(project(":core"))
    // Minecraft provides LWJGL core and OpenGL; the mod bundles the OpenXR module and its loader natives.
    compileOnly("org.lwjgl:lwjgl:$lwjgl")
    compileOnly("org.lwjgl:lwjgl-opengl:$lwjgl")
    compileOnly("org.lwjgl:lwjgl-openxr:$lwjgl")
}
