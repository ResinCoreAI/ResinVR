// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.vivecraft;

import ai.resincore.resinvr.core.Log;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.vivecraft.api.VRAPI;
import org.vivecraft.api.client.Tracker;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.client.VRRenderingAPI;
import org.vivecraft.api.client.data.OpenKeyboardContext;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRBodyPartData;
import org.vivecraft.api.data.VRPose;
import org.vivecraft.api.data.VRPoseHistory;
import org.vivecraft.api.server.VRServerAPI;

import java.util.Locale;
import java.util.UUID;

/**
 * For the hands-free smoke test: uses the Vivecraft API the way an add-on would (only through
 * {@code org.vivecraft.api}) and logs what it answers.
 */
public final class ApiSelfTest {
    private static int tickActive, tickInactive, frameActive;

    private ApiSelfTest() {}

    /** Registers two trackers, as an add-on would in its client initializer. */
    public static void register() {
        VRClientAPI.instance().addClientRegistrationHandler(event -> event.registerTrackers(
                tracker(Tracker.ProcessType.PER_TICK), tracker(Tracker.ProcessType.PER_FRAME)));
    }

    private static Tracker tracker(Tracker.ProcessType type) {
        return new Tracker() {
            @Override public ProcessType processType() { return type; }

            @Override public boolean isActive(@Nullable LocalPlayer player) { return player != null; }

            @Override
            public void activeProcess(@Nullable LocalPlayer player) {
                if (type == ProcessType.PER_TICK) tickActive++;
                else frameActive++;
            }

            @Override
            public void inactiveProcess(@Nullable LocalPlayer player) {
                if (type == ProcessType.PER_TICK) tickInactive++;
            }
        };
    }

    private static String v(@Nullable Vec3 p) {
        return p == null ? "null" : String.format(Locale.ROOT, "(%.2f, %.2f, %.2f)", p.x, p.y, p.z);
    }

    private static String part(@Nullable VRBodyPartData d) {
        return d == null ? "null" : v(d.getPos()) + " dir " + v(d.getDir())
                + String.format(Locale.ROOT, " yaw %.0f pitch %.0f", Math.toDegrees(d.getYaw()), Math.toDegrees(d.getPitch()));
    }

    /** Logs the API's view of the local player, then asks the integrated server the same. */
    public static void report(String when) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;
        VRAPI api = VRAPI.instance();
        VRClientAPI client = VRClientAPI.instance();
        VRRenderingAPI render = VRRenderingAPI.instance();
        Log.info("Vivecraft API " + when + ": isVRPlayer=" + api.isVRPlayer(player) + " isVRActive=" + client.isVRActive()
                + " fbt=" + client.getFBTMode() + " seated=" + client.isSeated() + " leftHanded=" + client.isLeftHanded()
                + " scale=" + client.getWorldScale() + " pass=" + render.getCurrentRenderPass()
                + " trackers tick/inactive/frame=" + tickActive + "/" + tickInactive + "/" + frameActive);
        VRPose pose = client.getPreTickWorldPose();
        Log.info("Vivecraft API " + when + ": player eyes " + v(player.getEyePosition()));
        Log.info("Vivecraft API " + when + ": head " + (pose == null ? "null" : part(pose.getHead())));
        Log.info("Vivecraft API " + when + ": main hand " + (pose == null ? "null" : part(pose.getMainHand())));
        Log.info("Vivecraft API " + when + ": off hand " + (pose == null ? "null" : part(pose.getOffHand()))
                + ", left foot " + (pose == null ? "-" : String.valueOf(pose.getBodyPartData(VRBodyPart.LEFT_FOOT))));
        VRPoseHistory history = client.getHistoricalVRPoses();
        if (history != null) {
            Log.info("Vivecraft API " + when + ": history " + history.ticksOfHistory() + " ticks, head moved "
                    + v(history.netMovement(VRBodyPart.HEAD, 20)) + " (player-relative " + v(history.netMovement(VRBodyPart.HEAD, 20, true))
                    + "), head speed " + String.format(Locale.ROOT, "%.3f", history.averageSpeed(VRBodyPart.HEAD, 20)) + " blocks/tick");
            try {
                history.getHistoricalData(201);
                Log.warn("Vivecraft API: getHistoricalData(201) should have thrown");
            } catch (IllegalArgumentException expected) {
                // As documented.
            }
        }
        Log.info("Vivecraft API " + when + ": hand render pos " + v(render.getHandRenderPos(net.minecraft.world.InteractionHand.MAIN_HAND)));
        client.triggerHapticPulse(VRBodyPart.MAIN_HAND, 0.1f);
        client.openKeyboard(OpenKeyboardContext.FORCE);

        IntegratedServer server = mc.getSingleplayerServer();
        UUID id = player.getUUID();
        if (server != null) server.execute(() -> {
            ServerPlayer p = server.getPlayerList().getPlayer(id);
            if (p == null) return;
            VRPose serverPose = VRAPI.instance().getVRPose(p);
            Log.info("Vivecraft API on the server " + when + ": isVRPlayer=" + VRAPI.instance().isVRPlayer(p)
                    + " head " + (serverPose == null ? "null" : v(serverPose.getHead().getPos())));
            VRServerAPI.instance().sendHapticPulse(p, VRBodyPart.OFF_HAND, 0.05f);
        });
    }
}
