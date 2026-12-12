// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.Log;
import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.body.ShieldGesture;
import ai.resincore.resinvr.core.comfort.ComfortVignette;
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
import ai.resincore.resinvr.mc.vivecraft.ClientBridge;
import com.mojang.logging.LogUtils;
import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
//#if MC < 1.21.11
import net.minecraft.client.GraphicsStatus;
//#endif
//#if MC >= 1.21.5
import ai.resincore.resinvr.mc.mixin.ClientInputAccessor;
import net.minecraft.world.phys.Vec2;
//#endif
//#if MC >= 1.21.2
import net.minecraft.client.player.ClientInput;
//#else
import net.minecraft.client.player.Input;
//#endif
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
//#if MC >= 1.21.2
import net.minecraft.world.item.ItemUseAnimation;
//#else
import net.minecraft.world.item.UseAnim;
//#endif
import org.joml.Matrix4f;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.EnumSet;
import java.util.Set;

/**
 * Glue between the version-independent {@link VrSession} and Minecraft.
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
    private boolean frameStarted;
    private boolean vsyncOff;
    private boolean f7Down;
    private long statusUntil;
    private GameInput input = GameInput.none();
    private final ShieldGesture shieldGesture = new ShieldGesture();
    /** Test runs can treat the desktop preview like a headset for frame pacing and focus. */
    private static final boolean TEST_HEADSET_PACING = Boolean.getBoolean("resinvr.test.headsetPacing");
    /** Settings changed for VR and put back when VR stops (null when unchanged). */
    private Boolean savedPauseOnLostFocus;
    private Double savedDistortion;
    /** Where the player was last tick, for the comfort vignette (NaN when unknown). */
    private double lastX = Double.NaN, lastY, lastZ;
    private double motion;
    private static final String SHIELD_BLOCK_SOUND = "minecraft:item.shield.block";
    private static final double SHIELD_UP_SECONDS = 0.03;
    private static final float SHIELD_UP_STRENGTH = 0.3f;
    private static final double SHIELD_HIT_SECONDS = 0.12;
    private static final float SHIELD_HIT_STRENGTH = 1.0f;
    /** The use key is held down for a shield raised by the gesture. */
    private boolean shieldHoldsUse;
    /** The use key is held down for a Vivecraft add-on's item-in-use tracker. */
    private boolean addonHoldsUse;
    /** Ticks to wait before trying again to raise a shield the game did not raise. */
    private int shieldRetry;
    private Player lastPlayer;
    private float lastSetYRot;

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
        // Vivecraft add-ons find their API here (Resin VR provides the mod id "vivecraft").
        ClientBridge.INSTANCE.attach();
        Log.info("ResinVR loaded (Minecraft " + McCompat.versionName() + "). F7 toggles VR.");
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
        if (!McCompat.usesOpenGl(Minecraft.getInstance())) {
            Log.info("VR needs the OpenGL renderer; set Graphics API to OpenGL in the video settings.");
            statusUntil = System.currentTimeMillis() + 30_000;
            return;
        }
        if (session.start(allowPreview)) {
            onStarted();
        } else {
            statusUntil = System.currentTimeMillis() + 30_000;
        }
    }

    private void onStarted() {
        Minecraft mc = Minecraft.getInstance();
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        // Fabulous / improved transparency draws through a post-processing chain sized to the window, not the eyes.
        //#if MC >= 1.21.11
        if (mc.options.improvedTransparency().get()) {
            mc.options.improvedTransparency().set(false);
            Log.info("Turned off improved transparency for VR");
        }
        //#else
        if (mc.options.graphicsMode().get() == GraphicsStatus.FABULOUS) {
            mc.options.graphicsMode().set(GraphicsStatus.FANCY);
            Log.info("Switched graphics from Fabulous to Fancy for VR");
        }
        //#endif
        // The headset paces frames; vsync to the monitor would halve the headset's frame rate.
        setVsyncOff(mc, session.isHeadset());
        if (headsetPacesFrames() && mc.options.pauseOnLostFocus) {
            // The player looks into the headset, not at the monitor: the game window losing focus
            // (a click on the desktop, Link's own window) must not pause the game under them.
            savedPauseOnLostFocus = true;
            mc.options.pauseOnLostFocus = false;
            Log.info("Turned off pause on lost focus for the headset");
        }
        double distortion = mc.options.screenEffectScale().get();
        if (distortion > 0) {
            // Nausea and nether portals warp and spin the view without the head moving, the worst
            // thing for motion sickness; at 0 the game shows its plain green overlay instead.
            savedDistortion = distortion;
            mc.options.screenEffectScale().set(0.0);
            Log.info("Turned off distortion effects for VR");
        }
        lastPlayer = null;
        lastX = Double.NaN;
        motion = 0;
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
        frameStarted = false;
        setVsyncOff(mc, false);
        // Put back what VR changed, unless the player changed it themselves meanwhile.
        if (savedPauseOnLostFocus != null && !mc.options.pauseOnLostFocus) mc.options.pauseOnLostFocus = savedPauseOnLostFocus;
        savedPauseOnLostFocus = null;
        if (savedDistortion != null && mc.options.screenEffectScale().get() == 0.0) mc.options.screenEffectScale().set(savedDistortion);
        savedDistortion = null;
        statusUntil = System.currentTimeMillis() + 15_000;
    }

    public void shutdown() {
        if (session.isActive()) stop("game closing");
    }

    /** True while a headset waits for each frame itself, so the game's own frame caps must stay off. */
    public boolean headsetPacesFrames() {
        return session.isActive() && (session.isHeadset() || TEST_HEADSET_PACING);
    }

    /** How strongly the game is moving the player right now, 0..1, for the comfort vignette. */
    public double motion() { return motion; }

    /**
     * Measures motion the player's body does not make: walking with the stick, smooth turning,
     * falling, riding, knockback. Room-scale steps don't move the player, so they never count.
     */
    private void trackMotion(Minecraft mc) {
        Player player = mc.player;
        if (player == null || McCompat.screen(mc) != null && mc.isPaused()) {
            lastX = Double.NaN;
            motion = 0;
            return;
        }
        double speed = 0;
        if (!Double.isNaN(lastX)) {
            double dx = player.getX() - lastX, dy = player.getY() - lastY, dz = player.getZ() - lastZ;
            double perTick = Math.sqrt(dx * dx + dy * dy + dz * dz);
            speed = perTick > 8 ? 0 : perTick * 20; // a teleport or respawn is not motion
        }
        lastX = player.getX();
        lastY = player.getY();
        lastZ = player.getZ();
        // Snap turns are instant, with no motion to see; only smooth turning counts.
        double turnRate = config.smoothTurn ? input.turn * 20 : 0;
        motion = ComfortVignette.target(speed, turnRate);
    }

    /** True while vsync is held off for the headset; read by the window code. */
    public boolean vsyncOff() { return vsyncOff; }

    private void setVsyncOff(Minecraft mc, boolean off) {
        vsyncOff = off;
        //#if MC >= 26.2
        ((ai.resincore.resinvr.mc.mixin.MinecraftAccessor) mc).resinvr$setWindowSurfaceNeedsReconfiguring(true);
        //#else
        mc.getWindow().updateVsync(!off && mc.options.enableVsync().get());
        //#endif
    }

    // ---------------------------------------------------------------- frame

    /**
     * Starts the VR frame: waits for the headset and puts the player's look on the head. Before
     * GameRenderer.update from 26.1 on (the camera is set up there), else at the start of GameRenderer.render.
     */
    public void beginVrFrame() {
        if (frameStarted) return;
        Minecraft mc = Minecraft.getInstance();
        // Wait for the first resource load: from 1.21.2 on, shaders only exist once it is done.
        if (!startDecided && McCompat.overlay(mc) == null) decideStart();
        test.onFrame();
        if (!session.isActive()) return;
        FrameInfo frame = session.beginFrame(MinecraftAngles.coreYaw(mc.player != null ? mc.player.getYRot() : 0));
        if (frame == null) {
            onStopped();
            return;
        }
        frameStarted = true;
        syncPlayerRotation(mc);
        ClientBridge.INSTANCE.onFrame();
    }

    /** GameRenderer.render, before anything is drawn (from 26.1 on: just before the first clear). */
    public void onRenderStart() {
        beginVrFrame();
        if (!frameStarted) return;
        renderer.beginFrame(session.shouldRender());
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
        player.setXRot(clamp(headX, -90, 90));
        player.yHeadRot = y;
        lastSetYRot = player.getYRot();
    }

    /** GameRenderer.render, after the GUI was drawn. */
    public void onRenderEnd() {
        renderer.endFrame();
        frameStarted = false;
        test.afterFrame();
    }

    /** Eye projection while an eye is being drawn, else null. */
    public Matrix4f eyeProjection(float far) {
        int eye = renderer.currentEye();
        if (eye < 0) return null;
        return McCompat.eyeProjection(session.eyeFov(eye), far);
    }

    /** From 26.1 on: the head pose for the camera while a VR frame is being set up, else null. */
    public Pose cameraHeadPose() {
        return frameStarted && session.shouldRender() ? session.head() : null;
    }

    /**
     * From 26.1 on: a projection for culling that holds both eyes' views (with some margin), in the
     * normal depth convention vanilla uses for culling.
     */
    public Matrix4f cullingProjection(float far, boolean zeroToOne) {
        if (!frameStarted || !session.shouldRender()) return null;
        double l = 0, r = 0, d = 0, u = 0;
        for (int i = 0; i < session.eyeCount(); i++) {
            Fov f = session.eyeFov(i);
            l = Math.min(l, f.tanLeft());
            r = Math.max(r, f.tanRight());
            d = Math.min(d, f.tanDown());
            u = Math.max(u, f.tanUp());
        }
        double m = 1.2 * McCompat.NEAR;
        return new Matrix4f().setFrustum((float) (l * m), (float) (r * m), (float) (d * m), (float) (u * m), McCompat.NEAR, far, zeroToOne);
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
        ClientBridge.INSTANCE.onTickStart();
        boolean f7 = McCompat.isF7Down(mc);
        if (f7 && !f7Down && McCompat.screen(mc) == null) {
            if (session.isActive()) stop("F7 pressed");
            else start(true);
        }
        f7Down = f7;

        if (!session.isActive()) {
            input = GameInput.none();
            dropShield(mc);
            return;
        }
        input = session.pollInput();
        trackMotion(mc);
        Set<Hand> claimed = ClientBridge.INSTANCE.onTickInput(McCompat.screen(mc) != null);
        if (McCompat.screen(mc) != null) {
            // Menus: the right trigger clicks where the laser points.
            pointer.handleMenuInput(input);
            releaseKeys(input.released);
            dropShield(mc);
            return;
        }
        input = withoutClaimedUse(mc, input, claimed);
        applyKeys(mc);
        applyShieldGesture(mc);
        applyAddonItemInUse(mc);
    }

    /** Minecraft.tick, at its end. */
    public void onTickEnd() {
        ClientBridge.INSTANCE.onTickEnd();
    }

    /**
     * A Vivecraft add-on's interact module took a controller's use control: that press must not also
     * use the held item. Use stays when another controller holds it down.
     */
    private GameInput withoutClaimedUse(Minecraft mc, GameInput in, Set<Hand> claimed) {
        if (claimed.isEmpty()) return in;
        boolean freeUse = false;
        for (Hand h : Hand.values()) freeUse |= session.useHeld(h) && !claimed.contains(h);
        if (freeUse || !in.held.contains(Action.USE) && !in.pressed.contains(Action.USE)) return in;
        Set<Action> held = EnumSet.copyOf(in.held);
        Set<Action> pressed = in.pressed.isEmpty() ? EnumSet.noneOf(Action.class) : EnumSet.copyOf(in.pressed);
        held.remove(Action.USE);
        pressed.remove(Action.USE);
        if (!shieldHoldsUse && !addonHoldsUse) mc.options.keyUse.setDown(false);
        return new GameInput(in.forward, in.strafe, in.turn, held, pressed, in.released);
    }

    /** Holds the use key down while a Vivecraft add-on's item-in-use tracker asks for it. */
    private void applyAddonItemInUse(Minecraft mc) {
        if (ClientBridge.INSTANCE.itemInUse()) {
            mc.options.keyUse.setDown(true);
            addonHoldsUse = true;
        } else if (addonHoldsUse) {
            addonHoldsUse = false;
            if (!input.held.contains(Action.USE) && !shieldHoldsUse) mc.options.keyUse.setDown(false);
        }
    }

    /**
     * Blocks while a held shield is up in front of the player (see {@link ShieldGesture}). The shield
     * is raised through its own hand, so raising it never uses the other hand's item (placing a
     * block, eating); the use key is then held down because the game stops using an item as soon
     * as the use key is up. The controller's use button keeps working as before.
     */
    private void applyShieldGesture(Minecraft mc) {
        LocalPlayer player = mc.player;
        InteractionHand hand = player == null || !config.shieldGesture ? null : shieldHand(player);
        Hand side = hand == null ? null : controllerFor(player, hand);
        if (side == null || !session.controller(side).active) {
            shieldGesture.reset();
            dropShield(mc);
            return;
        }
        if (!shieldGesture.update(session.head(), session.grip(side), 1)) {
            dropShield(mc);
            return;
        }
        if (!player.isUsingItem() && mc.gameMode != null) {
            if (shieldRetry > 0) {
                shieldRetry--;
            } else if (!onCooldown(player, player.getItemInHand(hand))) {
                mc.gameMode.useItem(player, hand);
                shieldRetry = 4;
            }
        }
        if (player.isUsingItem() && player.getUsedItemHand() == hand) {
            mc.options.keyUse.setDown(true);
            // A light tap as the shield comes up.
            if (!shieldHoldsUse) session.vibrate(side, SHIELD_UP_SECONDS, SHIELD_UP_STRENGTH);
            shieldHoldsUse = true;
        } else {
            dropShield(mc);
        }
    }

    /**
     * A sound started. The shield's block sound at the player while they block means the shield
     * just stopped a hit: a firm pulse in the hand that holds it, whether it was raised by the
     * gesture or the button.
     */
    public void onSound(String id, double x, double y, double z) {
        if (!session.isActive() || !SHIELD_BLOCK_SOUND.equals(id)) return;
        Player player = Minecraft.getInstance().player;
        if (player == null || !player.isBlocking()) return;
        double dx = x - player.getX(), dy = y - player.getY(), dz = z - player.getZ();
        if (dx * dx + dy * dy + dz * dz > 4) return;
        session.vibrate(controllerFor(player, player.getUsedItemHand()), SHIELD_HIT_SECONDS, SHIELD_HIT_STRENGTH);
    }

    /** Lets go of the use key if the shield gesture held it, unless the use button is down. */
    private void dropShield(Minecraft mc) {
        shieldRetry = 0;
        if (!shieldHoldsUse) return;
        shieldHoldsUse = false;
        if (!input.held.contains(Action.USE) && !addonHoldsUse) mc.options.keyUse.setDown(false);
    }

    /** The hand holding something that blocks, the main hand first; null if neither does. */
    private static InteractionHand shieldHand(LocalPlayer player) {
        if (blocks(player.getMainHandItem())) return InteractionHand.MAIN_HAND;
        if (blocks(player.getOffhandItem())) return InteractionHand.OFF_HAND;
        return null;
    }

    /** Minecraft's own clamp left {@code Mth} in 26.4; Java's needs Java 21. */
    private static float clamp(float value, float min, float max) {
        return value < min ? min : Math.min(value, max);
    }

    private static boolean blocks(ItemStack stack) {
        //#if MC >= 1.21.2
        return !stack.isEmpty() && stack.getUseAnimation() == ItemUseAnimation.BLOCK;
        //#else
        return !stack.isEmpty() && stack.getUseAnimation() == UseAnim.BLOCK;
        //#endif
    }

    private static boolean onCooldown(LocalPlayer player, ItemStack stack) {
        //#if MC >= 1.21.2
        return player.getCooldowns().isOnCooldown(stack);
        //#else
        return player.getCooldowns().isOnCooldown(stack.getItem());
        //#endif
    }

    /** The controller whose drawn hand holds a game hand's item: the main hand is on the player's main arm. */
    public static Hand controllerFor(Player player, InteractionHand hand) {
        HumanoidArm arm = hand == InteractionHand.MAIN_HAND ? player.getMainArm() : player.getMainArm().getOpposite();
        return arm == HumanoidArm.RIGHT ? Hand.RIGHT : Hand.LEFT;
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
        McCompat.setSelectedSlot(mc, Math.floorMod(McCompat.selectedSlot(mc) + step, 9));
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

    //#if MC >= 1.21.5
    /** KeyboardInput.tick: adds the left stick to the keyboard's movement (the player scales it for sneaking). */
    public void applyMovement(ClientInput in) {
        if (!session.isActive() || !input.hasMovement()) return;
        ClientInputAccessor acc = (ClientInputAccessor) in;
        Vec2 move = acc.resinvr$getMoveVector();
        float left = clamp(move.x - input.strafe, -1, 1); // x is positive to the left
        float forward = clamp(move.y + input.forward, -1, 1);
        float length = Mth.sqrt(left * left + forward * forward);
        if (length > 1) {
            left /= length;
            forward /= length;
        }
        acc.resinvr$setMoveVector(new Vec2(left, forward));
        net.minecraft.world.entity.player.Input k = in.keyPresses;
        in.keyPresses = new net.minecraft.world.entity.player.Input(k.forward() || input.forward > 0.5f,
                k.backward() || input.forward < -0.5f, k.left(), k.right(), k.jump(), k.shift(), k.sprint());
    }
    //#elif MC >= 1.21.2
    /** KeyboardInput.tick: adds the left stick to the keyboard's movement (the player scales it for sneaking). */
    public void applyMovement(ClientInput in) {
        if (!session.isActive() || !input.hasMovement()) return;
        in.forwardImpulse = clamp(in.forwardImpulse + input.forward, -1, 1);
        in.leftImpulse = clamp(in.leftImpulse - input.strafe, -1, 1); // leftImpulse is positive to the left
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
        in.forwardImpulse = clamp(in.forwardImpulse + f, -1, 1);
        in.leftImpulse = clamp(in.leftImpulse + s, -1, 1);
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
}
