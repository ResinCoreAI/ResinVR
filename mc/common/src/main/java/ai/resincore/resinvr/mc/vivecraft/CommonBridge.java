// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.vivecraft;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.jetbrains.annotations.Nullable;
import org.vivecraft.api.VRAPI;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRPose;
import org.vivecraft.api.data.VRPoseHistory;
import org.vivecraft.api.server.VRServerAPI;

import java.util.UUID;

/**
 * The Vivecraft API parts that also run on a server. Safe to load on a dedicated server: it never
 * touches client classes. Resin VR 2 has no network part yet, so it only knows the player of this
 * game's own client, which in singleplayer (and LAN host) is also a player of the integrated server.
 */
public final class CommonBridge implements VRAPI, VRServerAPI {
    public static final CommonBridge INSTANCE = new CommonBridge();

    /** What the client side tells the common side about its own player. */
    public interface LocalPlayerSide {
        /** The client player's id while it plays in VR, else null. */
        @Nullable UUID vrPlayer();

        @Nullable VRPose postTickWorldPose();

        @Nullable VRPoseHistory history();

        void hapticPulse(VRBodyPart bodyPart, float duration, float frequency, float amplitude, float delay);
    }

    private volatile LocalPlayerSide local;

    private CommonBridge() {}

    /** Called by the client side once at start. */
    public void setLocalPlayerSide(LocalPlayerSide side) { local = side; }

    /** The client side, when {@code player} is this game's own player in VR. */
    private @Nullable LocalPlayerSide localFor(@Nullable Player player) {
        LocalPlayerSide side = local;
        if (side == null || player == null) return null;
        UUID id = side.vrPlayer();
        return id != null && id.equals(player.getUUID()) ? side : null;
    }

    @Override
    public boolean isVRPlayer(Player player) {
        boolean vr = localFor(player) != null;
        if (!vr && local != null && player != null && local.vrPlayer() != null) {
            Unsupported.call("VRAPI.isVRPlayer for another player", "Resin VR has no server part yet, so it answers false");
        }
        return vr;
    }

    @Override
    public @Nullable VRPose getVRPose(Player player) {
        LocalPlayerSide side = localFor(player);
        return side == null ? null : side.postTickWorldPose();
    }

    @Override
    public @Nullable VRPoseHistory getHistoricalVRPoses(Player player) {
        LocalPlayerSide side = localFor(player);
        return side == null ? null : side.history();
    }

    @Override
    public void sendHapticPulse(ServerPlayer player, VRBodyPart bodyPart, float duration, float frequency, float amplitude, float delay) {
        LocalPlayerSide side = localFor(player);
        if (side != null) {
            side.hapticPulse(bodyPart, duration, frequency, amplitude, delay);
        } else if (player != null && local != null && local.vrPlayer() != null) {
            Unsupported.call("VRServerAPI.sendHapticPulse for another player", "Resin VR has no server part yet, so nothing is sent");
        }
    }
}
