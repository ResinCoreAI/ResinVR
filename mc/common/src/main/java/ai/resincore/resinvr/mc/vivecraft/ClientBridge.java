// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc.vivecraft;

import ai.resincore.resinvr.core.Log;
import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.math.MinecraftAngles;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.runtime.FrameInfo;
import ai.resincore.resinvr.core.runtime.Hand;
import ai.resincore.resinvr.mc.ResinVrClient;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.vivecraft.api.client.HeldInteractModule;
import org.vivecraft.api.client.InteractModule;
import org.vivecraft.api.client.ItemInUseTracker;
import org.vivecraft.api.client.Tracker;
import org.vivecraft.api.client.VRClientAPI;
import org.vivecraft.api.client.VRRenderingAPI;
import org.vivecraft.api.client.data.CloseKeyboardContext;
import org.vivecraft.api.client.data.OpenKeyboardContext;
import org.vivecraft.api.client.data.RenderPass;
import org.vivecraft.api.client.event.VivecraftClientRegistrationEvent;
import org.vivecraft.api.data.FBTMode;
import org.vivecraft.api.data.VRBodyPart;
import org.vivecraft.api.data.VRPose;
import org.vivecraft.api.data.VRPoseHistory;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

/**
 * The client half of Resin VR's stand-in for the Vivecraft API, backed by {@link ResinVrClient}'s VR state.
 * {@link ResinVrClient} calls the {@code on…} methods at the points the API documents: before and after
 * each game tick and before each frame. Add-on code runs guarded: an add-on that fails, or that needs a
 * Vivecraft class outside the public API, is switched off with a log line instead of crashing the game.
 */
public final class ClientBridge implements VRClientAPI, VRRenderingAPI, CommonBridge.LocalPlayerSide {
    public static final ClientBridge INSTANCE = new ClientBridge();

    /** Short pulses for interact modules taking a hand and succeeding (seconds, strength). */
    private static final float ACTIVE_PULSE = 0.02f, ACTIVE_STRENGTH = 0.3f;
    private static final float PRESS_PULSE = 0.05f, PRESS_STRENGTH = 0.8f;

    private final List<Consumer<VivecraftClientRegistrationEvent>> handlers = new ArrayList<>();
    private boolean registered;
    private final List<Tracker> trackers = new ArrayList<>();
    private final List<InteractModule> modules = new ArrayList<>();
    /** Add-on objects that failed and are left out from now on. */
    private final Set<Object> broken = Collections.newSetFromMap(new IdentityHashMap<>());

    /** The game's client thread (Resin VR starts on it). */
    private volatile Thread clientThread;
    private volatile UUID vrPlayer;
    private volatile PoseData preTickWorld, postTickWorld, postTickRoom, latestRoom;
    private final PoseHistory history = new PoseHistory();
    private float partialTick = 1;
    private boolean wasActive;

    private final Map<InteractionHand, HandState> hands = new EnumMap<>(InteractionHand.class);
    private boolean itemInUse;

    /** Haptic pulses asked for with a delay (System.nanoTime when due). */
    private final List<Object[]> delayedPulses = new ArrayList<>();

    private static final class HandState {
        InteractModule active;
        HeldInteractModule held;
        boolean wasDown;
        /** After a held module let go early: the hand stays taken until the control is released. */
        boolean waitForRelease;
    }

    private ClientBridge() {
        for (InteractionHand h : InteractionHand.values()) hands.put(h, new HandState());
    }

    /** Called once from Resin VR's client start: links the common side to this client's player. */
    public void attach() {
        clientThread = Thread.currentThread();
        CommonBridge.INSTANCE.setLocalPlayerSide(this);
    }

    private static ResinVrClient vr() { return ResinVrClient.get(); }

    private static boolean active() {
        ResinVrClient vr = vr();
        return vr != null && vr.isActive() && vr.session().frame() != null;
    }

    // ---------------------------------------------------------------- registration

    @Override
    public synchronized void addClientRegistrationHandler(Consumer<VivecraftClientRegistrationEvent> handler) {
        if (registered) throw new IllegalStateException("Vivecraft client registration is over: call this before the game loop starts");
        if (handler != null) handlers.add(handler);
    }

    /** Runs the registration handlers once, as the game loop starts. */
    private synchronized void register() {
        if (registered) return;
        registered = true;
        VivecraftClientRegistrationEvent event = new VivecraftClientRegistrationEvent() {
            @Override
            public void registerTrackers(Tracker... more) {
                for (Tracker t : more) if (t != null) trackers.add(t);
            }

            @Override
            public void registerInteractModules(InteractModule... more) {
                for (InteractModule m : more) if (m != null) modules.add(m);
            }
        };
        for (Consumer<VivecraftClientRegistrationEvent> h : handlers) {
            try {
                h.accept(event);
            } catch (RuntimeException | LinkageError e) {
                Unsupported.failed(h, "its Vivecraft registration", e);
            }
        }
        handlers.clear();
        modules.sort(Comparator.comparingInt(ClientBridge::priority).thenComparing(m -> String.valueOf(id(m))));
        if (!trackers.isEmpty() || !modules.isEmpty()) {
            Log.info("Vivecraft API: " + trackers.size() + " tracker(s) and " + modules.size() + " interact module(s) registered by add-ons");
        }
    }

    private static int priority(InteractModule m) {
        try {
            return m.getPriority();
        } catch (RuntimeException | LinkageError e) {
            return 0;
        }
    }

    private static Object id(InteractModule m) {
        try {
            return m.getId();
        } catch (RuntimeException | LinkageError e) {
            return m.getClass().getName();
        }
    }

    /** Runs add-on code; a failure switches that add-on object off. Returns false when it failed or is off. */
    private boolean guard(Object addon, String during, Runnable code) {
        if (broken.contains(addon)) return false;
        try {
            code.run();
            return true;
        } catch (RuntimeException | LinkageError e) {
            broken.add(addon);
            Unsupported.failed(addon, during, e);
            return false;
        }
    }

    // ---------------------------------------------------------------- hooks from ResinVrClient

    /** Minecraft.tick, before anything else in the tick. */
    public void onTickStart() {
        register();
        Minecraft mc = Minecraft.getInstance();
        boolean on = active();
        if (wasActive && !on) onVrStopped(mc.player);
        wasActive = on;
        Player player = mc.player;
        vrPlayer = on && player != null ? player.getUUID() : null;
        preTickWorld = on && player != null ? worldPose(player.getEyePosition(), player.position()) : null;
        firePulses();
    }

    /** Minecraft.tick, after the tick (and after the loaders' own end-of-tick events). */
    public void onTickEnd() {
        Minecraft mc = Minecraft.getInstance();
        Player player = mc.player;
        if (!active() || player == null) {
            postTickWorld = null;
            postTickRoom = null;
            return;
        }
        postTickWorld = worldPose(player.getEyePosition(), player.position());
        postTickRoom = roomPose();
        if (postTickWorld != null) history.add(postTickWorld);
    }

    /** Before a VR frame is drawn: per-frame trackers. */
    public void onFrame() {
        if (!active()) return;
        latestRoom = roomPose();
        firePulses();
        runTrackers(Tracker.ProcessType.PER_FRAME, Minecraft.getInstance().player);
    }

    /** The game's partial tick for this frame, for {@link #getWorldRenderPose()}. */
    public void setPartialTick(float partialTick) { this.partialTick = partialTick; }

    /**
     * During the tick, after the controllers were read and before keys reach the game: per-tick trackers,
     * and without a menu open, item-in-use trackers and interact modules. Returns the controllers whose use control an interact module took, so it
     * must not reach the game as "use".
     */
    public Set<Hand> onTickInput(boolean menuOpen) {
        Set<Hand> claimed = EnumSet.noneOf(Hand.class);
        if (!active()) return claimed;
        LocalPlayer player = Minecraft.getInstance().player;
        runTrackers(Tracker.ProcessType.PER_TICK, player);
        itemInUse = false;
        if (player != null && !menuOpen) {
            for (Tracker t : trackers) {
                if (!(t instanceof ItemInUseTracker) || broken.contains(t)) continue;
                ItemInUseTracker it = (ItemInUseTracker) t;
                boolean[] keep = {false};
                guard(t, "ItemInUseTracker.itemInUse", () -> keep[0] = it.isActive(player) && it.itemInUse(player));
                itemInUse |= keep[0];
            }
            interact(player, claimed);
        }
        return claimed;
    }

    /** True while an add-on's item-in-use tracker wants the use key held down. */
    public boolean itemInUse() { return itemInUse; }

    private void onVrStopped(@Nullable LocalPlayer player) {
        for (InteractionHand h : InteractionHand.values()) {
            HandState st = hands.get(h);
            if (st.held != null) {
                HeldInteractModule held = st.held;
                guard(held, "HeldInteractModule.onRelease", () -> held.onRelease(player, h));
            }
            if (st.active != null) {
                InteractModule m = st.active;
                guard(m, "InteractModule.reset", () -> m.reset(player, h));
            }
            hands.put(h, new HandState());
        }
        history.clear();
        itemInUse = false;
        vrPlayer = null;
        preTickWorld = postTickWorld = postTickRoom = latestRoom = null;
        synchronized (delayedPulses) {
            delayedPulses.clear();
        }
    }

    private void runTrackers(Tracker.ProcessType type, @Nullable LocalPlayer player) {
        for (Tracker t : trackers) {
            if (broken.contains(t)) continue;
            guard(t, "Tracker", () -> {
                if (t.processType() != type) return;
                t.idleProcess(player);
                if (t.isActive(player)) t.activeProcess(player);
                else t.inactiveProcess(player);
            });
        }
    }

    // ---------------------------------------------------------------- interact modules

    private void interact(LocalPlayer player, Set<Hand> claimed) {
        VrSession s = vr().session();
        for (InteractionHand ih : InteractionHand.values()) {
            Hand controller = ResinVrClient.controllerFor(player, ih);
            HandState st = hands.get(ih);
            boolean down = s.useHeld(controller);
            boolean pressed = down && !st.wasDown;
            st.wasDown = down;

            if (st.held != null) {
                HeldInteractModule held = st.held;
                boolean[] keep = {false};
                boolean ok = guard(held, "HeldInteractModule.onHoldTick", () -> keep[0] = down && held.onHoldTick(player, ih));
                if (!ok || !keep[0]) {
                    guard(held, "HeldInteractModule.onRelease", () -> held.onRelease(player, ih));
                    st.held = null;
                    st.waitForRelease = down;
                }
                claimed.add(controller);
                continue;
            }
            if (st.waitForRelease) {
                if (down) {
                    claimed.add(controller);
                    continue;
                }
                st.waitForRelease = false;
            }

            Vec3 handPos = handPosition(ih);
            InteractModule found = null;
            for (InteractModule m : modules) {
                boolean[] yes = {false};
                if (guard(m, "InteractModule.isActive", () -> yes[0] = m.isActive(player, ih, handPos)) && yes[0]) {
                    found = m;
                    break;
                }
            }
            if (found != st.active) {
                if (st.active != null) {
                    InteractModule old = st.active;
                    guard(old, "InteractModule.reset", () -> old.reset(player, ih));
                } else {
                    s.vibrate(controller, ACTIVE_PULSE, ACTIVE_STRENGTH);
                }
                st.active = found;
            }
            if (found == null) continue;
            claimed.add(controller);
            if (!pressed) continue;
            InteractModule m = found;
            boolean[] success = {false};
            guard(m, "InteractModule.onPress", () -> success[0] = m.onPress(player, ih));
            if (!success[0]) continue;
            s.vibrate(controller, PRESS_PULSE, PRESS_STRENGTH);
            boolean[] swing = {true};
            guard(m, "InteractModule.swingsArm", () -> swing[0] = m.swingsArm());
            if (swing[0]) {
                //#if MC >= 26.3
                player.swing(ih, player.getItemInHand(ih).getInteractAnimation(), false);
                //#else
                player.swing(ih);
                //#endif
            }
            if (m instanceof HeldInteractModule) st.held = (HeldInteractModule) m;
        }
    }

    private Vec3 handPosition(InteractionHand hand) {
        PoseData pose = preTickWorld;
        if (pose != null) return pose.getHand(hand).getPos();
        Player player = Minecraft.getInstance().player;
        return player == null ? Vec3.ZERO : player.getEyePosition();
    }

    // ---------------------------------------------------------------- poses

    private static boolean leftHandedSetting() {
        return Minecraft.getInstance().options.mainHand().get() == HumanoidArm.LEFT;
    }

    /** The controller held in a game hand: the main hand is on the player's main arm. */
    private static Hand controller(InteractionHand hand) {
        Player player = Minecraft.getInstance().player;
        if (player != null) return ResinVrClient.controllerFor(player, hand);
        boolean mainIsLeft = leftHandedSetting();
        return (hand == InteractionHand.MAIN_HAND) == mainIsLeft ? Hand.LEFT : Hand.RIGHT;
    }

    /** The head and pointing poses around {@code eye} (the player's eye position in the world). */
    private static @Nullable PoseData worldPose(Vec3 eye, @Nullable Vec3 playerPos) {
        if (!active()) return null;
        VrSession s = vr().session();
        return new PoseData(BodyPart.at(eye, s.head()),
                BodyPart.at(eye, s.aim(controller(InteractionHand.MAIN_HAND))),
                BodyPart.at(eye, s.aim(controller(InteractionHand.OFF_HAND))),
                leftHandedSetting(), playerPos);
    }

    /** The head and pointing poses in the real room (tracking space, meters). */
    private static @Nullable PoseData roomPose() {
        if (!active()) return null;
        FrameInfo f = vr().session().frame();
        return new PoseData(BodyPart.at(Vec3.ZERO, f.head),
                BodyPart.at(Vec3.ZERO, f.controller(controller(InteractionHand.MAIN_HAND)).aim),
                BodyPart.at(Vec3.ZERO, f.controller(controller(InteractionHand.OFF_HAND)).aim),
                leftHandedSetting(), null);
    }

    private Vec3 renderEye() {
        Player player = Minecraft.getInstance().player;
        return player == null ? Vec3.ZERO : player.getEyePosition(partialTick);
    }

    @Override public boolean isVRInitialized() { return active(); }

    @Override public boolean isVRActive() { return active(); }

    @Override public @Nullable VRPose getLatestRoomPose() { return active() ? latestRoom : null; }

    @Override public @Nullable VRPose getPostTickRoomPose() { return active() ? postTickRoom : null; }

    @Override public @Nullable VRPose getPreTickWorldPose() { return active() ? preTickWorld : null; }

    @Override public @Nullable VRPose getPostTickWorldPose() { return active() ? postTickWorld : null; }

    @Override
    public @Nullable VRPose getWorldRenderPose() {
        Player player = Minecraft.getInstance().player;
        return active() && player != null ? worldPose(renderEye(), player.getPosition(partialTick)) : null;
    }

    @Override public @Nullable VRPoseHistory getHistoricalVRPoses() { return active() ? history : null; }

    // ---------------------------------------------------------------- LocalPlayerSide (for the common side)

    @Override public @Nullable UUID vrPlayer() { return vrPlayer; }

    @Override public @Nullable VRPose postTickWorldPose() { return postTickWorld; }

    @Override public @Nullable VRPoseHistory history() { return vrPlayer == null ? null : history; }

    @Override
    public void hapticPulse(VRBodyPart bodyPart, float duration, float frequency, float amplitude, float delay) {
        triggerHapticPulse(bodyPart, duration, frequency, amplitude, delay);
    }

    // ---------------------------------------------------------------- settings, haptics, keyboard

    @Override
    public void triggerHapticPulse(VRBodyPart bodyPart, float duration, float frequency, float amplitude, float delay) {
        // Only the hands vibrate; frequency is up to the runtime (OpenXR's default), as the API allows.
        if (bodyPart == null || !bodyPart.isHand() || !(duration > 0)) return;
        InteractionHand hand = bodyPart == VRBodyPart.MAIN_HAND ? InteractionHand.MAIN_HAND : InteractionHand.OFF_HAND;
        float strength = Math.max(0, Math.min(1, amplitude));
        if (delay > 0) {
            synchronized (delayedPulses) {
                delayedPulses.add(new Object[]{System.nanoTime() + (long) (delay * 1e9), hand, duration, strength});
            }
            return;
        }
        // From another thread (the integrated server) the pulse waits for the next frame.
        if (Thread.currentThread() != clientThread) {
            synchronized (delayedPulses) {
                delayedPulses.add(new Object[]{System.nanoTime(), hand, duration, strength});
            }
            return;
        }
        if (active()) vr().session().vibrate(controller(hand), duration, strength);
    }

    private void firePulses() {
        List<Object[]> due = new ArrayList<>();
        synchronized (delayedPulses) {
            long now = System.nanoTime();
            for (Iterator<Object[]> it = delayedPulses.iterator(); it.hasNext(); ) {
                Object[] p = it.next();
                if ((Long) p[0] <= now) {
                    due.add(p);
                    it.remove();
                }
            }
        }
        if (!active()) return;
        for (Object[] p : due) vr().session().vibrate(controller((InteractionHand) p[1]), (Float) p[2], (Float) p[3]);
    }

    @Override public boolean isSeated() { return false; }

    @Override public boolean isLeftHanded() { return leftHandedSetting(); }

    @Override public FBTMode getFBTMode() { return FBTMode.ARMS_ONLY; }

    @Override
    public float getWorldScale() {
        ResinVrClient vr = vr();
        return vr == null ? 1F : (float) vr.config().worldScale;
    }

    @Override
    public boolean openKeyboard(OpenKeyboardContext openKeyboardContext) {
        if (active()) Unsupported.call("VRClientAPI.openKeyboard", "Resin VR has no VR keyboard, so none opens");
        return false;
    }

    @Override
    public boolean closeKeyboard(CloseKeyboardContext closeKeyboardContext) {
        return false;
    }

    // ---------------------------------------------------------------- rendering

    private static boolean vrFrame() {
        ResinVrClient vr = vr();
        return vr != null && vr.isVrFrame();
    }

    @Override public boolean isVanillaRenderPass() { return !vrFrame(); }

    @Override
    public RenderPass getCurrentRenderPass() {
        if (!vrFrame()) return RenderPass.VANILLA;
        int eye = vr().renderer().currentEye();
        return eye == 0 ? RenderPass.LEFT : eye == 1 ? RenderPass.RIGHT : RenderPass.GUI;
    }

    @Override
    public boolean isFirstRenderPass() {
        return !vrFrame() || vr().renderer().currentEye() == 0;
    }

    @Override
    public Matrix4f getRenderPassMatrix(RenderPass pass) {
        Quat q;
        if (active() && pass == RenderPass.LEFT) q = vr().session().eye(0).orientation;
        else if (active() && pass == RenderPass.RIGHT) q = vr().session().eye(1).orientation;
        else if (active()) q = vr().session().head().orientation;
        else {
            Player player = Minecraft.getInstance().player;
            q = player == null ? Quat.IDENTITY : MinecraftAngles.orientation(player.getYRot(), player.getXRot());
        }
        return new Matrix4f().rotation(quaternion(q));
    }

    /** Where a hand is drawn: the controller's grip, in the world. */
    private @Nullable Pose gripPose(InteractionHand hand) {
        if (!active()) return null;
        return vr().session().grip(controller(hand));
    }

    @Override
    public Vec3 getHandRenderPos(InteractionHand hand) {
        Vec3 eye = renderEye();
        Pose grip = gripPose(hand);
        return grip == null ? eye : eye.add(grip.position.x, grip.position.y, grip.position.z);
    }

    /** The hand's offset from the camera being drawn and its orientation; null outside VR. */
    private @Nullable Pose handFromCamera(InteractionHand hand) {
        Pose grip = gripPose(hand);
        if (grip == null) return null;
        Pose camera = vr().cameraPose();
        ai.resincore.resinvr.core.math.Vec3 cam = camera == null ? ai.resincore.resinvr.core.math.Vec3.ZERO : camera.position;
        return new Pose(grip.position.sub(cam), grip.orientation);
    }

    @Override
    public void setupRenderingAtHand(InteractionHand hand, PoseStack stack) {
        Pose p = handFromCamera(hand);
        if (p == null) return;
        stack.translate((float) p.position.x, (float) p.position.y, (float) p.position.z);
        //#if MC >= 26.3
        stack.rotate(quaternion(p.orientation));
        //#elif MC >= 1.19.3
        stack.mulPose(quaternion(p.orientation));
        //#else
        Quaternionf q = quaternion(p.orientation);
        stack.mulPose(new com.mojang.math.Quaternion(q.x, q.y, q.z, q.w));
        //#endif
    }

    @Override
    public void setupRenderingAtHand(InteractionHand hand, Matrix4f matrix) {
        Pose p = handFromCamera(hand);
        if (p == null) return;
        matrix.translate((float) p.position.x, (float) p.position.y, (float) p.position.z).rotate(quaternion(p.orientation));
    }

    private static Quaternionf quaternion(Quat q) {
        return new Quaternionf((float) q.x, (float) q.y, (float) q.z, (float) q.w);
    }
}
