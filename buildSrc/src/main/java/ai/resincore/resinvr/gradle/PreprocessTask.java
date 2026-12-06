// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.gradle;

import org.gradle.api.DefaultTask;
import org.gradle.api.file.ConfigurableFileCollection;
import org.gradle.api.file.DirectoryProperty;
import org.gradle.api.file.FileTree;
import org.gradle.api.file.RegularFileProperty;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.Input;
import org.gradle.api.tasks.InputFile;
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
import java.util.ArrayList;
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

    /**
     * Lines {@code condition | from | to}: in versions where the condition holds, every {@code from}
     * becomes {@code to}, in dotted and in slashed (descriptor) form. For packages and classes that
     * moved, so imports and mixin targets need no //#if.
     */
    @InputFile @PathSensitive(PathSensitivity.RELATIVE)
    public abstract RegularFileProperty getRenames();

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
        Conditions conditions = new Conditions(getMinecraft().get(), getLoader().get());
        Preprocessor pre = new Preprocessor(conditions);
        List<String[]> renames = new ArrayList<>();
        for (String line : Files.readAllLines(getRenames().get().getAsFile().toPath(), StandardCharsets.UTF_8)) {
            line = line.trim();
            if (line.isEmpty() || line.startsWith("#")) continue;
            String[] parts = line.split("[|]");
            if (parts.length != 3) throw new IllegalArgumentException("renames.txt: bad line: " + line);
            if (!conditions.test(parts[0].trim())) continue;
            String from = parts[1].trim(), to = parts[2].trim();
            renames.add(new String[] {from, to});
            renames.add(new String[] {from.replace('.', '/'), to.replace('.', '/')});
        }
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
                    if (!renames.isEmpty()) {
                        for (int i = 0; i < out.size(); i++) {
                            String l = out.get(i);
                            for (String[] r : renames) l = l.replace(r[0], r[1]);
                            out.set(i, l);
                        }
                    }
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
