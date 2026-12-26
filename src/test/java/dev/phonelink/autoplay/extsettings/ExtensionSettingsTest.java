package dev.phonelink.autoplay.extsettings;

import dev.phonelink.autoplay.AutoPlay;
import dev.phonelink.autoplay.AutoPlayConfig;
import dev.phonelink.autoplay.ScorePrivacyConfig;
import dev.phonelink.autoplay.nav.NavigatorConfig;
import dev.phonelink.autoplay.vr.PhoneVrConfig;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Arrays;
import java.util.Properties;
import java.util.Set;

/** Regression tests for Extension Settings config integration, bounds and page state. */
public final class ExtensionSettingsTest {
    private static int checks;

    private ExtensionSettingsTest() {
    }

    public static void main(String[] args) throws Exception {
        testPrivacyConfig();
        testScoreGate();
        testNavSettingsRoundTrip();
        testVrEnabledConfig();
        testSliderBounds();
        testPageState();
        System.out.println("ALL EXTENSION SETTINGS TESTS PASSED (" + checks + " checks)");
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            throw new AssertionError("FAILED: " + message);
        }
    }

    private static void testPrivacyConfig() throws Exception {
        ScorePrivacyConfig.resetDefaults();
        check(!ScorePrivacyConfig.blockScores, "score privacy defaults off");
        check(dev.phonelink.autoplay.AutoPlay.scoresAllowed(), "scores allowed by default");

        Properties p = new Properties();
        p.setProperty("blockScores", "true");
        ScorePrivacyConfig.apply(p);
        check(ScorePrivacyConfig.blockScores, "blockScores=true honored");
        p.setProperty("blockScores", "on");
        ScorePrivacyConfig.apply(p);
        check(ScorePrivacyConfig.blockScores, "blockScores=on honored");
        p.setProperty("blockScores", "not-a-bool");
        ScorePrivacyConfig.apply(p);
        check(!ScorePrivacyConfig.blockScores, "invalid bool falls back to off");
        p.setProperty("blockScores", "TRUE");
        ScorePrivacyConfig.apply(p);
        check(ScorePrivacyConfig.blockScores, "case-insensitive bool");

        ScorePrivacyConfig.blockScores = true;
        Properties out = ScorePrivacyConfig.toProperties();
        ScorePrivacyConfig.resetDefaults();
        ScorePrivacyConfig.apply(out);
        check(ScorePrivacyConfig.blockScores, "privacy roundtrip");

        Path dir = Files.createTempDirectory("phonelink-privacy-test-");
        Path file = dir.resolve("config").resolve("phonelink-extension").resolve("score-privacy.properties");
        ScorePrivacyConfig.blockScores = true;
        check(ScorePrivacyConfig.saveTo(file), "privacy save works");
        check(Files.isRegularFile(file), "privacy file exists");
        ScorePrivacyConfig.blockScores = false;
        ScorePrivacyConfig.loadFrom(file);
        check(ScorePrivacyConfig.blockScores, "privacy file loads");
        try {
            Set<java.nio.file.attribute.PosixFilePermission> perms = Files.getPosixFilePermissions(file);
            check(perms.equals(Set.of(java.nio.file.attribute.PosixFilePermission.OWNER_READ,
                    java.nio.file.attribute.PosixFilePermission.OWNER_WRITE)), "privacy file owner-only");
        } catch (UnsupportedOperationException ignored) {
        }
        // Invalid or unsafe files are ignored safely.
        ScorePrivacyConfig.blockScores = true;
        ScorePrivacyConfig.loadFrom(dir.resolve("missing.properties"));
        check(ScorePrivacyConfig.blockScores, "missing file keeps current value");
        Path bad = dir.resolve("bad.properties");
        try (OutputStream o = Files.newOutputStream(bad)) {
            o.write("blockScores=maybe\n".getBytes());
        }
        ScorePrivacyConfig.loadFrom(bad);
        check(!ScorePrivacyConfig.blockScores, "invalid file value falls back to off");
        ScorePrivacyConfig.resetDefaults();
    }

    private static void testScoreGate() {
        AutoPlayConfig.apply(new Properties());
        ScorePrivacyConfig.resetDefaults();
        check(AutoPlay.scoresAllowed(), "default scores allowed");
        ScorePrivacyConfig.blockScores = true;
        check(!AutoPlay.scoresAllowed(), "Score Privacy blocks scores while Auto Play is off");
        Properties on = new Properties();
        on.setProperty("enabled", "true");
        AutoPlayConfig.apply(on);
        check(!AutoPlay.scoresAllowed(), "Auto Play blocks scores");
        ScorePrivacyConfig.resetDefaults();
        AutoPlayConfig.apply(new Properties());
        check(AutoPlay.scoresAllowed(), "scores allowed again after reset");
    }

    private static void testNavSettingsRoundTrip() throws Exception {
        NavigatorConfig.apply(new Properties());
        check(NavigatorConfig.arrivalRadius == 4, "nav radius default");
        check(NavigatorConfig.soundOn && NavigatorConfig.miniCompass && !NavigatorConfig.autoStop, "nav defaults");
        Path dir = Files.createTempDirectory("phonelink-ext-nav-");
        Path file = dir.resolve("settings.properties");
        NavigatorConfig.arrivalRadius = 13;
        NavigatorConfig.soundOn = false;
        NavigatorConfig.autoStop = true;
        NavigatorConfig.miniCompass = false;
        check(NavigatorConfig.save(file), "nav settings save");
        NavigatorConfig.apply(new Properties());
        NavigatorConfig.load(file);
        check(NavigatorConfig.arrivalRadius == 13, "nav radius persisted");
        check(!NavigatorConfig.soundOn, "nav sound persisted");
        check(NavigatorConfig.autoStop, "nav autoStop persisted");
        check(!NavigatorConfig.miniCompass, "nav miniCompass persisted");
        NavigatorConfig.apply(new Properties());
        Properties bad = new Properties();
        bad.setProperty("arrivalRadius", "9999");
        bad.setProperty("sound", "what");
        NavigatorConfig.apply(bad);
        check(NavigatorConfig.arrivalRadius == NavigatorConfig.MAX_RADIUS, "nav radius clamped");
        check(NavigatorConfig.soundOn, "bad nav bool falls back to default");
        NavigatorConfig.apply(new Properties());
    }

    private static void testVrEnabledConfig() throws Exception {
        PhoneVrConfig.resetDefaults();
        check(PhoneVrConfig.enabled, "VR phone enabled default");
        PhoneVrConfig.resetDefaults();
        PhoneVrConfig.apply(new Properties());
        check(PhoneVrConfig.enabled, "missing key keeps VR phone enabled");
        Properties off = PhoneVrConfig.toProperties();
        off.setProperty("phone.enabled", "false");
        PhoneVrConfig.apply(off);
        check(!PhoneVrConfig.enabled, "phone.enabled=false honored");
        Properties round = PhoneVrConfig.toProperties();
        PhoneVrConfig.apply(new Properties());
        check(PhoneVrConfig.enabled, "apply resets to default");
        PhoneVrConfig.apply(round);
        check(!PhoneVrConfig.enabled, "VR enabled roundtrip");
        Path dir = Files.createTempDirectory("phonelink-ext-vr-");
        Path file = dir.resolve("vr.properties");
        PhoneVrConfig.saveTo(file);
        Properties loaded = new Properties();
        try (java.io.InputStream in = Files.newInputStream(file)) {
            loaded.load(in);
        }
        PhoneVrConfig.apply(loaded);
        check(!PhoneVrConfig.enabled, "VR enabled saved to file");
        PhoneVrConfig.resetDefaults();
    }

    private static void testSliderBounds() {
        AutoPlayConfig.apply(new Properties());
        PhoneVrConfig.resetDefaults();
        NavigatorConfig.apply(new Properties());

        ExtensionSettingsUi.setSliderValue(ExtensionSettingsUi.SL_CHESS_THINK, 99999);
        check(AutoPlayConfig.chessThinkMs == 5000, "chess think upper clamp");
        ExtensionSettingsUi.setSliderValue(ExtensionSettingsUi.SL_CHESS_THINK, -50);
        check(AutoPlayConfig.chessThinkMs == 100, "chess think lower clamp");
        ExtensionSettingsUi.setSliderValue(ExtensionSettingsUi.SL_CHESS_DEPTH, 999);
        check(AutoPlayConfig.chessDepth == 30, "chess depth clamp");
        ExtensionSettingsUi.setSliderValue(ExtensionSettingsUi.SL_KEYBEAT_RATE, 500);
        check(AutoPlayConfig.rhythmRate == AutoPlay.MAX_RHYTHM_RATE, "rhythm clamp");
        ExtensionSettingsUi.setSliderValue(ExtensionSettingsUi.SL_ADDALL, 0);
        check(AutoPlayConfig.addAllLimit == 1, "add-all clamp");

        ExtensionSettingsUi.setSliderValue(504, 99.0);
        check(PhoneVrConfig.scale == 3.0F, "scale max clamp");
        ExtensionSettingsUi.setSliderValue(504, 0.0);
        check(PhoneVrConfig.scale == 0.5F, "scale min clamp");
        ExtensionSettingsUi.setSliderValue(505, 1.0);
        check(PhoneVrConfig.gripOffsetX == 0.10F, "offset max clamp");
        ExtensionSettingsUi.setSliderValue(506, -1.0);
        check(PhoneVrConfig.gripOffsetY == -0.10F, "offset min clamp");
        ExtensionSettingsUi.setSliderValue(508, 999.0);
        check(PhoneVrConfig.gripRotX == 90.0F, "rotation max clamp");
        ExtensionSettingsUi.setSliderValue(511, 0.0);
        check(PhoneVrConfig.sensitivity == 0.4F, "sensitivity clamp");
        ExtensionSettingsUi.setSliderValue(512, 999.0);
        check(PhoneVrConfig.autoDimSeconds == 120, "auto-dim clamp");
        ExtensionSettingsUi.setSliderValue(513, 0.0);
        check(PhoneVrConfig.brightness == 0.25F, "brightness clamp");
        ExtensionSettingsUi.setSliderValue(513, 2.0);
        check(PhoneVrConfig.brightness == 1.0F, "brightness max clamp");

        ExtensionSettingsUi.setSliderValue(ExtensionSettingsUi.SL_NAV_RADIUS, 999.0);
        check(NavigatorConfig.arrivalRadius == NavigatorConfig.MAX_RADIUS, "nav radius extended clamp");
        ExtensionSettingsUi.setSliderValue(ExtensionSettingsUi.SL_NAV_RADIUS, 0.0);
        check(NavigatorConfig.arrivalRadius == NavigatorConfig.MIN_RADIUS, "nav radius min clamp");

        // Reset statistics helper path uses the same config fields.
        AutoPlayConfig.puzzlesStarted = 5;
        AutoPlayConfig.puzzlesSolved = 3;
        AutoPlayConfig.puzzlesFailed = 2;
        AutoPlayConfig.totalSolveMs = 900;
        Arrays.fill(AutoPlayConfig.bestMs, 100L);
        AutoPlayConfig.apply(new Properties());
        check(AutoPlayConfig.puzzlesStarted == 0 && AutoPlayConfig.bestMs[0] == -1L, "apply resets stats");
    }

    private static void testPageState() {
        ExtensionSettingsUi.close();
        check(!ExtensionSettingsUi.isOpen(), "closed by default");
        ExtensionSettingsUi.open();
        check(ExtensionSettingsUi.isOpen(), "open works");
        check(ExtensionSettingsUi.currentPage() == ExtensionSettingsUi.PAGE_ROOT, "starts at root");
        for (int p = 1; p < ExtensionSettingsUi.PAGE_COUNT; p++) {
            ExtensionSettingsUi.openPage(p);
            check(ExtensionSettingsUi.currentPage() == p, "opens page " + p);
            ExtensionSettingsUi.back();
            check(ExtensionSettingsUi.isOpen(), "back from page keeps settings open");
            check(ExtensionSettingsUi.currentPage() == ExtensionSettingsUi.PAGE_ROOT, "back returns to root");
        }
        ExtensionSettingsUi.openPage(99);
        check(ExtensionSettingsUi.currentPage() == ExtensionSettingsUi.PAGE_ROOT, "invalid page ignored");
        ExtensionSettingsUi.back();
        check(!ExtensionSettingsUi.isOpen(), "back at root closes page");
        ExtensionSettingsUi.close();
    }
}
