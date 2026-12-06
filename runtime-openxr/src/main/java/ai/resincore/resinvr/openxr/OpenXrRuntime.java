// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.openxr;

import ai.resincore.resinvr.core.Log;
import ai.resincore.resinvr.core.math.Fov;
import ai.resincore.resinvr.core.math.Pose;
import ai.resincore.resinvr.core.math.Quat;
import ai.resincore.resinvr.core.math.Vec3;
import ai.resincore.resinvr.core.runtime.ControllerState;
import ai.resincore.resinvr.core.runtime.EyeView;
import ai.resincore.resinvr.core.runtime.FrameInfo;
import ai.resincore.resinvr.core.runtime.Hand;
import ai.resincore.resinvr.core.runtime.VrException;
import ai.resincore.resinvr.core.runtime.VrRuntime;
import org.lwjgl.PointerBuffer;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;
import org.lwjgl.openxr.KHROpenGLEnable;
import org.lwjgl.openxr.XR10;
import org.lwjgl.openxr.XrCompositionLayerProjection;
import org.lwjgl.openxr.XrCompositionLayerProjectionView;
import org.lwjgl.openxr.XrEventDataBuffer;
import org.lwjgl.openxr.XrEventDataSessionStateChanged;
import org.lwjgl.openxr.XrFovf;
import org.lwjgl.openxr.XrFrameBeginInfo;
import org.lwjgl.openxr.XrFrameEndInfo;
import org.lwjgl.openxr.XrFrameState;
import org.lwjgl.openxr.XrFrameWaitInfo;
import org.lwjgl.openxr.XrGraphicsBindingOpenGLWin32KHR;
import org.lwjgl.openxr.XrGraphicsBindingOpenGLXlibKHR;
import org.lwjgl.openxr.XrGraphicsRequirementsOpenGLKHR;
import org.lwjgl.openxr.XrInstance;
import org.lwjgl.openxr.XrPosef;
import org.lwjgl.openxr.XrReferenceSpaceCreateInfo;
import org.lwjgl.openxr.XrSession;
import org.lwjgl.openxr.XrSessionBeginInfo;
import org.lwjgl.openxr.XrSessionCreateInfo;
import org.lwjgl.openxr.XrSpace;
import org.lwjgl.openxr.XrSpaceLocation;
import org.lwjgl.openxr.XrSwapchain;
import org.lwjgl.openxr.XrSwapchainCreateInfo;
import org.lwjgl.openxr.XrSwapchainImageAcquireInfo;
import org.lwjgl.openxr.XrSwapchainImageBaseHeader;
import org.lwjgl.openxr.XrSwapchainImageOpenGLKHR;
import org.lwjgl.openxr.XrSwapchainImageReleaseInfo;
import org.lwjgl.openxr.XrSwapchainImageWaitInfo;
import org.lwjgl.openxr.XrView;
import org.lwjgl.openxr.XrViewConfigurationView;
import org.lwjgl.openxr.XrViewLocateInfo;
import org.lwjgl.openxr.XrViewState;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.Platform;

import java.nio.IntBuffer;
import java.nio.LongBuffer;

import static org.lwjgl.openxr.XR10.*;
import static org.lwjgl.system.MemoryUtil.NULL;

/**
 * VR through OpenXR with the OpenGL graphics binding, written against the OpenXR 1.0 specification.
 * Works with any conformant runtime: SteamVR, Meta/Oculus, Windows Mixed Reality, Monado, WiVRn, ...
 */
public final class OpenXrRuntime implements VrRuntime {
    // OpenGL formats we can copy Minecraft's 8-bit color into, best first. sRGB formats show the
    // game's (already gamma-encoded) colors as they are when copied without conversion.
    private static final long GL_SRGB8_ALPHA8 = 0x8C43;
    private static final long GL_SRGB8 = 0x8C41;
    private static final long GL_RGBA8 = 0x8058;
    private static final long GL_RGB10_A2 = 0x8059;

    private final XrInstance instance;
    private final long systemId;
    private final String runtimeName;
    private final String systemName;

    private XrSession session;
    private XrSpace playSpace;
    private OpenXrInput input;
    /** Pulses waiting for the next frame, per hand (0 = left): duration in nanoseconds, 0 for none. */
    private final long[] pulseNanos = new long[2];
    private final float[] pulseAmplitude = new float[2];
    private final Swapchain[] swapchains = new Swapchain[2];
    private XrView.Buffer views;
    private XrEventDataBuffer eventBuffer;
    private int copyFramebuffer;

    private int sessionState = XR_SESSION_STATE_UNKNOWN;
    private boolean sessionRunning;
    private boolean exitRequested;
    private boolean frameBegun;
    private boolean frameShouldRender;
    private long predictedDisplayTime;
    private final boolean[] eyeSubmitted = new boolean[2];
    private Pose lastHead = new Pose(new Vec3(0, 1.6, 0), Quat.IDENTITY);
    private EyeView[] lastEyes;

    OpenXrRuntime(XrInstance instance, long systemId, String runtimeName, String systemName) {
        this.instance = instance;
        this.systemId = systemId;
        this.runtimeName = runtimeName;
        this.systemName = systemName;
        Fov fallback = Fov.symmetric(Math.toRadians(100), 0.9);
        lastEyes = new EyeView[]{new EyeView(lastHead, fallback), new EyeView(lastHead, fallback)};
    }

    @Override public String id() { return "openxr"; }

    @Override public String displayName() { return "OpenXR: " + runtimeName + " - " + systemName; }

    @Override public boolean isHeadset() { return true; }

    @Override
    public void start() throws VrException {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            // The spec requires asking for the graphics requirements before creating the session.
            if (AndroidXr.active()) {
                AndroidXr.checkGraphicsRequirements(instance, systemId);
            } else {
                XrGraphicsRequirementsOpenGLKHR req = XrGraphicsRequirementsOpenGLKHR.calloc(stack).type$Default();
                check(KHROpenGLEnable.xrGetOpenGLGraphicsRequirementsKHR(instance, systemId, req), "xrGetOpenGLGraphicsRequirementsKHR");
            }

            long binding = graphicsBinding(stack);
            PointerBuffer ptr = stack.mallocPointer(1);
            check(xrCreateSession(instance, XrSessionCreateInfo.calloc(stack).type$Default().next(binding).systemId(systemId), ptr),
                    "xrCreateSession");
            session = new XrSession(ptr.get(0), instance);

            playSpace = createPlaySpace(stack);
            createSwapchains(stack);
            input = new OpenXrInput(instance, session, stack);
            eventBuffer = XrEventDataBuffer.calloc();
            copyFramebuffer = GL30.glGenFramebuffers();

            // Wait briefly for READY so the first frames already go to the headset.
            long deadline = System.nanoTime() + 3_000_000_000L;
            while (!sessionRunning && !exitRequested && System.nanoTime() < deadline) {
                pollEvents();
                if (!sessionRunning) Thread.sleep(10);
            }
            Log.info("OpenXR session " + (sessionRunning ? "running" : "created, waiting for the headset to become ready")
                    + "; eye size " + eyeWidth() + "x" + eyeHeight());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            stop();
            throw new VrException("interrupted while starting OpenXR");
        } catch (VrException | RuntimeException e) {
            stop();
            throw e;
        }
    }

    private long graphicsBinding(MemoryStack stack) throws VrException {
        if (AndroidXr.active()) return AndroidXr.graphicsBinding(stack);
        Platform platform = Platform.get();
        if (platform == Platform.WINDOWS) {
            long dc = org.lwjgl.opengl.WGL.wglGetCurrentDC();
            long rc = org.lwjgl.opengl.WGL.wglGetCurrentContext();
            if (dc == NULL || rc == NULL) throw new VrException("no current OpenGL context");
            return XrGraphicsBindingOpenGLWin32KHR.calloc(stack).type$Default().hDC(dc).hGLRC(rc).address();
        }
        if (platform == Platform.LINUX) {
            long display = org.lwjgl.opengl.GLX12.glXGetCurrentDisplay();
            long drawable = org.lwjgl.opengl.GLX.glXGetCurrentDrawable();
            long context = org.lwjgl.opengl.GLX.glXGetCurrentContext();
            if (display == NULL || context == NULL) throw new VrException("no current GLX context (Wayland-only sessions are not supported yet)");
            return XrGraphicsBindingOpenGLXlibKHR.calloc(stack).type$Default()
                    .xDisplay(display).glxDrawable(drawable).glxContext(context).address();
        }
        throw new VrException("OpenXR with OpenGL is not available on " + platform.getName());
    }

    private XrSpace createPlaySpace(MemoryStack stack) throws VrException {
        IntBuffer count = stack.mallocInt(1);
        check(xrEnumerateReferenceSpaces(session, count, null), "xrEnumerateReferenceSpaces");
        IntBuffer types = stack.mallocInt(count.get(0));
        check(xrEnumerateReferenceSpaces(session, count, types), "xrEnumerateReferenceSpaces");
        int type = XR_REFERENCE_SPACE_TYPE_LOCAL;
        for (int i = 0; i < count.get(0); i++) {
            if (types.get(i) == XR_REFERENCE_SPACE_TYPE_STAGE) type = XR_REFERENCE_SPACE_TYPE_STAGE;
        }
        XrReferenceSpaceCreateInfo info = XrReferenceSpaceCreateInfo.calloc(stack).type$Default()
                .referenceSpaceType(type).poseInReferenceSpace(OpenXrRuntime::identity);
        PointerBuffer ptr = stack.mallocPointer(1);
        check(xrCreateReferenceSpace(session, info, ptr), "xrCreateReferenceSpace");
        Log.info("OpenXR play space: " + (type == XR_REFERENCE_SPACE_TYPE_STAGE ? "stage (room scale)" : "local (seated)"));
        return new XrSpace(ptr.get(0), session);
    }

    static void identity(XrPosef pose) {
        pose.orientation().set(0, 0, 0, 1);
        pose.position$().set(0, 0, 0);
    }

    private void createSwapchains(MemoryStack stack) throws VrException {
        IntBuffer count = stack.mallocInt(1);
        check(xrEnumerateViewConfigurationViews(instance, systemId, XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO, count, null),
                "xrEnumerateViewConfigurationViews");
        if (count.get(0) != 2) throw new VrException("headset reports " + count.get(0) + " views, expected 2");
        XrViewConfigurationView.Buffer configViews = XrViewConfigurationView.calloc(2, stack);
        for (XrViewConfigurationView v : configViews) v.type$Default();
        check(xrEnumerateViewConfigurationViews(instance, systemId, XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO, count, configViews),
                "xrEnumerateViewConfigurationViews");

        check(xrEnumerateSwapchainFormats(session, count, null), "xrEnumerateSwapchainFormats");
        LongBuffer formats = stack.mallocLong(count.get(0));
        check(xrEnumerateSwapchainFormats(session, count, formats), "xrEnumerateSwapchainFormats");
        long format = pickFormat(formats, count.get(0));

        for (int eye = 0; eye < 2; eye++) {
            XrViewConfigurationView v = configViews.get(eye);
            int w = v.recommendedImageRectWidth();
            int h = v.recommendedImageRectHeight();
            XrSwapchainCreateInfo info = XrSwapchainCreateInfo.calloc(stack).type$Default()
                    .usageFlags(XR_SWAPCHAIN_USAGE_COLOR_ATTACHMENT_BIT | XR_SWAPCHAIN_USAGE_TRANSFER_DST_BIT)
                    .format(format).sampleCount(1).width(w).height(h).faceCount(1).arraySize(1).mipCount(1);
            PointerBuffer ptr = stack.mallocPointer(1);
            check(xrCreateSwapchain(session, info, ptr), "xrCreateSwapchain");
            XrSwapchain handle = new XrSwapchain(ptr.get(0), session);

            check(xrEnumerateSwapchainImages(handle, count, null), "xrEnumerateSwapchainImages");
            int n = count.get(0);
            XrSwapchainImageOpenGLKHR.Buffer images = XrSwapchainImageOpenGLKHR.calloc(n);
            // XrSwapchainImageOpenGLESKHR has the same layout, only another type.
            int imageType = AndroidXr.active() ? AndroidXr.TYPE_SWAPCHAIN_IMAGE_OPENGL_ES : KHROpenGLEnable.XR_TYPE_SWAPCHAIN_IMAGE_OPENGL_KHR;
            for (XrSwapchainImageOpenGLKHR img : images) img.type(imageType);
            check(xrEnumerateSwapchainImages(handle, count, XrSwapchainImageBaseHeader.create(images.address(), n)),
                    "xrEnumerateSwapchainImages");
            int[] textures = new int[n];
            for (int i = 0; i < n; i++) textures[i] = images.get(i).image();
            images.free();
            swapchains[eye] = new Swapchain(handle, w, h, textures);
        }
        views = XrView.calloc(2);
        for (XrView v : views) v.type$Default();
        Log.info(String.format("OpenXR swapchains %dx%d, format 0x%X", swapchains[0].width, swapchains[0].height, format));
    }

    private static long pickFormat(LongBuffer formats, int count) throws VrException {
        long[] preferred = {GL_SRGB8_ALPHA8, GL_SRGB8, GL_RGBA8, GL_RGB10_A2};
        for (long want : preferred) {
            for (int i = 0; i < count; i++) if (formats.get(i) == want) return want;
        }
        if (count == 0) throw new VrException("runtime offers no swapchain formats");
        return formats.get(0);
    }

    @Override public int eyeWidth() { return swapchains[0] == null ? 0 : swapchains[0].width; }

    @Override public int eyeHeight() { return swapchains[0] == null ? 0 : swapchains[0].height; }

    private void pollEvents() throws VrException {
        while (true) {
            eventBuffer.type$Default().next(NULL);
            int result = xrPollEvent(instance, eventBuffer);
            if (result == XR_EVENT_UNAVAILABLE) return;
            check(result, "xrPollEvent");
            int type = eventBuffer.type();
            if (type == XR_TYPE_EVENT_DATA_SESSION_STATE_CHANGED) {
                XrEventDataSessionStateChanged e = XrEventDataSessionStateChanged.create(eventBuffer.address());
                onStateChanged(e.state());
            } else if (type == XR_TYPE_EVENT_DATA_INSTANCE_LOSS_PENDING) {
                Log.info("OpenXR runtime is shutting down");
                exitRequested = true;
            }
        }
    }

    private void onStateChanged(int state) throws VrException {
        sessionState = state;
        if (state == XR_SESSION_STATE_READY) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                check(xrBeginSession(session, XrSessionBeginInfo.calloc(stack).type$Default()
                        .primaryViewConfigurationType(XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO)), "xrBeginSession");
            }
            sessionRunning = true;
            Log.info("OpenXR session started");
        } else if (state == XR_SESSION_STATE_STOPPING) {
            sessionRunning = false;
            check(xrEndSession(session), "xrEndSession");
            Log.info("OpenXR session paused by the runtime");
        } else if (state == XR_SESSION_STATE_EXITING || state == XR_SESSION_STATE_LOSS_PENDING) {
            sessionRunning = false;
            exitRequested = true;
        }
    }

    @Override
    public FrameInfo beginFrame() throws VrException {
        pollEvents();
        frameBegun = false;
        frameShouldRender = false;
        eyeSubmitted[0] = eyeSubmitted[1] = false;
        if (!sessionRunning) {
            return new FrameInfo(false, lastHead, lastEyes, ControllerState.INACTIVE, ControllerState.INACTIVE);
        }
        try (MemoryStack stack = MemoryStack.stackPush()) {
            XrFrameState state = XrFrameState.calloc(stack).type$Default();
            check(xrWaitFrame(session, XrFrameWaitInfo.calloc(stack).type$Default(), state), "xrWaitFrame");
            predictedDisplayTime = state.predictedDisplayTime();
            check(xrBeginFrame(session, XrFrameBeginInfo.calloc(stack).type$Default()), "xrBeginFrame");
            frameBegun = true;
            frameShouldRender = state.shouldRender();

            if (frameShouldRender) locateViews(stack);
            ControllerState left = ControllerState.INACTIVE;
            ControllerState right = ControllerState.INACTIVE;
            if (sessionState == XR_SESSION_STATE_FOCUSED) {
                input.sync(stack);
                left = input.read(stack, 0, playSpace, predictedDisplayTime);
                right = input.read(stack, 1, playSpace, predictedDisplayTime);
                sendPulses(stack);
            }
            return new FrameInfo(frameShouldRender, lastHead, lastEyes, left, right);
        }
    }

    @Override
    public void vibrate(Hand hand, double seconds, float amplitude) {
        int i = hand == Hand.LEFT ? 0 : 1;
        synchronized (pulseNanos) {
            pulseNanos[i] = Math.max(1L, (long) (seconds * 1e9));
            pulseAmplitude[i] = Math.max(0, Math.min(1, amplitude));
        }
    }

    private void sendPulses(MemoryStack stack) {
        for (int i = 0; i < 2; i++) {
            long nanos;
            float amplitude;
            synchronized (pulseNanos) {
                nanos = pulseNanos[i];
                amplitude = pulseAmplitude[i];
                pulseNanos[i] = 0;
            }
            if (nanos <= 0) continue;
            try {
                input.vibrate(stack, i, nanos, amplitude);
            } catch (VrException e) {
                Log.info("Controller vibration failed: " + e.getMessage());
            }
        }
    }

    private void locateViews(MemoryStack stack) throws VrException {
        XrViewState viewState = XrViewState.calloc(stack).type$Default();
        IntBuffer count = stack.mallocInt(1);
        XrViewLocateInfo info = XrViewLocateInfo.calloc(stack).type$Default()
                .viewConfigurationType(XR_VIEW_CONFIGURATION_TYPE_PRIMARY_STEREO)
                .displayTime(predictedDisplayTime).space(playSpace);
        check(xrLocateViews(session, info, viewState, count, views), "xrLocateViews");
        long flags = viewState.viewStateFlags();
        if ((flags & XR_VIEW_STATE_ORIENTATION_VALID_BIT) == 0) return; // keep the last good poses
        EyeView[] eyes = new EyeView[2];
        for (int i = 0; i < 2; i++) {
            XrView v = views.get(i);
            XrFovf f = v.fov();
            eyes[i] = new EyeView(pose(v.pose()), new Fov(f.angleLeft(), f.angleRight(), f.angleUp(), f.angleDown()));
        }
        lastEyes = eyes;
        Vec3 mid = eyes[0].pose.position.lerp(eyes[1].pose.position, 0.5);
        lastHead = new Pose(mid, eyes[0].pose.orientation.slerp(eyes[1].pose.orientation, 0.5));
    }

    static Pose pose(XrPosef p) {
        return new Pose(new Vec3(p.position$().x(), p.position$().y(), p.position$().z()),
                new Quat(p.orientation().x(), p.orientation().y(), p.orientation().z(), p.orientation().w()));
    }

    @Override
    public void submitEye(int eye, int framebuffer, int width, int height) throws VrException {
        if (!frameBegun || !frameShouldRender || eye < 0 || eye > 1) return;
        Swapchain sc = swapchains[eye];
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer index = stack.mallocInt(1);
            check(xrAcquireSwapchainImage(sc.handle, XrSwapchainImageAcquireInfo.calloc(stack).type$Default(), index),
                    "xrAcquireSwapchainImage");
            check(xrWaitSwapchainImage(sc.handle, XrSwapchainImageWaitInfo.calloc(stack).type$Default().timeout(XR_INFINITE_DURATION)),
                    "xrWaitSwapchainImage");
            int texture = sc.textures[index.get(0)];

            int prevRead = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
            int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
            // OpenGL ES encodes into sRGB targets unless EXT_sRGB_write_control turns it off (it is on by
            // default there and glIsEnabled may not know it); the game's colors are already encoded.
            boolean srgb = AndroidXr.active() || GL11.glIsEnabled(GL30.GL_FRAMEBUFFER_SRGB);
            if (srgb) GL11.glDisable(GL30.GL_FRAMEBUFFER_SRGB);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copyFramebuffer);
            GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, texture, 0);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, framebuffer);
            GL30.glBlitFramebuffer(0, 0, width, height, 0, 0, sc.width, sc.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
            GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, 0, 0);
            GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, prevRead);
            GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
            if (srgb) GL11.glEnable(GL30.GL_FRAMEBUFFER_SRGB);

            check(xrReleaseSwapchainImage(sc.handle, XrSwapchainImageReleaseInfo.calloc(stack).type$Default()),
                    "xrReleaseSwapchainImage");
            eyeSubmitted[eye] = true;
        }
    }

    @Override
    public void endFrame() throws VrException {
        if (!frameBegun) return;
        frameBegun = false;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer layers = stack.mallocPointer(1);
            int layerCount = 0;
            if (frameShouldRender && eyeSubmitted[0] && eyeSubmitted[1]) {
                XrCompositionLayerProjectionView.Buffer projViews = XrCompositionLayerProjectionView.calloc(2, stack);
                for (int i = 0; i < 2; i++) {
                    XrView v = views.get(i);
                    Swapchain sc = swapchains[i];
                    projViews.get(i).type$Default().pose(v.pose()).fov(v.fov()).subImage(s -> s
                            .swapchain(sc.handle)
                            .imageRect(r -> {
                                r.offset().set(0, 0);
                                r.extent().set(sc.width, sc.height);
                            })
                            .imageArrayIndex(0));
                }
                XrCompositionLayerProjection layer = XrCompositionLayerProjection.calloc(stack).type$Default()
                        .space(playSpace).views(projViews);
                layers.put(0, layer.address());
                layerCount = 1;
            }
            XrFrameEndInfo info = XrFrameEndInfo.calloc(stack).type$Default()
                    .displayTime(predictedDisplayTime)
                    .environmentBlendMode(XR_ENVIRONMENT_BLEND_MODE_OPAQUE)
                    .layerCount(layerCount)
                    .layers(layerCount == 0 ? null : layers);
            check(xrEndFrame(session, info), "xrEndFrame");
        }
    }

    @Override public boolean exitRequested() { return exitRequested; }

    @Override
    public void stop() {
        if (session != null && sessionRunning) {
            xrRequestExitSession(session);
            xrEndSession(session);
            sessionRunning = false;
        }
        if (input != null) {
            input.destroy();
            input = null;
        }
        for (int i = 0; i < swapchains.length; i++) {
            if (swapchains[i] != null) {
                xrDestroySwapchain(swapchains[i].handle);
                swapchains[i] = null;
            }
        }
        if (playSpace != null) {
            xrDestroySpace(playSpace);
            playSpace = null;
        }
        if (session != null) {
            xrDestroySession(session);
            session = null;
        }
        if (copyFramebuffer != 0) {
            GL30.glDeleteFramebuffers(copyFramebuffer);
            copyFramebuffer = 0;
        }
        if (views != null) {
            views.free();
            views = null;
        }
        if (eventBuffer != null) {
            eventBuffer.free();
            eventBuffer = null;
        }
        xrDestroyInstance(instance);
    }

    void check(int result, String what) throws VrException {
        OpenXrProvider.check(instance, result, what);
    }

    private static final class Swapchain {
        final XrSwapchain handle;
        final int width;
        final int height;
        final int[] textures;

        Swapchain(XrSwapchain handle, int width, int height, int[] textures) {
            this.handle = handle;
            this.width = width;
            this.height = height;
            this.textures = textures;
        }
    }
}
