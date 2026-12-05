// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.gradle;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileTree;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFiles;
import org.gradle.api.tasks.OutputDirectory;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.gradle.api.tasks.TaskAction;

import java.io.File;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * Runs the {@link Preprocessor} over the shared Minecraft sources for one target, and writes the
 * mixin config listing the mixins that are left (so it never names a class left out by //#file).
 */
public abstract class PreprocessTask extends DefaultTask {
    @InputFiles @PathSensitive(PathSensitivity.RELATIVE)
    public abstract ConfigurableFileCollection getSources();

    @Input public abstract Property<String> getMinecraft();

    @Input public abstract Property<String> getLoader();

    @Input public abstract Property<Integer> getJavaLevel();

    @Input public abstract Property<String> getMixinPackage();

    @OutputDirectory public abstract DirectoryProperty getJavaOutput();

    @OutputDirectory public abstract DirectoryProperty getResourceOutput();

    @TaskAction
    public void run() throws IOException {
        Path javaOut = getJavaOutput().get().getAsFile().toPath();
        Path resOut = getResourceOutput().get().getAsFile().toPath();
        getProject().delete(javaOut.toFile(), resOut.toFile());
        Files.createDirectories(javaOut);
        Files.createDirectories(resOut);
        Preprocessor pre = new Preprocessor(new Conditions(getMinecraft().get(), getLoader().get()));
        String mixinDir = getMixinPackage().get().replace('.', '/') + "/";
        Set<String> mixins = new TreeSet<>();
        for (File root : getSources().getFiles()) {
            FileTree tree = getProject().fileTree(root);
            tree.visit(d -> {
                if (d.isDirectory() || !d.getName().endsWith(".java")) return;
                String rel = d.getRelativePath().getPathString();
                try {
                    List<String> lines = Files.readAllLines(d.getFile().toPath(), StandardCharsets.UTF_8);
                    List<String> out = pre.process(lines, rel);
                    if (out == null) return;
                    Path target = javaOut.resolve(rel);
                    Files.createDirectories(target.getParent());
                    Files.write(target, out, StandardCharsets.UTF_8);
                    if (rel.startsWith(mixinDir) && rel.indexOf('/', mixinDir.length()) < 0) {
                        mixins.add(rel.substring(mixinDir.length(), rel.length() - 5));
                    }
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            });
        }
        StringBuilder json = new StringBuilder();
        json.append("{\n  \"required\": true,\n  \"minVersion\": \"0.8\",\n");
        json.append("  \"package\": \"").append(getMixinPackage().get()).append("\",\n");
        json.append("  \"compatibilityLevel\": \"JAVA_").append(getJavaLevel().get()).append("\",\n");
        json.append("  \"client\": [");
        int i = 0;
        for (String m : mixins) json.append(i++ == 0 ? "\n" : ",\n").append("    \"").append(m).append('"');
        json.append("\n  ],\n  \"injectors\": {\n    \"defaultRequire\": 1\n  }\n}\n");
        Files.write(resOut.resolve("resinvr.mixins.json"), json.toString().getBytes(StandardCharsets.UTF_8));
    }
}
