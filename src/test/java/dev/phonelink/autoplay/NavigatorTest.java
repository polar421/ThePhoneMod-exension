package dev.phonelink.autoplay;

import dev.phonelink.autoplay.nav.NavigatorConfig;
import dev.phonelink.autoplay.nav.NavigatorIcons;
import dev.phonelink.autoplay.nav.NavigatorMath;
import dev.phonelink.autoplay.nav.NavigatorStore;
import dev.phonelink.autoplay.nav.NavigatorWaypoint;
import dev.phonelink.autoplay.nav.NavigatorWaypoints;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

/** Pure-Java checks for the Navigator math, storage, sorting, backups and settings. */
public final class NavigatorTest {
    private static int checks;

    private NavigatorTest() {
    }

    public static void main(String[] args) throws Exception {
        testIcons();
        testHeadingAndBearings();
        testDistancesAndFormatting();
        testDimensionHelpers();
        testConversion();
        testNamesAndDefaults();
        testEncodeDecode();
        testCorruptHandling();
        testWorldKeys();
        testWorldFiles();
        testBackups();
        testSortingAndSearch();
        testConfig();
        testArrival();
        System.out.println("ALL NAVIGATOR TESTS PASSED (" + checks + " checks)");
    }

    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) {
            throw new AssertionError("FAILED: " + message);
        }
    }

    private static void near(double a, double b, double eps, String message) {
        check(Math.abs(a - b) <= eps, message + " (got " + a + " expected " + b + ")");
    }

    private static void testIcons() {
        check(NavigatorIcons.IDS.length == NavigatorIcons.LABELS.length, "icon labels match ids");
        check(NavigatorIcons.COLORS.length == NavigatorIcons.COLOR_NAMES.length, "color names match colors");
        check(NavigatorIcons.GLYPHS.length == NavigatorIcons.IDS.length, "glyph count matches ids");
        check(NavigatorIcons.COMPASS_APP.length == 16, "compass app icon has 16 rows");
        for (String row : NavigatorIcons.COMPASS_APP) {
            check(row.length() == 16, "compass icon row width");
        }
        for (int i = 0; i < NavigatorIcons.GLYPHS.length; i++) {
            String[] rows = NavigatorIcons.GLYPHS[i];
            check(rows.length == 16, "glyph row count: " + NavigatorIcons.IDS[i]);
            for (String row : rows) {
                check(row.length() == 16, "glyph row width: " + NavigatorIcons.IDS[i]);
            }
        }
        check(NavigatorIcons.valid("home"), "home icon exists");
        check(NavigatorIcons.valid("death"), "death icon exists");
        check(!NavigatorIcons.valid("not_real"), "unknown icon rejected");
        check("home".equals(NavigatorIcons.id(0)), "icon id lookup");
        check(NavigatorIcons.id(-5).equals("custom"), "invalid icon index falls back");
        check(NavigatorIcons.label("village").equals("Village"), "icon label lookup");
        check(NavigatorIcons.glyph("nope") == NavigatorIcons.GLYPHS[NavigatorIcons.DEFAULT_ICON],
                "unknown icon uses default glyph");
        check(NavigatorIcons.colorOrDefault(0) == NavigatorIcons.DEFAULT_COLOR, "zero color defaults");
        check(NavigatorIcons.colorOrDefault(0xFF123456) == 0x123456, "color alpha stripped");
    }

    private static void testHeadingAndBearings() {
        near(NavigatorMath.normalizeDegrees(-90), 270, 0.001, "normalize negative");
        near(NavigatorMath.normalizeDegrees(720), 0, 0.001, "normalize full turns");
        near(NavigatorMath.normalizeDegrees(450), 90, 0.001, "normalize large");
        near(NavigatorMath.headingFromYaw(0), 180, 0.001, "yaw 0 is south");
        near(NavigatorMath.headingFromYaw(-90), 90, 0.001, "yaw -90 is east");
        near(NavigatorMath.headingFromYaw(90), 270, 0.001, "yaw 90 is west");
        near(NavigatorMath.headingFromYaw(180), 0, 0.001, "yaw 180 is north");
        near(NavigatorMath.headingFromYaw(-180), 0, 0.001, "yaw -180 is north");
        near(NavigatorMath.headingFromYaw(45), 225, 0.001, "yaw 45 is southwest");
        check(NavigatorMath.directionName(0).equals("North"), "dir 0");
        check(NavigatorMath.directionName(45).equals("Northeast"), "dir 45");
        check(NavigatorMath.directionName(90).equals("East"), "dir 90");
        check(NavigatorMath.directionName(135).equals("Southeast"), "dir 135");
        check(NavigatorMath.directionName(180).equals("South"), "dir 180");
        check(NavigatorMath.directionName(225).equals("Southwest"), "dir 225");
        check(NavigatorMath.directionName(270).equals("West"), "dir 270");
        check(NavigatorMath.directionName(315).equals("Northwest"), "dir 315");
        check(NavigatorMath.directionName(337.5F).equals("North"), "north boundary");
        check(NavigatorMath.directionName(22.4F).equals("North"), "north upper boundary");
        check(NavigatorMath.directionName(22.5F).equals("Northeast"), "northeast boundary");
        check(NavigatorMath.directionShort(270).equals("W"), "short west");
        check(NavigatorMath.directionShort(315).equals("NW"), "short northwest");

        near(NavigatorMath.bearingDegrees(0, 0, 0, -10), 0, 0.001, "bearing north");
        near(NavigatorMath.bearingDegrees(0, 0, 10, 0), 90, 0.001, "bearing east");
        near(NavigatorMath.bearingDegrees(0, 0, 0, 10), 180, 0.001, "bearing south");
        near(NavigatorMath.bearingDegrees(0, 0, -10, 0), 270, 0.001, "bearing west");
        near(NavigatorMath.bearingDegrees(0, 0, 10, -10), 45, 0.001, "bearing northeast");
        near(NavigatorMath.bearingDegrees(100, -50, 100, -50), 0, 0.001, "bearing at same point");
        near(NavigatorMath.relativeBearing(10, 350), 20, 0.001, "relative wraps forward");
        near(NavigatorMath.relativeBearing(350, 10), 340, 0.001, "relative wraps left");
        near(NavigatorMath.relativeBearing(90, 180), 270, 0.001, "relative target left");
        near(NavigatorMath.relativeBearing(180, 180), 0, 0.001, "relative target ahead");
    }

    private static void testDistancesAndFormatting() {
        near(NavigatorMath.horizontalDistance(0, 0, 3, 4), 5, 0.0001, "horizontal 3-4-5");
        near(NavigatorMath.distance3d(0, 0, 0, 2, 3, 6), 7, 0.0001, "3D distance");
        near(NavigatorMath.horizontalDistance(10, 10, 10, 10), 0, 0.0001, "zero horizontal");
        check(NavigatorMath.formatBlocks(3.2).equals("3 blocks"), "blocks rounded");
        check(NavigatorMath.formatBlocks(0).equals("0 blocks"), "zero blocks");
        check(NavigatorMath.formatBlocks(1500).equals("1.5k blocks"), "blocks thousands");
        check(NavigatorMath.formatVertical(0).equals("Level"), "vertical zero");
        check(NavigatorMath.formatVertical(0.2).equals("Level"), "vertical small");
        check(NavigatorMath.formatVertical(12.4).equals("12 blocks up"), "vertical up");
        check(NavigatorMath.formatVertical(-7.8).equals("8 blocks down"), "vertical down");
        check(NavigatorMath.formatEstimate(100.0).equals("100"), "estimate integer");
        check(NavigatorMath.formatEstimate(100.625).equals("100.6"), "estimate decimal");
        check(NavigatorMath.formatWhole(3.9).equals("4"), "whole round");
    }

    private static void testDimensionHelpers() {
        check(NavigatorMath.isOverworld("minecraft:overworld"), "overworld check");
        check(NavigatorMath.isNether("minecraft:the_nether"), "nether check");
        check(NavigatorMath.isEnd("minecraft:the_end"), "end check");
        check(NavigatorMath.isNetherPair("minecraft:overworld", "minecraft:the_nether"), "nether pair");
        check(NavigatorMath.isNetherPair("minecraft:the_nether", "minecraft:overworld"), "reverse nether pair");
        check(!NavigatorMath.isNetherPair("minecraft:overworld", "minecraft:the_end"), "end not nether pair");
        check(!NavigatorMath.isNetherPair("minecraft:the_end", "minecraft:the_end"), "same dim not pair");
        check(NavigatorMath.dimensionDisplayName("minecraft:overworld").equals("Overworld"), "display overworld");
        check(NavigatorMath.dimensionDisplayName("minecraft:the_nether").equals("Nether"), "display nether");
        check(NavigatorMath.dimensionDisplayName("minecraft:the_end").equals("End"), "display end");
        check(NavigatorMath.dimensionDisplayName("mymod:sky_island").equals("Mymod: Sky Island"), "display custom");
        check(NavigatorMath.dimensionDisplayName("custom:deep/dark").equals("Custom: Deep Dark"), "display custom path");
        check(NavigatorMath.dimensionDisplayName("").equals("Unknown"), "display unknown");
    }

    private static void testConversion() {
        near(NavigatorMath.overworldToNether(800), 100, 0.0001, "800 overworld to nether");
        near(NavigatorMath.overworldToNether(-800), -100, 0.0001, "negative overworld to nether");
        near(NavigatorMath.overworldToNether(100), 12.5, 0.0001, "fraction conversion");
        near(NavigatorMath.netherToOverworld(100), 800, 0.0001, "100 nether to overworld");
        near(NavigatorMath.netherToOverworld(-40), -320, 0.0001, "negative nether to overworld");
        near(NavigatorMath.netherToOverworld(0), 0, 0.0001, "zero conversion");
    }

    private static void testNamesAndDefaults() {
        check(NavigatorWaypoint.cleanName("  Home  ").equals("Home"), "name trimmed");
        check(NavigatorWaypoint.cleanName("\u00a7cRed\u0000Name").equals("RedName"), "name formatting stripped");
        String longName = "1234567890123456789012345678901234567890";
        check(NavigatorWaypoint.cleanName(longName).length() == NavigatorWaypoint.MAX_NAME_LENGTH,
                "name limited to 32");
        check(NavigatorWaypoint.defaultIcon("bogus").equals("custom"), "default icon");
        check(NavigatorWaypoint.defaultColor(0) == NavigatorIcons.DEFAULT_COLOR, "default color");
        NavigatorWaypoint w = new NavigatorWaypoint("id-1", "Home", "home", 0xFF112233,
                10, 64, -20, "minecraft:overworld", true, false);
        check(w.color == 0x112233, "waypoint stores RGB color");
        check(w.copy().name.equals(w.name) && w.copy().x == w.x && w.copy().dimension.equals(w.dimension),
                "waypoint copy");
        check(w.coordinateInRange(), "normal coordinate in range");
        NavigatorWaypoint bad = new NavigatorWaypoint("id-2", "Far", "home", 0x123456,
                30_000_001, 64, 0, "minecraft:overworld", false, false);
        check(!bad.coordinateInRange(), "out of range coordinate detected");
    }

    private static List<NavigatorWaypoint> sample() {
        List<NavigatorWaypoint> list = new ArrayList<>();
        list.add(new NavigatorWaypoint("a-1", "Home | Base", "home", 0xEF4444, 10, 64, -20,
                "minecraft:overworld", true, false));
        list.add(new NavigatorWaypoint("a-2", "Caf\u00e9", "village", 0x22C55E, -100, 70, 200,
                "minecraft:the_nether", false, false));
        list.add(new NavigatorWaypoint("a-3", "Last Death", "death", 0xEF4444, 5, 12, 7,
                "minecraft:the_end", false, true));
        return list;
    }

    private static void testEncodeDecode() {
        List<NavigatorWaypoint> list = sample();
        String encoded = NavigatorStore.encode(list);
        check(encoded.startsWith(NavigatorStore.HEADER + "\n"), "encoded header");
        NavigatorStore.Decoded decoded = NavigatorStore.decode(encoded);
        check(!decoded.corrupt, "roundtrip not corrupt");
        check(decoded.badLines == 0, "roundtrip no bad lines");
        check(decoded.waypoints.size() == 3, "roundtrip count");
        for (int i = 0; i < 3; i++) {
            NavigatorWaypoint a = list.get(i);
            NavigatorWaypoint b = decoded.waypoints.get(i);
            check(a.id.equals(b.id) && a.name.equals(b.name) && a.icon.equals(b.icon), "roundtrip basic " + i);
            check(a.color == b.color && a.x == b.x && a.y == b.y && a.z == b.z, "roundtrip coords " + i);
            check(a.dimension.equals(b.dimension) && a.favorite == b.favorite && a.death == b.death,
                    "roundtrip flags " + i);
        }
        check(encoded.contains("Home | Base") == false, "name is encoded safely");
        NavigatorStore.Decoded empty = NavigatorStore.decode(NavigatorStore.HEADER + "\n");
        check(!empty.corrupt && empty.waypoints.isEmpty(), "header-only file is valid and empty");
    }

    private static void testCorruptHandling() {
        check(NavigatorStore.decode(null).corrupt, "null is corrupt");
        check(NavigatorStore.decode("not a navigator file").corrupt, "bad header is corrupt");
        check(NavigatorStore.decode("").corrupt, "empty is corrupt");
        NavigatorStore.Decoded garbage = NavigatorStore.decode(NavigatorStore.HEADER + "\nthis is broken\n");
        check(garbage.corrupt && garbage.waypoints.isEmpty() && garbage.badLines == 1, "garbage line corrupts");
        String good = NavigatorStore.encode(sample());
        String mixed = good + "W|too|few\nW|bad id|x|home|zzzzzz|1|2|3|minecraft:overworld|0|0\n";
        NavigatorStore.Decoded mixedDecoded = NavigatorStore.decode(mixed);
        check(!mixedDecoded.corrupt, "mixed file keeps valid entries");
        check(mixedDecoded.waypoints.size() == 3, "mixed valid count");
        check(mixedDecoded.badLines == 2, "mixed bad count");
        String badFields = NavigatorStore.HEADER + "\n"
                + "W|ok1|SG9tZQ|home|123456|1|2|3|minecraft:overworld|0|0\n"
                + "W|ok2|SG9tZQ|bogusicon|123456|1|2|3|minecraft:overworld|0|0\n"
                + "W|ok3|SG9tZQ|home|zzzzzz|1|2|3|minecraft:overworld|0|0\n"
                + "W|ok4|SG9tZQ|home|123456|99999999|2|3|minecraft:overworld|0|0\n"
                + "W|ok5|SG9tZQ|home|123456|1|2|3|bad dim|0|0\n"
                + "W|ok6|!!!notbase64|home|123456|1|2|3|minecraft:overworld|0|0\n"
                + "W|ok7|SG9tZQ|home|123456|1|2|3|minecraft:overworld|2|0\n"
                + "W|ok1|SG9tZQ|base|123456|4|5|6|minecraft:the_end|1|0\n";
        NavigatorStore.Decoded parsed = NavigatorStore.decode(badFields);
        check(parsed.waypoints.size() == 1 && parsed.waypoints.get(0).id.equals("ok1"), "only valid line kept");
        check(parsed.badLines == 7, "invalid field lines counted");
        String twoDeaths = NavigatorStore.HEADER + "\n"
                + "W|d1|TGFzdCBEZWF0aA|death|ef4444|1|2|3|minecraft:overworld|0|1\n"
                + "W|d2|TGFzdCBEZWF0aA|death|ef4444|4|5|6|minecraft:overworld|0|1\n";
        NavigatorStore.Decoded deaths = NavigatorStore.decode(twoDeaths);
        check(deaths.waypoints.size() == 1 && deaths.badLines == 1, "only one death waypoint allowed");
    }

    private static void testWorldKeys() {
        String sp1 = NavigatorStore.worldKey(true, "singleplayer|My World|MyWorldFolder");
        String sp2 = NavigatorStore.worldKey(true, "singleplayer|Other World|OtherFolder");
        String mp1 = NavigatorStore.worldKey(false, "server|play.example.org:25565");
        String mp2 = NavigatorStore.worldKey(false, "server|another.example.org:25565");
        check(sp1.startsWith("sp-") && sp1.length() == 19, "singleplayer key format");
        check(mp1.startsWith("mp-") && mp1.length() == 19, "server key format");
        check(!sp1.equals(sp2), "different worlds have different keys");
        check(!mp1.equals(mp2), "different servers have different keys");
        check(!mp1.contains("example") && !mp1.contains("25565") && !mp1.contains("play"),
                "server key hides address");
        check(NavigatorStore.worldKey(false, "server|play.example.org:25565").equals(mp1), "world key stable");
        check(NavigatorStore.safeWorldKey("../secret").equals("secret"), "world key filename sanitized");
        check(NavigatorStore.safeWorldKey("").equals("unknown"), "empty world key sanitized");
        check(NavigatorStore.safeStamp("20261226-120000"), "valid stamp");
        check(!NavigatorStore.safeStamp("../bad"), "bad stamp rejected");
        check(!NavigatorStore.safeStamp(""), "empty stamp rejected");
    }

    private static void testWorldFiles() throws Exception {
        Path dir = Files.createTempDirectory("phonelink-nav-test-");
        try {
            Path file1 = dir.resolve("world-" + NavigatorStore.worldKey(true, "world1") + ".txt");
            Path file2 = dir.resolve("world-" + NavigatorStore.worldKey(true, "world2") + ".txt");
            List<NavigatorWaypoint> list = sample();
            check(NavigatorStore.save(file1, list), "save world file");
            check(Files.isRegularFile(file1), "world file exists");
            check(NavigatorStore.save(file2, List.of(list.get(0))), "save second world file");
            List<NavigatorWaypoint> loaded1 = NavigatorStore.load(file1);
            List<NavigatorWaypoint> loaded2 = NavigatorStore.load(file2);
            check(loaded1.size() == 3, "world 1 keeps its waypoints");
            check(loaded2.size() == 1 && loaded2.get(0).name.equals("Home | Base"), "world 2 separate");
            check(NavigatorStore.load(dir.resolve("missing.txt")).isEmpty(), "missing file is empty");
            // Corrupt file is quarantined, never crashes, and never drops into another world.
            Files.writeString(file1, "garbage data", StandardCharsets.UTF_8);
            List<NavigatorWaypoint> corruptLoaded = NavigatorStore.load(file1);
            check(corruptLoaded.isEmpty(), "corrupt file loads empty");
            check(Files.exists(file1.resolveSibling(file1.getFileName() + ".corrupt")), "corrupt file quarantined");
            check(NavigatorStore.load(file2).size() == 1, "other world unaffected by corruption");
            check(NavigatorStore.save(file1, list), "save after corruption works");
            check(NavigatorStore.load(file1).size() == 3, "recovered file loads");
            try (var stream = Files.list(dir)) {
                check(stream.noneMatch(p -> p.getFileName().toString().endsWith(".tmp")), "no temp files left");
            }
            // Oversized file is refused safely.
            StringBuilder big = new StringBuilder(NavigatorStore.HEADER).append('\n');
            while (big.length() < NavigatorStore.MAX_FILE_BYTES + 64) {
                big.append("W|x|SG9tZQ|home|123456|1|2|3|minecraft:overworld|0|0\n");
            }
            Path huge = dir.resolve("huge.txt");
            Files.writeString(huge, big.toString(), StandardCharsets.UTF_8);
            check(NavigatorStore.load(huge).isEmpty(), "oversized file rejected");
            check(!NavigatorStore.save(null, list), "null path rejected");
        } finally {
            deleteTree(dir);
        }
    }

    private static void testBackups() throws Exception {
        Path dir = Files.createTempDirectory("phonelink-nav-backup-");
        try {
            Path backups = dir.resolve("backups");
            String key = NavigatorStore.worldKey(true, "backup world");
            List<NavigatorWaypoint> list = sample();
            String name = NavigatorStore.exportBackup(backups, key, "20261226-120000", list);
            check(name != null && name.startsWith("nav-backup-" + key + "-") && name.endsWith(".txt"),
                    "backup file name");
            check(name.contains("singleplayer") == false, "backup name hides world details");
            List<String> listed = NavigatorStore.listBackups(backups);
            check(listed.size() == 1 && listed.get(0).equals(name), "backup listed");
            List<NavigatorWaypoint> loaded = NavigatorStore.loadBackup(backups, name);
            check(loaded != null && loaded.size() == 3, "backup loads");
            check(loaded.get(0).name.equals("Home | Base") && loaded.get(1).dimension.equals("minecraft:the_nether"),
                    "backup preserves names and dimensions");
            check(NavigatorStore.exportBackup(backups, key, "../bad", list) == null, "bad stamp rejected in export");
            check(NavigatorStore.loadBackup(backups, "../" + name) == null, "path traversal rejected");
            check(NavigatorStore.loadBackup(backups, "other.txt") == null, "foreign file rejected");
            check(NavigatorStore.loadBackup(backups, "missing.txt") == null, "missing backup rejected");
            Path corrupt = backups.resolve("nav-backup-sp-deadbeef-20261226-120001.txt");
            Files.writeString(corrupt, "broken", StandardCharsets.UTF_8);
            check(NavigatorStore.loadBackup(backups, corrupt.getFileName().toString()) == null,
                    "corrupt backup rejected");
            check(NavigatorStore.listBackups(backups).contains(corrupt.getFileName().toString()),
                    "corrupt backup still listed for user visibility");
            check(NavigatorStore.exportBackup(backups, key, "20261226-120002", List.of()) != null,
                    "empty backup allowed");
            check(NavigatorStore.listBackups(null).isEmpty(), "null backup dir empty");
            check(NavigatorStore.loadBackup(null, name) == null, "null backup dir load rejected");
        } finally {
            deleteTree(dir);
        }
    }

    private static void testSortingAndSearch() {
        List<NavigatorWaypoint> list = new ArrayList<>();
        NavigatorWaypoint home = new NavigatorWaypoint("1", "Home", "home", 0xEF4444, 0, 64, 0,
                "minecraft:overworld", true, false);
        NavigatorWaypoint base = new NavigatorWaypoint("2", "Base", "base", 0x22C55E, 100, 64, 0,
                "minecraft:overworld", false, false);
        NavigatorWaypoint portal = new NavigatorWaypoint("3", "Nether Portal", "nether_portal", 0x8B5CF6, 10, 64, 0,
                "minecraft:the_nether", true, false);
        list.add(home);
        list.add(base);
        list.add(portal);
        List<NavigatorWaypoint> byName = NavigatorWaypoints.view(list, false, "", false, 0, 0, "minecraft:overworld");
        check(byName.get(0).name.equals("Base") && byName.get(1).name.equals("Home")
                && byName.get(2).name.equals("Nether Portal"), "sort by name");
        List<NavigatorWaypoint> byDist = NavigatorWaypoints.view(list, false, "", true, 0, 0, "minecraft:overworld");
        check(byDist.get(0).id.equals("1") && byDist.get(1).id.equals("2") && byDist.get(2).id.equals("3"),
                "sort by distance for same dimension, other dimension at end");
        List<NavigatorWaypoint> favs = NavigatorWaypoints.view(list, true, "", false, 0, 0, "minecraft:overworld");
        check(favs.size() == 2 && favs.get(0).name.equals("Home"), "favorites filter");
        List<NavigatorWaypoint> search = NavigatorWaypoints.view(list, false, "port", false, 0, 0, "minecraft:overworld");
        check(search.size() == 1 && search.get(0).name.equals("Nether Portal"), "search case-insensitive");
        List<NavigatorWaypoint> none = NavigatorWaypoints.view(list, false, "zzz", false, 0, 0, "minecraft:overworld");
        check(none.isEmpty(), "search with no match");
        List<NavigatorWaypoint> both = NavigatorWaypoints.view(list, true, "home", false, 0, 0, "minecraft:overworld");
        check(both.size() == 1 && both.get(0).id.equals("1"), "search and favorites combined");
        check(NavigatorWaypoints.deathWaypoint(list) == null, "no death waypoint in sample");
        List<NavigatorWaypoint> withDeath = new ArrayList<>(list);
        withDeath.add(new NavigatorWaypoint("4", "Last Death", "death", 0xEF4444, 1, 2, 3,
                "minecraft:overworld", false, true));
        check(NavigatorWaypoints.deathWaypoint(withDeath) != null, "find death waypoint");
        check(NavigatorWaypoints.findById(withDeath, "3") == portal, "find waypoint by id");
        check(NavigatorWaypoints.findById(withDeath, "missing") == null, "missing waypoint id");
    }

    private static void testConfig() throws Exception {
        NavigatorConfig.apply(new Properties());
        check(NavigatorConfig.arrivalRadius == NavigatorConfig.DEFAULT_RADIUS, "default radius");
        check(NavigatorConfig.soundOn, "default sound on");
        check(!NavigatorConfig.autoStop, "default auto-stop off");
        check(NavigatorConfig.miniCompass, "default mini compass on");

        Properties p = new Properties();
        p.setProperty("arrivalRadius", "0");
        p.setProperty("sound", "off");
        p.setProperty("autoStop", "on");
        p.setProperty("miniCompass", "false");
        NavigatorConfig.apply(p);
        check(NavigatorConfig.arrivalRadius == 1, "radius clamps to minimum");
        check(!NavigatorConfig.soundOn, "sound off parsed");
        check(NavigatorConfig.autoStop, "autoStop on parsed");
        check(!NavigatorConfig.miniCompass, "mini compass off parsed");

        p.setProperty("arrivalRadius", "999");
        p.setProperty("sound", "maybe");
        NavigatorConfig.apply(p);
        check(NavigatorConfig.arrivalRadius == 64, "radius clamps to maximum");
        check(NavigatorConfig.soundOn, "bad boolean uses default");

        p.setProperty("arrivalRadius", "not-a-number");
        NavigatorConfig.apply(p);
        check(NavigatorConfig.arrivalRadius == NavigatorConfig.DEFAULT_RADIUS, "bad radius falls back");

        NavigatorConfig.arrivalRadius = 13;
        NavigatorConfig.soundOn = false;
        NavigatorConfig.autoStop = true;
        NavigatorConfig.miniCompass = false;
        String encoded = NavigatorConfig.encode();
        NavigatorConfig.apply(new Properties());
        NavigatorConfig.decode(encoded);
        check(NavigatorConfig.arrivalRadius == 13 && !NavigatorConfig.soundOn
                && NavigatorConfig.autoStop && !NavigatorConfig.miniCompass, "config encode/decode");

        Path dir = Files.createTempDirectory("phonelink-nav-config-");
        try {
            Path file = dir.resolve("settings.properties");
            check(NavigatorConfig.save(file), "config save");
            NavigatorConfig.apply(new Properties());
            NavigatorConfig.load(file);
            check(NavigatorConfig.arrivalRadius == 13 && NavigatorConfig.autoStop
                    && !NavigatorConfig.miniCompass, "config file roundtrip");
            Files.writeString(file, "arrivalRadius=500\nsound=off\n", StandardCharsets.UTF_8);
            NavigatorConfig.load(file);
            check(NavigatorConfig.arrivalRadius == 64 && !NavigatorConfig.soundOn, "config file bounds");
            check(!NavigatorConfig.save(null), "null config path rejected");
            NavigatorConfig.apply(new Properties());
        } finally {
            deleteTree(dir);
        }
    }

    private static void testArrival() {
        check(NavigatorMath.arrived(4.0, 4), "arrived at radius");
        check(NavigatorMath.arrived(0.0, 1), "arrived at zero");
        check(!NavigatorMath.arrived(4.1, 4), "not arrived outside radius");
        check(!NavigatorMath.arrived(2.0, 0), "zero radius clamped to one");
    }

    private static void deleteTree(Path dir) throws Exception {
        if (dir == null || !Files.exists(dir)) {
            return;
        }
        try (var stream = Files.walk(dir)) {
            stream.sorted((a, b) -> b.getNameCount() - a.getNameCount()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (Exception ignored) {
                }
            });
        }
    }
}
