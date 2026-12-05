// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.Log;
import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.config.VrConfig;
import ai.resincore.resinvr.core.input.Action;
import ai.resincore.resinvr.core.input.GameInput;
import ai.resincore.resinvr.core.math.Fov;
import ai.resincore.resinvr.core.math.MinecraftAngles;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.runtime.FrameInfo;
import ai.resincore.resinvr.core.runtime.Hand;
import ai.resincore.resinvr.core.runtime.RuntimeProvider;
import ai.resincore.resinvr.mc.mixin.KeyMappingAccessor;
import ai.resincore.resinvr.mc.mixin.MinecraftAccessor;
import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.logging.LogUtils;
import net.minecraft.client.CameraType;
import net.minecraft.client.GraphicsStatus;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
//#if MC >= 1.21.2
import net.minecraft.client.player.ClientInput;
//#else
import net.minecraft.client.player.Input;
//#endif
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.Set;

/**
 * Glue between the version-independent {@link VrSession} and Minecraft 1.21.1.
 * Mixins call into this class; it owns the eye and GUI render targets and the frame order.
 */
public final class ResinVrClient {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static ResinVrClient instance;

    private final VrConfig config;
    private final VrSession session;
    private final StereoRenderer renderer = new StereoRenderer(this);
    private final ControllerPointer pointer = new ControllerPointer(this);
    private final TestDriver test = new TestDriver(this);

    private boolean startDecided;
    private boolean f7Down;
    private long statusUntil;
    private GameInput input = GameInput.none();
    private Player lastPlayer;
    private float lastSetYRot;
    private boolean savedRenderHand = true;

    private ResinVrClient(Path configDir) {
        Log.setSink(new Log.Sink() {
            @Override public void info(String message) { LOGGER.info("[ResinVR] {}", message); }
            @Override public void warn(String message, Throwable error) { LOGGER.warn("[ResinVR] {}", message, error); }
        });
        this.config = VrConfig.load(configDir.resolve("resinvr.properties"));
        this.session = new VrSession(config);
    }

    /** Called once by the loader entrypoint, before the first frame. */
    public static void init(Path configDir, RuntimeProvider... providers) {
        if (instance != null) return;
        instance = new ResinVrClient(configDir);
        for (RuntimeProvider p : providers) instance.session.addProvider(p);
        Log.info("ResinVR loaded (Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().getName() + "). F7 toggles VR.");
    }

    /** Null before init, for example in early mixin calls. */
    public static ResinVrClient get() { return instance; }

    public VrSession session() { return session; }

    public VrConfig config() { return config; }

    public StereoRenderer renderer() { return renderer; }

    public ControllerPointer pointer() { return pointer; }

    public TestDriver test() { return test; }

    public boolean isActive() { return session.isActive(); }

    /** True while the current frame is drawn for VR (eyes swapped in). */
    public boolean isVrFrame() { return renderer.isVrFrame(); }

    // ---------------------------------------------------------------- start / stop

    private void decideStart() {
        startDecided = true;
        VrSession.Request request = VrSession.requestFromSystemProperties(config);
        if (request == VrSession.Request.OFF) {
            Log.info("VR start is off (config or -Dresinvr.start=false). F7 starts it.");
            return;
        }
        start(request == VrSession.Request.FORCE_PREVIEW || config.previewWithoutHeadset);
    }

    public void start(boolean allowPreview) {
        if (session.start(allowPreview)) {
            onStarted();
        } else {
            statusUntil = System.currentTimeMillis() + 30_000;
        }
    }

    private void onStarted() {
        Minecraft mc = Minecraft.getInstance();
        savedRenderHand = true;
        mc.gameRenderer.setRenderHand(false);
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        if (mc.options.graphicsMode().get() == GraphicsStatus.FABULOUS) {
            // Fabulous' post-processing chain is sized to the window, not to the eyes.
            mc.options.graphicsMode().set(GraphicsStatus.FANCY);
            Log.info("Switched graphics from Fabulous to Fancy for VR");
        }
        if (session.isHeadset()) {
            // The headset paces frames; vsync to the monitor would halve the headset's frame rate.
            mc.getWindow().updateVsync(false);
        }
        lastPlayer = null;
        statusUntil = System.currentTimeMillis() + 15_000;
    }

    public void stop(String reason) {
        Set<Action> held = session.stop(reason);
        releaseKeys(held);
        onStopped();
    }

    private void onStopped() {
        Minecraft mc = Minecraft.getInstance();
        renderer.destroyTargets();
        mc.gameRenderer.setRenderHand(savedRenderHand);
        mc.getWindow().updateVsync(mc.options.enableVsync().get());
        statusUntil = System.currentTimeMillis() + 15_000;
    }

    public void shutdown() {
        if (session.isActive()) stop("game closing");
    }

    // ---------------------------------------------------------------- frame

    /** GameRenderer.render, before anything is drawn. */
    public void onRenderStart() {
        Minecraft mc = Minecraft.getInstance();
        // Wait for the first resource load: from 1.21.2 on, shaders only exist once it is done.
        if (!startDecided && mc.getOverlay() == null) decideStart();
        test.onFrame();
        if (!session.isActive()) return;
        FrameInfo frame = session.beginFrame(MinecraftAngles.coreYaw(mc.player != null ? mc.player.getYRot() : 0));
        if (frame == null) {
            onStopped();
            return;
        }
        syncPlayerRotation(mc);
        renderer.beginFrame(frame.shouldRender);
    }

    /** Keeps the player's look angles on the head, and turns the room when the game turns the player (teleports). */
    private void syncPlayerRotation(Minecraft mc) {
        Player player = mc.player;
        if (player == null) {
            lastPlayer = null;
            return;
        }
        Pose head = session.head();
        float headY = MinecraftAngles.yRot(head.forward());
        float headX = MinecraftAngles.xRot(head.forward());
        if (player != lastPlayer) {
            float delta = Mth.wrapDegrees(player.getYRot() - headY);
            session.turn(-Math.toRadians(delta));
            lastPlayer = player;
        } else {
            float external = Mth.wrapDegrees(player.getYRot() - lastSetYRot);
            if (Math.abs(external) > 0.5f) session.turn(-Math.toRadians(external));
        }
        head = session.head();
        headY = MinecraftAngles.yRot(head.forward());
        headX = MinecraftAngles.xRot(head.forward());
        float y = player.getYRot() + Mth.wrapDegrees(headY - player.getYRot());
        player.setYRot(y);
        player.setXRot(Mth.clamp(headX, -90, 90));
        player.yHeadRot = y;
        lastSetYRot = player.getYRot();
    }

    /** GameRenderer.render, after the GUI was drawn. */
    public void onRenderEnd() {
        renderer.endFrame();
        test.afterFrame();
    }

    /** Eye projection while an eye is being drawn, else null. */
    public Matrix4f eyeProjection(float far) {
        int eye = renderer.currentEye();
        if (eye < 0) return null;
        Fov f = session.eyeFov(eye);
        float near = 0.05f;
        return new Matrix4f().setFrustum(
                (float) (near * f.tanLeft()), (float) (near * f.tanRight()),
                (float) (near * f.tanDown()), (float) (near * f.tanUp()), near, far);
    }

    /** World-relative pose of the eye being drawn, or of the head outside eye drawing; null when not in VR. */
    public Pose cameraPose() {
        if (!renderer.isVrFrame()) return null;
        int eye = renderer.currentEye();
        return eye >= 0 ? session.eye(eye) : session.head();
    }

    // ---------------------------------------------------------------- input

    /** Minecraft.tick, before key bindings and the player are processed. */
    public void onTick() {
        Minecraft mc = Minecraft.getInstance();
        test.onTick();
        boolean f7 = InputConstants.isKeyDown(mc.getWindow().getWindow(), GLFW.GLFW_KEY_F7);
        if (f7 && !f7Down && mc.screen == null) {
            if (session.isActive()) stop("F7 pressed");
            else start(true);
        }
        f7Down = f7;

        if (!session.isActive()) {
            input = GameInput.none();
            return;
        }
        input = session.pollInput();
        if (mc.screen != null) {
            // Menus: the right trigger clicks where the laser points.
            pointer.handleMenuInput(input);
            releaseKeys(input.released);
            return;
        }
        applyKeys(mc);
    }

    private void applyKeys(Minecraft mc) {
        for (Action a : input.pressed) {
            KeyMapping key = keyFor(mc, a);
            if (key != null) {
                key.setDown(true);
                click(key);
            }
            switch (a) {
                case INVENTORY:
                    click(mc.options.keyInventory);
                    break;
                case PAUSE:
                    mc.pauseGame(false);
                    break;
                case HOTBAR_NEXT:
                    scrollHotbar(mc, 1);
                    break;
                case HOTBAR_PREVIOUS:
                    scrollHotbar(mc, -1);
                    break;
                default:
                    break;
            }
        }
        releaseKeys(input.released);
    }

    private static void scrollHotbar(Minecraft mc, int step) {
        if (mc.player == null) return;
        // The game sends the new slot to the server on its next tick.
        mc.player.getInventory().selected = Math.floorMod(mc.player.getInventory().selected + step, 9);
    }

    private static void click(KeyMapping key) {
        KeyMappingAccessor acc = (KeyMappingAccessor) key;
        acc.resinvr$setClickCount(acc.resinvr$getClickCount() + 1);
    }

    private void releaseKeys(Set<Action> released) {
        Minecraft mc = Minecraft.getInstance();
        for (Action a : released) {
            KeyMapping key = keyFor(mc, a);
            if (key != null) key.setDown(false);
        }
    }

    private static KeyMapping keyFor(Minecraft mc, Action a) {
        switch (a) {
            case JUMP: return mc.options.keyJump;
            case SNEAK: return mc.options.keyShift;
            case SPRINT: return mc.options.keySprint;
            case ATTACK: return mc.options.keyAttack;
            case USE: return mc.options.keyUse;
            default: return null;
        }
    }

    //#if MC >= 1.21.2
    /** KeyboardInput.tick: adds the left stick to the keyboard's movement (the player scales it for sneaking). */
    public void applyMovement(ClientInput in) {
        if (!session.isActive() || !input.hasMovement()) return;
        in.forwardImpulse = Mth.clamp(in.forwardImpulse + input.forward, -1, 1);
        in.leftImpulse = Mth.clamp(in.leftImpulse - input.strafe, -1, 1); // leftImpulse is positive to the left
        net.minecraft.world.entity.player.Input k = in.keyPresses;
        in.keyPresses = new net.minecraft.world.entity.player.Input(k.forward() || input.forward > 0.5f,
                k.backward() || input.forward < -0.5f, k.left(), k.right(), k.jump(), k.shift(), k.sprint());
    }
    //#else
    /** KeyboardInput.tick: adds the left stick to the keyboard's movement. */
    public void applyMovement(Input in, boolean sneaking, float sneakFactor) {
        if (!session.isActive() || !input.hasMovement()) return;
        float f = input.forward;
        float s = -input.strafe; // Minecraft's leftImpulse is positive to the left
        if (sneaking) {
            f *= sneakFactor;
            s *= sneakFactor;
        }
        in.forwardImpulse = Mth.clamp(in.forwardImpulse + f, -1, 1);
        in.leftImpulse = Mth.clamp(in.leftImpulse + s, -1, 1);
        if (input.forward > 0.5f) in.up = true;
        if (input.forward < -0.5f) in.down = true;
    }
    //#endif

    /** Mouse movement while in VR: turns the simulated head in the preview, nothing on a headset. */
    public boolean onMouseTurn(double dx, double dy, double sensitivity) {
        if (!session.isActive()) return false;
        if (!session.isHeadset()) {
            double factor = Math.pow(sensitivity * 0.6 + 0.2, 3) * 8.0 * 0.15;
            session.runtime().addLook(-Math.toRadians(dx * factor), -Math.toRadians(dy * factor));
        }
        return true;
    }

    // ---------------------------------------------------------------- status

    /** Text for the HUD and title screen, or null when there is nothing to say. */
    public String statusLine() {
        if (session.isActive() && !session.isHeadset()) return "ResinVR " + session.status();
        if (System.currentTimeMillis() < statusUntil) {
            return session.isActive() ? "ResinVR " + session.status() : "ResinVR: " + session.status() + " F7: desktop VR preview.";
        }
        return null;
    }

    static void setMainTarget(RenderTarget target) {
        ((MinecraftAccessor) Minecraft.getInstance()).resinvr$setMainRenderTarget(target);
    }
}
