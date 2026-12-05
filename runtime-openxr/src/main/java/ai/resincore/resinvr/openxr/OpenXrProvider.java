// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.openxr;

import ai.resincore.resinvr.core.Log;
import ai.resincore.resinvr.core.runtime.RuntimeProvider;
import ai.resincore.resinvr.core.runtime.VrException;
import ai.resincore.resinvr.core.runtime.VrRuntime;
import org.lwjgl.PointerBuffer;
import org.lwjgl.openxr.KHROpenGLEnable;
import org.lwjgl.openxr.XR;
import org.lwjgl.openxr.XrApplicationInfo;
import org.lwjgl.openxr.XrExtensionProperties;
import org.lwjgl.openxr.XrInstance;
import org.lwjgl.openxr.XrInstanceCreateInfo;
import org.lwjgl.openxr.XrInstanceProperties;
import org.lwjgl.openxr.XrSystemGetInfo;
import org.lwjgl.openxr.XrSystemProperties;
import org.lwjgl.system.MemoryStack;

import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;

import static org.lwjgl.openxr.XR10.*;

/** Finds an OpenXR runtime and a connected headset. */
public final class OpenXrProvider implements RuntimeProvider {
    private static boolean loaderLoaded;

    @Override public String name() { return "OpenXR"; }

    @Override
    public VrRuntime create() throws VrException {
        loadLoader();
        XrInstance instance = null;
        try (MemoryStack stack = MemoryStack.stackPush()) {
            if (!hasExtension(stack, KHROpenGLEnable.XR_KHR_OPENGL_ENABLE_EXTENSION_NAME)) {
                throw new VrException("the active OpenXR runtime does not support OpenGL");
            }
            XrApplicationInfo app = XrApplicationInfo.calloc(stack)
                    .applicationName(stack.UTF8("Minecraft (ResinVR)"))
                    .applicationVersion(1)
                    .engineName(stack.UTF8("ResinVR"))
                    .engineVersion(1)
                    .apiVersion(XR_CURRENT_API_VERSION);
            PointerBuffer extensions = stack.mallocPointer(1).put(0, stack.UTF8(KHROpenGLEnable.XR_KHR_OPENGL_ENABLE_EXTENSION_NAME));
            XrInstanceCreateInfo info = XrInstanceCreateInfo.calloc(stack).type$Default()
                    .applicationInfo(app)
                    .enabledExtensionNames(extensions);
            PointerBuffer ptr = stack.mallocPointer(1);
            int result = xrCreateInstance(info, ptr);
            if (result == XR_ERROR_RUNTIME_UNAVAILABLE || result == XR_ERROR_RUNTIME_FAILURE) {
                throw new VrException("no OpenXR runtime is installed or active (" + resultName(null, result) + ")");
            }
            check(null, result, "xrCreateInstance");
            instance = new XrInstance(ptr.get(0), info);

            XrInstanceProperties props = XrInstanceProperties.calloc(stack).type$Default();
            check(instance, xrGetInstanceProperties(instance, props), "xrGetInstanceProperties");
            String runtimeName = props.runtimeNameString();

            LongBuffer system = stack.mallocLong(1);
            result = xrGetSystem(instance, XrSystemGetInfo.calloc(stack).type$Default()
                    .formFactor(XR_FORM_FACTOR_HEAD_MOUNTED_DISPLAY), system);
            if (result == XR_ERROR_FORM_FACTOR_UNAVAILABLE) {
                throw new VrException("OpenXR runtime '" + runtimeName + "' found, but no headset is connected");
            }
            check(instance, result, "xrGetSystem");

            XrSystemProperties sys = XrSystemProperties.calloc(stack).type$Default();
            check(instance, xrGetSystemProperties(instance, system.get(0), sys), "xrGetSystemProperties");
            String systemName = sys.systemNameString();
            Log.info("OpenXR runtime '" + runtimeName + "', headset '" + systemName + "'");
            XrInstance ready = instance;
            instance = null;
            return new OpenXrRuntime(ready, system.get(0), runtimeName, systemName);
        } finally {
            if (instance != null) xrDestroyInstance(instance);
        }
    }

    private static synchronized void loadLoader() throws VrException {
        if (loaderLoaded) return;
        try {
            XR.create();
            loaderLoaded = true;
        } catch (UnsatisfiedLinkError | IllegalStateException e) {
            throw new VrException("the OpenXR loader could not be loaded on this system (" + e.getMessage() + ")", e);
        }
    }

    private static boolean hasExtension(MemoryStack stack, String name) throws VrException {
        IntBuffer count = stack.mallocInt(1);
        int result = xrEnumerateInstanceExtensionProperties((ByteBuffer) null, count, null);
        if (result == XR_ERROR_RUNTIME_UNAVAILABLE || result == XR_ERROR_RUNTIME_FAILURE) {
            throw new VrException("no OpenXR runtime is installed or active (" + resultName(null, result) + ")");
        }
        check(null, result, "xrEnumerateInstanceExtensionProperties");
        XrExtensionProperties.Buffer props = XrExtensionProperties.calloc(count.get(0), stack);
        for (XrExtensionProperties p : props) p.type$Default();
        check(null, xrEnumerateInstanceExtensionProperties((ByteBuffer) null, count, props), "xrEnumerateInstanceExtensionProperties");
        for (XrExtensionProperties p : props) {
            if (name.equals(p.extensionNameString())) return true;
        }
        return false;
    }

    static void check(XrInstance instance, int result, String what) throws VrException {
        if (result >= 0) return; // XR_SUCCESS and the positive "qualified success" codes
        throw new VrException(what + " failed: " + resultName(instance, result));
    }

    static String resultName(XrInstance instance, int result) {
        if (instance != null) {
            try (MemoryStack stack = MemoryStack.stackPush()) {
                ByteBuffer buf = stack.malloc(XR_MAX_RESULT_STRING_SIZE);
                if (xrResultToString(instance, result, buf) >= 0) return org.lwjgl.system.MemoryUtil.memUTF8Safe(buf);
            }
        }
        switch (result) {
            case XR_ERROR_RUNTIME_UNAVAILABLE: return "XR_ERROR_RUNTIME_UNAVAILABLE";
            case XR_ERROR_RUNTIME_FAILURE: return "XR_ERROR_RUNTIME_FAILURE";
            case XR_ERROR_FORM_FACTOR_UNAVAILABLE: return "XR_ERROR_FORM_FACTOR_UNAVAILABLE";
            case XR_ERROR_API_VERSION_UNSUPPORTED: return "XR_ERROR_API_VERSION_UNSUPPORTED";
            case XR_ERROR_EXTENSION_NOT_PRESENT: return "XR_ERROR_EXTENSION_NOT_PRESENT";
            default: return "XrResult " + result;
        }
    }
}
