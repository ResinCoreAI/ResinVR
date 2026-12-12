// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// Fabric Loom and Architectury Loom (the Forge layers) share class names, so each is declared, with its version,
// only in the layers that use it: sibling projects then get separate plugin class loaders.
plugins {
    id("net.neoforged.moddev") version "2.0.149" apply false
}

subprojects {
    group = providers.gradleProperty("maven_group").get()
    version = providers.gradleProperty("mod_version").get()

    repositories {
        mavenCentral()
    }

    tasks.withType<JavaCompile>().configureEach {
        options.encoding = "UTF-8"
    }
    tasks.withType<Jar>().configureEach {
        from(rootProject.file("LICENSE")) { rename { "LICENSE_ResinVR" } }
    }
}
