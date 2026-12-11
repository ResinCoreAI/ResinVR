// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.vivecraft;

import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.vivecraft.api.data.FBTMode;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRBodyPartData;
import org.vivecraft.api.data.VRPose;

import java.util.EnumMap;
import java.util.Map;

/** An immutable pose: the head and both hands. Resin VR has no seated mode and no body trackers. */
final class PoseData implements VRPose {
    private final Map<VRBodyPart, BodyPart> parts;
    private final boolean leftHanded;
    /** Where the player stood when the pose was taken (for player-relative history); null for room poses. */
    private final Vec3 playerPos;

    PoseData(BodyPart head, BodyPart mainHand, BodyPart offHand, boolean leftHanded, @Nullable Vec3 playerPos) {
        this(parts(head, mainHand, offHand), leftHanded, playerPos);
    }

    private PoseData(Map<VRBodyPart, BodyPart> parts, boolean leftHanded, Vec3 playerPos) {
        this.parts = parts;
        this.leftHanded = leftHanded;
        this.playerPos = playerPos;
    }

    private static Map<VRBodyPart, BodyPart> parts(BodyPart head, BodyPart mainHand, BodyPart offHand) {
        Map<VRBodyPart, BodyPart> m = new EnumMap<>(VRBodyPart.class);
        m.put(VRBodyPart.HEAD, head);
        m.put(VRBodyPart.MAIN_HAND, mainHand);
        m.put(VRBodyPart.OFF_HAND, offHand);
        return m;
    }

    /** The same pose with the player's position taken out. */
    PoseData relativeToPlayer() {
        if (playerPos == null) return this;
        Map<VRBodyPart, BodyPart> m = new EnumMap<>(VRBodyPart.class);
        for (Map.Entry<VRBodyPart, BodyPart> e : parts.entrySet()) m.put(e.getKey(), e.getValue().minus(playerPos));
        return new PoseData(m, leftHanded, null);
    }

    /** Position of a part, in world space or relative to the player; null when the part isn't tracked. */
    @Nullable ai.resincore.resinvr.core.math.Vec3 position(VRBodyPart part, boolean playerRelative) {
        BodyPart b = parts.get(part);
        if (b == null) return null;
        Vec3 p = b.getPos();
        if (playerRelative && playerPos != null) p = p.subtract(playerPos);
        return new ai.resincore.resinvr.core.math.Vec3(p.x, p.y, p.z);
    }

    @Override
    public @Nullable VRBodyPartData getBodyPartData(VRBodyPart vrBodyPart) {
        return vrBodyPart == null ? null : parts.get(vrBodyPart);
    }

    @Override public FBTMode getFBTMode() { return FBTMode.ARMS_ONLY; }

    @Override public boolean isSeated() { return false; }

    @Override public boolean isLeftHanded() { return leftHanded; }

    @Override
    public String toString() { return "VRPose" + parts; }
}
