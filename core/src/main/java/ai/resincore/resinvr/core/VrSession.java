// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core;

import ai.resincore.resinvr.core.config.VrConfig;
import ai.resincore.resinvr.core.input.Action;
import ai.resincore.resinvr.core.input.GameInput;
import ai.resincore.resinvr.core.input.InputMapper;
import ai.resincore.resinvr.core.math.Fov;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.runtime.ControllerState;
import ai.resincore.resinvr.core.runtime.FrameInfo;
import ai.resincore.resinvr.core.runtime.Hand;
import ai.resincore.resinvr.core.runtime.PreviewRuntime;
import ai.resincore.resinvr.core.runtime.RuntimeProvider;
import ai.resincore.resinvr.core.runtime.VrException;
import ai.resincore.resinvr.core.runtime.VrRuntime;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * The VR state of the running game, independent of Minecraft version and loader.
 * The Minecraft layer calls it from the render thread: {@link #beginFrame}, then the eye and hand
 * queries while drawing, {@link #submitEye} per eye, and {@link #endFrame}.
 *
 * <p>All poses it hands out are "world-relative": the position is an offset in world axes from the
 * player's eye position, the orientation is in world axes. The Minecraft layer adds the eye position.
 */
public final class VrSession {
    /** Where the decision to start came from, for the status line. */
    public enum Request { AUTO, FORCE_PREVIEW, OFF }

    private final VrConfig config;
    private final List<RuntimeProvider> providers = new ArrayList<RuntimeProvider>();
    private final ai.resincore.resinvr.core.tracking.PlaySpace space = new ai.resincore.resinvr.core.tracking.PlaySpace();
    private final InputMapper mapper;

    private VrRuntime runtime;
    private FrameInfo frame;
    private boolean inFrame;
    private String status = "VR not started";
    private String lastHeadsetProblem = "";
    private long lastInputNanos;

    public VrSession(VrConfig config) {
        this.config = config;
        this.mapper = new InputMapper(config);
        space.setScale(config.worldScale);
    }

    public VrConfig config() { return config; }

    public void addProvider(RuntimeProvider provider) { providers.add(provider); }

    public List<RuntimeProvider> providers() { return Collections.unmodifiableList(providers); }

    /** Reads -Dresinvr.start (set by the ResinCraft launcher's VR mode) and -Dresinvr.preview. */
    /**
     * True when the game itself runs on the headset (Android, such as a Meta Quest): the desktop preview
     * makes no sense there.
     */
    public static boolean isStandaloneHeadset() {
        return System.getProperty("os.version", "").startsWith("Android-");
    }

    public static Request requestFromSystemProperties(VrConfig config) {
        if (Boolean.getBoolean("resinvr.preview")) return Request.FORCE_PREVIEW;
        String start = System.getProperty("resinvr.start");
        if (start != null) return Boolean.parseBoolean(start) ? Request.AUTO : Request.OFF;
        return config.startInVr ? Request.AUTO : Request.OFF;
    }

    /**
     * Starts VR: the first provider with a headset wins. Without one, falls back to the desktop preview
     * when {@code allowPreview}; otherwise stays off and explains why in {@link #status()}.
     * Needs the game's OpenGL context to be current.
     */
    public boolean start(boolean allowPreview) {
        if (runtime != null) return true;
        StringBuilder reasons = new StringBuilder();
        String only = System.getProperty("resinvr.provider", "").trim();
        for (RuntimeProvider p : providers) {
            if (!only.isEmpty() && !p.name().equalsIgnoreCase(only)) continue;
            VrRuntime candidate = null;
            try {
                candidate = p.create();
                candidate.start();
                use(candidate);
                return true;
            } catch (VrException | RuntimeException | LinkageError e) {
                if (candidate != null) candidate.stop();
                String why = e instanceof VrException ? e.getMessage() : e.toString();
                Log.info(p.name() + ": " + why);
                if (e instanceof RuntimeException || e instanceof LinkageError) Log.warn(p.name() + " failed", e);
                if (reasons.length() > 0) reasons.append("; ");
                reasons.append(p.name()).append(": ").append(why);
            }
        }
        lastHeadsetProblem = reasons.length() == 0 ? "no VR backend available" : reasons.toString();
        if (allowPreview && !isStandaloneHeadset()) {
            PreviewRuntime preview = new PreviewRuntime("no headset - " + lastHeadsetProblem);
            preview.start();
            use(preview);
            return true;
        }
        status = "No VR headset found (" + lastHeadsetProblem + "). Playing without VR.";
        Log.info(status);
        return false;
    }

    private void use(VrRuntime r) {
        runtime = r;
        space.reset();
        status = r.isHeadset() ? "VR: " + r.displayName() : "VR desktop preview - no headset found (" + lastHeadsetProblem + ")";
        Log.info("Started " + r.displayName() + ", eye size " + r.eyeWidth() + "x" + r.eyeHeight());
    }

    /** Leaves VR. Returns the actions that were held, so the game can release them. */
    public Set<Action> stop(String reason) {
        Set<Action> released = mapper.releaseAll();
        if (runtime != null) {
            try {
                if (inFrame) runtime.endFrame();
            } catch (VrException | RuntimeException e) {
                Log.warn("Ending the last VR frame failed", e);
            }
            runtime.stop();
            Log.info("Stopped VR: " + reason);
        }
        runtime = null;
        frame = null;
        inFrame = false;
        status = "VR off: " + reason;
        return released;
    }

    public boolean isActive() { return runtime != null; }

    public VrRuntime runtime() { return runtime; }

    public boolean isHeadset() { return runtime != null && runtime.isHeadset(); }

    /** One line for the HUD or title screen describing the VR state. */
    public String status() { return status; }

    public String lastHeadsetProblem() { return lastHeadsetProblem; }

    /**
     * Starts a frame. {@code playerYawCore} (core yaw, radians) is used to face the player's current
     * direction the first time tracking starts.
     *
     * @return the frame, or null when VR stopped (the reason is in {@link #status()})
     */
    public FrameInfo beginFrame(double playerYawCore) {
        if (runtime == null) return null;
        if (inFrame) endFrame();
        try {
            if (runtime.exitRequested()) {
                stop("the VR runtime asked to exit");
                return null;
            }
            frame = runtime.beginFrame();
            inFrame = true;
            if (!space.isCalibrated()) space.recenter(frame.head, playerYawCore);
            return frame;
        } catch (VrException | RuntimeException e) {
            Log.warn("VR frame failed", e);
            stop(e.getMessage() == null ? e.toString() : e.getMessage());
            return null;
        }
    }

    public FrameInfo frame() { return frame; }

    public boolean shouldRender() { return frame != null && frame.shouldRender; }

    public int eyeCount() { return frame == null ? 0 : frame.eyes.length; }

    /** Eye pose: offset from the player's eyes plus world orientation. */
    public Pose eye(int eye) { return space.toWorldRelative(frame.eyes[eye].pose); }

    public Fov eyeFov(int eye) { return frame.eyes[eye].fov; }

    public Pose head() { return space.toWorldRelative(frame.head); }

    /** Controller pointing pose, world-relative like {@link #eye}. */
    public Pose aim(Hand hand) { return space.toWorldRelative(frame.controller(hand).aim); }

    public Pose grip(Hand hand) { return space.toWorldRelative(frame.controller(hand).grip); }

    public ControllerState controller(Hand hand) {
        return frame == null ? ControllerState.INACTIVE : frame.controller(hand);
    }

    public void submitEye(int eye, int framebuffer, int width, int height) {
        if (runtime == null || !inFrame) return;
        try {
            runtime.submitEye(eye, framebuffer, width, height);
        } catch (VrException | RuntimeException e) {
            Log.warn("Submitting eye " + eye + " failed", e);
            stop(e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    public void endFrame() {
        if (runtime == null || !inFrame) return;
        inFrame = false;
        try {
            runtime.endFrame();
        } catch (VrException | RuntimeException e) {
            Log.warn("Ending VR frame failed", e);
            stop(e.getMessage() == null ? e.toString() : e.getMessage());
        }
    }

    /**
     * Reads the controllers into game input and applies turning and recentering to the play space.
     * Call once per game update (tick or frame).
     */
    public GameInput pollInput() {
        long now = System.nanoTime();
        double seconds = lastInputNanos == 0 ? 0 : Math.min(0.25, (now - lastInputNanos) / 1e9);
        lastInputNanos = now;
        if (frame == null) return GameInput.none();
        GameInput in = mapper.map(frame.left, frame.right, seconds);
        if (in.turn != 0) space.turn(in.turn, frame.head.position);
        if (in.pressed.contains(Action.RECENTER)) space.recenter(frame.head, space.orientation(frame.head.orientation).yaw());
        return in;
    }

    /** Whether a controller's use control is down, as of the last {@link #pollInput}. */
    public boolean useHeld(Hand hand) { return runtime != null && mapper.useHeld(hand); }

    /** Turns the room, for example from the preview's mouse look. Positive = left. */
    /** Vibrates a controller, scaled by the haptics setting; nothing happens outside VR or with haptics off. */
    public void vibrate(Hand hand, double seconds, float amplitude) {
        float strength = Math.max(0, Math.min(1, amplitude * config.haptics));
        if (runtime == null || strength <= 0 || seconds <= 0) return;
        runtime.vibrate(hand, seconds, strength);
    }

    public void turn(double radians) {
        if (frame != null) space.turn(radians, frame.head.position);
    }

    public ai.resincore.resinvr.core.tracking.PlaySpace playSpace() { return space; }
}
