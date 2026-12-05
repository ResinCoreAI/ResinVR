// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.openxr;

import ai.resincore.resinvr.core.Log;
import ai.resincore.resinvr.core.VrSession;
import ai.resincore.resinvr.core.runtime.VrException;
import org.lwjgl.PointerBuffer;
import org.lwjgl.openxr.KHRLoaderInit;
import org.lwjgl.openxr.XrInstance;
import org.lwjgl.openxr.XrLoaderInitInfoBaseHeaderKHR;
import org.lwjgl.system.JNI;
import org.lwjgl.system.Library;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.SharedLibrary;

import static org.lwjgl.openxr.XR10.xrGetInstanceProcAddr;
import static org.lwjgl.system.MemoryUtil.*;

/**
 * OpenXR on a standalone Android headset (Meta Quest), where the game draws with OpenGL ES through EGL.
 *
 * <p>Upstream LWJGL has no classes for the Android and OpenGL ES parts of OpenXR, so the few structs and
 * functions needed are written here from the OpenXR 1.0 specification (extensions
 * {@code XR_KHR_loader_init_android}, {@code XR_KHR_android_create_instance} and
 * {@code XR_KHR_opengl_es_enable}), laid out by hand for 64-bit.
 *
 * <p>The Android app hosting the game (Resin Launcher Quest) puts the Android VM ({@code JavaVM*}) and its
 * activity (a JNI global reference) in the environment as hex numbers before the game starts.
 */
final class AndroidXr {
    static final String EXT_OPENGL_ES = "XR_KHR_opengl_es_enable";
    static final String EXT_ANDROID_CREATE_INSTANCE = "XR_KHR_android_create_instance";

    // XrStructureType values from the specification.
    static final int TYPE_INSTANCE_CREATE_INFO_ANDROID = 1000008000;
    static final int TYPE_GRAPHICS_BINDING_OPENGL_ES_ANDROID = 1000024001;
    static final int TYPE_SWAPCHAIN_IMAGE_OPENGL_ES = 1000024002;
    static final int TYPE_GRAPHICS_REQUIREMENTS_OPENGL_ES = 1000024003;
    static final int TYPE_LOADER_INIT_INFO_ANDROID = 1000089000;

    private static final String ENV_VM = "RESIN_DALVIK_VM";
    private static final String ENV_ACTIVITY = "RESIN_DALVIK_ACTIVITY";
    private static final int EGL_CONFIG_ID = 0x3028;
    private static final int EGL_NONE = 0x3038;

    private static SharedLibrary egl;

    private AndroidXr() {}

    static boolean active() {
        return VrSession.isStandaloneHeadset();
    }

    private static long fromEnv(String name) throws VrException {
        String v = System.getenv(name);
        if (v == null || v.isEmpty()) {
            throw new VrException("the Android app did not hand over " + name + " (start the game from Resin Launcher Quest)");
        }
        try {
            return Long.parseUnsignedLong(v.trim(), 16);
        } catch (NumberFormatException e) {
            throw new VrException(name + " is not a pointer: " + v);
        }
    }

    static long vm() throws VrException { return fromEnv(ENV_VM); }

    static long activity() throws VrException { return fromEnv(ENV_ACTIVITY); }

    /**
     * Attaches this thread to the Android VM (the OpenXR loader and runtime call into it from here), then
     * runs xrInitializeLoaderKHR, which Android requires before any other OpenXR call.
     */
    static void initLoader() throws VrException {
        long vm = vm();
        long activity = activity();
        try (MemoryStack stack = MemoryStack.stackPush()) {
            // JNIInvokeInterface: reserved0..2, DestroyJavaVM, AttachCurrentThread, ...
            long functions = memGetAddress(vm);
            long attach = memGetAddress(functions + 4L * org.lwjgl.system.Pointer.POINTER_SIZE);
            PointerBuffer env = stack.mallocPointer(1);
            int jni = JNI.callPPPI(vm, memAddress(env), NULL, attach);
            if (jni != 0) Log.info("Attaching the render thread to the Android VM returned " + jni);

            // XrLoaderInitInfoAndroidKHR { type; next; applicationVM; applicationContext; }
            long info = stack.ncalloc(8, 32, 1);
            memPutInt(info, TYPE_LOADER_INIT_INFO_ANDROID);
            memPutAddress(info + 16, vm);
            memPutAddress(info + 24, activity);
            int result = KHRLoaderInit.xrInitializeLoaderKHR(XrLoaderInitInfoBaseHeaderKHR.create(info));
            OpenXrProvider.check(null, result, "xrInitializeLoaderKHR");
        }
    }

    /** XrInstanceCreateInfoAndroidKHR, for the instance create info's next chain. */
    static long instanceCreateInfo(MemoryStack stack) throws VrException {
        long info = stack.ncalloc(8, 32, 1);
        memPutInt(info, TYPE_INSTANCE_CREATE_INFO_ANDROID);
        memPutAddress(info + 16, vm());
        memPutAddress(info + 24, activity());
        return info;
    }

    /** xrGetOpenGLESGraphicsRequirementsKHR, which the spec requires before xrCreateSession. */
    static void checkGraphicsRequirements(XrInstance instance, long systemId) throws VrException {
        try (MemoryStack stack = MemoryStack.stackPush()) {
            PointerBuffer fn = stack.mallocPointer(1);
            OpenXrProvider.check(instance, xrGetInstanceProcAddr(instance, "xrGetOpenGLESGraphicsRequirementsKHR", fn),
                    "xrGetInstanceProcAddr(xrGetOpenGLESGraphicsRequirementsKHR)");
            // XrGraphicsRequirementsOpenGLESKHR { type; next; XrVersion min; XrVersion max; }
            long req = stack.ncalloc(8, 32, 1);
            memPutInt(req, TYPE_GRAPHICS_REQUIREMENTS_OPENGL_ES);
            OpenXrProvider.check(instance, JNI.callPJPI(instance.address(), systemId, req, fn.get(0)),
                    "xrGetOpenGLESGraphicsRequirementsKHR");
            Log.info("OpenXR needs OpenGL ES " + version(memGetLong(req + 16)) + " to " + version(memGetLong(req + 24)));
        }
    }

    private static String version(long v) {
        return (v >>> 48) + "." + ((v >>> 32) & 0xFFFF);
    }

    /** XrGraphicsBindingOpenGLESAndroidKHR for the game's current EGL context. */
    static long graphicsBinding(MemoryStack stack) throws VrException {
        SharedLibrary lib = egl();
        long display = JNI.callP(lib.getFunctionAddress("eglGetCurrentDisplay"));
        long context = JNI.callP(lib.getFunctionAddress("eglGetCurrentContext"));
        if (display == NULL || context == NULL) throw new VrException("no current EGL context on the render thread");
        long config = currentConfig(stack, lib, display, context);
        long binding = stack.ncalloc(8, 40, 1);
        memPutInt(binding, TYPE_GRAPHICS_BINDING_OPENGL_ES_ANDROID);
        memPutAddress(binding + 16, display);
        memPutAddress(binding + 24, config);
        memPutAddress(binding + 32, context);
        return binding;
    }

    /** The EGLConfig the current context was made with (eglQueryContext gives only its id). */
    private static long currentConfig(MemoryStack stack, SharedLibrary lib, long display, long context) {
        long id = stack.ncalloc(4, 1, 4);
        JNI.callPPPI(display, context, EGL_CONFIG_ID, id, lib.getFunctionAddress("eglQueryContext"));
        long attribs = stack.ncalloc(4, 3, 4);
        memPutInt(attribs, EGL_CONFIG_ID);
        memPutInt(attribs + 4, memGetInt(id));
        memPutInt(attribs + 8, EGL_NONE);
        PointerBuffer config = stack.callocPointer(1);
        long count = stack.ncalloc(4, 1, 4);
        // EGLBoolean eglChooseConfig(EGLDisplay, const EGLint *attribs, EGLConfig *configs, EGLint size, EGLint *count)
        JNI.callPPPPI(display, attribs, memAddress(config), 1, count, lib.getFunctionAddress("eglChooseConfig"));
        if (memGetInt(count) < 1) Log.info("Could not find the EGL config of the game's context; the runtime gets none");
        return config.get(0);
    }

    private static synchronized SharedLibrary egl() throws VrException {
        if (egl == null) {
            try {
                egl = Library.loadNative(AndroidXr.class, "org.lwjgl.egl", "libEGL.so");
            } catch (Throwable t) {
                throw new VrException("could not load libEGL.so (" + t + ")");
            }
        }
        return egl;
    }
}
