// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC < 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.core.math.MinecraftAngles;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.mc.ResinVrClient;
import net.minecraft.client.Camera;
import net.minecraft.world.entity.Entity;
//#if MC >= 1.21.11
import net.minecraft.world.level.Level;
//#else
import net.minecraft.world.level.BlockGetter;
//#endif
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Puts the camera at the tracked eye. Minecraft's camera rotation already uses the OpenXR convention
 * (camera looks down -Z, +Y up), so the eye orientation is copied in as it is.
 */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow private Vec3 position;
    @Shadow @Final private Quaternionf rotation;
    @Shadow @Final private Vector3f forwards;
    @Shadow @Final private Vector3f up;
    @Shadow @Final private Vector3f left;
    @Shadow private float xRot;
    @Shadow private float yRot;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "setup", at = @At("TAIL"))
    //#if MC >= 1.21.11
    private void resinvr$vrPose(Level level,
    //#else
    private void resinvr$vrPose(BlockGetter level,
    //#endif
                                 Entity entity, boolean detached, boolean thirdPersonReverse,
                                 float partialTick, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        Pose pose = vr == null ? null : vr.cameraPose();
        if (pose == null) return;
        setPosition(position.add(pose.position.x, pose.position.y, pose.position.z));
        rotation.set((float) pose.orientation.x, (float) pose.orientation.y, (float) pose.orientation.z, (float) pose.orientation.w);
        forwards.set(0, 0, -1).rotate(rotation);
        up.set(0, 1, 0).rotate(rotation);
        left.set(-1, 0, 0).rotate(rotation);
        ai.resincore.resinvr.core.math.Vec3 f = pose.forward();
        yRot = MinecraftAngles.yRot(f);
        xRot = MinecraftAngles.xRot(f);
    }
}
