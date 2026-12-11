package com.mrkalsi.elytria;

import java.util.Arrays;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.RenderPass;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.pipeline.RenderPipeline;
import com.mojang.renderpearl.api.vertex.VertexFormat;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.StagedVertexBuffer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.resources.Identifier;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelExtractionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelTerrainRenderContext;

/**
 * Draws the ribbons. Structure copied from the official Fabric docs "Rendering in the World" example
 * (extract -> prepare -> draw). Depth state is KEPT so ribbons hide behind blocks.
 */
public final class RibbonRenderer {
    public static final RibbonRenderer INSTANCE = new RibbonRenderer();

    private static final RenderPipeline PIPELINE = RenderPipelines.register(
        RenderPipeline.builder(RenderPipelines.DEBUG_FILLED_SNIPPET)
            .withLocation(Identifier.fromNamespaceAndPath("elytria", "pipeline/ribbon"))
            .build());

    private static final Vector4f COLOR_MODULATOR = new Vector4f(1f, 1f, 1f, 1f);
    private static final Vector3f MODEL_OFFSET = new Vector3f();
    private static final Matrix4f TEXTURE_MATRIX = new Matrix4f();
    private static final StagedVertexBuffer STAGED_BUFFER =
        new StagedVertexBuffer(() -> "Elytria Ribbons", RenderType.SMALL_BUFFER_SIZE);

    // Extracted vertex pairs per ribbon: 7 floats per vertex (x y z r g b a), left then right.
    private float[][] extracted = new float[0][];
    private int[] extractedLen = new int[0];
    private StagedVertexBuffer.Draw draw;

    private RibbonRenderer() {}

    public void init() {
        LevelExtractionEvents.END_EXTRACTION.register(this::extract);
        LevelRenderEvents.BEFORE_RENDER_PASS.register(this::prepare);
        LevelRenderEvents.END_MAIN.register(ctx -> STAGED_BUFFER.endFrame());
    }

    // ---- extraction: copy the ribbons into plain arrays (immutable snapshot for the draw phase) ----
    private void extract(LevelExtractionContext context) {
        float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
        int n = TrailManager.TRAILS.length;
        if (extracted.length != n) { extracted = new float[n][]; extractedLen = new int[n]; }

        for (int i = 0; i < n; i++) {
            final int idx = i;
            extractedLen[idx] = 0;
            TrailManager.TRAILS[idx].emit(partial, (x, y, z, r, g, b, a) -> {
                float[] buf = extracted[idx];
                int len = extractedLen[idx];
                if (buf == null) buf = new float[7 * 512];
                if (len + 7 > buf.length) buf = Arrays.copyOf(buf, buf.length * 2);
                buf[len] = (float) x; buf[len + 1] = (float) y; buf[len + 2] = (float) z;
                buf[len + 3] = r; buf[len + 4] = g; buf[len + 5] = b; buf[len + 6] = a;
                extracted[idx] = buf;
                extractedLen[idx] = len + 7;
            });
        }
    }

    // ---- prepare: write quads into the staged buffer ----
    private void prepare(LevelTerrainRenderContext context) {
        boolean any = false;
        for (int len : extractedLen) if (len >= 28) { any = true; break; }
        if (!any) { this.draw = null; return; }

        VertexFormat format = PIPELINE.getVertexFormatBinding(0);
        assert format != null;
        PrimitiveTopology primitive = PIPELINE.getPrimitiveTopology();
        StagedVertexBuffer.Draw d = STAGED_BUFFER.appendDraw(format, primitive,
            primitive == PrimitiveTopology.QUADS ? RenderSystem.getProjectionType().vertexSorting() : null);

        Vec3 cam = context.levelState().cameraRenderState.pos;
        Matrix4f m = new Matrix4f().translate((float) -cam.x, (float) -cam.y, (float) -cam.z);
        VertexConsumer vc = STAGED_BUFFER.getVertexBuilder(d);

        for (int i = 0; i < extracted.length; i++) {
            float[] v = extracted[i];
            int len = extractedLen[i];
            // each "pair" = 2 vertices = 14 floats
            for (int p = 0; p + 28 <= len; p += 14) {
                int a = p, b = p + 7, c = p + 21, e = p + 14;   // L0, R0, R1, L1
                quad(vc, m, v, a, b, c, e);   // front
                quad(vc, m, v, e, c, b, a);   // back (reverse winding) so it's visible from both sides
            }
        }

        STAGED_BUFFER.upload();
        this.draw = d;
    }

    private static void quad(VertexConsumer vc, Matrix4f m, float[] v, int i0, int i1, int i2, int i3) {
        vtx(vc, m, v, i0); vtx(vc, m, v, i1); vtx(vc, m, v, i2); vtx(vc, m, v, i3);
    }

    private static void vtx(VertexConsumer vc, Matrix4f m, float[] v, int i) {
        vc.addVertex(m, v[i], v[i + 1], v[i + 2]).setColor(v[i + 3], v[i + 4], v[i + 5], v[i + 6]);
    }

    // ---- draw: called from LevelRendererMixin after translucent terrain ----
    public void draw(RenderPass renderPass) {
        if (this.draw == null) return;
        StagedVertexBuffer.ExecuteInfo info = STAGED_BUFFER.getExecuteInfo(this.draw);
        if (info == null) return;

        GpuBufferSlice dynamicTransforms = RenderSystem.getDynamicUniforms()
            .writeTransform(RenderSystem.getModelViewMatrixCopy(), COLOR_MODULATOR, MODEL_OFFSET, TEXTURE_MATRIX);

        renderPass.pushDebugGroup(() -> "Elytria Ribbons");
        renderPass.setPipeline(RenderSystem.getCompiledPipeline(PIPELINE));
        RenderSystem.bindDefaultUniforms(renderPass);
        renderPass.setUniform("DynamicTransforms", dynamicTransforms);
        renderPass.setVertexBuffer(0, info.vertexBuffer().slice());
        renderPass.setIndexBuffer(info.indexBuffer(), info.indexType());
        renderPass.drawIndexed(info.indexCount(), 1, info.firstIndex(), info.baseVertex(), 0);
        renderPass.popDebugGroup();
    }

    public static void close() { STAGED_BUFFER.close(); }
}
