// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
import net.minecraftforge.jarjar.gradle.JarJarDependencyMethods

plugins {
    // mc/common, preprocessed for this version and loader (see buildSrc).
    id("resinvr.mc")
    java
    id("net.minecraftforge.gradle")
    id("net.minecraftforge.jarjar")
}

val mc = "1.21.1"
val forge = "52.1.21"
val lwjgl = providers.gradleProperty("lwjgl_version").get()

base { archivesName = "ResinVR-forge-$mc" }

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
}

// Forge runs Minecraft with Mojang's names since 1.20.6, so the jar needs no remapping.
minecraft {
    mappings("official", mc)
    runs {
        configureEach {
            workingDir.convention(layout.projectDirectory.dir("run"))
            args("--mixin.config=resinvr.mixins.json")
            providers.gradleProperty("resinvr.args").orNull?.split(" ")?.filter { it.isNotBlank() }?.forEach { jvmArgs(it) }
        }
        register("client")
    }
}

repositories {
    minecraft.mavenizer(this)
    maven(fg.forgeMaven)
    maven(fg.minecraftLibsMaven)
}

// The jar-in-jar is the release jar; the plain one is only an input to it.
jarJar.register {
    archiveClassifier = null
}
tasks.named<Jar>("jar") {
    archiveClassifier = "slim"
    manifest { attributes["MixinConfigs"] = "resinvr.mixins.json" }
}

dependencies {
    implementation(minecraft.dependency("net.minecraftforge:forge:$mc-$forge"))

    implementation(project(":core"))
    "jarJar"(project(":core"))
    implementation(project(":runtime-openxr"))
    "jarJar"(project(":runtime-openxr"))
    implementation("org.lwjgl:lwjgl-openxr:$lwjgl")
    "jarJar"("org.lwjgl:lwjgl-openxr:$lwjgl")

    // The mixins use MixinExtras (WrapOperation, Local); Forge does not ship it.
    implementation("io.github.llamalad7:mixinextras-forge:0.5.0")
    "jarJar"("io.github.llamalad7:mixinextras-forge:0.5.0")
}

tasks.processResources {
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("META-INF/mods.toml") { expand(props) }
}

// Resin Launcher installs only files ending in -quest.jar on a Meta Quest, and never those on a PC.
// The same jar runs on both, so the Quest file is a renamed copy.
val questJar by tasks.registering(Copy::class) {
    from(tasks.named("jarJar"))
    into(layout.buildDirectory.dir("quest"))
    rename { it.removeSuffix(".jar") + "-quest.jar" }
}
tasks.named("build") { dependsOn(questJar, "jarJar") }
