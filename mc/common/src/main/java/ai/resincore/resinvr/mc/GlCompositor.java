// SPDX-License-Identifier: AGPL-3.0-only
// Copyright (C) 2026 Puirkle
package ai.resincore.resinvr.mc;

import ai.resincore.resinvr.core.Log;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL13;
import org.lwjgl.opengl.GL14;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL20;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL33;
import org.lwjgl.system.MemoryStack;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * Draws ResinVR's own things (the GUI panel, controllers, the laser, the window mirror) with plain
 * OpenGL 3.2 core calls, so the same code works on every Minecraft version and renderer.
 *
 * <p>Minecraft keeps a cache of the GL state it set. Between {@link #begin} and {@link #end} this class
 * changes that state freely; {@link #end} puts every value back exactly as it read it, so Minecraft's
 * cache stays right. Textures and framebuffers are passed as GL names.
 */
final class GlCompositor {
    private static final int FLOATS_PER_VERTEX = 9; // x y z, u v, r g b a
    private static final String VERTEX_SHADER = "#version 150\n"
            + "in vec3 aPos;\nin vec2 aUv;\nin vec4 aColor;\n"
            + "uniform mat4 uMatrix;\n"
            + "out vec2 vUv;\nout vec4 vColor;\n"
            + "void main() { vUv = aUv; vColor = aColor; gl_Position = uMatrix * vec4(aPos, 1.0); }\n";
    private static final String FRAGMENT_SHADER = "#version 150\n"
            + "in vec2 vUv;\nin vec4 vColor;\n"
            + "uniform sampler2D uTexture;\nuniform int uTextured;\n"
            + "out vec4 fragColor;\n"
            // Fully see-through pixels (empty parts of a skin's sleeve layer) leave color and depth alone.
            + "void main() { vec4 c = uTextured != 0 ? texture(uTexture, vUv) * vColor : vColor;\n"
            + "  if (c.a < 0.004) discard;\n  fragColor = c; }\n";

    private int program;
    private int uMatrix;
    private int uTextured;
    private int vao;
    private int vbo;
    private boolean broken;
    private boolean inside;

    private float[] vertices = new float[FLOATS_PER_VERTEX * 256];
    private int vertexCount;

    // Framebuffers made around other code's textures: one per slot (eye 0, eye 1, window, ...).
    private final int[] fbo = new int[4];
    private final int[] fboColor = new int[4];
    private final int[] fboDepth = new int[4];

    // Saved state
    private int sProgram, sVao, sArrayBuffer, sActiveTexture, sTexture0, sSampler0, sDrawFbo, sReadFbo;
    private final int[] sViewport = new int[4];
    private boolean sScissor, sDepthTest, sDepthMask, sBlend, sCull, sPolygonOffset, sLogicOp;
    private int sDepthFunc, sBlendSrcRgb, sBlendDstRgb, sBlendSrcAlpha, sBlendDstAlpha, sBlendEqRgb, sBlendEqAlpha;
    private final boolean[] sColorMask = new boolean[4];
    private final float[] sClearColor = new float[4];
    private double sClearDepth;

    /** False when the shaders could not be built; callers then skip ResinVR's own drawing. */
    boolean usable() {
        if (program == 0 && !broken) init();
        return !broken;
    }

    private void init() {
        try {
            int vs = compile(GL20.GL_VERTEX_SHADER, VERTEX_SHADER);
            int fs = compile(GL20.GL_FRAGMENT_SHADER, FRAGMENT_SHADER);
            int p = GL20.glCreateProgram();
            GL20.glAttachShader(p, vs);
            GL20.glAttachShader(p, fs);
            GL20.glBindAttribLocation(p, 0, "aPos");
            GL20.glBindAttribLocation(p, 1, "aUv");
            GL20.glBindAttribLocation(p, 2, "aColor");
            GL30.glBindFragDataLocation(p, 0, "fragColor");
            GL20.glLinkProgram(p);
            GL20.glDeleteShader(vs);
            GL20.glDeleteShader(fs);
            if (GL20.glGetProgrami(p, GL20.GL_LINK_STATUS) == GL11.GL_FALSE) {
                String log = GL20.glGetProgramInfoLog(p);
                GL20.glDeleteProgram(p);
                throw new IllegalStateException("linking failed: " + log);
            }
            program = p;
            uMatrix = GL20.glGetUniformLocation(p, "uMatrix");
            uTextured = GL20.glGetUniformLocation(p, "uTextured");

            int prevVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
            int prevBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
            vao = GL30.glGenVertexArrays();
            vbo = GL15.glGenBuffers();
            GL30.glBindVertexArray(vao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
            int stride = FLOATS_PER_VERTEX * 4;
            GL20.glEnableVertexAttribArray(0);
            GL20.glVertexAttribPointer(0, 3, GL11.GL_FLOAT, false, stride, 0);
            GL20.glEnableVertexAttribArray(1);
            GL20.glVertexAttribPointer(1, 2, GL11.GL_FLOAT, false, stride, 12);
            GL20.glEnableVertexAttribArray(2);
            GL20.glVertexAttribPointer(2, 4, GL11.GL_FLOAT, false, stride, 20);
            GL30.glBindVertexArray(prevVao);
            GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, prevBuffer);
        } catch (RuntimeException e) {
            broken = true;
            Log.warn("ResinVR's OpenGL drawing could not start; the GUI panel and controllers will not show", e);
        }
    }

    private static int compile(int type, String source) {
        int s = GL20.glCreateShader(type);
        GL20.glShaderSource(s, source);
        GL20.glCompileShader(s);
        if (GL20.glGetShaderi(s, GL20.GL_COMPILE_STATUS) == GL11.GL_FALSE) {
            String log = GL20.glGetShaderInfoLog(s);
            GL20.glDeleteShader(s);
            throw new IllegalStateException("shader compile failed: " + log);
        }
        return s;
    }

    /** A framebuffer drawing into {@code color} (and {@code depth}, 0 for none), kept for the slot. */
    int framebuffer(int slot, int color, int depth) {
        if (fbo[slot] != 0 && fboColor[slot] == color && fboDepth[slot] == depth) return fbo[slot];
        int prevDraw = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        if (fbo[slot] == 0) fbo[slot] = GL30.glGenFramebuffers();
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, fbo[slot]);
        GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_COLOR_ATTACHMENT0, GL11.GL_TEXTURE_2D, color, 0);
        GL30.glFramebufferTexture2D(GL30.GL_DRAW_FRAMEBUFFER, GL30.GL_DEPTH_ATTACHMENT, GL11.GL_TEXTURE_2D, depth, 0);
        int status = GL30.glCheckFramebufferStatus(GL30.GL_DRAW_FRAMEBUFFER);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, prevDraw);
        if (status != GL30.GL_FRAMEBUFFER_COMPLETE) Log.info("Framebuffer for slot " + slot + " is incomplete: 0x" + Integer.toHexString(status));
        fboColor[slot] = color;
        fboDepth[slot] = depth;
        return fbo[slot];
    }

    /** Reads the state this class may change. Pair with {@link #end}. */
    void begin() {
        if (inside) throw new IllegalStateException("begin twice");
        inside = true;
        sProgram = GL11.glGetInteger(GL20.GL_CURRENT_PROGRAM);
        sVao = GL11.glGetInteger(GL30.GL_VERTEX_ARRAY_BINDING);
        sArrayBuffer = GL11.glGetInteger(GL15.GL_ARRAY_BUFFER_BINDING);
        sActiveTexture = GL11.glGetInteger(GL13.GL_ACTIVE_TEXTURE);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        sTexture0 = GL11.glGetInteger(GL11.GL_TEXTURE_BINDING_2D);
        sSampler0 = GL11.glGetInteger(GL33.GL_SAMPLER_BINDING);
        sDrawFbo = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        sReadFbo = GL11.glGetInteger(GL30.GL_READ_FRAMEBUFFER_BINDING);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            IntBuffer ib = stack.mallocInt(4);
            GL11.glGetIntegerv(GL11.GL_VIEWPORT, ib);
            ib.get(sViewport);
            java.nio.ByteBuffer bb = stack.malloc(4);
            GL11.glGetBooleanv(GL11.GL_COLOR_WRITEMASK, bb);
            for (int i = 0; i < 4; i++) sColorMask[i] = bb.get(i) != 0;
            FloatBuffer fb = stack.mallocFloat(4);
            GL11.glGetFloatv(GL11.GL_COLOR_CLEAR_VALUE, fb);
            fb.get(sClearColor);
        }
        sClearDepth = GL11.glGetDouble(GL11.GL_DEPTH_CLEAR_VALUE);
        sScissor = GL11.glIsEnabled(GL11.GL_SCISSOR_TEST);
        sDepthTest = GL11.glIsEnabled(GL11.GL_DEPTH_TEST);
        sDepthMask = GL11.glGetBoolean(GL11.GL_DEPTH_WRITEMASK);
        sDepthFunc = GL11.glGetInteger(GL11.GL_DEPTH_FUNC);
        sBlend = GL11.glIsEnabled(GL11.GL_BLEND);
        sBlendSrcRgb = GL11.glGetInteger(GL14.GL_BLEND_SRC_RGB);
        sBlendDstRgb = GL11.glGetInteger(GL14.GL_BLEND_DST_RGB);
        sBlendSrcAlpha = GL11.glGetInteger(GL14.GL_BLEND_SRC_ALPHA);
        sBlendDstAlpha = GL11.glGetInteger(GL14.GL_BLEND_DST_ALPHA);
        sBlendEqRgb = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_RGB);
        sBlendEqAlpha = GL11.glGetInteger(GL20.GL_BLEND_EQUATION_ALPHA);
        sCull = GL11.glIsEnabled(GL11.GL_CULL_FACE);
        sPolygonOffset = GL11.glIsEnabled(GL11.GL_POLYGON_OFFSET_FILL);
        sLogicOp = GL11.glIsEnabled(GL11.GL_COLOR_LOGIC_OP);

        GL33.glBindSampler(0, 0);
        GL11.glDisable(GL11.GL_SCISSOR_TEST);
        GL11.glDisable(GL11.GL_CULL_FACE);
        GL11.glDisable(GL11.GL_POLYGON_OFFSET_FILL);
        GL11.glDisable(GL11.GL_COLOR_LOGIC_OP);
        GL11.glColorMask(true, true, true, true);
    }

    /** Puts back everything {@link #begin} read. */
    void end() {
        if (!inside) return;
        inside = false;
        GL20.glUseProgram(sProgram);
        GL30.glBindVertexArray(sVao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, sArrayBuffer);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, sTexture0);
        GL33.glBindSampler(0, sSampler0);
        GL13.glActiveTexture(sActiveTexture);
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, sDrawFbo);
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, sReadFbo);
        GL11.glViewport(sViewport[0], sViewport[1], sViewport[2], sViewport[3]);
        GL11.glColorMask(sColorMask[0], sColorMask[1], sColorMask[2], sColorMask[3]);
        GL11.glClearColor(sClearColor[0], sClearColor[1], sClearColor[2], sClearColor[3]);
        GL11.glClearDepth(sClearDepth);
        set(GL11.GL_SCISSOR_TEST, sScissor);
        set(GL11.GL_DEPTH_TEST, sDepthTest);
        GL11.glDepthMask(sDepthMask);
        GL11.glDepthFunc(sDepthFunc);
        set(GL11.GL_BLEND, sBlend);
        GL14.glBlendFuncSeparate(sBlendSrcRgb, sBlendDstRgb, sBlendSrcAlpha, sBlendDstAlpha);
        GL20.glBlendEquationSeparate(sBlendEqRgb, sBlendEqAlpha);
        set(GL11.GL_CULL_FACE, sCull);
        set(GL11.GL_POLYGON_OFFSET_FILL, sPolygonOffset);
        set(GL11.GL_COLOR_LOGIC_OP, sLogicOp);
    }

    private static void set(int cap, boolean on) {
        if (on) GL11.glEnable(cap);
        else GL11.glDisable(cap);
    }

    /** Makes {@code framebuffer} the draw target with a full-size viewport. */
    void target(int framebuffer, int width, int height) {
        GL30.glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, framebuffer);
        GL11.glViewport(0, 0, width, height);
    }

    void clear(float r, float g, float b, float a, double depth) {
        GL11.glClearColor(r, g, b, a);
        GL11.glClearDepth(depth);
        GL11.glDepthMask(true);
        GL11.glClear(GL11.GL_COLOR_BUFFER_BIT | GL11.GL_DEPTH_BUFFER_BIT);
    }

    // ---------------------------------------------------------------- geometry

    void vertex(double x, double y, double z, float u, float v, int argb) {
        int need = (vertexCount + 1) * FLOATS_PER_VERTEX;
        if (need > vertices.length) vertices = java.util.Arrays.copyOf(vertices, vertices.length * 2);
        int i = vertexCount * FLOATS_PER_VERTEX;
        vertices[i] = (float) x;
        vertices[i + 1] = (float) y;
        vertices[i + 2] = (float) z;
        vertices[i + 3] = u;
        vertices[i + 4] = v;
        vertices[i + 5] = ((argb >> 16) & 0xFF) / 255f;
        vertices[i + 6] = ((argb >> 8) & 0xFF) / 255f;
        vertices[i + 7] = (argb & 0xFF) / 255f;
        vertices[i + 8] = ((argb >>> 24) & 0xFF) / 255f;
        vertexCount++;
    }

    /** Two triangles from four corners in order around the quad. */
    void quad(double[] a, double[] b, double[] c, double[] d, int argb) {
        tri(a, b, c, argb);
        tri(a, c, d, argb);
    }

    private void tri(double[] a, double[] b, double[] c, int argb) {
        vertex(a[0], a[1], a[2], 0, 0, argb);
        vertex(b[0], b[1], b[2], 0, 0, argb);
        vertex(c[0], c[1], c[2], 0, 0, argb);
    }

    boolean hasVertices() { return vertexCount > 0; }

    /**
     * Draws the triangles collected since the last draw.
     *
     * @param texture GL texture name, or 0 for plain colors
     * @param premultiplied blend for colors already multiplied by alpha (else ordinary alpha blending)
     * @param depthFunc GL depth function, or 0 to draw without depth testing or writing
     */
    void draw(Matrix4f matrix, int texture, boolean premultiplied, int depthFunc) {
        if (vertexCount == 0) return;
        GL20.glUseProgram(program);
        try (MemoryStack stack = MemoryStack.stackPush()) {
            GL20.glUniformMatrix4fv(uMatrix, false, matrix.get(stack.mallocFloat(16)));
        }
        GL20.glUniform1i(uTextured, texture != 0 ? 1 : 0);
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        GL11.glEnable(GL11.GL_BLEND);
        GL20.glBlendEquationSeparate(GL14.GL_FUNC_ADD, GL14.GL_FUNC_ADD);
        if (premultiplied) GL14.glBlendFuncSeparate(GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        else GL14.glBlendFuncSeparate(GL11.GL_SRC_ALPHA, GL11.GL_ONE_MINUS_SRC_ALPHA, GL11.GL_ONE, GL11.GL_ONE_MINUS_SRC_ALPHA);
        if (depthFunc != 0) {
            GL11.glEnable(GL11.GL_DEPTH_TEST);
            GL11.glDepthFunc(depthFunc);
            GL11.glDepthMask(true);
        } else {
            GL11.glDisable(GL11.GL_DEPTH_TEST);
            GL11.glDepthMask(false);
        }
        GL30.glBindVertexArray(vao);
        GL15.glBindBuffer(GL15.GL_ARRAY_BUFFER, vbo);
        FloatBuffer data = MemoryUtil.memAllocFloat(vertexCount * FLOATS_PER_VERTEX);
        try {
            data.put(vertices, 0, vertexCount * FLOATS_PER_VERTEX).flip();
            GL15.glBufferData(GL15.GL_ARRAY_BUFFER, data, GL15.GL_STREAM_DRAW);
        } finally {
            MemoryUtil.memFree(data);
        }
        GL11.glDrawArrays(GL11.GL_TRIANGLES, 0, vertexCount);
        vertexCount = 0;
    }

    /**
     * Like {@link #draw} with ordinary alpha blending, but samples {@code texture} with nearest
     * filtering (crisp skin pixels). The texture's own filter settings are put back afterwards.
     */
    void drawPixelated(Matrix4f matrix, int texture, int depthFunc) {
        if (vertexCount == 0) return;
        GL13.glActiveTexture(GL13.GL_TEXTURE0);
        GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
        int min = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER);
        int mag = GL11.glGetTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_NEAREST);
        GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_NEAREST);
        try {
            draw(matrix, texture, false, depthFunc);
        } finally {
            GL11.glBindTexture(GL11.GL_TEXTURE_2D, texture);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, min);
            GL11.glTexParameteri(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, mag);
        }
    }

    void discard() { vertexCount = 0; }

    /** Copies a whole framebuffer into a box of the current draw framebuffer, keeping its aspect ratio. */
    void blitFit(int source, int sw, int sh, int x, int y, int w, int h) {
        double scale = Math.min((double) w / sw, (double) h / sh);
        int dw = (int) Math.round(sw * scale);
        int dh = (int) Math.round(sh * scale);
        int dx = x + (w - dw) / 2;
        int dy = y + (h - dh) / 2;
        GL30.glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, source);
        GL30.glBlitFramebuffer(0, 0, sw, sh, dx, dy, dx + dw, dy + dh, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
    }

    /** Frees the GL objects. Needs the game's GL context. */
    void destroy() {
        for (int i = 0; i < fbo.length; i++) {
            if (fbo[i] != 0) GL30.glDeleteFramebuffers(fbo[i]);
            fbo[i] = 0;
            fboColor[i] = 0;
            fboDepth[i] = 0;
        }
    }
}
