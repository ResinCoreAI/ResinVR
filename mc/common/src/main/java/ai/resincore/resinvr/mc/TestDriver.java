// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.Log;
import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.mc.mixin.CreateWorldScreenInvoker;
import net.minecraft.client.Minecraft;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;

/**
 * Hands-free smoke test, enabled with {@code -Dresinvr.test.autoplay=true}: creates a world, captures the
 * VR mirror from the title screen, in the world, after turning the head and with the inventory open,
 * then quits. Screenshots go to the game's screenshots folder as resinvr-*.png.
 */
public final class TestDriver {
    private enum Step { TITLE, CREATE, WORLD, TURN, INVENTORY, QUIT, DONE }

    private final ResinVrClient client;
    private final boolean enabled = Boolean.getBoolean("resinvr.test.autoplay");
    private Step step = Step.TITLE;
    private int ticks;
    private String pendingShot;

    TestDriver(ResinVrClient client) {
        this.client = client;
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
                if (McCompat.screen(mc) instanceof TitleScreen && McCompat.overlay(mc) == null && ticks > 60) {
                    shot("0-title");
                    McCompat.openCreateWorld(mc);
                    next(Step.CREATE);
                }
                break;
            case CREATE:
                if (McCompat.screen(mc) instanceof CreateWorldScreen && ticks > 20) {
                    CreateWorldScreen screen = (CreateWorldScreen) McCompat.screen(mc);
                    screen.getUiState().setName("ResinVR Test");
                    screen.getUiState().setGameMode(WorldCreationUiState.SelectedGameMode.CREATIVE);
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
                } else if (ticks > 200) {
                    report("in world");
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
                    shot("2-turned");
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
