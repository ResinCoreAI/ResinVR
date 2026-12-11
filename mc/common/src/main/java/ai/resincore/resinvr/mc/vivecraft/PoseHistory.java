// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.vivecraft;

import ai.resincore.resinvr.core.body.MotionHistory;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRPose;
import org.vivecraft.api.data.VRPoseHistory;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;

/**
 * The local player's poses of the last 200 ticks, newest first. Filled on the client thread; read from
 * the client and, in singleplayer, the integrated server, so every method locks.
 */
final class PoseHistory implements VRPoseHistory {
    static final int MAX_TICKS = 200;
    private final ArrayDeque<PoseData> poses = new ArrayDeque<>();

    synchronized void add(PoseData pose) {
        poses.addFirst(pose);
        while (poses.size() > MAX_TICKS) poses.removeLast();
    }

    synchronized void clear() { poses.clear(); }

    private static void check(int ticksBack) {
        if (ticksBack < 0 || ticksBack > MAX_TICKS) throw new IllegalArgumentException("ticksBack must be 0 to " + MAX_TICKS + ", not " + ticksBack);
    }

    private static void check(VRBodyPart part) {
        if (part == null) throw new IllegalArgumentException("bodyPart is null");
    }

    @Override public synchronized int ticksOfHistory() { return poses.size(); }

    @Override public synchronized List<VRPose> getAllHistoricalData() { return Collections.unmodifiableList(new ArrayList<VRPose>(poses)); }

    @Override
    public synchronized @Nullable VRPose getHistoricalData(int ticksBack, boolean playerPositionRelative) {
        check(ticksBack);
        if (ticksBack >= poses.size()) return null;
        Iterator<PoseData> it = poses.iterator();
        for (int i = 0; i < ticksBack; i++) it.next();
        PoseData p = it.next();
        return playerPositionRelative ? p.relativeToPlayer() : p;
    }

    /** The part's positions, newest first, up to {@code maxTicksBack} ticks back; null when it isn't tracked. */
    private ai.resincore.resinvr.core.math.Vec3[] positions(VRBodyPart part, int maxTicksBack, boolean relative) {
        check(maxTicksBack);
        check(part);
        int n = Math.min(poses.size(), maxTicksBack + 1);
        if (n == 0) return null;
        ai.resincore.resinvr.core.math.Vec3[] out = new ai.resincore.resinvr.core.math.Vec3[n];
        Iterator<PoseData> it = poses.iterator();
        for (int i = 0; i < n; i++) {
            out[i] = it.next().position(part, relative);
            if (out[i] == null) return null;
        }
        return out;
    }

    private static Vec3 mc(ai.resincore.resinvr.core.math.Vec3 v) { return new Vec3(v.x, v.y, v.z); }

    @Override
    public synchronized @Nullable Vec3 netMovement(VRBodyPart bodyPart, int maxTicksBack, boolean playerPositionRelative) {
        ai.resincore.resinvr.core.math.Vec3[] p = positions(bodyPart, maxTicksBack, playerPositionRelative);
        return p == null ? null : mc(MotionHistory.netMovement(p, maxTicksBack));
    }

    @Override
    public synchronized @Nullable Vec3 averageVelocity(VRBodyPart bodyPart, int maxTicksBack, boolean playerPositionRelative) {
        ai.resincore.resinvr.core.math.Vec3[] p = positions(bodyPart, maxTicksBack, playerPositionRelative);
        return p == null ? null : mc(MotionHistory.averageVelocity(p, maxTicksBack));
    }

    @Override
    public synchronized double averageSpeed(VRBodyPart bodyPart, int maxTicksBack, boolean playerPositionRelative) {
        ai.resincore.resinvr.core.math.Vec3[] p = positions(bodyPart, maxTicksBack, playerPositionRelative);
        return p == null ? 0 : MotionHistory.averageSpeed(p, maxTicksBack);
    }

    @Override
    public synchronized @Nullable Vec3 averagePosition(VRBodyPart bodyPart, int maxTicksBack, boolean playerPositionRelative) {
        ai.resincore.resinvr.core.math.Vec3[] p = positions(bodyPart, maxTicksBack, playerPositionRelative);
        return p == null ? null : mc(MotionHistory.averagePosition(p, maxTicksBack));
    }
}
