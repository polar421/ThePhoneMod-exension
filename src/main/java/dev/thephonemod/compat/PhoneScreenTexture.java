package dev.thephonemod.compat;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.Window;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack.Pose;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.ThirdPersonPhone;
import dev.thephonemod.games.Cosmetics;
import dev.thephonemod.media.RenderQuirks;
import dev.thephonemod.media.Shaders;
import dev.thephonemod.net.NearbyScreens;
import dev.thephonemod.net.PhoneLooks;
import dev.thephonemod.ui.Gfx;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import org.joml.Matrix4f;

public final class PhoneScreenTexture {
    public static final Identifier ID = Identifier.fromNamespaceAndPath("thephonemod", "phone_screen");
    private static TextureTarget target;
    private static Gpu.Canvas canvas;
    public static boolean drawing;
    private static Consumer<Gfx> waiting;
    private static int waitingW;
    private static int waitingH;
    private static float u1;
    private static float v1;
    private static long drawnAt;
    private static final Gpu.TargetTexture TEXTURE = new Gpu.TargetTexture();
    private static int probing;
    public static boolean flipped = true;
    private static final Identifier WHITE = Identifier.fromNamespaceAndPath("thephonemod", "textures/misc/white.png");

    private PhoneScreenTexture() {
    }

    public static RenderTarget target() {
        return target;
    }

    static void later(int w, int h, Consumer<Gfx> draw) {
        waiting = draw;
        waitingW = w;
        waitingH = h;
    }

    static void drawWaiting() {
        Consumer<Gfx> draw = waiting;
        waiting = null;
        if (draw != null) {
            render(waitingW, waitingH, draw);
        }
    }

    private static void render(int w, int h, Consumer<Gfx> draw) {
        Minecraft mc = Minecraft.getInstance();
        Window win = mc.getWindow();
        int fw = win.getWidth();
        int fh = win.getHeight();
        if (target == null) {
            target = Gpu.target("thephonemod phone screen", fw, fh);
            TEXTURE.use(target);
            Shims.show(ID, TEXTURE);
            canvas = new Gpu.Canvas();
            RenderQuirks.phoneScreenRecreated();
        } else if (target.width != fw || target.height != fh) {
            Gpu.resize(target, fw, fh);
            TEXTURE.use(target);
            RenderQuirks.phoneScreenRecreated();
        }

        Gpu.clear(target);
        double scale = win.getGuiScale();
        boolean dot = (w + 8) * scale <= target.width;
        canvas.draw(g -> {
            draw.accept(g);
            if (dot) {
                g.fill(w + 3, h / 2 - 2, w + 7, h / 2 + 2, 0xFF00C853);
            }
        }, () -> drawing = true, () -> drawing = false);
        if (dot && probing == 0 && RenderQuirks.phoneScreenCheckDue()) {
            probe((int)((w + 5) * scale), (int)(h / 2 * scale));
        }

        u1 = (float)(w * scale / target.width);
        v1 = (float)(h * scale / target.height);
        drawnAt = System.currentTimeMillis();
        NearbyScreens.grab(target, (int)(w * scale), (int)(h * scale), flipped && RenderQuirks.bottomRowFirst());
    }

    private static void probe(int dotX, int dotY) {
        int[][] at = new int[][]{{dotX, dotY}, {dotX, target.height - 1 - dotY}};

        try {
            Gpu.Pixels buf = new Gpu.Pixels("thephonemod phone screen check", Gpu.room(target, 4L * at.length));
            probing = at.length;

            for (int i = 0; i < at.length; i++) {
                int x = Math.min(at[i][0], target.width - 1);
                int y = Math.max(0, Math.min(at[i][1], target.height - 1));
                buf.copy(target, 4L * i, x, y, 1, 1, () -> {
                    if (--probing <= 0) {
                        boolean clear = true;

                        try {
                            for (int c : buf.read(at.length)) {
                                clear &= (c & 0xFFFFFF) == 0;
                            }
                        } catch (Throwable t) {
                            buf.close();
                            return;
                        }

                        buf.close();
                        RenderQuirks.phoneScreenProbed(clear);
                    }
                });
            }
        } catch (Throwable t) {
            probing = 0;
        }
    }

    public static Matrix4f handToCamera() {
        return new Matrix4f(RenderSystem.getModelViewStack());
    }

    public static boolean ready() {
        return target != null;
    }

    public static void drawQuad(PoseStack pose, SubmitNodeCollector collector) {
        if (target != null) {
            boolean glRows = flipped && RenderQuirks.bottomRowFirst();
            screenQuad(pose, collector, ID, u1, glRows ? 1.0F : 0.0F, glRows ? 1.0F - v1 : v1);
        }
    }

    private static void screenQuad(PoseStack pose, SubmitNodeCollector collector, Identifier id, float right, float top, float btm) {
        float x = 0.1875F;
        float y = 0.375F;
        float z = 0.03325F;
        boolean shaders = Shaders.active();
        int light = shaders ? shaderLight : 15728880;
        int col = shaders ? gray(shaderDim) : -1;
        Gpu.submit(collector, pose, shaders ? shaderType(id) : RenderTypes.beaconBeam(id, false), (p, vc) -> {
            vertex(vc, p, -x, -y, z, 0.0F, btm, light, col);
            vertex(vc, p, x, -y, z, right, btm, light, col);
            vertex(vc, p, x, y, z, right, top, light, col);
            vertex(vc, p, -x, y, z, 0.0F, top, light, col);
        });
    }

    public static int shaderLight = 15728880;
    public static float shaderDim = 1.0F;
    public static int shaderKind = Gpu.SHADER_SCREEN;

    private static net.minecraft.client.renderer.rendertype.RenderType shaderType(net.minecraft.resources.Identifier id) {
        return switch (shaderKind) {
            case 1 -> RenderTypes.eyes(id);
            case 2 -> RenderTypes.beaconBeam(id, false);
            case 3 -> RenderTypes.entityTranslucentEmissive(id);
            case 4 -> RenderTypes.text(id);
            case 5 -> RenderTypes.beaconBeam(id, true);
            default -> RenderTypes.entitySolid(id);
        };
    }

    private static int gray(float v) {
        int c = Math.max(0, Math.min(255, Math.round(v * 255.0F)));
        return 0xFF000000 | c << 16 | c << 8 | c;
    }

    private static void vertex(VertexConsumer vc, Pose p, float x, float y, float z, float u, float v, int light, int col) {
        vc.addVertex(p, x, y, z).setColor(col).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(p, 0.0F, 0.0F, 1.0F);
    }

    public static void drawLook(PoseStack pose, SubmitNodeCollector collector, int light, PhoneLooks.Look look) {
        boolean mine = look.who() != null && look.who().equals(Compat.myId());
        NearbyScreens.Seen s = mine ? null : NearbyScreens.of(look.who());
        boolean across = mine ? ThePhoneMod.ui().phoneAcross() || ThePhoneMod.ui().sidewaysVideo() : s != null && s.texture() != null && s.turned();
        pose.pushPose();
        if (across) {
            pose.mulPose(new Matrix4f().rotateZ((float)(Math.PI / 2.0)));
        }

        if (mine) {
            NearbyScreens.wantOwn();
            if (System.currentTimeMillis() - drawnAt < 500L) {
                drawQuad(pose, collector);
            } else {
                drawScreenQuads(pose, collector, ThirdPersonPhone.screen());
            }
        } else {
            Identifier picture = s == null ? null : (Identifier)s.texture();
            if (picture != null) {
                screenQuad(pose, collector, picture, 1.0F, 0.0F, 1.0F);
            } else {
                drawScreenQuads(pose, collector, s != null && s.hidden() ? ThirdPersonPhone.privateScreen() : ThirdPersonPhone.screen());
            }
        }

        PhoneRender.theirs(pose, collector, light, look);
        pose.popPose();
    }

    private static void drawScreenQuads(PoseStack pose, SubmitNodeCollector collector, List<Cosmetics.Quad> quads) {
        Gpu.submit(
            collector,
            pose,
            Shaders.active() ? shaderType(WHITE) : RenderTypes.beaconBeam(WHITE, false),
            (p, vc) -> {
                for (Cosmetics.Quad q : quads) {
                    float[] v = q.xyz();

                    for (int i = 0; i < 12; i += 3) {
                        vc.addVertex(p, v[i], v[i + 1], v[i + 2])
                            .setColor(q.argb())
                            .setUv(0.5F, 0.5F)
                            .setOverlay(OverlayTexture.NO_OVERLAY)
                            .setLight(15728880)
                            .setNormal(p, 0.0F, 0.0F, 1.0F);
                    }
                }
            }
        );
    }
}
