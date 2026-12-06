// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.mixin;

import net.minecraft.client.MouseHandler;
//#if MC >= 1.21.9
import net.minecraft.client.input.MouseButtonInfo;
//#endif
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

@Mixin(MouseHandler.class)
public interface MouseHandlerInvoker {
    //#if MC >= 26.3
    @Invoker("onMove")
    void resinvr$onMove(long window, double x, double y, double xrel, double yrel);
    //#else
    @Invoker("onMove")
    void resinvr$onMove(long window, double x, double y);
    //#endif

    //#if MC >= 1.21.9
    @Invoker("onButton")
    void resinvr$onButton(long window, MouseButtonInfo button, int action);
    //#else
    @Invoker("onPress")
    void resinvr$onPress(long window, int button, int action, int modifiers);
    //#endif
}
