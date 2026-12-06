// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.config;

import ai.resincore.resinvr.core.Log;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Properties;

/** Player settings, stored as config/resinvr.properties in the game folder. */
public final class VrConfig {
    public enum Mirror { SIDE_BY_SIDE, LEFT_EYE, RIGHT_EYE }
    /** How hands look in first person: arms in the player's skin, or simple controller shapes. */
    public enum Hands { ARMS, CONTROLLERS }

    /** Start in VR when a headset is found. The launcher's -Dresinvr.start overrides this. */
    public boolean startInVr = true;
    /** Show the desktop preview when there is no headset, instead of the normal flat game. */
    public boolean previewWithoutHeadset = false;
    public boolean smoothTurn = false;
    public float snapTurnDegrees = 30;
    public float smoothTurnDegreesPerSecond = 120;
    public float deadzone = 0.2f;
    public double worldScale = 1.0;
    public Mirror mirror = Mirror.LEFT_EYE;
    public Hands hands = Hands.ARMS;
    /** Block with a shield by holding it up in front, with no button. */
    public boolean shieldGesture = true;
    /** Strength of controller vibration, 0 (off) to 1. */
    public float haptics = 1.0f;
    /** How far the view narrows while the game moves the player, 0 (never) to 1. */
    public float comfortVignette = 0.7f;
    /** Distance of menus in front of the player, meters. */
    public double menuDistance = 1.6;

    private Path file;

    public static VrConfig load(Path file) {
        VrConfig c = new VrConfig();
        c.file = file;
        if (Files.isRegularFile(file)) {
            Properties p = new Properties();
            try (InputStream in = Files.newInputStream(file)) {
                p.load(in);
                c.startInVr = bool(p, "startInVr", c.startInVr);
                c.previewWithoutHeadset = bool(p, "previewWithoutHeadset", c.previewWithoutHeadset);
                c.smoothTurn = bool(p, "smoothTurn", c.smoothTurn);
                c.snapTurnDegrees = (float) num(p, "snapTurnDegrees", c.snapTurnDegrees, 1, 180);
                c.smoothTurnDegreesPerSecond = (float) num(p, "smoothTurnDegreesPerSecond", c.smoothTurnDegreesPerSecond, 10, 720);
                c.deadzone = (float) num(p, "deadzone", c.deadzone, 0, 0.9);
                c.worldScale = num(p, "worldScale", c.worldScale, 0.05, 20);
                c.menuDistance = num(p, "menuDistance", c.menuDistance, 0.5, 5);
                c.mirror = choice(p, "mirror", Mirror.class, c.mirror);
                c.hands = choice(p, "hands", Hands.class, c.hands);
                c.shieldGesture = bool(p, "shieldGesture", c.shieldGesture);
                c.haptics = (float) num(p, "haptics", c.haptics, 0, 1);
                c.comfortVignette = (float) num(p, "comfortVignette", c.comfortVignette, 0, 1);
            } catch (IOException | RuntimeException e) {
                Log.warn("Could not read " + file + ", using defaults", e);
            }
        } else {
            c.save();
        }
        return c;
    }

    public void save() {
        if (file == null) return;
        Properties p = new Properties();
        p.setProperty("startInVr", Boolean.toString(startInVr));
        p.setProperty("previewWithoutHeadset", Boolean.toString(previewWithoutHeadset));
        p.setProperty("smoothTurn", Boolean.toString(smoothTurn));
        p.setProperty("snapTurnDegrees", Float.toString(snapTurnDegrees));
        p.setProperty("smoothTurnDegreesPerSecond", Float.toString(smoothTurnDegreesPerSecond));
        p.setProperty("deadzone", Float.toString(deadzone));
        p.setProperty("worldScale", Double.toString(worldScale));
        p.setProperty("menuDistance", Double.toString(menuDistance));
        p.setProperty("mirror", mirror.name().toLowerCase(Locale.ROOT));
        p.setProperty("hands", hands.name().toLowerCase(Locale.ROOT));
        p.setProperty("shieldGesture", Boolean.toString(shieldGesture));
        p.setProperty("haptics", Float.toString(haptics));
        p.setProperty("comfortVignette", Float.toString(comfortVignette));
        try {
            Files.createDirectories(file.getParent());
            try (OutputStream out = Files.newOutputStream(file)) {
                p.store(out, "ResinVR settings");
            }
        } catch (IOException e) {
            Log.warn("Could not save " + file, e);
        }
    }

    private static <E extends Enum<E>> E choice(Properties p, String key, Class<E> type, E def) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try {
            return Enum.valueOf(type, v.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            Log.warn("Unknown " + key + " '" + v + "', using " + def.name().toLowerCase(Locale.ROOT));
            return def;
        }
    }

    private static boolean bool(Properties p, String key, boolean def) {
        String v = p.getProperty(key);
        return v == null ? def : Boolean.parseBoolean(v.trim());
    }

    private static double num(Properties p, String key, double def, double min, double max) {
        String v = p.getProperty(key);
        if (v == null) return def;
        try {
            return Math.max(min, Math.min(max, Double.parseDouble(v.trim())));
        } catch (NumberFormatException e) {
            return def;
        }
    }
}
