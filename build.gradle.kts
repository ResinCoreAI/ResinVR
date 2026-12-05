// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.19.7" apply false
    id("net.fabricmc.fabric-loom") version "1.19.7" apply false
    id("net.neoforged.moddev") version "2.0.149" apply false
    id("net.minecraftforge.gradle") version "7.0.41" apply false
    id("net.minecraftforge.jarjar") version "0.2.3" apply false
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
