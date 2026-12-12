// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.input.Action;
import ai.resincore.resinvr.core.input.GameInput;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.runtime.Hand;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The right controller as a pointer: it picks blocks and entities in the world in place of the
 * crosshair, and moves the mouse over menus shown on the GUI panel.
 */
public final class ControllerPointer {
    private static final double MENU_RAY = 6.0;

    private final ResinVrClient client;
    private boolean laser;
    private ai.resincore.resinvr.core.math.Vec3 laserStart = ai.resincore.resinvr.core.math.Vec3.ZERO;
    private ai.resincore.resinvr.core.math.Vec3 laserEnd = ai.resincore.resinvr.core.math.Vec3.ZERO;
    private boolean menuHit;
    private double menuX;
    private double menuY;

    ControllerPointer(ResinVrClient client) {
        this.client = client;
    }

    public boolean hasLaser() { return laser; }

    /** World-relative (offset from the player's eyes). */
    public ai.resincore.resinvr.core.math.Vec3 laserStart() { return laserStart; }

    public ai.resincore.resinvr.core.math.Vec3 laserEnd() { return laserEnd; }

    /** GameRenderer.pick (Minecraft.pick from 26.1 on): replaces the head's crosshair target with what the right controller points at. */
    public void pick(float partialTick) {
        ai.resincore.resinvr.mc.vivecraft.ClientBridge.INSTANCE.setPartialTick(partialTick);
        laser = false;
        if (!client.isActive() || !client.session().shouldRender()) return;
        Minecraft mc = Minecraft.getInstance();
        VrSession s = client.session();
        Entity entity = mc.getCameraEntity();
        if (entity == null || mc.player == null || mc.level == null || McCompat.screen(mc) != null) return;
        if (!s.controller(Hand.RIGHT).active) return;

        Pose aim = s.aim(Hand.RIGHT);
        Vec3 eye = entity.getEyePosition(partialTick);
        Vec3 origin = eye.add(aim.position.x, aim.position.y, aim.position.z);
        ai.resincore.resinvr.core.math.Vec3 f = aim.forward();
        Vec3 dir = new Vec3(f.x, f.y, f.z);
        //#if MC >= 1.20.5
        double blockRange = mc.player.blockInteractionRange();
        double entityRange = mc.player.entityInteractionRange();
        //#else
        // Before 1.20.5 the reach comes from the game mode: 4.5 blocks (5 in creative), entities 3 (6 in creative).
        double blockRange = mc.gameMode == null ? 4.5 : mc.gameMode.getPickRange();
        double entityRange = mc.gameMode != null && mc.gameMode.hasFarPickRange() ? 6.0 : 3.0;
        //#endif
        double reach = Math.max(blockRange, entityRange);
        Vec3 end = origin.add(dir.scale(reach));

        BlockHitResult block = mc.level.clip(new ClipContext(origin, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, entity));
        double blockDist2 = block.getType() == HitResult.Type.MISS ? reach * reach : block.getLocation().distanceToSqr(origin);
        AABB box = new AABB(origin, end).inflate(1.0);
        EntityHitResult hitEntity = ProjectileUtil.getEntityHitResult(entity, origin, end, box,
                e -> !e.isSpectator() && e.isPickable(), blockDist2);

        // The server measures reach from the eyes, so targets must also be in range from there.
        HitResult result;
        if (hitEntity != null && hitEntity.getLocation().distanceToSqr(origin) < blockDist2
                && hitEntity.getLocation().distanceToSqr(eye) <= entityRange * entityRange) {
            result = hitEntity;
        } else if (block.getType() != HitResult.Type.MISS && block.getLocation().distanceToSqr(eye) <= blockRange * blockRange) {
            result = block;
        } else {
            //#if MC >= 1.19.4
            result = BlockHitResult.miss(end, nearest(dir), BlockPos.containing(end));
            //#else
            result = BlockHitResult.miss(end, nearest(dir), new BlockPos(end));
            //#endif
        }
        mc.hitResult = result;
        mc.crosshairPickEntity = result instanceof EntityHitResult ? ((EntityHitResult) result).getEntity() : null;

        Vec3 hit = result.getType() == HitResult.Type.MISS ? end : result.getLocation();
        laserStart = aim.position;
        laserEnd = new ai.resincore.resinvr.core.math.Vec3(hit.x - eye.x, hit.y - eye.y, hit.z - eye.z);
        laser = true;
    }

    /** End of a VR frame: points the right controller at the GUI panel while a menu is open. */
    void updateMenuPointer(Minecraft mc) {
        menuHit = false;
        boolean menu = McCompat.screen(mc) != null || mc.level == null;
        if (!menu) return;
        laser = false;
        VrSession s = client.session();
        if (!s.controller(Hand.RIGHT).active) return;
        StereoRenderer r = client.renderer();
        Pose aim = s.aim(Hand.RIGHT);
        ai.resincore.resinvr.core.math.Vec3 o = aim.position;
        ai.resincore.resinvr.core.math.Vec3 d = aim.forward();
        Quat rot = r.panelRotation();
        ai.resincore.resinvr.core.math.Vec3 n = rot.rotate(new ai.resincore.resinvr.core.math.Vec3(0, 0, 1));
        double denom = d.dot(n);
        laserStart = o;
        laserEnd = o.add(d.scale(MENU_RAY));
        laser = true;
        if (denom >= -1e-6) return; // pointing away from the panel
        double t = r.panelCenter().sub(o).dot(n) / denom;
        if (t <= 0 || t > MENU_RAY) return;
        ai.resincore.resinvr.core.math.Vec3 p = o.add(d.scale(t));
        ai.resincore.resinvr.core.math.Vec3 local = rot.conjugate().rotate(p.sub(r.panelCenter()));
        double u = local.x / r.panelWidth() + 0.5;
        double vTop = 0.5 - local.y / r.panelHeight();
        laserEnd = p;
        if (u < 0 || u > 1 || vTop < 0 || vTop > 1) return;
        menuHit = true;
        menuX = u * mc.getWindow().getScreenWidth();
        menuY = vTop * mc.getWindow().getScreenHeight();
        // On a headset the controller is the mouse. The desktop preview keeps the real mouse.
        if (s.isHeadset()) {
            McCompat.mouseMove(mc, menuX, menuY);
        }
    }

    /** Minecraft.tick while a menu is open: trigger = left click, grip = right click, menu button = back. */
    void handleMenuInput(GameInput in) {
        Minecraft mc = Minecraft.getInstance();
        Screen screen = McCompat.screen(mc);
        if (screen == null) return;
        if (client.session().isHeadset() && menuHit) {
            if (in.pressed.contains(Action.ATTACK)) McCompat.mouseButton(mc, false, true);
            if (in.released.contains(Action.ATTACK)) McCompat.mouseButton(mc, false, false);
            if (in.pressed.contains(Action.USE)) McCompat.mouseButton(mc, true, true);
            if (in.released.contains(Action.USE)) McCompat.mouseButton(mc, true, false);
        }
        if ((in.pressed.contains(Action.PAUSE) || in.pressed.contains(Action.INVENTORY)) && screen.shouldCloseOnEsc()) {
            screen.onClose();
        }
    }

    private static Direction nearest(Vec3 d) {
        //#if MC >= 1.21.2
        return Direction.getApproximateNearest(d.x, d.y, d.z);
        //#else
        return Direction.getNearest(d.x, d.y, d.z);
        //#endif
    }
}
