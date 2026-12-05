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

import org.lwjgl.Version;
import org.lwjgl.system.Configuration;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.nio.LongBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.util.Locale;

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
            boolean android = AndroidXr.active();
            String graphicsExt = android ? AndroidXr.EXT_OPENGL_ES : KHROpenGLEnable.XR_KHR_OPENGL_ENABLE_EXTENSION_NAME;
            if (!hasExtension(stack, graphicsExt)) {
                throw new VrException("the active OpenXR runtime does not support " + (android ? "OpenGL ES" : "OpenGL"));
            }
            XrApplicationInfo app = XrApplicationInfo.calloc(stack)
                    .applicationName(stack.UTF8("Minecraft (ResinVR)"))
                    .applicationVersion(1)
                    .engineName(stack.UTF8("ResinVR"))
                    .engineVersion(1)
                    .apiVersion(XR_CURRENT_API_VERSION);
            boolean androidInstance = android && hasExtension(stack, AndroidXr.EXT_ANDROID_CREATE_INSTANCE);
            PointerBuffer extensions = stack.mallocPointer(androidInstance ? 2 : 1).put(0, stack.UTF8(graphicsExt));
            if (androidInstance) extensions.put(1, stack.UTF8(AndroidXr.EXT_ANDROID_CREATE_INSTANCE));
            XrInstanceCreateInfo info = XrInstanceCreateInfo.calloc(stack).type$Default()
                    .next(androidInstance ? AndroidXr.instanceCreateInfo(stack) : 0L)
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
            // A loader named on the command line (-Dorg.lwjgl.openxr.libname, as the Quest app does) wins.
            if (System.getProperty("org.lwjgl.openxr.libname") == null && !AndroidXr.active()) {
                String loader = extractLoader();
                if (loader != null) Configuration.OPENXR_LIBRARY_NAME.set(loader);
            }
            // LWJGL loads the Khronos loader when the XR class initializes, unless explicit init is configured.
            if (XR.getFunctionProvider() == null) XR.create();
            if (AndroidXr.active()) AndroidXr.initLoader();
            loaderLoaded = true;
        } catch (UnsatisfiedLinkError | IllegalStateException | ExceptionInInitializerError | NoClassDefFoundError e) {
            throw new VrException("the OpenXR loader could not be loaded on this system (" + e + ")", e);
        }
    }

    /**
     * Copies the bundled Khronos loader for this platform to a stable temp folder and returns its path,
     * or null when none is bundled (LWJGL then looks for a system-wide loader).
     */
    private static String extractLoader() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        if (!arch.equals("amd64") && !arch.equals("x86_64")) return null;
        String dir;
        String file;
        if (os.contains("win")) {
            dir = "windows-x64";
            file = "openxr-loader.dll";
        } else if (os.contains("linux")) {
            dir = "linux-x64";
            file = "libopenxr_loader.so";
        } else {
            return null;
        }
        try (InputStream in = OpenXrProvider.class.getResourceAsStream("natives/" + dir + "/" + file)) {
            if (in == null) return null;
            byte[] bytes = readAll(in);
            Path target = Paths.get(System.getProperty("java.io.tmpdir"), "resinvr-natives", Version.getVersion(), dir, file);
            if (!Files.isRegularFile(target) || Files.size(target) != bytes.length) {
                Files.createDirectories(target.getParent());
                Path tmp = Files.createTempFile(target.getParent(), file, ".part");
                Files.write(tmp, bytes);
                try {
                    Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
                } catch (IOException e) {
                    Files.deleteIfExists(tmp); // another game instance holds the file; its copy is identical
                }
            }
            return target.toAbsolutePath().toString();
        } catch (IOException e) {
            Log.warn("Could not extract the OpenXR loader, trying the system one", e);
            return null;
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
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
