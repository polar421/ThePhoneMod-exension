package dev.thephonemod.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.GpuFormat;
import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.textures.FilterMode;
import com.mojang.renderpearl.api.textures.GpuSampler;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.renderpearl.api.pipeline.PrimitiveTopology;
import com.mojang.renderpearl.api.textures.GpuTextureView;
import dev.thephonemod.mixin.RenderPipelinesAccessor;
import net.minecraft.resources.Identifier;
import dev.thephonemod.mixin.RenderTargetAccessor;
import dev.thephonemod.ui.Gfx;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiPipeline;
import net.minecraft.client.renderer.BindGroupLayouts;
import net.minecraft.client.renderer.pipeline.variant.GuiRenderPipelineVariant;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.texture.TextureHandle;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.render.GuiRenderer;
import net.minecraft.client.renderer.state.gui.GuiRenderState;
import org.joml.Vector4f;

public final class Gpu {
    static final int SHADER_SCREEN = 1;

    private static GuiPipeline camera;

    private Gpu() {
    }

    static GuiPipeline textured() {
        return GuiPipeline.TEXTURED;
    }

    static GuiPipeline camera() {
        if (camera == null) {
            Identifier id = Identifier.fromNamespaceAndPath("thephonemod", "core/camera");
            RenderPipeline p = RenderPipeline.builder(RenderPipelinesAccessor.thephonemod$globals())
                .withBindGroupLayout(BindGroupLayouts.PROJECTION)
                .withBindGroupLayout(BindGroupLayouts.DYNAMIC_TRANSFORMS)
                .withBindGroupLayout(BindGroupLayouts.SAMPLER0)
                .withColorTargetState(GuiRenderPipelineVariant.TEXTURED.colorTargetState())
                .withPrimitiveTopology(PrimitiveTopology.QUADS)
                .withVertexBinding(0, DefaultVertexFormat.POSITION_TEX_COLOR)
                .withVertexShader("core/position_tex_color")
                .withFragmentShader(id)
                .withLocation(id)
                .build();
            camera = GuiPipeline.of(() -> p);
        }

        return camera;
    }

    static TextureTarget target(String label, int w, int h) {
        return new TextureTarget(label, w, h, GpuFormat.RGBA8_UNORM, GpuFormat.D32_FLOAT);
    }

    static void resize(RenderTarget t, int w, int h) {
        t.resize(w, h);
    }

    static void submit(SubmitNodeCollector to, PoseStack pose, RenderType typ, SubmitNodeCollector.CustomGeometryRenderer what) {
        to.submitCustomGeometry(pose, typ, what);
    }

    static final class TargetTexture implements TextureHandle {
        private GpuTextureView view;

        void use(TextureTarget t) {
            this.view = t.getColorTextureView();
        }

        @Override
        public GpuTextureView textureView() {
            return this.view;
        }

        @Override
        public GpuSampler sampler() {
            return smooth();
        }
    }

    static void clear(RenderTarget t) {
        RenderSystem.getDevice().createCommandEncoder().clearColorAndDepthTextures(t.getColorTexture(), new Vector4f(0.0F, 0.0F, 0.0F, 0.0F), t.getDepthTexture(), 1.0);
    }

    static GpuSampler smooth() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
    }

    static GpuSampler sharp() {
        return RenderSystem.getSamplerCache().getClampToEdge(FilterMode.NEAREST);
    }

    public static boolean exists(RenderTarget t) {
        return t.getColorTexture() != null;
    }

    public static boolean readable(RenderTarget t) {
        return t.getColorTexture().getFormat().blockSize() == 4;
    }

    public static long room(RenderTarget from, long bytes) {
        return bytes;
    }

    public static boolean ownSize() {
        return true;
    }

    static void copy(RenderTarget from, RenderTarget to) {
        RenderSystem.getDevice().createCommandEncoder().copyTextureToTexture(from.getColorTexture(), to.getColorTexture(), 0, 0, 0, 0, 0, to.width, to.height);
    }

    static void swap(RenderTarget a, RenderTarget b) {
        RenderTargetAccessor one = (RenderTargetAccessor)a;
        RenderTargetAccessor two = (RenderTargetAccessor)b;
        var color = a.getColorTexture();
        var colorView = a.getColorTextureView();
        var depth = a.getDepthTexture();
        var depthView = a.getDepthTextureView();
        int w = a.width;
        int h = a.height;
        one.thephonemod$setColor(b.getColorTexture());
        one.thephonemod$setColorView(b.getColorTextureView());
        one.thephonemod$setDepth(b.getDepthTexture());
        one.thephonemod$setDepthView(b.getDepthTextureView());
        a.width = b.width;
        a.height = b.height;
        two.thephonemod$setColor(color);
        two.thephonemod$setColorView(colorView);
        two.thephonemod$setDepth(depth);
        two.thephonemod$setDepthView(depthView);
        b.width = w;
        b.height = h;
    }

    public static final class Pixels {
        private final GpuBuffer buffer;
        private AutoCloseable mapped;

        public Pixels(String lab, long buf) {
            this.buffer = RenderSystem.getDevice().createBuffer(() -> lab, GpuBuffer.USAGE_MAP_READ | GpuBuffer.USAGE_COPY_DST, buf);
        }

        public long size() {
            return this.buffer.size();
        }

        public boolean closed() {
            return this.buffer.isClosed();
        }

        public void close() {
            this.buffer.close();
        }

        public void copy(RenderTarget from, long offset, int x, int y, int w, int h, Runnable then) {
            RenderSystem.getDevice().createCommandEncoder().copyTextureToBuffer(from.getColorTexture(), this.buffer, offset, 0, x, y, w, h);
            RenderSystem.queueFencedTask(then);
        }

        public ByteBuffer open(long bytes) {
            var view = this.buffer.map(true, false);
            this.mapped = view;
            return view.data();
        }

        public void done() {
            unmap(this.mapped);
            this.mapped = null;
        }

        public int[] read(int count) {
            int[] px = new int[count];

            try (var view = this.buffer.map(true, false)) {
                view.data().order(ByteOrder.LITTLE_ENDIAN).asIntBuffer().get(px, 0, count);
            }

            return px;
        }
    }

    private static void unmap(AutoCloseable view) {
        if (view != null) {
            try {
                view.close();
            } catch (Exception e) {
                throw new IllegalStateException(e);
            }
        }
    }

    static final class Canvas {
        private final GuiRenderState state = new GuiRenderState();
        private final GuiRenderer renderer;

        Canvas() {
            this.renderer = new GuiRenderer(this.state, Minecraft.getInstance().gameRenderer.featureRenderDispatcher(), List.of());
        }

        void draw(Consumer<Gfx> what, Runnable before, Runnable after) {
            this.state.reset();
            what.accept(new GfxImpl(new GuiGraphicsExtractor(Minecraft.getInstance(), this.state, -1, -1)));
            before.run();

            try {
                this.renderer.render();
            } finally {
                after.run();
            }

            this.renderer.endFrame();
        }
    }
}
