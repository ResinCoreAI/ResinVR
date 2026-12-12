// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
//#file MC >= 26.1
package ai.resincore.resinvr.mc.mixin;

import ai.resincore.resinvr.core.math.MinecraftAngles;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.mc.ResinVrClient;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Puts the camera at the tracked head while the frame is set up (culling and what gets extracted);
 * each eye then moves it a little further while drawing. Minecraft's camera rotation uses the OpenXR
 * convention (looks down -Z, +Y up), so the orientation is copied in as it is.
 */
@Mixin(Camera.class)
public abstract class CameraVrMixin {
    @Shadow private Vec3 position;
    @Shadow @Final private Quaternionf rotation;
    @Shadow @Final private Vector3f forwards;
    @Shadow @Final private Vector3f up;
    @Shadow @Final private Vector3f left;
    @Shadow private float xRot;
    @Shadow private float yRot;
    @Shadow private float depthFar;
    @Shadow private int matrixPropertiesDirty;

    @Shadow
    protected abstract void setPosition(Vec3 pos);

    @Inject(method = "update", at = @At(value = "INVOKE", shift = At.Shift.AFTER,
            target = "Lnet/minecraft/client/Camera;alignWithEntity(F)V"))
    private void resinvr$headPose(DeltaTracker deltaTracker, CallbackInfo ci) {
        ResinVrClient vr = ResinVrClient.get();
        Pose pose = vr == null ? null : vr.cameraHeadPose();
        if (pose == null) return;
        setPosition(position.add(pose.position.x, pose.position.y, pose.position.z));
        rotation.set((float) pose.orientation.x, (float) pose.orientation.y, (float) pose.orientation.z, (float) pose.orientation.w);
        forwards.set(0, 0, -1).rotate(rotation);
        up.set(0, 1, 0).rotate(rotation);
        left.set(-1, 0, 0).rotate(rotation);
        ai.resincore.resinvr.core.math.Vec3 f = pose.forward();
        yRot = MinecraftAngles.yRot(f);
        xRot = MinecraftAngles.xRot(f);
        matrixPropertiesDirty |= 3;
    }

    //#if MC >= 26.4
    /** Culls with a view wide enough for both eyes (26.4 builds the culling projection inside createCullFrustum). */
    @ModifyArg(method = "createCullFrustum", index = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/renderer/culling/Frustum;<init>(Lorg/joml/Matrix4fc;Lorg/joml/Matrix4f;)V"))
    private Matrix4f resinvr$cullBothEyes(Matrix4f projection) {
        ResinVrClient vr = ResinVrClient.get();
        Matrix4f m = vr == null ? null : vr.cullingProjection(depthFar, false);
        return m != null ? m : projection;
    }
    //#else
    /** Culls with a view wide enough for both eyes. */
    @Inject(method = "createProjectionMatrixForCulling", at = @At("RETURN"), cancellable = true)
    private void resinvr$cullBothEyes(CallbackInfoReturnable<Matrix4f> cir) {
        ResinVrClient vr = ResinVrClient.get();
        if (vr == null) return;
        //#if MC >= 26.2
        Matrix4f m = vr.cullingProjection(depthFar, RenderSystem.getDevice().getDeviceInfo().isZZeroToOne());
        //#else
        Matrix4f m = vr.cullingProjection(depthFar, false);
        //#endif
        if (m != null) cir.setReturnValue(m);
    }
    //#endif
}
