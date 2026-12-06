// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.gradle;

import org.gradle.api.Plugin;
import org.gradle.api.Project;
import org.gradle.api.plugins.JavaPlugin;
import org.gradle.api.plugins.JavaPluginExtension;
import org.gradle.api.provider.Property;
import org.gradle.api.tasks.SourceSet;
import org.gradle.api.tasks.TaskProvider;

/**
 * For a loader layer {@code mc/<version>/<loader>}: preprocesses the shared Minecraft sources in
 * {@code mc/common} for that version and loader, and adds them to the main source set.
 */
public final class McTargetPlugin implements Plugin<Project> {
    public abstract static class Extension {
        /** Minecraft version, such as 1.21.1. Defaults to the parent folder's name. */
        public abstract Property<String> getMinecraft();

        /** fabric, forge or neoforge. Defaults to the folder's name. */
        public abstract Property<String> getLoader();

        /** Java level of the mixin config, such as 21. */
        public abstract Property<Integer> getJavaLevel();
    }

    @Override
    public void apply(Project project) {
        Extension ext = project.getExtensions().create("resinvrMc", Extension.class);
        ext.getMinecraft().convention(project.getProjectDir().getParentFile().getName());
        ext.getLoader().convention(project.getProjectDir().getName());
        ext.getJavaLevel().convention(21);
        project.getPlugins().apply(JavaPlugin.class);

        java.io.File common = project.getRootProject().file("mc/common/src/main");
        TaskProvider<PreprocessTask> task = project.getTasks().register("preprocessMc", PreprocessTask.class, t -> {
            t.setGroup("resinvr");
            t.setDescription("Preprocesses mc/common for this Minecraft version and loader");
            t.getSources().from(new java.io.File(common, "java"));
            t.getRenames().set(project.getRootProject().file("mc/common/renames.txt"));
            t.getMinecraft().set(ext.getMinecraft());
            t.getLoader().set(ext.getLoader());
            t.getJavaLevel().set(ext.getJavaLevel());
            t.getMixinPackage().set("ai.resincore.resinvr.mc.mixin");
            t.getJavaOutput().set(project.getLayout().getBuildDirectory().dir("generated/resinvr/java"));
            t.getResourceOutput().set(project.getLayout().getBuildDirectory().dir("generated/resinvr/resources"));
        });
        SourceSet main = project.getExtensions().getByType(JavaPluginExtension.class).getSourceSets().getByName("main");
        main.getJava().srcDir(task.flatMap(PreprocessTask::getJavaOutput));
        main.getResources().srcDir(task.flatMap(PreprocessTask::getResourceOutput));
        main.getResources().srcDir(new java.io.File(common, "resources"));
    }
}
