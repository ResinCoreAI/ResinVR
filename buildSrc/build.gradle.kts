// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
plugins {
    `java-gradle-plugin`
}

repositories { mavenCentral() }

tasks.withType<JavaCompile>().configureEach { options.release = 17 }

dependencies {
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test { useJUnitPlatform() }

gradlePlugin {
    plugins {
        register("resinvrMc") {
            id = "resinvr.mc"
            implementationClass = "ai.resincore.resinvr.gradle.McTargetPlugin"
        }
    }
}
