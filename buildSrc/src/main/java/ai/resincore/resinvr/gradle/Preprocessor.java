// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.gradle;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * ResinVR's source preprocessor: one Minecraft source tree serves many versions and loaders.
 *
 * <pre>
 * //#file MC &gt;= 1.21.2            whole file only for these targets (before the first type)
 * //#if MC &gt;= 1.21.2 &amp;&amp; FABRIC
 *     code for those targets
 * //#elif MC &gt;= 1.21
 *     ...
 * //#else
 *     ...
 * //#endif
 * </pre>
 * Lines of inactive branches become empty, so line numbers in errors and stack traces stay the same.
 */
public final class Preprocessor {
    private final Conditions conditions;

    public Preprocessor(Conditions conditions) {
        this.conditions = conditions;
    }

    /** The processed lines, or null when a {@code //#file} condition leaves the file out. */
    public List<String> process(List<String> lines, String where) {
        List<String> out = new ArrayList<>(lines.size());
        // Each level: [parent active, this branch active, some branch taken]
        Deque<boolean[]> stack = new ArrayDeque<>();
        boolean active = true;
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i);
            String t = line.trim();
            String at = where + ":" + (i + 1);
            if (t.startsWith("//#file ")) {
                if (!conditions.test(t.substring(8))) return null;
                out.add("");
            } else if (t.startsWith("//#if ")) {
                boolean take = active && conditions.test(t.substring(6));
                stack.push(new boolean[]{active, take, take});
                active = take;
                out.add("");
            } else if (t.startsWith("//#elif ")) {
                boolean[] level = level(stack, at);
                boolean take = level[0] && !level[2] && conditions.test(t.substring(8));
                level[1] = take;
                level[2] |= take;
                active = take;
                out.add("");
            } else if (t.equals("//#else")) {
                boolean[] level = level(stack, at);
                boolean take = level[0] && !level[2];
                level[1] = take;
                level[2] = true;
                active = take;
                out.add("");
            } else if (t.equals("//#endif")) {
                boolean[] level = stack.pop();
                active = level[0];
                out.add("");
            } else if (t.startsWith("//#")) {
                throw new IllegalArgumentException(at + ": unknown directive " + t);
            } else {
                out.add(active ? line : "");
            }
        }
        if (!stack.isEmpty()) throw new IllegalArgumentException(where + ": missing //#endif");
        return out;
    }

    private static boolean[] level(Deque<boolean[]> stack, String at) {
        if (stack.isEmpty()) throw new IllegalArgumentException(at + ": //#elif or //#else without //#if");
        return stack.peek();
    }
}
