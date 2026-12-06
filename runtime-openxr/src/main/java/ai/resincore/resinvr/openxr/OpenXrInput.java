// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.openxr;

import ai.resincore.resinvr.core.Log;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.runtime.ControllerState;
import ai.resincore.resinvr.core.runtime.VrException;
import org.lwjgl.PointerBuffer;
import org.lwjgl.openxr.XrAction;
import org.lwjgl.openxr.XrActionCreateInfo;
import org.lwjgl.openxr.XrActionSet;
import org.lwjgl.openxr.XrActionSetCreateInfo;
import org.lwjgl.openxr.XrActionSpaceCreateInfo;
import org.lwjgl.openxr.XrActionStateBoolean;
import org.lwjgl.openxr.XrActionStateFloat;
import org.lwjgl.openxr.XrActionStateGetInfo;
import org.lwjgl.openxr.XrActionStateVector2f;
import org.lwjgl.openxr.XrActionSuggestedBinding;
import org.lwjgl.openxr.XrActionsSyncInfo;
import org.lwjgl.openxr.XrActiveActionSet;
import org.lwjgl.openxr.XrHapticActionInfo;
import org.lwjgl.openxr.XrHapticBaseHeader;
import org.lwjgl.openxr.XrHapticVibration;
import org.lwjgl.openxr.XrInstance;
import org.lwjgl.openxr.XrInteractionProfileSuggestedBinding;
import org.lwjgl.openxr.XrSession;
import org.lwjgl.openxr.XrSessionActionSetsAttachInfo;
import org.lwjgl.openxr.XrSpace;
import org.lwjgl.openxr.XrSpaceLocation;
import org.lwjgl.system.MemoryStack;

import java.nio.LongBuffer;
import java.util.ArrayList;
import java.util.List;

import static org.lwjgl.openxr.XR10.*;

/**
 * Controller input through OpenXR actions. The game's actions are declared once, the runtime is told
 * which controller inputs suit them for each interaction profile it may know, and every frame the
 * current values are read per hand. Profile and input paths come from the OpenXR specification.
 */
final class OpenXrInput {
    private static final String[] HANDS = {"/user/hand/left", "/user/hand/right"};

    private final XrInstance instance;
    private final XrSession session;
    private final XrActionSet set;
    private final long[] handPaths = new long[2];
    private final XrAction aim;
    private final XrAction grip;
    private final XrAction trigger;
    private final XrAction squeeze;
    private final XrAction stick;
    private final XrAction primary;
    private final XrAction secondary;
    private final XrAction stickClick;
    private final XrAction menu;
    private final XrAction haptic;
    private final XrSpace[] aimSpaces = new XrSpace[2];
    private final XrSpace[] gripSpaces = new XrSpace[2];

    OpenXrInput(XrInstance instance, XrSession session, MemoryStack stack) throws VrException {
        this.instance = instance;
        this.session = session;
        for (int i = 0; i < 2; i++) handPaths[i] = path(stack, HANDS[i]);

        PointerBuffer ptr = stack.mallocPointer(1);
        check(xrCreateActionSet(instance, XrActionSetCreateInfo.calloc(stack).type$Default()
                .actionSetName(stack.UTF8("gameplay"))
                .localizedActionSetName(stack.UTF8("Gameplay"))
                .priority(0), ptr), "xrCreateActionSet");
        set = new XrActionSet(ptr.get(0), instance);

        aim = action(stack, "aim", "Aim pose", XR_ACTION_TYPE_POSE_INPUT);
        grip = action(stack, "grip", "Grip pose", XR_ACTION_TYPE_POSE_INPUT);
        trigger = action(stack, "trigger", "Attack / use", XR_ACTION_TYPE_FLOAT_INPUT);
        squeeze = action(stack, "squeeze", "Grab", XR_ACTION_TYPE_FLOAT_INPUT);
        stick = action(stack, "thumbstick", "Move / turn", XR_ACTION_TYPE_VECTOR2F_INPUT);
        primary = action(stack, "primary", "Jump / inventory", XR_ACTION_TYPE_BOOLEAN_INPUT);
        secondary = action(stack, "secondary", "Sneak / recenter", XR_ACTION_TYPE_BOOLEAN_INPUT);
        stickClick = action(stack, "thumbstick_click", "Sprint", XR_ACTION_TYPE_BOOLEAN_INPUT);
        menu = action(stack, "menu", "Pause", XR_ACTION_TYPE_BOOLEAN_INPUT);
        haptic = action(stack, "haptic", "Vibration", XR_ACTION_TYPE_VIBRATION_OUTPUT);

        suggestBindings(stack);

        PointerBuffer sets = stack.mallocPointer(1).put(0, set.address());
        check(xrAttachSessionActionSets(session, XrSessionActionSetsAttachInfo.calloc(stack).type$Default().actionSets(sets)),
                "xrAttachSessionActionSets");

        for (int i = 0; i < 2; i++) {
            aimSpaces[i] = actionSpace(stack, aim, handPaths[i]);
            gripSpaces[i] = actionSpace(stack, grip, handPaths[i]);
        }
    }

    private XrAction action(MemoryStack stack, String name, String label, int type) throws VrException {
        LongBuffer subpaths = stack.longs(handPaths[0], handPaths[1]);
        PointerBuffer ptr = stack.mallocPointer(1);
        check(xrCreateAction(set, XrActionCreateInfo.calloc(stack).type$Default()
                .actionName(stack.UTF8(name))
                .localizedActionName(stack.UTF8(label))
                .actionType(type)
                .subactionPaths(subpaths), ptr), "xrCreateAction " + name);
        return new XrAction(ptr.get(0), set);
    }

    private XrSpace actionSpace(MemoryStack stack, XrAction action, long hand) throws VrException {
        PointerBuffer ptr = stack.mallocPointer(1);
        check(xrCreateActionSpace(session, XrActionSpaceCreateInfo.calloc(stack).type$Default()
                .action(action).subactionPath(hand).poseInActionSpace(OpenXrRuntime::identity), ptr), "xrCreateActionSpace");
        return new XrSpace(ptr.get(0), session);
    }

    /** One suggested binding: an action and a full input path. */
    private static final class Bind {
        final XrAction action;
        final String path;

        Bind(XrAction action, String path) {
            this.action = action;
            this.path = path;
        }
    }

    private void suggestBindings(MemoryStack stack) {
        String l = HANDS[0];
        String r = HANDS[1];

        List<Bind> simple = new ArrayList<Bind>();
        both(simple, aim, "/input/aim/pose");
        both(simple, grip, "/input/grip/pose");
        both(simple, trigger, "/input/select/click");
        both(simple, menu, "/input/menu/click");
        both(simple, haptic, "/output/haptic");
        suggest(stack, "/interaction_profiles/khr/simple_controller", simple);

        List<Bind> touch = new ArrayList<Bind>();
        both(touch, aim, "/input/aim/pose");
        both(touch, grip, "/input/grip/pose");
        both(touch, trigger, "/input/trigger/value");
        both(touch, squeeze, "/input/squeeze/value");
        both(touch, stick, "/input/thumbstick");
        both(touch, stickClick, "/input/thumbstick/click");
        touch.add(new Bind(primary, l + "/input/x/click"));
        touch.add(new Bind(secondary, l + "/input/y/click"));
        touch.add(new Bind(primary, r + "/input/a/click"));
        touch.add(new Bind(secondary, r + "/input/b/click"));
        touch.add(new Bind(menu, l + "/input/menu/click"));
        both(touch, haptic, "/output/haptic");
        suggest(stack, "/interaction_profiles/oculus/touch_controller", touch);

        List<Bind> index = new ArrayList<Bind>();
        both(index, aim, "/input/aim/pose");
        both(index, grip, "/input/grip/pose");
        both(index, trigger, "/input/trigger/value");
        both(index, squeeze, "/input/squeeze/value");
        both(index, stick, "/input/thumbstick");
        both(index, stickClick, "/input/thumbstick/click");
        index.add(new Bind(primary, l + "/input/a/click"));
        index.add(new Bind(menu, l + "/input/b/click"));
        index.add(new Bind(primary, r + "/input/a/click"));
        index.add(new Bind(secondary, r + "/input/b/click"));
        both(index, haptic, "/output/haptic");
        suggest(stack, "/interaction_profiles/valve/index_controller", index);

        List<Bind> vive = new ArrayList<Bind>();
        both(vive, aim, "/input/aim/pose");
        both(vive, grip, "/input/grip/pose");
        both(vive, trigger, "/input/trigger/value");
        both(vive, squeeze, "/input/squeeze/click");
        both(vive, stick, "/input/trackpad");
        vive.add(new Bind(stickClick, l + "/input/trackpad/click"));
        vive.add(new Bind(primary, r + "/input/trackpad/click"));
        vive.add(new Bind(menu, l + "/input/menu/click"));
        vive.add(new Bind(secondary, r + "/input/menu/click"));
        both(vive, haptic, "/output/haptic");
        suggest(stack, "/interaction_profiles/htc/vive_controller", vive);

        List<Bind> wmr = new ArrayList<Bind>();
        both(wmr, aim, "/input/aim/pose");
        both(wmr, grip, "/input/grip/pose");
        both(wmr, trigger, "/input/trigger/value");
        both(wmr, squeeze, "/input/squeeze/click");
        both(wmr, stick, "/input/thumbstick");
        both(wmr, stickClick, "/input/thumbstick/click");
        wmr.add(new Bind(primary, l + "/input/trackpad/click"));
        wmr.add(new Bind(primary, r + "/input/trackpad/click"));
        wmr.add(new Bind(menu, l + "/input/menu/click"));
        wmr.add(new Bind(secondary, r + "/input/menu/click"));
        both(wmr, haptic, "/output/haptic");
        suggest(stack, "/interaction_profiles/microsoft/motion_controller", wmr);
    }

    private static void both(List<Bind> list, XrAction action, String input) {
        list.add(new Bind(action, HANDS[0] + input));
        list.add(new Bind(action, HANDS[1] + input));
    }

    /** A profile the runtime doesn't accept is logged and skipped; the others still apply. */
    private void suggest(MemoryStack outer, String profile, List<Bind> binds) {
        try (MemoryStack stack = outer.push()) {
            XrActionSuggestedBinding.Buffer buf = XrActionSuggestedBinding.calloc(binds.size(), stack);
            for (int i = 0; i < binds.size(); i++) {
                buf.get(i).action(binds.get(i).action).binding(path(stack, binds.get(i).path));
            }
            int result = xrSuggestInteractionProfileBindings(instance, XrInteractionProfileSuggestedBinding.calloc(stack)
                    .type$Default().interactionProfile(path(stack, profile)).suggestedBindings(buf));
            if (result != XR_SUCCESS) Log.info("OpenXR did not accept bindings for " + profile + " (" + result + ")");
        } catch (VrException e) {
            Log.info("OpenXR bindings for " + profile + " skipped: " + e.getMessage());
        }
    }

    private long path(MemoryStack stack, String path) throws VrException {
        LongBuffer out = stack.mallocLong(1);
        check(xrStringToPath(instance, path, out), "xrStringToPath " + path);
        return out.get(0);
    }

    void sync(MemoryStack stack) throws VrException {
        XrActiveActionSet.Buffer active = XrActiveActionSet.calloc(1, stack);
        active.get(0).actionSet(set).subactionPath(XR_NULL_PATH);
        int result = xrSyncActions(session, XrActionsSyncInfo.calloc(stack).type$Default().activeActionSets(active));
        if (result != XR_SESSION_NOT_FOCUSED) check(result, "xrSyncActions");
    }

    /** @param hand 0 = left, 1 = right */
    ControllerState read(MemoryStack stack, int hand, XrSpace base, long time) throws VrException {
        long sub = handPaths[hand];
        Pose aimPose = locate(stack, aimSpaces[hand], base, time);
        Pose gripPose = locate(stack, gripSpaces[hand], base, time);
        if (aimPose == null) return ControllerState.INACTIVE;
        if (gripPose == null) gripPose = aimPose;

        XrActionStateVector2f s = XrActionStateVector2f.calloc(stack).type$Default();
        check(xrGetActionStateVector2f(session, info(stack, stick, sub), s), "xrGetActionStateVector2f");
        float sx = s.isActive() ? s.currentState().x() : 0;
        float sy = s.isActive() ? s.currentState().y() : 0;
        return new ControllerState(true, aimPose, gripPose,
                floatState(stack, trigger, sub), floatState(stack, squeeze, sub), sx, sy,
                boolState(stack, primary, sub), boolState(stack, secondary, sub),
                boolState(stack, stickClick, sub), boolState(stack, menu, sub));
    }

    /**
     * One vibration pulse on a hand's controller; the runtime picks the frequency.
     *
     * @param hand 0 = left, 1 = right
     */
    void vibrate(MemoryStack stack, int hand, long nanos, float amplitude) throws VrException {
        XrHapticVibration vibration = XrHapticVibration.calloc(stack).type$Default()
                .duration(nanos).frequency(XR_FREQUENCY_UNSPECIFIED).amplitude(amplitude);
        XrHapticActionInfo info = XrHapticActionInfo.calloc(stack).type$Default().action(haptic).subactionPath(handPaths[hand]);
        check(xrApplyHapticFeedback(session, info, XrHapticBaseHeader.create(vibration.address())), "xrApplyHapticFeedback");
    }

    private Pose locate(MemoryStack stack, XrSpace space, XrSpace base, long time) throws VrException {
        XrSpaceLocation loc = XrSpaceLocation.calloc(stack).type$Default();
        check(xrLocateSpace(space, base, time, loc), "xrLocateSpace");
        long need = XR_SPACE_LOCATION_ORIENTATION_VALID_BIT | XR_SPACE_LOCATION_POSITION_VALID_BIT;
        if ((loc.locationFlags() & need) != need) return null;
        return OpenXrRuntime.pose(loc.pose());
    }

    private XrActionStateGetInfo info(MemoryStack stack, XrAction action, long sub) {
        return XrActionStateGetInfo.calloc(stack).type$Default().action(action).subactionPath(sub);
    }

    private float floatState(MemoryStack stack, XrAction action, long sub) throws VrException {
        XrActionStateFloat st = XrActionStateFloat.calloc(stack).type$Default();
        check(xrGetActionStateFloat(session, info(stack, action, sub), st), "xrGetActionStateFloat");
        return st.isActive() ? st.currentState() : 0;
    }

    private boolean boolState(MemoryStack stack, XrAction action, long sub) throws VrException {
        XrActionStateBoolean st = XrActionStateBoolean.calloc(stack).type$Default();
        check(xrGetActionStateBoolean(session, info(stack, action, sub), st), "xrGetActionStateBoolean");
        return st.isActive() && st.currentState();
    }

    void destroy() {
        for (int i = 0; i < 2; i++) {
            if (aimSpaces[i] != null) xrDestroySpace(aimSpaces[i]);
            if (gripSpaces[i] != null) xrDestroySpace(gripSpaces[i]);
        }
        xrDestroyActionSet(set); // also destroys its actions
    }

    private void check(int result, String what) throws VrException {
        OpenXrProvider.check(instance, result, what);
    }
}
