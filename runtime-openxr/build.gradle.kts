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

// The Khronos OpenXR loader for each platform, shipped inside this jar under our own package and
// extracted at run time. Every loader (Fabric, NeoForge, legacy Forge) can then find it the same way,
// without nesting LWJGL's natives jars (NeoForge's jar-in-jar can't tell classifiers apart).
val natives by configurations.creating { isTransitive = false }
dependencies {
    natives("org.lwjgl:lwjgl-openxr:$lwjgl:natives-windows")
    natives("org.lwjgl:lwjgl-openxr:$lwjgl:natives-linux")
}

tasks.jar {
    from(natives.elements.map { files -> files.map { zipTree(it) } }) {
        include("windows/x64/org/lwjgl/openxr/*.dll", "linux/x64/org/lwjgl/openxr/*.so")
        eachFile {
            val parts = relativePath.segments
            relativePath = RelativePath(true, "ai", "resincore", "resinvr", "openxr", "natives", "${parts[0]}-${parts[1]}", parts.last())
        }
        includeEmptyDirs = false
    }
}
