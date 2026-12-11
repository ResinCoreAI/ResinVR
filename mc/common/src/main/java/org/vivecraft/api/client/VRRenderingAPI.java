// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
// The type and member names follow the public Vivecraft API documentation
// (https://vivecraft.github.io/javadoc/), so add-ons written for it run on Resin VR.
// The code is Resin VR's own.
package org.vivecraft.api.client;

import ai.resincore.resinvr.mc.vivecraft.ClientBridge;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.vivecraft.api.client.data.RenderPass;

/** Render-time queries. Only meaningful while the game is drawing. */
public interface VRRenderingAPI {
    static VRRenderingAPI instance() { return ClientBridge.INSTANCE; }

    boolean isVanillaRenderPass();

    RenderPass getCurrentRenderPass();

    boolean isFirstRenderPass();

    Matrix4f getRenderPassMatrix(RenderPass pass);

    Vec3 getHandRenderPos(InteractionHand hand);

    void setupRenderingAtHand(InteractionHand hand, PoseStack stack);

    void setupRenderingAtHand(InteractionHand hand, Matrix4f matrix);
}
