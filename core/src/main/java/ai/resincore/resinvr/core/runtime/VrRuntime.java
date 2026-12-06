// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.core.runtime;

/**
 * A VR backend: OpenXR on a real headset, or the desktop preview.
 *
 * <p>Call order, all on the render thread with the game's OpenGL context current:
 * {@link #start()} once, then every frame {@link #beginFrame()}, {@link #submitEye} for each eye
 * and {@link #endFrame()}, and finally {@link #stop()}.
 */
public interface VrRuntime {
    /** Short id for logs and config: "openxr", "preview". */
    String id();

    /** Name shown to the player, for example "OpenXR: SteamVR/OpenXR - Index HMD". */
    String displayName();

    /** True when frames go to a real headset; false for the desktop preview. */
    boolean isHeadset();

    void start() throws VrException;

    /** Recommended render size of one eye in pixels. Valid after {@link #start()}. */
    int eyeWidth();

    int eyeHeight();

    /** Waits for the runtime's frame slot and predicts poses. Never returns null while running. */
    FrameInfo beginFrame() throws VrException;

    /** Copy one eye's finished image into the runtime. {@code framebuffer} is a GL framebuffer object. */
    void submitEye(int eye, int framebuffer, int width, int height) throws VrException;

    void endFrame() throws VrException;

    /** True after the runtime asked the app to leave VR (headset removed, runtime closing, ...). */
    boolean exitRequested();

    void stop();

    /**
     * Vibrates a controller once. Pulses asked for between frames are sent with the next frame;
     * a newer pulse for the same hand replaces one not yet sent.
     *
     * @param seconds   how long
     * @param amplitude strength, 0..1
     */
    default void vibrate(Hand hand, double seconds, float amplitude) {}

    /** Simulated head input, used by the desktop preview only. */
    default void addLook(double yawRadians, double pitchRadians) {}
}
