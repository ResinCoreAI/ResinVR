// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.Log;
import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.runtime.PreviewRuntime;
import ai.resincore.resinvr.core.runtime.VrRuntime;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import ai.resincore.resinvr.mc.mixin.CreateWorldScreenInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
//#if MC >= 1.19.4
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
//#endif

/**
 * Hands-free smoke test, enabled with {@code -Dresinvr.test.autoplay=true}: creates a world, captures the
 * VR mirror from the title screen, in the world, after turning the head and with the inventory open,
 * then quits. Screenshots go to the game's screenshots folder as resinvr-*.png.
 */
public final class TestDriver {
    private enum Step { TITLE, CREATE, WORLD, TURN, SHIELD, WALK, INVENTORY, QUIT, DONE }

    private final ResinVrClient client;
    private final boolean enabled = Boolean.getBoolean("resinvr.test.autoplay");
    private Step step = Step.TITLE;
    private int ticks;
    private String pendingShot;

    TestDriver(ResinVrClient client) {
        this.client = client;
        // Uses the Vivecraft API like an add-on, before the game loop starts as add-ons must.
        if (enabled) ai.resincore.resinvr.mc.vivecraft.ApiSelfTest.register();
    }

    public static boolean hiddenWindow() {
        return Boolean.getBoolean("resinvr.test.hidden");
    }

    void onFrame() {}

    void onTick() {
        if (!enabled || step == Step.DONE) return;
        Minecraft mc = Minecraft.getInstance();
        ticks++;
        switch (step) {
            case TITLE:
                // Wait for VR to start too (some loaders start it a tick later), but not forever.
                if (McCompat.screen(mc) instanceof TitleScreen && McCompat.overlay(mc) == null && ticks > 60
                        && (client.isActive() || ticks > 400)) {
                    Log.info("Test title screen: frame limit " + framerateLimit(mc) + ", pause on lost focus "
                            + mc.options.pauseOnLostFocus + ", distortion " + mc.options.screenEffectScale().get());
                    shot("0-title");
                    McCompat.openCreateWorld(mc);
                    next(Step.CREATE);
                } else if (ticks == 1200) {
                    Object screen = McCompat.screen(mc);
                    Log.warn("Test still waiting for the title screen; showing " + (screen == null ? "no screen" : screen.getClass().getName()));
                    pendingShot = "stuck";
                }
                break;
            case CREATE:
                if (McCompat.screen(mc) instanceof CreateWorldScreen && ticks > 20) {
                    CreateWorldScreen screen = (CreateWorldScreen) McCompat.screen(mc);
                    //#if MC >= 1.19.4
                    screen.getUiState().setName("ResinVR Test");
                    screen.getUiState().setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
                    //#endif
                    // (Before 1.19.4 the screen keeps its game mode private; the world step makes the player creative.)
                    ((CreateWorldScreenInvoker) screen).resinvr$onCreate();
                    next(Step.WORLD);
                }
                break;
            case WORLD:
                if (mc.player == null || mc.level == null || McCompat.screen(mc) != null) {
                    ticks = 0;
                } else if (ticks == 100) {
                    // Something to see in each hand: a tool on the right, a special model on the left.
                    mc.player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
                    mc.player.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
                    // The server must agree, or it refuses to raise the shield.
                    IntegratedServer server = mc.getSingleplayerServer();
                    java.util.UUID id = mc.player.getUUID();
                    if (server != null) server.execute(() -> {
                        ServerPlayer p = server.getPlayerList().getPlayer(id);
                        if (p == null) return;
                        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_SWORD));
                        p.setItemInHand(InteractionHand.OFF_HAND, new ItemStack(Items.SHIELD));
                        //#if MC < 1.19.4
                        p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                        //#endif
                    });
                } else if (ticks > 200) {
                    report("in world");
                    ai.resincore.resinvr.mc.vivecraft.ApiSelfTest.report("in world");
                    //#if MC < 26.1
                    cameraCheck(mc);
                    //#endif
                    shot("1-world");
                    next(Step.TURN);
                }
                break;
            case TURN:
                if (ticks <= 30 && client.isActive() && !client.session().isHeadset()) {
                    // Turn the simulated head 60 degrees right and 24 degrees down.
                    client.session().runtime().addLook(Math.toRadians(-2), Math.toRadians(-0.8));
                } else if (ticks > 45) {
                    report("after turning");
                    ai.resincore.resinvr.mc.vivecraft.ApiSelfTest.report("after turning");
                    shot("2-turned");
                    next(Step.SHIELD);
                }
                break;
            case SHIELD:
                // Hold the shield up: the gesture should block with no button, and stop when lowered.
                if (mc.player == null) {
                    next(Step.INVENTORY);
                } else if (ticks == 1) {
                    Log.info("Test shield resting: using=" + mc.player.isUsingItem() + " blocking=" + mc.player.isBlocking());
                    poseHand(PreviewRuntime.TestPose.RAISED);
                } else if (ticks == 25) {
                    Log.info("Test shield raised: using=" + mc.player.isUsingItem() + " blocking=" + mc.player.isBlocking());
                    shot("4-shield");
                    hitFromTheFront(mc);
                } else if (ticks == 30) {
                    poseHand(PreviewRuntime.TestPose.LOWERED);
                } else if (ticks == 40) {
                    Log.info("Test shield lowered: using=" + mc.player.isUsingItem() + " blocking=" + mc.player.isBlocking());
                    // The same hit with the shield down must hurt, and must not pulse.
                    hitFromTheFront(mc);
                    poseHand(null);
                    next(Step.WALK);
                }
                break;
            case WALK:
                // Drop the player from 30 blocks up (creative takes no fall damage): the comfort
                // vignette should close while falling and open again after landing.
                if (mc.player == null) {
                    next(Step.INVENTORY);
                } else if (ticks == 1) {
                    Log.info("Test standing: vignette " + String.format(java.util.Locale.ROOT, "%.2f", client.renderer().vignetteAmount()));
                    liftPlayer(mc, 30);
                } else if (ticks == 18) {
                    Log.info("Test falling: motion " + String.format(java.util.Locale.ROOT, "%.2f", client.motion())
                            + " vignette " + String.format(java.util.Locale.ROOT, "%.2f", client.renderer().vignetteAmount()));
                    shot("5-falling");
                } else if (ticks == 70) {
                    Log.info("Test stopped: vignette " + String.format(java.util.Locale.ROOT, "%.2f", client.renderer().vignetteAmount()));
                    next(Step.INVENTORY);
                }
                break;
            case INVENTORY:
                if (ticks == 1 && mc.player != null) McCompat.setScreen(mc, new InventoryScreen(mc.player));
                if (ticks > 25) {
                    shot("3-inventory");
                    next(Step.QUIT);
                }
                break;
            case QUIT:
                if (ticks > 15) {
                    Log.info("Test run finished, quitting");
                    next(Step.DONE);
                    mc.stop();
                }
                break;
            default:
                break;
        }
    }

    /**
     * Hits the player with an explosion three blocks in front of them, in survival for the moment
     * (creative players take no hits), so a raised shield blocks it.
     */
    private static void hitFromTheFront(Minecraft mc) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) return;
            p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            // Shields guard the way the head faces.
            double yaw = Math.toRadians(p.getYHeadRot());
            net.minecraft.world.phys.Vec3 front = p.getEyePosition().add(-Math.sin(yaw) * 3, 0, Math.cos(yaw) * 3);
            boolean blocking = p.isBlocking();
            //#if MC >= 1.19.4
            net.minecraft.world.damagesource.DamageSource source =
                    new net.minecraft.world.damagesource.DamageSource(p.damageSources().explosion(null, null).typeHolder(), front);
            //#elif MC >= 1.19.3
            // An explosion at a point, which shields block from the front like the newer positioned source.
            net.minecraft.world.damagesource.DamageSource source =
                    net.minecraft.world.damagesource.DamageSource.badRespawnPointExplosion(front);
            //#else
            // Only sources with an entity have a position here: a zombie standing in front (never added to the world).
            net.minecraft.world.entity.monster.Zombie zombie = net.minecraft.world.entity.EntityType.ZOMBIE.create(p.level);
            zombie.setPos(front);
            net.minecraft.world.damagesource.DamageSource source = net.minecraft.world.damagesource.DamageSource.mobAttack(zombie);
            //#endif
            float healthBefore = p.getHealth();
            //#if MC >= 1.21.2
            p.hurtServer((net.minecraft.server.level.ServerLevel) p.level(), source, 4);
            //#else
            p.hurt(source, 4);
            //#endif
            Log.info("Test shield hit from the front: server blocking " + blocking + ", health " + healthBefore + " -> " + p.getHealth());
            p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
        });
    }

    /** Moves the player straight up on the server, not flying, so they fall. */
    private static void liftPlayer(Minecraft mc, double height) {
        IntegratedServer server = mc.getSingleplayerServer();
        if (server == null || mc.player == null) return;
        java.util.UUID id = mc.player.getUUID();
        server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) return;
            p.getAbilities().flying = false;
            p.onUpdateAbilities();
            p.teleportTo(p.getX(), p.getY() + height, p.getZ());
        });
    }

    private static int framerateLimit(Minecraft mc) {
        //#if MC >= 1.21.2
        return mc.getFramerateLimitTracker().getFramerateLimit();
        //#else
        return ((ai.resincore.resinvr.mc.mixin.MinecraftAccessor) mc).resinvr$getFramerateLimit();
        //#endif
    }

    /** Holds the simulated shield hand in a pose; null lets it go. */
    private void poseHand(PreviewRuntime.TestPose pose) {
        Minecraft mc = Minecraft.getInstance();
        VrRuntime runtime = client.isActive() ? client.session().runtime() : null;
        if (!(runtime instanceof PreviewRuntime) || mc.player == null) return;
        ((PreviewRuntime) runtime).poseHand(pose == null ? null : ResinVrClient.controllerFor(mc.player, InteractionHand.OFF_HAND), pose);
    }

    private void next(Step s) {
        step = s;
        ticks = 0;
    }

    private void shot(String name) {
        pendingShot = name;
    }

    private void report(String when) {
        VrSession s = client.session();
        if (!s.isActive() || s.frame() == null) {
            Log.info("Test " + when + ": VR not active - " + s.status());
            return;
        }
        Pose head = s.head();
        Minecraft mc = Minecraft.getInstance();
        Log.info(String.format(java.util.Locale.ROOT,
                "Test %s: runtime=%s eyes=%dx%d headOffset=%s headYaw=%.1f player yRot=%.1f xRot=%.1f hit=%s",
                when, s.runtime().displayName(), s.runtime().eyeWidth(), s.runtime().eyeHeight(),
                head.position, Math.toDegrees(head.orientation.yaw()),
                mc.player != null ? mc.player.getYRot() : 0f, mc.player != null ? mc.player.getXRot() : 0f,
                mc.hitResult != null ? mc.hitResult.getType() + "@" + mc.hitResult.getLocation() : "none"));
    }

    //#if MC < 26.1
    /**
     * The VR camera's rotation against the one vanilla gives the same angles: 1.0 when they agree. Particles and
     * name tags turn to face the camera with it, so a mismatch shows them back to front.
     */
    private static void cameraCheck(Minecraft mc) {
        net.minecraft.client.Camera cam = mc.gameRenderer.getMainCamera();
        net.minecraft.client.Camera vanilla = new net.minecraft.client.Camera();
        //#if MC >= 1.21.11
        ((ai.resincore.resinvr.mc.mixin.CameraInvoker) vanilla).resinvr$setRotation(cam.yRot(), cam.xRot());
        //#else
        ((ai.resincore.resinvr.mc.mixin.CameraInvoker) vanilla).resinvr$setRotation(cam.getYRot(), cam.getXRot());
        //#endif
        //#if MC >= 1.19.3
        double match = Math.abs(cam.rotation().dot(vanilla.rotation()));
        //#else
        com.mojang.math.Quaternion a = cam.rotation(), b = vanilla.rotation();
        double match = Math.abs(a.i() * b.i() + a.j() * b.j() + a.k() * b.k() + a.r() * b.r());
        //#endif
        Log.info(String.format(java.util.Locale.ROOT, "Test camera rotation matches vanilla: %.4f", match));
    }
    //#endif

    /** End of GameRenderer.render: the window target holds the finished mirror image. */
    void afterFrame() {
        if (pendingShot == null) return;
        String name = "resinvr-" + pendingShot + ".png";
        pendingShot = null;
        Minecraft mc = Minecraft.getInstance();
        //#if MC >= 1.21.6
        Screenshot.grab(mc.gameDirectory, name, McCompat.mainTarget(mc), 1, msg -> Log.info("Test screenshot: " + msg.getString()));
        //#else
        Screenshot.grab(mc.gameDirectory, name, McCompat.mainTarget(mc), msg -> Log.info("Test screenshot: " + msg.getString()));
        //#endif
    }
}
