// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.gradle;

import java.util.Locale;

/**
 * Evaluates the conditions of ResinVR's source preprocessor.
 *
 * <p>Grammar: {@code term ( "||" term )*}, {@code term = atom ( "&&" atom )*},
 * {@code atom = ["!"] ( "MC" op version | loader )}, with {@code op} one of {@code >= > <= < == !=}
 * and {@code loader} one of {@code FABRIC FORGE NEOFORGE}. Example: {@code MC >= 1.21.2 && !FORGE}.
 */
public final class Conditions {
    private final String minecraft;
    private final String loader;

    public Conditions(String minecraft, String loader) {
        this.minecraft = minecraft;
        this.loader = loader.toUpperCase(Locale.ROOT);
    }

    public boolean test(String expression) {
        for (String term : expression.split("\\|\\|")) {
            boolean all = true;
            for (String atom : term.split("&&")) {
                if (!atom(atom.trim())) {
                    all = false;
                    break;
                }
            }
            if (all) return true;
        }
        return false;
    }

    private boolean atom(String atom) {
        if (atom.startsWith("!")) return !atom(atom.substring(1).trim());
        if (atom.equals("FABRIC") || atom.equals("FORGE") || atom.equals("NEOFORGE")) return atom.equals(loader);
        if (!atom.startsWith("MC")) throw new IllegalArgumentException("unknown condition: " + atom);
        String rest = atom.substring(2).trim();
        String[] ops = {">=", "<=", "==", "!=", ">", "<"};
        for (String op : ops) {
            if (rest.startsWith(op)) {
                int c = compareVersions(minecraft, rest.substring(op.length()).trim());
                switch (op) {
                    case ">=": return c >= 0;
                    case "<=": return c <= 0;
                    case "==": return c == 0;
                    case "!=": return c != 0;
                    case ">": return c > 0;
                    default: return c < 0;
                }
            }
        }
        throw new IllegalArgumentException("unknown comparison: " + atom);
    }

    /** Compares dotted version numbers part by part: 1.21.11 > 1.21.2, 26.1 > 1.21.11. */
    public static int compareVersions(String a, String b) {
        String[] x = a.split("\\.");
        String[] y = b.split("\\.");
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? Integer.parseInt(x[i]) : 0;
            int q = i < y.length ? Integer.parseInt(y[i]) : 0;
            if (p != q) return Integer.compare(p, q);
        }
        return 0;
    }
}
