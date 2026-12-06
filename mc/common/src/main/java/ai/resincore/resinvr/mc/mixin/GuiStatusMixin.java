// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.mc.ResinVrClient;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Gui;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.util.FormattedCharSequence;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

/** Status line (preview notice, "no headset found", ...) on top of every HUD and menu. */
//#if MC >= 26.2
@Mixin(Gui.class)
//#else
@Mixin(net.minecraft.client.renderer.GameRenderer.class)
//#endif
public abstract class GuiStatusMixin {
    //#if MC >= 26.2
    @Inject(method = "extractRenderState", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Hud;extractDeferredSubtitles()V"))
    //#else
    @Inject(method = "extractGui", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/Gui;extractDeferredSubtitles()V"))
    //#endif
    private void resinvr$status(DeltaTracker deltaTracker, boolean shouldRenderLevel, boolean resourcesLoaded, CallbackInfo ci,
                                @Local GuiGraphicsExtractor graphics) {
        ResinVrClient vr = ResinVrClient.get();
        String line = vr == null ? null : vr.statusLine();
        if (line == null) return;
        Minecraft mc = Minecraft.getInstance();
        int width = graphics.guiWidth() - 8;
        List<FormattedCharSequence> lines = mc.font.split(FormattedText.of(line), width);
        graphics.nextStratum();
        graphics.fill(0, 0, graphics.guiWidth(), 6 + lines.size() * 9, 0xA0000000);
        for (int i = 0; i < lines.size(); i++) graphics.text(mc.font, lines.get(i), 4, 4 + i * 9, 0xFFFFD27A, false);
    }
}
