// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.gradle;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PreprocessorTest {
    private static List<String> run(String mc, String loader, String... lines) {
        return new Preprocessor(new Conditions(mc, loader)).process(Arrays.asList(lines), "Test.java");
    }

    @Test
    void versions() {
        assertTrue(Conditions.compareVersions("1.21.11", "1.21.2") > 0);
        assertTrue(Conditions.compareVersions("26.1", "1.21.11") > 0);
        assertEquals(0, Conditions.compareVersions("1.21", "1.21.0"));
        Conditions c = new Conditions("1.21.4", "neoforge");
        assertTrue(c.test("MC >= 1.21.2 && MC < 1.21.5"));
        assertTrue(c.test("FABRIC || NEOFORGE"));
        assertFalse(c.test("!NEOFORGE"));
    }

    @Test
    void branches() {
        String[] src = {"a", "//#if MC >= 1.21.2", "b", "//#elif MC >= 1.21", "c", "//#else", "d", "//#endif", "e"};
        assertEquals(Arrays.asList("a", "", "b", "", "", "", "", "", "e"), run("1.21.4", "fabric", src));
        assertEquals(Arrays.asList("a", "", "", "", "c", "", "", "", "e"), run("1.21.1", "fabric", src));
        assertEquals(Arrays.asList("a", "", "", "", "", "", "d", "", "e"), run("1.20.1", "fabric", src));
    }

    @Test
    void nestedInsideInactive() {
        String[] src = {"//#if FORGE", "//#if MC >= 1.0", "x", "//#endif", "//#else", "y", "//#endif"};
        assertEquals(Arrays.asList("", "", "", "", "", "y", ""), run("1.21.1", "fabric", src));
    }

    @Test
    void wholeFile() {
        assertNull(run("1.21.1", "fabric", "//#file MC >= 1.21.2", "class A {}"));
        assertNotNull(run("1.21.4", "fabric", "//#file MC >= 1.21.2", "class A {}"));
    }
}
