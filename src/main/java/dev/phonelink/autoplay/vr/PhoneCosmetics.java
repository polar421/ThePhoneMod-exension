package dev.phonelink.autoplay.vr;

import dev.thephonemod.games.CaseDesign;
import dev.thephonemod.games.Cosmetics;
import dev.thephonemod.games.PhoneArt;
import dev.thephonemod.games.PhoneMesh;
import dev.thephonemod.games.PhoneVrCosmeticAccess;
import dev.thephonemod.net.PhoneLooks;

import java.util.ArrayList;
import java.util.List;

/**
 * Bridges The Phone Mod's existing Style cosmetics system into VR. This class never owns or
 * stores cosmetic data: the worn case design, finish, charms, straps and topper all come from
 * The Phone Mod's {@code Cases} / {@code Cosmetics} / {@code PhoneLooks} data, so desktop and
 * VR show the same selection.
 *
 * <p>The case shell wraps the physical VR phone and samples its colours from the desktop
 * {@code PhoneArt.back()} painter. Charms use the desktop charm mesh scaled to the VR phone;
 * toppers (head cosmetics) use the desktop topper quads on the tracked VR avatar head.</p>
 */
public final class PhoneCosmetics {
    /** Desktop phone screen is 0.375 wide (12 voxels); scale desktop cosmetics to the VR screen width. */
    public static final float CHARM_SCALE = PhoneSpec.SCREEN_WIDTH / 0.375F;
    /** Desktop ring offset from the case edge (0.6 PhoneMesh.P), scaled to the VR phone. */
    public static final float CHARM_RING_OFFSET = 0.6F * PhoneMesh.P * CHARM_SCALE;
    /** Extra clearance outside the VR case edge so the swinging, tilted charm never touches the phone. */
    public static final float CHARM_EDGE_GAP = 0.0010F;
    /** Desktop toppers are designed for a 0.375-wide phone top; fit them to a 0.5-wide avatar head. */
    public static final float HEAD_SCALE = 0.5F / 0.375F;
    /** The VR topper starts at its attach point, so no desktop phone-top offset is needed. */
    public static final float TOPPER_BASE_Y = 0.0F;
    /** Head top above the HMD/eye origin in world blocks (Minecraft eye height vs head top). */
    public static final float HEAD_TOP_OFFSET = 0.245F;

    private final CosmeticCaseMesh caseMesh = CosmeticCaseMesh.create();
    private final CosmeticQuadBuffer charmBuffer = new CosmeticQuadBuffer();
    private final CosmeticQuadBuffer topperBuffer = new CosmeticQuadBuffer();
    private final CosmeticFrameCache topperCache = new CosmeticFrameCache();

    private CaseDesign paintDesign;
    private String paintFinish = "";
    private long paintMs;
    private final CosmeticCaseMesh.Painter casePainter = new CosmeticCaseMesh.Painter() {
        @Override
        public int pattern(float u, float v, float shade) {
            CaseDesign design = paintDesign;
            if (design == null) {
                return opaque(0xFF000000);
            }
            // Our shell uses a 6 x 12 pattern grid; the desktop case uses a 14 x 26 cell grid.
            float uu = Math.max(0.0F, Math.min(6.0F, u));
            float vv = Math.max(0.0F, Math.min(12.0F, v));
            float fx = uu / 6.0F * CaseDesign.W;
            float fy = vv / 12.0F * CaseDesign.H;
            int px = PhoneArt.M + Math.min(CaseDesign.W * PhoneArt.K - 1,
                    Math.max(0, (int) (fx * PhoneArt.K)));
            int py = PhoneArt.M + Math.min(CaseDesign.H * PhoneArt.K - 1,
                    Math.max(0, (int) (fy * PhoneArt.K)));
            int argb = PhoneArt.back(paintFinish, design, px, py, paintMs);
            if ((argb >>> 24) == 0) {
                argb = CaseDesign.average(design.main()) | 0xFF000000;
            }
            argb = opaque(argb);
            return shade >= 0.999F ? argb : opaque(Cosmetics.shade(argb, shade));
        }

        @Override
        public int shadeBase(float shade) {
            CaseDesign design = paintDesign;
            int base = design == null ? 0xFF000000
                    : CaseDesign.average(design.trim().isEmpty() ? design.main() : design.trim()) | 0xFF000000;
            return shade >= 0.999F ? base : opaque(Cosmetics.shade(base, shade));
        }

        @Override
        public int shadeAccent(float shade) {
            CaseDesign design = paintDesign;
            int accent = design == null ? 0xFF000000 : CaseDesign.average(design.second()) | 0xFF000000;
            return shade >= 0.999F ? accent : opaque(Cosmetics.shade(accent, shade));
        }
    };

    private boolean hasCase;
    private boolean hasCharm;
    private boolean hasTopper;
    private long frame = Long.MIN_VALUE;

    private static int opaque(int argb) {
        return argb | 0xFF000000;
    }

    /** Refreshes the VR vertex buffers at most once per rendered frame. */
    public void update(long frameId, float timeSeconds) {
        if (frameId == frame) {
            return;
        }
        frame = frameId;
        PhoneLooks.Look look = PhoneLooks.mine();
        CaseDesign design = look.design();

        hasCase = design != null;
        if (hasCase) {
            paintDesign = design;
            paintFinish = look.finish() == null ? "" : look.finish();
            paintMs = (long) (timeSeconds * 1000.0F);
            caseMesh.paint(casePainter);
        }

        updateCharms(look, timeSeconds);
        updateTopper(look.topper(), timeSeconds);
    }

    private void updateCharms(PhoneLooks.Look look, float timeSeconds) {
        Cosmetics.Item first = look.charm();
        Cosmetics.Item second = look.charm2();
        if (first == null && second == null) {
            charmBuffer.clear();
            hasCharm = false;
            return;
        }
        charmBuffer.reset();
        if (second != null) {
            appendCharm(second, look.strap2(), true, timeSeconds);
        }
        if (first != null) {
            appendCharm(first, look.strap(), false, timeSeconds);
        }
        hasCharm = charmBuffer.length() > 0;
    }

    private void appendCharm(Cosmetics.Item item, int strap, boolean second, float timeSeconds) {
        PhoneMesh.Mesh mesh = PhoneMesh.charm(item, strap, second);
        // Match the desktop ring placement: 0.6 PhoneMesh.P outside the case edge, plus a small
        // VR clearance margin so a swinging charm never touches the phone shell.
        float ringX = -(PhoneSpec.HALF_W + CosmeticCaseMesh.EXTRA) - CHARM_RING_OFFSET - CHARM_EDGE_GAP;
        float ringY = 9.5F * PhoneMesh.P * CHARM_SCALE;
        float ringZ = 0.7F * PhoneMesh.P * CHARM_SCALE;
        // The desktop charm function tilts the pendant outward around the ring (asin of the
        // charm width over its reach). That tilt keeps the wide pendant outside the phone body.
        float[] size = PhoneMesh.charmSize(item);
        float baseAngle = charmBaseAngleDegrees(
                size.length > 0 ? size[0] : 0.0F,
                size.length > 1 ? size[1] : 0.0F,
                PhoneMesh.beads(second));
        float side = (second ? 6.0F : 0.0F)
                + (float) Math.sin(timeSeconds * (second ? 1.9F : 2.3F) + (second ? 2.0F : 0.0F)) * 7.0F;
        float tilt = (float) Math.cos(timeSeconds * (second ? 1.4F : 1.7F) + (second ? 1.0F : 0.0F)) * 5.0F;
        // Sway may only add outward angle; it must never swing the charm into the phone.
        float angle = baseAngle + Math.max(0.0F, side);
        charmBuffer.append(mesh.quads(), CHARM_SCALE, ringX, ringY, ringZ, -angle, tilt);
        if (!mesh.lit().isEmpty()) {
            charmBuffer.append(mesh.lit(), CHARM_SCALE, ringX, ringY, ringZ, -angle, tilt);
        }
    }

    /**
     * Desktop outward hang angle in degrees for a charm, from its width and height in desktop
     * mesh units and its bead count. Clamped to 0..90 degrees for safe values.
     */
    static float charmBaseAngleDegrees(float charmWidth, float charmHeight, int beads) {
        float reach = beads * 0.6F * PhoneMesh.P + charmHeight * 0.5F;
        if (!(reach > 0.0F) || !Float.isFinite(reach) || !(charmWidth > 0.0F) || !Float.isFinite(charmWidth)) {
            return 0.0F;
        }
        float ratio = Math.min(1.0F, charmWidth / reach);
        return (float) Math.toDegrees(Math.asin(ratio));
    }

    private void updateTopper(Cosmetics.Item topper, float timeSeconds) {
        if (topper == null) {
            topperBuffer.clear();
            topperCache.invalidate();
            hasTopper = false;
            return;
        }
        boolean animated = topperAnimated(topper.shape());
        String key = topper.id() + ":" + topper.color() + ":" + topper.accent();
        if (topperCache.needsRebuild(animated, key, 0, timeSeconds)) {
            List<Cosmetics.Quad> quads = new ArrayList<>();
            PhoneVrCosmeticAccess.topperShape(quads, topper, TOPPER_BASE_Y, timeSeconds);
            topperBuffer.set(quads, HEAD_SCALE, 0.0F);
        }
        hasTopper = true;
    }

    /** True for topper shapes whose desktop geometry or colours change with time. */
    static boolean topperAnimated(Cosmetics.Shape shape) {
        return shape == Cosmetics.Shape.PROPELLER
                || shape == Cosmetics.Shape.FLAMES
                || shape == Cosmetics.Shape.SPROUT
                || shape == Cosmetics.Shape.BOBBERS
                || shape == Cosmetics.Shape.XP_ORB
                || shape == Cosmetics.Shape.LANTERN
                || shape == Cosmetics.Shape.COIN
                || shape == Cosmetics.Shape.RAINBOW_HEART;
    }

    public boolean hasCase() {
        return hasCase;
    }

    public float[] caseVertices() {
        return caseMesh.vertices();
    }

    public int caseLength() {
        return hasCase ? caseMesh.length() : 0;
    }

    public int caseQuadCount() {
        return caseMesh.quadCount();
    }

    public boolean hasCharm() {
        return hasCharm;
    }

    public float[] charmVertices() {
        return charmBuffer.data();
    }

    public int charmLength() {
        return hasCharm ? charmBuffer.length() : 0;
    }

    public boolean hasTopper() {
        return hasTopper;
    }

    public float[] topperVertices() {
        return topperBuffer.data();
    }

    public int topperLength() {
        return hasTopper ? topperBuffer.length() : 0;
    }
}
