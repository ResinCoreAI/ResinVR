// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.body.HeldItem;
import ai.resincore.resinvr.core.body.SkinArm;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import ai.resincore.resinvr.core.runtime.Hand;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.HumanoidArm;
//#if MC >= 1.19.4
import net.minecraft.world.item.ItemDisplayContext;
//#else
import net.minecraft.client.renderer.block.model.ItemTransforms;
//#endif
import net.minecraft.world.item.ItemStack;
import org.joml.Quaternionf;
//#if MC >= 1.21.9
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
//#else
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
//#endif

/**
 * Draws the items in the player's hands at the controllers, in place of vanilla's first-person
 * hands. It is called with the pose stack vanilla prepares for the hand, which is in view space
 * (the eye at the origin, looking down -Z).
 */
public final class HandItems {
    private HandItems() {}

    //#if MC >= 1.21.9
    public static void render(PoseStack pose, SubmitNodeCollector out, int light) {
    //#else
    public static void render(ItemInHandRenderer renderer, PoseStack pose, MultiBufferSource.BufferSource out, int light) {
    //#endif
        try {
            //#if MC >= 1.21.9
            draw(pose, out, light);
            //#else
            draw(renderer, pose, out, light);
            //#endif
        } finally {
            // Vanilla's own hand drawing ends by flushing the buffers (up to 26.1).
            //#if MC < 1.21.9
            out.endBatch();
            //#elif MC < 26.2
            Minecraft.getInstance().renderBuffers().bufferSource().endBatch();
            //#endif
        }
    }

    //#if MC >= 1.21.9
    private static void draw(PoseStack pose, SubmitNodeCollector out, int light) {
    //#else
    private static void draw(ItemInHandRenderer renderer, PoseStack pose, MultiBufferSource.BufferSource out, int light) {
    //#endif
        ResinVrClient vr = ResinVrClient.get();
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (vr == null || player == null) return;
        int eye = vr.renderer().currentEye();
        if (eye < 0) return;
        VrSession s = vr.session();
        Pose eyePose = s.eye(eye);
        Quat toView = eyePose.orientation.conjugate();
        McCompat.Skin skin = McCompat.playerSkin(mc);
        boolean slim = skin != null && skin.slim();

        for (Hand hand : Hand.values()) {
            if (!s.controller(hand).active) continue;
            HumanoidArm arm = hand == Hand.RIGHT ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
            ItemStack stack = player.getMainArm() == arm ? player.getMainHandItem() : player.getOffhandItem();
            if (stack.isEmpty()) continue;
            boolean left = hand == Hand.LEFT;

            HeldItem.Placement p = HeldItem.placement(hand, slim, SkinArm.armFrame(s.grip(hand)), 1);
            Vec3 at = toView.rotate(p.position.sub(eyePose.position));
            Quat rot = toView.mul(p.rotation).normalize();
            float k = (float) p.scale;
            pose.pushPose();
            pose.translate((float) at.x, (float) at.y, (float) at.z);
            rotate(pose, new Quaternionf((float) rot.x, (float) rot.y, (float) rot.z, (float) rot.w));
            pose.scale(k, k, k);
            // From here on, the same steps vanilla takes for an item in a character's hand.
            rotate(pose, new Quaternionf().rotationX((float) Math.toRadians(-90)));
            rotate(pose, new Quaternionf().rotationY((float) Math.PI));
            pose.translate((left ? -1 : 1) / 16.0F, 0.125F, -0.625F);
            //#if MC >= 1.19.4
            ItemDisplayContext context = left ? ItemDisplayContext.THIRD_PERSON_LEFT_HAND : ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
            //#else
            ItemTransforms.TransformType context = left ? ItemTransforms.TransformType.THIRD_PERSON_LEFT_HAND : ItemTransforms.TransformType.THIRD_PERSON_RIGHT_HAND;
            //#endif
            int seed = player.getId() + context.ordinal();
            //#if MC >= 1.21.9
            // A new state per item: the newer versions draw later from what was submitted.
            ItemStackRenderState state = new ItemStackRenderState();
            mc.getItemModelResolver().updateForTopItem(state, stack, context, player.level(), player, seed);
            state.submit(pose, out, light, OverlayTexture.NO_OVERLAY, 0);
            //#elif MC >= 1.21.5
            renderer.renderItem(player, stack, context, pose, out, light);
            //#else
            renderer.renderItem(player, stack, context, left, pose, out, light);
            //#endif
            pose.popPose();
        }
    }

    private static void rotate(PoseStack pose, Quaternionf q) {
        //#if MC >= 26.3
        pose.rotate(q);
        //#elif MC >= 1.19.3
        pose.mulPose(q);
        //#else
        pose.mulPose(new com.mojang.math.Quaternion(q.x, q.y, q.z, q.w));
        //#endif
    }
}
