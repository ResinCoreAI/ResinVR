// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

/**
 * Tiny logging facade. The core has no dependencies, so each Minecraft layer plugs in
 * the logger its version and loader provide (log4j, SLF4J, ...).
 */
public final class Log {
    public interface Sink {
        void info(String message);
        void warn(String message, Throwable error);
    }

    private static volatile Sink sink = new Sink() {
        @Override public void info(String message) { System.out.println("[ResinVR] " + message); }
        @Override public void warn(String message, Throwable error) {
            System.err.println("[ResinVR] " + message);
            if (error != null) error.printStackTrace();
        }
    };

    private Log() {}

    public static void setSink(Sink s) { sink = s; }
    public static void info(String message) { sink.info(message); }
    public static void warn(String message) { sink.warn(message, null); }
    public static void warn(String message, Throwable error) { sink.warn(message, error); }
}
