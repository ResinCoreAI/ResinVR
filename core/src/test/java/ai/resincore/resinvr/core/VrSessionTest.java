// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

import ai.resincore.resinvr.core.config.VrConfig;
import ai.resincore.resinvr.core.runtime.RuntimeProvider;
import ai.resincore.resinvr.core.runtime.VrException;
import ai.resincore.resinvr.core.runtime.VrRuntime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class VrSessionTest {
    private final String osVersion = System.getProperty("os.version");
    private final List<String> tried = new ArrayList<>();

    @AfterEach
    void restore() {
        System.setProperty("os.version", osVersion);
        System.clearProperty("resinvr.provider");
    }

    private RuntimeProvider noHeadset(String name) {
        return new RuntimeProvider() {
            @Override public String name() { return name; }
            @Override public VrRuntime create() throws VrException {
                tried.add(name);
                throw new VrException("no headset");
            }
        };
    }

    @Test
    void desktopFallsBackToPreview() {
        System.setProperty("os.version", "10.0");
        VrSession s = new VrSession(new VrConfig());
        s.addProvider(noHeadset("OpenXR"));
        assertTrue(s.start(true));
        assertFalse(s.isHeadset());
        s.stop("test");
    }

    @Test
    void standaloneHeadsetNeverUsesPreview() {
        System.setProperty("os.version", "Android-12");
        VrSession s = new VrSession(new VrConfig());
        s.addProvider(noHeadset("OpenXR"));
        assertFalse(s.start(true));
        assertFalse(s.isActive());
    }

    @Test
    void providerPropertyPicksOne() {
        System.setProperty("resinvr.provider", "openxr");
        VrSession s = new VrSession(new VrConfig());
        s.addProvider(noHeadset("Other"));
        s.addProvider(noHeadset("OpenXR"));
        s.start(false);
        assertEquals(java.util.Collections.singletonList("OpenXR"), tried);
    }
}
