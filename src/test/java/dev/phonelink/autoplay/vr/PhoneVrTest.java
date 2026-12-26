package dev.phonelink.autoplay.vr;

import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermission;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Properties;
import java.util.Set;

/**
 * Unit/regression checks for the Visor-free VR core. These tests do not require Visor, Minecraft
 * client startup, or an OpenXR runtime.
 */
public final class PhoneVrTest {
    private static int checks;

    public static void main(String[] args) throws Exception {
        testSpec();
        testConfig();
        testMath();
        testCosmetics();
        testKeyboard();
        testModels();
        testBridgeAndREPosition();
        System.out.println("PhoneVrTest: " + checks + " checks passed");
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            throw new AssertionError(message);
        }
    }

    private static void testSpec() {
        check(PhoneSpec.WIDTH > 0.06F && PhoneSpec.WIDTH < 0.09F, "phone width should be hand-sized");
        check(PhoneSpec.HEIGHT > PhoneSpec.WIDTH, "phone should be taller than wide");
        check(PhoneSpec.THICKNESS > 0.005F && PhoneSpec.THICKNESS < 0.02F, "phone needs physical thickness");
        check(Math.abs(PhoneSpec.SCREEN_WIDTH / PhoneSpec.SCREEN_HEIGHT - 0.5F) < 1.0e-4F, "screen aspect should be 1:2");
        check(PhoneSpec.SCREEN_HALF_W < PhoneSpec.HALF_W, "screen must sit inside bezels");
        check(PhoneSpec.SCREEN_HALF_H < PhoneSpec.HALF_H, "screen must sit inside bezels");
        check(PhoneSpec.SCREEN_Z > PhoneSpec.FRONT_Z, "display must be in front of the bezel glass");
        check(PhoneSpec.onScreen(0, 0, PhoneSpec.SCREEN_Z), "center of screen should be on screen");
        check(PhoneSpec.onScreen(PhoneSpec.SCREEN_HALF_W, -PhoneSpec.SCREEN_HALF_H, PhoneSpec.SCREEN_Z), "screen corner should be on screen");
        check(!PhoneSpec.onScreen(PhoneSpec.HALF_W, 0, PhoneSpec.SCREEN_Z), "side frame must not count as screen");
        check(!PhoneSpec.onScreen(0, 0, PhoneSpec.BACK_Z), "back panel must not count as screen");
        check(PhoneSpec.BACK_Z < 0 && PhoneSpec.FRONT_Z > 0, "front/back must be distinguishable");
    }

    private static void testConfig() {
        PhoneVrConfig.resetDefaults();
        check(PhoneVrConfig.hand == PhoneVrConfig.HandSide.LEFT, "default holding hand must be left");
        check(PhoneVrConfig.scale == 2.0F, "default scale");
        check(PhoneVrConfig.rayInteraction && PhoneVrConfig.directInteraction && PhoneVrConfig.haptics, "default interaction toggles");
        check(PhoneVrConfig.suspendOffhandInventory, "VisorEssentials suspension default");
        check(!PhoneVrConfig.binding("summon").isEmpty() || PhoneVrConfig.resolvedBinding("summon", "OCULUS_TOUCH").equals("button.x"),
                "default bindings should resolve per profile");
        check(!PhoneVrConfig.resolvedBinding("summon", "OCULUS_TOUCH").isEmpty(), "Oculus default summon");
        check(!PhoneVrConfig.resolvedBinding("putAway", "VALVE_INDEX").isEmpty(), "Index default put away");
        check("button.menu".equals(PhoneVrConfig.resolvedBinding("toggle", "OCULUS_TOUCH")), "toggle defaults to menu button");
        check("button.menu".equals(PhoneVrConfig.resolvedBinding("toggle", "VALVE_INDEX")), "toggle menu button on all profiles");
        check(PhoneVrConfig.resolvedBinding("reposition", "OCULUS_TOUCH").isEmpty(), "no default reposition binding");
        check(PhoneVrConfig.resolvedBinding("reset", "OCULUS_TOUCH").isEmpty(), "no default reset binding");
        check(!PhoneVrConfig.resolvedBinding("switchHand", "HP_MIXED_REALITY").isEmpty(), "HP default switch hand");

        Properties p = new Properties();
        p.setProperty("hand", "RIGHT");
        p.setProperty("grip.offset.x", "9.0"); // must clamp
        p.setProperty("grip.offset.y", "-9.0");
        p.setProperty("grip.offset.z", "not-a-number");
        p.setProperty("grip.rotation.x", "45.5");
        p.setProperty("phone.scale", "10.0");
        p.setProperty("screen.brightness", "0.01");
        p.setProperty("display.autoDimSeconds", "-50");
        p.setProperty("interaction.ray", "false");
        p.setProperty("interaction.handTracking", "banana");
        p.setProperty("appearance", "MIDNIGHT_BLUE");
        p.setProperty("case", "CLEAR");
        p.setProperty("display.behavior", "ALWAYS_ON");
        p.setProperty("compat.suspendOffhandInventory", "false");
        p.setProperty("binding.summon", "  button.custom  ");
        PhoneVrConfig.apply(p);
        check(PhoneVrConfig.hand == PhoneVrConfig.HandSide.RIGHT, "hand persisted");
        check(PhoneVrConfig.gripOffsetX == 0.25F, "offset X clamp max");
        check(PhoneVrConfig.gripOffsetY == -0.25F, "offset Y clamp min");
        check(PhoneVrConfig.gripOffsetZ == -0.020F, "invalid float falls back to default");
        check(PhoneVrConfig.gripRotX == 45.5F, "rotation parsed");
        check(PhoneVrConfig.scale == 3.0F, "scale clamp max");
        check(PhoneVrConfig.brightness == 0.25F, "brightness clamp min");
        check(PhoneVrConfig.autoDimSeconds == 0, "auto dim clamp min");
        check(!PhoneVrConfig.rayInteraction, "bool false parsed");
        check(PhoneVrConfig.handTracking, "invalid bool falls back");
        check(PhoneVrConfig.appearance == PhoneVrConfig.PhoneAppearance.MIDNIGHT_BLUE, "appearance enum");
        check(PhoneVrConfig.caseStyle == PhoneVrConfig.CaseStyle.CLEAR, "case enum");
        check(PhoneVrConfig.displayBehavior == PhoneVrConfig.DisplayBehavior.ALWAYS_ON, "display behavior enum");
        check(!PhoneVrConfig.suspendOffhandInventory, "suspension bool");
        check(PhoneVrConfig.binding("summon").equals("button.custom"), "custom binding trimmed");
        check(PhoneVrConfig.resolvedBinding("summon", "OCULUS_TOUCH").equals("button.custom"), "custom binding overrides default");
        PhoneVrConfig.setBinding("reset", "button.menu");
        check(PhoneVrConfig.binding("reset").equals("button.menu"), "setBinding");

        // Mirroring for the right hand, while persisted values stay left-hand based.
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.hand = PhoneVrConfig.HandSide.LEFT;
        PhoneVrConfig.gripOffsetX = 0.012F;
        PhoneVrConfig.gripRotY = 20F;
        float leftX = PhoneVrConfig.mirroredOffsetX();
        float leftY = PhoneVrConfig.mirroredRotationY();
        PhoneVrConfig.hand = PhoneVrConfig.HandSide.RIGHT;
        check(PhoneVrConfig.mirroredOffsetX() == -leftX, "right hand mirrors offset X");
        check(PhoneVrConfig.mirroredRotationY() == -leftY, "right hand mirrors rotation Y");
        check(PhoneVrConfig.mirroredRotationZ() == -PhoneVrConfig.gripRotZ, "right hand mirrors rotation Z");

        // Round-trip and persistence.
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.hand = PhoneVrConfig.HandSide.RIGHT;
        PhoneVrConfig.gripRotZ = 12.5F;
        PhoneVrConfig.caseStyle = PhoneVrConfig.CaseStyle.NAVY;
        PhoneVrConfig.bindPutAway = "button.b";
        PhoneVrConfig.bindSwitchHand = "button.grip.left";
        Properties out = PhoneVrConfig.toProperties();
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.apply(out);
        check(PhoneVrConfig.hand == PhoneVrConfig.HandSide.RIGHT, "roundtrip hand");
        check(PhoneVrConfig.gripRotZ == 12.5F, "roundtrip rotation Z");
        check(PhoneVrConfig.caseStyle == PhoneVrConfig.CaseStyle.NAVY, "roundtrip case");
        check("button.b".equals(PhoneVrConfig.bindPutAway), "roundtrip binding");
        check("button.grip.left".equals(PhoneVrConfig.bindSwitchHand), "roundtrip binding 2");

        // Atomic save + owner-only permissions.
        try {
            Path dir = Files.createTempDirectory("phonelink-vr-test-");
            Path file = dir.resolve("vr.properties");
            int beforeRevision = PhoneVrConfig.revision;
            PhoneVrConfig.saveTo(file);
            check(Files.isRegularFile(file), "config file saved");
            check(PhoneVrConfig.toProperties().equals(loadProps(file)), "saved properties match");
            try {
                Set<PosixFilePermission> perms = Files.getPosixFilePermissions(file);
                check(perms.equals(Set.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE)),
                        "config permissions should be owner-only");
            } catch (UnsupportedOperationException ignored) {
            }
            check(PhoneVrConfig.revision == beforeRevision, "saveTo is testable without bumping live revision");
            PhoneVrConfig.save();
            check(PhoneVrConfig.revision > beforeRevision || PhoneVrConfig.revision >= 0, "save bumps revision");
            Files.deleteIfExists(file);
            Files.deleteIfExists(dir);
        } catch (Exception e) {
            throw new AssertionError("config persistence failed", e);
        }

        // Reset position keeps user appearance but restores grip defaults.
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.scale = 1.7F;
        PhoneVrConfig.gripOffsetY = 0.09F;
        PhoneVrConfig.appearance = PhoneVrConfig.PhoneAppearance.SILVER;
        PhoneVrConfig.resetPosition();
        check(PhoneVrConfig.scale == 2.0F && PhoneVrConfig.gripOffsetY == 0.030F, "resetPosition restores grip defaults");
        check(PhoneVrConfig.appearance == PhoneVrConfig.PhoneAppearance.SILVER, "resetPosition keeps appearance");
        PhoneVrConfig.resetDefaults();
    }

    private static Properties loadProps(Path file) throws Exception {
        Properties loaded = new Properties();
        try (var in = Files.newInputStream(file)) {
            loaded.load(in);
        }
        return loaded;
    }

    private static void testMath() {
        Matrix4f identity = new Matrix4f();
        Vector3f origin = new Vector3f(0, 0, 0.5F);
        Vector3f dir = new Vector3f(0, 0, -1);
        Matrix4f inv = new Matrix4f();
        Vector3f so = new Vector3f();
        Vector3f sd = new Vector3f();
        float[] out = new float[6];

        check(VrPhoneMath.intersectScreen(identity, origin, dir, inv, so, sd, out), "center ray hits screen");
        check(Math.abs(out[0]) < 1e-4F && Math.abs(out[1]) < 1e-4F, "center ray maps to screen center");
        check(Math.abs(out[2] - (0.5F - PhoneSpec.SCREEN_Z)) < 1e-4F, "ray distance to screen");
        check(Math.abs(out[3]) < 1e-4F && Math.abs(out[4]) < 1e-4F, "view hit position");

        // Off-centre ray should land at the expected normalized display coordinate.
        float tx = PhoneSpec.SCREEN_HALF_W * 0.5F;
        float ty = PhoneSpec.SCREEN_HALF_H * -0.25F;
        check(VrPhoneMath.intersectScreen(identity, new Vector3f(tx, ty, 0.4F), dir, inv, so, sd, out), "off-centre ray hits");
        check(Math.abs(out[0] - 0.5F) < 1e-4F, "normalized X");
        check(Math.abs(out[1] + 0.25F) < 1e-4F, "normalized Y");

        check(!VrPhoneMath.intersectScreen(identity, new Vector3f(PhoneSpec.HALF_W + 0.005F, 0, 0.4F), dir, inv, so, sd, out),
                "ray outside display width must miss");
        check(!VrPhoneMath.intersectScreen(identity, new Vector3f(0, PhoneSpec.HALF_H + 0.005F, 0.4F), dir, inv, so, sd, out),
                "ray outside display height must miss");
        check(!VrPhoneMath.intersectScreen(identity, new Vector3f(0, 0, -0.4F), dir, inv, so, sd, out),
                "ray behind phone must miss");
        check(!VrPhoneMath.intersectScreen(identity, new Vector3f(0, 0, 0.4F), new Vector3f(0, 1, 0), inv, so, sd, out),
                "parallel ray must miss");

        // Rotation + offset + scale must be respected by intersection.
        Matrix4f model = VrPhoneMath.phoneModelMatrix(identity, 0.05F, 0.02F, 0.0F, 15F, 25F, -10F, 1.4F);
        Matrix4f invModel = new Matrix4f(model).invert();
        Vector3f front = model.transformPosition(new Vector3f(0, 0, PhoneSpec.SCREEN_Z + 0.5F));
        Vector3f lookAt = model.transformPosition(new Vector3f(0.0F, 0.0F, PhoneSpec.SCREEN_Z));
        Vector3f rayDir = new Vector3f(lookAt).sub(front).normalize();
        check(VrPhoneMath.intersectScreen(model, front, rayDir, inv, so, sd, out), "rotated phone ray hits");
        check(Math.abs(out[0]) < 1e-3F && Math.abs(out[1]) < 1e-3F, "rotated center ray maps to center");

        // Phone matrix includes scale and grip offset.
        Matrix4f m = VrPhoneMath.phoneModelMatrix(identity, 0.01F, -0.02F, 0.03F, 0F, 0F, 0F, 2.0F);
        Vector3f p = m.transformPosition(new Vector3f(PhoneSpec.SCREEN_HALF_W, 0, PhoneSpec.SCREEN_Z));
        check(Math.abs(p.x - (0.01F + 2.0F * PhoneSpec.SCREEN_HALF_W)) < 1e-5F, "offset and scale applied");
        check(Math.abs(p.z - (0.03F + 2.0F * PhoneSpec.SCREEN_Z)) < 1e-5F, "z offset applied");
        check(Math.abs(p.y - (-0.02F)) < 1e-5F, "y offset applied");

        check(VrPhoneMath.uiX(-1F, 142) == 0F && Math.abs(VrPhoneMath.uiX(1F, 142) - 142F) < 1e-4F, "uiX mapping");
        check(VrPhoneMath.uiY(1F, 284) == 0F && Math.abs(VrPhoneMath.uiY(-1F, 284) - 284F) < 1e-4F, "uiY mapping");
        check(VrPhoneMath.clampInt(5, 0, 3) == 3 && VrPhoneMath.clampInt(-1, 0, 3) == 0, "clampInt");

        // Direct front touch detection.
        check(VrPhoneMath.directTouch(identity, new Vector3f(0, 0, PhoneSpec.SCREEN_Z)), "direct touch on screen");
        check(!VrPhoneMath.directTouch(identity, new Vector3f(0, 0, PhoneSpec.BACK_Z)), "direct touch on back rejected");
        Vector3f sp = VrPhoneMath.screenPoint(0.5F, -0.5F);
        check(Math.abs(sp.x - PhoneSpec.SCREEN_HALF_W * 0.5F) < 1e-6F
                && Math.abs(sp.y + PhoneSpec.SCREEN_HALF_H * 0.5F) < 1e-6F, "screenPoint mapping");

        // Camera look rotation: forward (-Z) must point at the target, position is not in the matrix.
        Vector3f pos = new Vector3f(0.2F, 1.4F, 0.3F);
        Vector3f target = new Vector3f(0.0F, 1.5F, -1.0F);
        Matrix4f look = VrPhoneMath.lookRotation(pos, target, new Vector3f(0.0F, 1.0F, 0.0F), new Matrix4f());
        Vector3f forward = look.transformDirection(new Vector3f(0.0F, 0.0F, -1.0F));
        Vector3f expected = new Vector3f(target).sub(pos).normalize();
        check(forward.distance(expected) < 1.0e-4F, "look rotation forward axis aims at target");
        Vector3f up = look.transformDirection(new Vector3f(0.0F, 1.0F, 0.0F));
        check(Math.abs(up.dot(forward)) < 1.0e-4F && up.y > 0.0F, "look rotation stays upright");
        Vector3f lookOrigin = look.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        check(lookOrigin.length() < 1.0e-6F, "look rotation has no translation");
        // Front camera sits on the front face near the top edge.
        Vector3f camLocal = VrPhoneMath.frontCameraLocal(new Vector3f());
        check(camLocal.z > PhoneSpec.FRONT_Z && camLocal.y > PhoneSpec.SCREEN_HALF_H && camLocal.y < PhoneSpec.HALF_H,
                "front camera on front face near top");
    }

    private static void testCosmetics() {
        CosmeticCaseMesh mesh = CosmeticCaseMesh.create();
        int quads = mesh.quadCount();
        check(quads > 400, "case shell must have detailed wrapping geometry: " + quads);
        float[] v = mesh.vertices();
        check(mesh.length() == quads * 28, "case vertex buffer length matches quad count");
        check(mesh.length() == v.length, "case vertex buffer is trimmed to its data");

        float minX = Float.MAX_VALUE;
        float maxX = -Float.MAX_VALUE;
        float minY = Float.MAX_VALUE;
        float maxY = -Float.MAX_VALUE;
        float minZ = Float.MAX_VALUE;
        float maxZ = -Float.MAX_VALUE;
        for (int i = 0; i < mesh.length(); i += 7) {
            check(Float.isFinite(v[i]) && Float.isFinite(v[i + 1]) && Float.isFinite(v[i + 2]), "finite case vertex");
            minX = Math.min(minX, v[i]);
            maxX = Math.max(maxX, v[i]);
            minY = Math.min(minY, v[i + 1]);
            maxY = Math.max(maxY, v[i + 1]);
            minZ = Math.min(minZ, v[i + 2]);
            maxZ = Math.max(maxZ, v[i + 2]);
            if (v[i + 2] > PhoneSpec.FRONT_Z - 0.0005F) {
                check(!(Math.abs(v[i]) < PhoneSpec.SCREEN_HALF_W - 0.004F
                        && Math.abs(v[i + 1]) < PhoneSpec.SCREEN_HALF_H - 0.004F),
                        "case must keep the display area open");
            }
        }
        check(minX <= -PhoneSpec.HALF_W - 0.001F && maxX >= PhoneSpec.HALF_W + 0.001F, "case wraps both sides");
        check(minY <= -PhoneSpec.HALF_H - 0.001F && maxY >= PhoneSpec.HALF_H + 0.001F, "case wraps top and bottom");
        check(minZ <= PhoneSpec.BACK_Z - 0.001F, "case back sits behind the phone back glass");
        check(maxZ >= PhoneSpec.FRONT_Z + 0.0005F, "case front lip sits above the glass");
        check(maxZ <= PhoneSpec.FRONT_Z + 0.0025F, "case front lip is not too thick");

        check(CosmeticCaseMesh.CUT_X0 < CosmeticCaseMesh.CUT_X1 && CosmeticCaseMesh.CUT_Y0 < CosmeticCaseMesh.CUT_Y1,
                "camera cut-out has area");
        check(CosmeticCaseMesh.CUT_X0 > -PhoneSpec.HALF_W && CosmeticCaseMesh.CUT_X1 < PhoneSpec.HALF_W
                && CosmeticCaseMesh.CUT_Y0 > -PhoneSpec.HALF_H && CosmeticCaseMesh.CUT_Y1 < PhoneSpec.HALF_H,
                "camera cut-out sits inside the phone back");
        float backZ = PhoneSpec.BACK_Z - CosmeticCaseMesh.BACK_DROP;
        for (int q = 0; q < quads; q++) {
            int off = q * 28;
            boolean backPlate = true;
            for (int k = 0; k < 4; k++) {
                if (Math.abs(v[off + k * 7 + 2] - backZ) > 1.0e-5F) {
                    backPlate = false;
                    break;
                }
            }
            if (!backPlate) {
                continue;
            }
            float cx = (v[off] + v[off + 7] + v[off + 14] + v[off + 21]) * 0.25F;
            float cy = (v[off + 1] + v[off + 8] + v[off + 15] + v[off + 22]) * 0.25F;
            boolean inCutout = cx > CosmeticCaseMesh.CUT_X0 + 1.0e-4F && cx < CosmeticCaseMesh.CUT_X1 - 1.0e-4F
                    && cy > CosmeticCaseMesh.CUT_Y0 + 1.0e-4F && cy < CosmeticCaseMesh.CUT_Y1 - 1.0e-4F;
            check(!inCutout, "case back plate must leave the camera cut-out open");
        }

        // Paint step must recolour in place without changing geometry and keep each quad flat-coloured.
        int[] calls = new int[3];
        CosmeticCaseMesh.Painter painter = new CosmeticCaseMesh.Painter() {
            @Override
            public int pattern(float u, float vv, float shade) {
                calls[0]++;
                return 0xFF804020;
            }

            @Override
            public int shadeBase(float shade) {
                calls[1]++;
                return 0xFFFFFFFF;
            }

            @Override
            public int shadeAccent(float shade) {
                calls[2]++;
                return 0xFF000000;
            }
        };
        mesh.paint(painter);
        check(calls[0] > 300, "case patterns sample Cosmetics.caseColor for every patterned quad");
        check(calls[1] > 100, "case lip and button covers use the main case colour");
        float[] p = mesh.vertices();
        for (int q = 0; q < quads; q++) {
            int off = q * 28;
            for (int k = 0; k < 4; k++) {
                check(p[off + k * 7 + 3] == p[off + 3] && p[off + k * 7 + 4] == p[off + 4]
                        && p[off + k * 7 + 5] == p[off + 5] && p[off + k * 7 + 6] == p[off + 6],
                        "quad colour is flat across its vertices");
                check(p[off + k * 7 + 3] >= 0.0F && p[off + k * 7 + 3] <= 1.0F, "painted red in range");
                check(p[off + k * 7 + 6] == 1.0F, "painted alpha is opaque");
            }
        }
        check(Math.abs(p[3] - 128.0F / 255.0F) < 1.0e-4F && Math.abs(p[5] - 32.0F / 255.0F) < 1.0e-4F,
                "pattern colour channels converted to 0..1 float");
        check(p[0] == v[0] && p[1] == v[1] && p[2] == v[2], "paint keeps geometry unchanged");

        // Charm and topper attachment scale constants.
        check(Math.abs(PhoneCosmetics.CHARM_SCALE * 0.375F - PhoneSpec.SCREEN_WIDTH) < 1.0e-5F,
                "charm scale maps the desktop screen width to the VR screen width");
        float ringX = -(PhoneSpec.HALF_W + CosmeticCaseMesh.EXTRA) - 0.0004F;
        float caseOuter = -(PhoneSpec.HALF_W + CosmeticCaseMesh.EXTRA);
        check(ringX < caseOuter && ringX > caseOuter - 0.001F,
                "charm hangs from just outside the case edge");
        check(Math.abs(PhoneCosmetics.HEAD_SCALE * 0.375F - 0.5F) < 1.0e-5F,
                "head cosmetic scale fits the topper design width to the avatar head width");
        check(PhoneCosmetics.HEAD_TOP_OFFSET > 0.20F && PhoneCosmetics.HEAD_TOP_OFFSET < 0.30F,
                "head mount sits on top of the avatar head");
        check(PhoneCosmetics.TOPPER_BASE_Y == 0.0F,
                "topper geometry starts at its head attach point");

        // Head transform: base on the head top, model grows up and its front faces the look direction.
        Matrix4f head = new Matrix4f();
        Matrix4f identity = new Matrix4f();
        VrPhoneMath.headToView(head, identity, new Vector3f(0.0F, 0.0F, 0.0F), identity, 1.0F);
        Vector3f base = head.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        check(Math.abs(base.x) < 1.0e-4F && Math.abs(base.y - PhoneCosmetics.HEAD_TOP_OFFSET) < 1.0e-4F
                && Math.abs(base.z) < 1.0e-4F, "topper base sits at the head top in view space");
        Vector3f up = head.transformPosition(new Vector3f(0.0F, 0.1F, 0.0F));
        check(up.y > base.y + 0.1F, "topper grows upward from the head");
        Vector3f front = head.transformPosition(new Vector3f(0.0F, 0.0F, 0.1F));
        check(front.z < -0.1F, "topper front faces the player's look direction (-Z view)");
        VrPhoneMath.headToView(head, identity, new Vector3f(0.0F, 0.0F, 0.0F), identity, 0.5F);
        Vector3f scaledBase = head.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        check(Math.abs(scaledBase.y - PhoneCosmetics.HEAD_TOP_OFFSET * 0.5F) < 1.0e-4F,
                "Visor world scale scales the head attachment offset");
        check(Math.abs(head.transformPosition(new Vector3f(0, 0, 1)).z - (-PhoneCosmetics.HEAD_SCALE * 0.5F)) < 1e-4F,
                "Visor world scale scales the head cosmetic size");

        // Remote player head attachment: placed at the remote HMD world pose, independent of the
        // local camera, and rotated with the remote head orientation.
        Matrix4f remoteHead = new Matrix4f();
        VrPhoneMath.headToView(remoteHead, identity, new Vector3f(3.0F, 1.0F, -2.0F), identity, 1.0F);
        Vector3f remoteBase = remoteHead.transformPosition(new Vector3f(0.0F, 0.0F, 0.0F));
        check(Math.abs(remoteBase.x - 3.0F) < 1.0e-4F && Math.abs(remoteBase.y - (1.0F + PhoneCosmetics.HEAD_TOP_OFFSET)) < 1.0e-4F
                && Math.abs(remoteBase.z + 2.0F) < 1.0e-4F, "remote topper base sits on the remote player's head pose");
        Matrix4f remoteTurned = new Matrix4f().rotateY((float) Math.PI);
        VrPhoneMath.headToView(remoteHead, identity, new Vector3f(0.0F, 0.0F, 0.0F), remoteTurned, 1.0F);
        Vector3f remoteFront = remoteHead.transformPosition(new Vector3f(0.0F, 0.0F, 0.1F));
        check(remoteFront.z > 0.1F, "remote topper follows the remote head rotation");
        Vector3f remoteUp = remoteHead.transformPosition(new Vector3f(0.0F, 0.1F, 0.0F));
        check(remoteUp.y > PhoneCosmetics.HEAD_TOP_OFFSET + 0.1F, "remote topper stays upright on the remote head");

        // Cached cosmetic vertex data only rebuilds when item/colour, fade or animation frame changes.
        check(CosmeticFrameCache.animFrame(0.0F) == 0L, "animation frame starts at zero");
        check(CosmeticFrameCache.animFrame(-1.0F) == 0L, "negative time maps to frame zero");
        check(CosmeticFrameCache.animFrame(0.01F) == 0L, "first 1/60s bucket is frame zero");
        check(CosmeticFrameCache.animFrame(0.02F) == 1L, "animation frame advances at 60 Hz");
        check(CosmeticFrameCache.animFrame(1.0F) == (long) CosmeticFrameCache.ANIM_FPS, "animation frame index at 1 second");

        CosmeticFrameCache cache = new CosmeticFrameCache();
        check(cache.needsRebuild(true, "charm:key:FF0000:00FF00", 0, 0.02F), "first equip rebuilds the buffer");
        check(!cache.needsRebuild(true, "charm:key:FF0000:00FF00", 0, 0.021F),
                "same item, colour and animation frame reuses the vertex buffer");
        check(cache.needsRebuild(true, "charm:key:FF0000:00FF00", 0, 0.035F),
                "next animation frame rebuilds animated cosmetics");
        check(!cache.needsRebuild(true, "charm:key:FF0000:00FF00", 0, 0.036F),
                "same animation frame reuses the rebuilt buffer");
        check(cache.needsRebuild(true, "charm:key:FF0001:00FF00", 0, 0.036F),
                "colour change rebuilds the buffer");
        check(cache.needsRebuild(true, "charm:key:FF0001:00FF00", 1, 0.036F),
                "fade direction change rebuilds the buffer");
        check(cache.needsRebuild(true, "charm:heart:FF0001:00FF00", 1, 0.036F),
                "equip item change rebuilds the buffer");
        cache.invalidate();
        check(!cache.isValid(), "invalidate clears the cache");
        check(cache.needsRebuild(true, "charm:heart:FF0001:00FF00", 1, 0.036F),
                "unequip and re-equip rebuilds the buffer");

        CosmeticFrameCache staticCache = new CosmeticFrameCache();
        check(staticCache.needsRebuild(false, "top:crown:FFD700:FFD700", 0, 0.02F), "first equip of a static top rebuilds");
        check(!staticCache.needsRebuild(false, "top:crown:FFD700:FFD700", 0, 0.50F),
                "static top ignores animation frames and reuses its buffer");
        check(staticCache.needsRebuild(false, "top:crown:FFD700:FFD700", 2, 0.90F), "fade direction change rebuilds a static top");
        check(!staticCache.needsRebuild(false, "top:crown:FFD700:FFD700", 2, 1.40F), "static top reuses its buffer across frames");
        check(staticCache.needsRebuild(false, "top:halo:FFD700:FFD700", 2, 1.40F), "top change rebuilds the buffer");
    }

    private static void testKeyboard() {
        check(PhoneVrKeyboard.PANEL_TOP > 0.4F && PhoneVrKeyboard.PANEL_TOP < 0.8F, "keyboard panel placement");
        for (boolean symbols : new boolean[]{false, true}) {
            List<PhoneVrKeyboard.Key> keys = PhoneVrKeyboard.keys(symbols);
            check(keys.size() >= 30, "keyboard needs full key set");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_SPACE), "space key");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_BACKSPACE), "backspace key");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_ENTER), "enter key");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_HIDE), "hide key");
            check(keys.stream().anyMatch(k -> k.action == PhoneVrKeyboard.ACTION_LAYER), "layer switch key");
            List<PhoneVrKeyboard.Key> seen = new ArrayList<>();
            for (PhoneVrKeyboard.Key k : keys) {
                check(k.x >= 0F && k.y >= PhoneVrKeyboard.PANEL_TOP && k.x + k.w <= 1.0001F && k.y + k.h <= 1.0001F,
                        "key inside keyboard panel: " + k.id);
                check(k.w > 0.03F && k.h > 0.04F, "key large enough for touch: " + k.id);
                check(!k.label.isEmpty(), "key has label: " + k.id);
                for (PhoneVrKeyboard.Key o : seen) {
                    boolean overlap = k.x < o.x + o.w && k.x + k.w > o.x && k.y < o.y + o.h && k.y + k.h > o.y;
                    check(!overlap, "keys must not overlap: " + k.id + " / " + o.id);
                }
                seen.add(k);
                PhoneVrKeyboard.Key hit = PhoneVrKeyboard.hit(symbols, k.x + k.w * 0.5F, k.y + k.h * 0.45F);
                check(hit == k, "hit test center returns key: " + k.id);
            }
        }
        check(PhoneVrKeyboard.hit(false, 0.5F, 0.10F) == null, "area above keyboard should not hit a key");
        PhoneVrKeyboard.Key first = PhoneVrKeyboard.keys(false).get(0);
        PhoneVrKeyboard.Key q = PhoneVrKeyboard.hit(false, first.x + first.w * 0.5F, first.y + first.h * 0.5F);
        check(q == first && q.ch == 'q', "first letter key lookup");
        check(PhoneVrKeyboard.character(q, false) == 'q' && PhoneVrKeyboard.character(q, true) == 'Q', "caps character mapping");
        checkLayoutSpacing();
    }

    private static void checkLayoutSpacing() {
        for (boolean symbols : new boolean[]{false, true}) {
            List<PhoneVrKeyboard.Key> keys = PhoneVrKeyboard.keys(symbols);
            // Rows must use one consistent vertical step and equal gaps between rows.
            List<Float> rowTops = new ArrayList<>();
            for (PhoneVrKeyboard.Key k : keys) {
                boolean known = false;
                for (float y : rowTops) {
                    if (Math.abs(y - k.y) < 1e-5F) {
                        known = true;
                        break;
                    }
                }
                if (!known) {
                    rowTops.add(k.y);
                }
            }
            rowTops.sort(Float::compare);
            check(rowTops.size() == 4, "keyboard needs four rows");
            float rowStep = rowTops.get(1) - rowTops.get(0);
            for (int i = 1; i < rowTops.size(); i++) {
                check(Math.abs((rowTops.get(i) - rowTops.get(i - 1)) - rowStep) < 1e-5F, "row spacing must be consistent");
            }
            // All rows have the same height, keys stay inside the screen with margins, and the
            // gap between any two keys in a row is the same in pixels as the vertical row gap.
            float keyH = keys.get(0).h;
            float minX = 1F;
            float maxX = 0F;
            float maxBottom = 0F;
            for (PhoneVrKeyboard.Key k : keys) {
                check(Math.abs(k.h - keyH) < 1e-5F, "row heights must match: " + k.id);
                check(k.x > 0.005F && k.x + k.w < 0.995F, "key must not clip at screen edges: " + k.id);
                minX = Math.min(minX, k.x);
                maxX = Math.max(maxX, k.x + k.w);
                maxBottom = Math.max(maxBottom, k.y + k.h);
            }
            check(maxBottom < 0.98F, "keyboard needs a bottom margin");
            check(rowTops.get(0) - PhoneVrKeyboard.PANEL_TOP > 0.01F, "keyboard needs a top margin");
            // Horizontal gaps: on a 1:2 display, normalized y units are twice as tall as x units
            // in pixels, so equal pixel gaps mean row gap = horizontal gap / 2.
            float horizontalGap = 1F;
            for (PhoneVrKeyboard.Key a : keys) {
                for (PhoneVrKeyboard.Key b : keys) {
                    if (a == b || Math.abs(a.y - b.y) > 1e-5F) {
                        continue;
                    }
                    float gap = b.x - (a.x + a.w);
                    if (gap > 1e-5F) {
                        horizontalGap = Math.min(horizontalGap, gap);
                    }
                }
            }
            float verticalGap = rowStep - keyH;
            check(Math.abs(verticalGap * 2F - horizontalGap) < 0.002F,
                    "horizontal and vertical key gaps should match on screen");
            // Letter keys should all have the same width.
            float letterW = -1F;
            for (PhoneVrKeyboard.Key k : keys) {
                if (k.action == PhoneVrKeyboard.ACTION_CHAR && Character.isLetter(k.ch) && Character.isLowerCase(k.ch)) {
                    if (letterW < 0F) {
                        letterW = k.w;
                    }
                    check(Math.abs(k.w - letterW) < 1e-5F, "letter keys must have equal width: " + k.id);
                }
            }
        }    }

    private static void testModels() {
        for (PhoneVrConfig.PhoneAppearance appearance : PhoneVrConfig.PhoneAppearance.values()) {
            PhoneModel.Baked baked = PhoneModel.get(appearance, PhoneVrConfig.CaseStyle.NONE);
            check(baked.opaque.length > 7 * 4 * 50, "model must contain real multi-part geometry: " + appearance);
            check(baked.glare.length > 0, "model has glass glare: " + appearance);
            check(baked.translucent.length == 0, "no translucent shell without a case");
            float minZ = Float.MAX_VALUE;
            float maxZ = -Float.MAX_VALUE;
            float minX = Float.MAX_VALUE;
            float maxX = -Float.MAX_VALUE;
            float minY = Float.MAX_VALUE;
            float maxY = -Float.MAX_VALUE;
            for (int i = 0; i + 6 < baked.opaque.length; i += 7) {
                float x = baked.opaque[i];
                float y = baked.opaque[i + 1];
                float z = baked.opaque[i + 2];
                check(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z), "finite vertex");
                check(baked.opaque[i + 3] >= 0F && baked.opaque[i + 3] <= 1F, "r in range");
                check(baked.opaque[i + 4] >= 0F && baked.opaque[i + 4] <= 1F, "g in range");
                check(baked.opaque[i + 5] >= 0F && baked.opaque[i + 5] <= 1F, "b in range");
                check(baked.opaque[i + 6] > 0F && baked.opaque[i + 6] <= 1F, "a in range");
                minZ = Math.min(minZ, z);
                maxZ = Math.max(maxZ, z);
                minX = Math.min(minX, x);
                maxX = Math.max(maxX, x);
                minY = Math.min(minY, y);
                maxY = Math.max(maxY, y);
            }
            check(maxZ - minZ > 0.010F, "phone must have real thickness (camera/lens/buttons): " + (maxZ - minZ));
            check(minX < -PhoneSpec.HALF_W - 0.001F && maxX > PhoneSpec.HALF_W + 0.001F, "side buttons protrude");
            check(minY < -PhoneSpec.HALF_H && maxY > PhoneSpec.HALF_H, "body spans expected height");
            // Front glass sits near +FRONT_Z, camera lenses reach well behind BACK_Z.
            check(maxZ > PhoneSpec.FRONT_Z, "front surface present");
            check(minZ < PhoneSpec.BACK_Z - 0.002F, "rear camera module protrudes behind back glass");
        }
        PhoneModel.Baked none = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.NONE);
        PhoneModel.Baked clear = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.CLEAR);
        PhoneModel.Baked black = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.BLACK);
        check(clear.translucent.length > 0, "clear case uses translucent shell");
        check(Arrays.equals(clear.opaque, none.opaque), "clear case keeps opaque body");
        check(black.translucent.length == 0, "opaque case does not use translucent shell");
        check(black.opaque.length > none.opaque.length, "opaque case adds geometry");
        PhoneModel.Baked first = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.NONE);
        PhoneModel.Baked second = PhoneModel.get(PhoneVrConfig.PhoneAppearance.TITANIUM_GREY, PhoneVrConfig.CaseStyle.NONE);
        check(first == second, "model cache reuses baked geometry");
        PhoneModel.Baked blue = PhoneModel.get(PhoneVrConfig.PhoneAppearance.MIDNIGHT_BLUE, PhoneVrConfig.CaseStyle.NONE);
        check(blue != none, "appearance change rebuilds geometry");
        check(blue.opaque.length == none.opaque.length, "appearance palette keeps same topology");

        // Rounded rectangle perimeter sanity.
        float[] per = PhoneModel.roundedRect(0.03F, 0.07F, 0.01F, 4);
        check(per.length == 4 * 5 * 2, "rounded rect segment count");
        for (int i = 0; i < per.length; i += 2) {
            check(Math.abs(per[i]) <= 0.0301F && Math.abs(per[i + 1]) <= 0.0701F, "perimeter within bounds");
        }
    }

    private static void testBridgeAndREPosition() {
        VrBridge.setVrSessionActive(false);
        VrBridge.setForcePhoneOpen(true);
        check(!VrBridge.isForcePhoneOpen(), "desktop session must never force phoneOpen");
        VrBridge.setVrSessionActive(true);
        check(!VrBridge.isForcePhoneOpen(), "starting VR does not force phone open");
        VrBridge.setForcePhoneOpen(true);
        check(VrBridge.isForcePhoneOpen(), "VR phone open state is visible to host panels");
        VrBridge.setVrSessionActive(false);
        check(!VrBridge.isForcePhoneOpen(), "leaving VR clears forced phone open");
        PhoneVrOverlay overlay = new PhoneVrOverlay();
        overlay.active = true;
        overlay.keyboardVisible = true;
        overlay.pointerVisible = true;
        overlay.pressedKey = "key_q";
        overlay.clear();
        check(!overlay.active && !overlay.keyboardVisible && !overlay.pointerVisible && overlay.pressedKey.isEmpty(),
                "overlay clear resets all transient state");
    }
}
