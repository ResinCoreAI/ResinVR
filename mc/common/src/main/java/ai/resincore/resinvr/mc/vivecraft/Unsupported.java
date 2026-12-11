// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.vivecraft;

import ai.resincore.resinvr.core.Log;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Log lines for Vivecraft add-ons that ask for something Resin VR doesn't do. Each one is written once,
 * and the add-on gets a harmless answer instead of an error.
 */
public final class Unsupported {
    private static final Set<String> SAID = ConcurrentHashMap.newKeySet();
    private static final StackWalker WALKER = StackWalker.getInstance(StackWalker.Option.RETAIN_CLASS_REFERENCE);

    private Unsupported() {}

    /**
     * An add-on called {@code what}, which Resin VR doesn't support (yet); {@code why} says what happens instead.
     * Logged once per method (cheap after that: add-ons may call it every tick).
     */
    public static void call(String what, String why) {
        if (!SAID.add(what)) return;
        Log.warn(caller() + " called " + what + ", which Resin VR doesn't support yet; " + why);
    }

    /**
     * A Vivecraft add-on's code failed. A missing {@code org.vivecraft} class outside the public API
     * means the add-on uses Vivecraft's internals, which Resin VR can't stand in for.
     * Returns the line that was logged.
     */
    public static String failed(Object addon, String during, Throwable error) {
        String who = addon == null ? "a Vivecraft add-on" : addon.getClass().getName();
        String internal = internalClass(error);
        String line = internal != null
                ? who + " uses Vivecraft internals (" + internal + "), not its public API; Resin VR can't stand in for"
                        + " that part, so it is switched off. Play this add-on with Vivecraft for the full feature."
                : who + " failed in " + during + " and is switched off for this session: " + error;
        if (SAID.add(line)) {
            if (internal != null) Log.warn(line);
            else Log.warn(line, error);
        }
        return line;
    }

    /** The missing Vivecraft class named by a linkage error, if it is not part of the public API. */
    static String internalClass(Throwable error) {
        for (Throwable t = error; t != null; t = t.getCause()) {
            if (!(t instanceof LinkageError || t instanceof ClassNotFoundException)) continue;
            String m = String.valueOf(t.getMessage()).replace('/', '.');
            int at = m.indexOf("org.vivecraft.");
            if (at < 0) continue;
            int end = at;
            while (end < m.length() && (Character.isJavaIdentifierPart(m.charAt(end)) || m.charAt(end) == '.' || m.charAt(end) == '$')) end++;
            String name = m.substring(at, end);
            if (!name.startsWith("org.vivecraft.api.")) return name;
        }
        return null;
    }

    /** The first class on the stack outside Resin VR and the API package: the add-on that called. */
    private static String caller() {
        return WALKER.walk(frames -> frames
                .map(f -> f.getDeclaringClass().getName())
                .filter(n -> !n.startsWith("org.vivecraft.api.") && !n.startsWith("ai.resincore.resinvr."))
                .findFirst()
                .orElse("A Vivecraft add-on"));
    }
}
