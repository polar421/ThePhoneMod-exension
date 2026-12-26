package dev.phonelink.autoplay.nav;

import dev.phonelink.autoplay.nav.NavigatorUiState.Screen;
import dev.thephonemod.ThePhoneMod;
import dev.thephonemod.compat.PhoneFonts;
import dev.thephonemod.ui.Gfx;
import dev.thephonemod.ui.NavigatorInput;
import net.minecraft.client.Minecraft;
import java.util.List;

/** Draws and handles input for the Navigator screens inside the host phone UI. */
public final class NavigatorUi {
    // Host-facing action codes.
    static final int ACT_NONE = 0;
    static final int ACT_BACK = 1;
    static final int ACT_ADD = 2;
    static final int ACT_WAYPOINTS = 3;
    static final int ACT_LAST_DEATH = 4;
    static final int ACT_CONVERTER = 5;
    static final int ACT_BACKUP = 6;
    static final int ACT_SETTINGS = 7;
    static final int ACT_OPEN_NAV = 8;
    static final int ACT_SCROLL_UP = 9;
    static final int ACT_SCROLL_DOWN = 10;
    static final int ACT_SORT_TOGGLE = 11;
    static final int ACT_FAV_FILTER = 12;
    static final int ACT_FOCUS_SEARCH = 13;
    static final int ACT_FOCUS_NAME = 14;
    static final int ACT_FOCUS_X = 15;
    static final int ACT_FOCUS_Z = 16;
    static final int ACT_WP_ROW = 17;
    static final int ACT_ICON_BASE = 18; // + index
    static final int ACT_COLOR_BASE = 28; // + index
    static final int ACT_SAVE_EDIT = 40;
    static final int ACT_CANCEL_EDIT = 41;
    static final int ACT_NAV_EDIT = 42;
    static final int ACT_NAV_FAV = 43;
    static final int ACT_NAV_DELETE = 44;
    static final int ACT_NAV_STOP = 45;
    static final int ACT_NAV_AGAIN = 46;
    static final int ACT_NAV_CONVERT = 47;
    static final int ACT_RADIUS_MINUS = 48;
    static final int ACT_RADIUS_PLUS = 49;
    static final int ACT_TOGGLE_SOUND = 50;
    static final int ACT_TOGGLE_AUTOSTOP = 51;
    static final int ACT_TOGGLE_MINICOMPASS = 52;
    static final int ACT_DEATH_NAV = 53;
    static final int ACT_DEATH_CLEAR = 54;
    static final int ACT_EXPORT = 55;
    static final int ACT_BACKUP_ROW = 56;
    static final int ACT_CONV_MODE_0 = 57;
    static final int ACT_CONV_MODE_1 = 58;
    static final int ACT_CONV_FILL = 59;
    static final int ACT_CONV_COPY = 60;
    static final int ACT_CANCEL_DIALOG = 61;
    static final int ACT_CONFIRM_DELETE = 62;
    static final int ACT_CONFIRM_CLEAR_DEATH = 63;
    static final int ACT_CONFIRM_IMPORT = 64;

    private static final int CARD = 0xFF1C1C22;
    private static final int CARD2 = 0xFF282830;
    private static final int CARD3 = 0xFF202027;
    private static final int LINE = 0xFF2A2A32;
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MUTED = 0xFF9A9AA4;
    private static final int DIM = 0xFF6E6E78;
    private static final int BLUE = 0xFF2F7CF6;
    private static final int GREEN = 0xFF34C759;
    private static final int RED = 0xFFFF3B30;
    private static final int GOLD = 0xFFF5B301;
    private static final int AMBER = 0xFFFF9F43;
    private static final int DIAL = 0xFF15151B;
    private static final int SCROLL_ROW = 14;

    private static final int MAX_HITS = 96;
    private static final int[] HX1 = new int[MAX_HITS];
    private static final int[] HY1 = new int[MAX_HITS];
    private static final int[] HX2 = new int[MAX_HITS];
    private static final int[] HY2 = new int[MAX_HITS];
    private static final int[] HCODE = new int[MAX_HITS];
    private static final String[] HARG = new String[MAX_HITS];
    private static int hitCount;

    private static int sx;
    private static int sy;
    private static int sw;
    private static int sh;
    private static int viewTop;
    private static int viewBottom;
    private static int contentLimit;
    private static boolean clipped;

    private NavigatorUi() {
    }

    // ------------------------------------------------------------------ public entry points

    public static void draw(Gfx g, Object ui, int x, int y, int w, int h) {
        sx = x;
        sy = y;
        sw = w;
        sh = h;
        hitCount = 0;
        clipped = false;
        if (NavigatorUiState.editingField != NavigatorUiState.FIELD_NONE && !NavigatorInput.focusedOn(ui)) {
            commitText(ui);
        }
        switch (NavigatorUiState.screen) {
            case MAIN -> drawMain(g, ui);
            case LIST -> drawList(g, ui);
            case EDIT -> drawEdit(g, ui);
            case NAV -> drawNav(g, ui);
            case CONVERTER -> drawConverter(g, ui);
            case LAST_DEATH -> drawLastDeath(g, ui);
            case SETTINGS -> drawSettings(g, ui);
            case BACKUP -> drawBackup(g, ui);
        }
        if (NavigatorUiState.confirmKind != NavigatorUiState.CONFIRM_NONE) {
            drawConfirm(g);
        }
    }

    public static boolean click(Object ui, double mx, double my) {
        if (!NavigatorUiState.active) {
            return false;
        }
        if (mx < sx || mx >= sx + sw || my < sy + 14 || my >= sy + sh - 9) {
            return false;
        }
        int code = ACT_NONE;
        String arg = null;
        for (int i = hitCount - 1; i >= 0; i--) {
            if (mx >= HX1[i] && mx < HX2[i] && my >= HY1[i] && my < HY2[i]) {
                code = HCODE[i];
                arg = HARG[i];
                break;
            }
        }
        if (NavigatorUiState.confirmKind != NavigatorUiState.CONFIRM_NONE) {
            if (code == ACT_CANCEL_DIALOG) {
                NavigatorUiState.confirmKind = NavigatorUiState.CONFIRM_NONE;
                NavigatorUiState.confirmArg = "";
            } else if (code == confirmCode()) {
                handleConfirm(true);
            }
            return true;
        }
        if (NavigatorUiState.editingField != NavigatorUiState.FIELD_NONE) {
            commitText(ui);
        }
        if (code == ACT_NONE) {
            return true;
        }
        handleAction(ui, code, arg);
        return true;
    }

    public static boolean scroll(double amount) {
        if (!NavigatorUiState.active) {
            return false;
        }
        if (NavigatorUiState.scrollMax > 0 && amount != 0.0) {
            int dir = amount > 0.0 ? -1 : 1;
            NavigatorUiState.scroll = clamp(NavigatorUiState.scroll + dir * 34, 0, NavigatorUiState.scrollMax);
        }
        return true;
    }

    public static boolean handleBackKey(Object ui) {
        if (NavigatorUiState.confirmKind != NavigatorUiState.CONFIRM_NONE) {
            NavigatorUiState.confirmKind = NavigatorUiState.CONFIRM_NONE;
            NavigatorUiState.confirmArg = "";
            return true;
        }
        if (NavigatorUiState.editingField != NavigatorUiState.FIELD_NONE) {
            commitText(ui);
            return true;
        }
        if (NavigatorUiState.screen != Screen.MAIN) {
            NavigatorUiState.goBack();
            return true;
        }
        return false;
    }

    public static void onEnter(Object ui) {
        if (NavigatorUiState.editingField == NavigatorUiState.FIELD_NONE) {
            return;
        }
        int field = NavigatorUiState.editingField;
        commitText(ui);
        if (field == NavigatorUiState.FIELD_NAME && NavigatorUiState.screen == Screen.EDIT) {
            saveEdit(ui);
        }
    }

    public static void onEscape(Object ui) {
        if (NavigatorUiState.editingField != NavigatorUiState.FIELD_NONE) {
            commitText(ui);
        }
    }

    // ------------------------------------------------------------------ actions

    private static void handleAction(Object ui, int code, String arg) {
        if (code >= ACT_ICON_BASE && code < ACT_ICON_BASE + NavigatorIcons.IDS.length) {
            int index = code - ACT_ICON_BASE;
            NavigatorUiState.editIcon = NavigatorIcons.id(index);
            return;
        }
        if (code >= ACT_COLOR_BASE && code < ACT_COLOR_BASE + NavigatorIcons.COLORS.length) {
            int index = code - ACT_COLOR_BASE;
            NavigatorUiState.editColor = NavigatorIcons.COLORS[index];
            return;
        }
        switch (code) {
            case ACT_BACK -> NavigatorUiState.goBack();
            case ACT_ADD -> {
                if (!NavigatorManager.hasWorld) {
                    toast("Open a world first");
                } else {
                    NavigatorUiState.openAdd();
                }
            }
            case ACT_OPEN_NAV -> {
                if (NavigatorManager.active() != null) {
                    NavigatorUiState.push(Screen.NAV);
                }
            }
            case ACT_WAYPOINTS -> NavigatorUiState.push(Screen.LIST);
            case ACT_LAST_DEATH -> NavigatorUiState.push(Screen.LAST_DEATH);
            case ACT_CONVERTER -> openConverter(null);
            case ACT_BACKUP -> {
                NavigatorUiState.refreshBackups();
                NavigatorUiState.push(Screen.BACKUP);
            }
            case ACT_SETTINGS -> NavigatorUiState.push(Screen.SETTINGS);
            case ACT_SCROLL_UP -> NavigatorUiState.scroll = Math.max(0, NavigatorUiState.scroll - 44);
            case ACT_SCROLL_DOWN -> NavigatorUiState.scroll = Math.min(NavigatorUiState.scrollMax, NavigatorUiState.scroll + 44);
            case ACT_SORT_TOGGLE -> {
                NavigatorUiState.sortDistance = !NavigatorUiState.sortDistance;
                NavigatorUiState.markDirty();
            }
            case ACT_FAV_FILTER -> {
                NavigatorUiState.favoritesOnly = !NavigatorUiState.favoritesOnly;
                NavigatorUiState.markDirty();
            }
            case ACT_FOCUS_SEARCH -> focusField(ui, NavigatorUiState.FIELD_SEARCH);
            case ACT_FOCUS_NAME -> focusField(ui, NavigatorUiState.FIELD_NAME);
            case ACT_FOCUS_X -> focusField(ui, NavigatorUiState.FIELD_CONV_X);
            case ACT_FOCUS_Z -> focusField(ui, NavigatorUiState.FIELD_CONV_Z);
            case ACT_WP_ROW -> {
                if (arg != null && NavigatorManager.byId(arg) != null) {
                    NavigatorManager.setActive(arg);
                    NavigatorUiState.push(Screen.NAV);
                }
            }
            case ACT_SAVE_EDIT -> saveEdit(ui);
            case ACT_CANCEL_EDIT -> NavigatorUiState.goBack();
            case ACT_NAV_EDIT -> {
                if (arg != null) {
                    NavigatorUiState.openEdit(arg);
                }
            }
            case ACT_NAV_FAV -> {
                if (arg != null) {
                    boolean ok = NavigatorManager.toggleFavorite(arg);
                    NavigatorWaypoint w = NavigatorManager.byId(arg);
                    if (!ok) {
                        toast("Could not save waypoint");
                    } else if (w != null) {
                        toast(w.favorite ? "Added to favorites" : "Removed from favorites");
                    }
                }
            }
            case ACT_NAV_DELETE -> {
                if (arg != null && NavigatorManager.byId(arg) != null) {
                    NavigatorUiState.confirmKind = NavigatorUiState.CONFIRM_DELETE;
                    NavigatorUiState.confirmArg = arg;
                }
            }
            case ACT_NAV_STOP -> {
                NavigatorManager.stopNavigation();
                NavigatorUiState.goBack();
            }
            case ACT_NAV_AGAIN -> {
                if (NavigatorManager.lastArrivalId != null && NavigatorManager.byId(NavigatorManager.lastArrivalId) != null) {
                    NavigatorManager.setActive(NavigatorManager.lastArrivalId);
                    if (NavigatorUiState.screen != Screen.NAV) {
                        NavigatorUiState.push(Screen.NAV);
                    }
                }
            }
            case ACT_NAV_CONVERT -> {
                NavigatorWaypoint w = arg == null ? null : NavigatorManager.byId(arg);
                if (w != null) {
                    openConverter(w);
                }
            }
            case ACT_RADIUS_MINUS -> changeRadius(-1);
            case ACT_RADIUS_PLUS -> changeRadius(1);
            case ACT_TOGGLE_SOUND -> {
                NavigatorConfig.soundOn = !NavigatorConfig.soundOn;
                NavigatorConfig.save(NavigatorManager.settingsFile());
                toast("Arrival sound " + (NavigatorConfig.soundOn ? "ON" : "OFF"));
            }
            case ACT_TOGGLE_AUTOSTOP -> {
                NavigatorConfig.autoStop = !NavigatorConfig.autoStop;
                NavigatorConfig.save(NavigatorManager.settingsFile());
                toast("Auto-stop " + (NavigatorConfig.autoStop ? "ON" : "OFF"));
            }
            case ACT_TOGGLE_MINICOMPASS -> {
                NavigatorConfig.miniCompass = !NavigatorConfig.miniCompass;
                NavigatorConfig.save(NavigatorManager.settingsFile());
                toast("Mini compass " + (NavigatorConfig.miniCompass ? "ON" : "OFF"));
            }
            case ACT_DEATH_NAV -> {
                NavigatorWaypoint w = NavigatorManager.death();
                if (w != null) {
                    NavigatorManager.setActive(w.id);
                    NavigatorUiState.push(Screen.NAV);
                }
            }
            case ACT_DEATH_CLEAR -> {
                if (NavigatorManager.death() != null) {
                    NavigatorUiState.confirmKind = NavigatorUiState.CONFIRM_CLEAR_DEATH;
                    NavigatorUiState.confirmArg = "";
                }
            }
            case ACT_EXPORT -> {
                String file = NavigatorManager.exportBackup();
                if (file == null) {
                    toast(NavigatorManager.hasWorld ? "Could not save backup" : "Open a world first");
                } else {
                    NavigatorUiState.refreshBackups();
                    NavigatorUiState.scroll = 0;
                    toast("Backup saved");
                }
            }
            case ACT_BACKUP_ROW -> {
                if (arg != null) {
                    List<NavigatorWaypoint> parsed = NavigatorStore.loadBackup(NavigatorManager.backupsDir(), arg);
                    if (parsed == null) {
                        toast("Backup is not valid");
                    } else {
                        NavigatorUiState.confirmKind = NavigatorUiState.CONFIRM_IMPORT;
                        NavigatorUiState.confirmArg = arg;
                        NavigatorUiState.confirmCount = parsed.size();
                    }
                }
            }
            case ACT_CONV_MODE_0 -> NavigatorUiState.converterMode = 0;
            case ACT_CONV_MODE_1 -> NavigatorUiState.converterMode = 1;
            case ACT_CONV_FILL -> {
                if (!NavigatorManager.hasWorld) {
                    toast("Open a world first");
                } else {
                    NavigatorUiState.convX = Integer.toString(NavigatorManager.px);
                    NavigatorUiState.convZ = Integer.toString(NavigatorManager.pz);
                    NavigatorInput.clear(ui);
                    NavigatorUiState.editingField = NavigatorUiState.FIELD_NONE;
                }
            }
            case ACT_CONV_COPY -> copyConverted();
            default -> {
            }
        }
    }

    private static void focusField(Object ui, int field) {
        if (NavigatorUiState.editingField != NavigatorUiState.FIELD_NONE) {
            commitText(ui);
        }
        if (field == NavigatorUiState.FIELD_SEARCH && NavigatorUiState.screen == Screen.LIST) {
            NavigatorInput.focus(ui, NavigatorInput.Target.SEARCH, NavigatorUiState.searchQuery);
            NavigatorUiState.editingField = NavigatorUiState.FIELD_SEARCH;
        } else if (field == NavigatorUiState.FIELD_NAME && NavigatorUiState.screen == Screen.EDIT) {
            NavigatorInput.focus(ui, NavigatorInput.Target.NAME, NavigatorUiState.editName);
            NavigatorUiState.editingField = NavigatorUiState.FIELD_NAME;
        } else if (field == NavigatorUiState.FIELD_CONV_X && NavigatorUiState.screen == Screen.CONVERTER) {
            NavigatorInput.focus(ui, NavigatorInput.Target.CONV_X, NavigatorUiState.convX);
            NavigatorUiState.editingField = NavigatorUiState.FIELD_CONV_X;
        } else if (field == NavigatorUiState.FIELD_CONV_Z && NavigatorUiState.screen == Screen.CONVERTER) {
            NavigatorInput.focus(ui, NavigatorInput.Target.CONV_Z, NavigatorUiState.convZ);
            NavigatorUiState.editingField = NavigatorUiState.FIELD_CONV_Z;
        }
    }

    private static void commitText(Object ui) {
        if (NavigatorUiState.editingField == NavigatorUiState.FIELD_NONE) {
            NavigatorInput.clear(ui);
            return;
        }
        String text = NavigatorInput.text();
        switch (NavigatorUiState.editingField) {
            case NavigatorUiState.FIELD_SEARCH -> {
                NavigatorUiState.searchQuery = text;
                NavigatorUiState.filterDirty = true;
            }
            case NavigatorUiState.FIELD_NAME -> NavigatorUiState.editName = NavigatorWaypoint.cleanName(text);
            case NavigatorUiState.FIELD_CONV_X -> NavigatorUiState.convX = text.trim();
            case NavigatorUiState.FIELD_CONV_Z -> NavigatorUiState.convZ = text.trim();
            default -> {
            }
        }
        NavigatorInput.clear(ui);
        NavigatorUiState.editingField = NavigatorUiState.FIELD_NONE;
    }

    private static void saveEdit(Object ui) {
        if (NavigatorUiState.editingField == NavigatorUiState.FIELD_NAME) {
            commitText(ui);
        }
        String name = NavigatorWaypoint.cleanName(NavigatorUiState.editName);
        if (name.isEmpty()) {
            toast("Enter a waypoint name");
            focusField(ui, NavigatorUiState.FIELD_NAME);
            return;
        }
        boolean ok;
        if (NavigatorUiState.editNew) {
            ok = NavigatorManager.addWaypoint(name, NavigatorUiState.editIcon, NavigatorUiState.editColor,
                    NavigatorUiState.editX, NavigatorUiState.editY, NavigatorUiState.editZ, NavigatorUiState.editDim);
        } else if (NavigatorUiState.editId != null) {
            ok = NavigatorManager.updateWaypoint(NavigatorUiState.editId, name, NavigatorUiState.editIcon,
                    NavigatorUiState.editColor);
        } else {
            ok = false;
        }
        if (!ok) {
            toast("Could not save waypoint");
            return;
        }
        toast("Waypoint saved");
        NavigatorUiState.goBack();
    }

    private static void openConverter(NavigatorWaypoint source) {
        if (source != null) {
            NavigatorUiState.converterMode = NavigatorMath.isNether(source.dimension) ? 1 : 0;
            NavigatorUiState.convX = Integer.toString(source.x);
            NavigatorUiState.convZ = Integer.toString(source.z);
        } else {
            if (NavigatorManager.hasWorld) {
                NavigatorUiState.converterMode = NavigatorMath.isNether(NavigatorManager.snapshotDim) ? 1 : 0;
                NavigatorUiState.convX = Integer.toString(NavigatorManager.px);
                NavigatorUiState.convZ = Integer.toString(NavigatorManager.pz);
            } else {
                NavigatorUiState.convX = "";
                NavigatorUiState.convZ = "";
            }
        }
        NavigatorUiState.editingField = NavigatorUiState.FIELD_NONE;
        NavigatorUiState.push(Screen.CONVERTER);
    }

    private static void changeRadius(int delta) {
        NavigatorConfig.arrivalRadius = NavigatorConfig.clampRadius(NavigatorConfig.arrivalRadius + delta);
        NavigatorConfig.save(NavigatorManager.settingsFile());
        toast("Arrival radius " + NavigatorConfig.arrivalRadius + " blocks");
    }

    private static int confirmCode() {
        return switch (NavigatorUiState.confirmKind) {
            case NavigatorUiState.CONFIRM_DELETE -> ACT_CONFIRM_DELETE;
            case NavigatorUiState.CONFIRM_CLEAR_DEATH -> ACT_CONFIRM_CLEAR_DEATH;
            case NavigatorUiState.CONFIRM_IMPORT -> ACT_CONFIRM_IMPORT;
            default -> ACT_NONE;
        };
    }

    private static void handleConfirm(boolean yes) {
        int kind = NavigatorUiState.confirmKind;
        String arg = NavigatorUiState.confirmArg;
        NavigatorUiState.confirmKind = NavigatorUiState.CONFIRM_NONE;
        NavigatorUiState.confirmArg = "";
        if (!yes) {
            return;
        }
        if (kind == NavigatorUiState.CONFIRM_DELETE) {
            boolean ok = NavigatorManager.deleteWaypoint(arg);
            toast(ok ? "Waypoint deleted" : "Could not delete waypoint");
            if (NavigatorUiState.screen == Screen.NAV && NavigatorManager.activeId == null) {
                NavigatorUiState.goBack();
            }
            NavigatorUiState.markDirty();
        } else if (kind == NavigatorUiState.CONFIRM_CLEAR_DEATH) {
            boolean ok = NavigatorManager.clearLastDeath();
            toast(ok ? "Last Death cleared" : "Could not clear Last Death");
        } else if (kind == NavigatorUiState.CONFIRM_IMPORT) {
            int result = NavigatorManager.importBackup(arg);
            if (result >= 0) {
                toast("Imported " + result + (result == 1 ? " waypoint" : " waypoints"));
            } else if (result == -1) {
                toast("Open a world first");
            } else {
                toast("Could not import backup");
            }
            NavigatorUiState.markDirty();
        }
    }

    private static void copyConverted() {
        double[] result = converterResult();
        if (result == null) {
            toast("Enter valid X and Z");
            return;
        }
        String y = NavigatorManager.hasWorld ? Integer.toString(NavigatorManager.py) : "(current Y)";
        String text = "X " + NavigatorMath.formatEstimate(result[0]) + " Y " + y
                + " Z " + NavigatorMath.formatEstimate(result[1]) + " (estimate)";
        try {
            Minecraft mc = Minecraft.getInstance();
            if (mc != null && mc.keyboardHandler != null) {
                mc.keyboardHandler.setClipboard(text);
                toast("Coordinates copied");
            }
        } catch (Throwable t) {
            toast("Could not copy coordinates");
        }
    }

    private static double parseCoord(String text) {
        if (text == null) {
            return Double.NaN;
        }
        String t = text.trim();
        if (t.isEmpty()) {
            return Double.NaN;
        }
        try {
            double v = Double.parseDouble(t);
            if (!Double.isFinite(v) || Math.abs(v) > 30_000_001.0) {
                return Double.NaN;
            }
            return v;
        } catch (NumberFormatException e) {
            return Double.NaN;
        }
    }

    private static double[] converterResult() {
        double x = parseCoord(NavigatorUiState.convX);
        double z = parseCoord(NavigatorUiState.convZ);
        if (Double.isNaN(x) || Double.isNaN(z)) {
            return null;
        }
        double ox;
        double oz;
        if (NavigatorUiState.converterMode == 0) {
            ox = NavigatorMath.overworldToNether(x);
            oz = NavigatorMath.overworldToNether(z);
        } else {
            ox = NavigatorMath.netherToOverworld(x);
            oz = NavigatorMath.netherToOverworld(z);
        }
        return new double[]{ox, oz};
    }

    private static void toast(String text) {
        try {
            if (ThePhoneMod.ui() != null) {
                ThePhoneMod.ui().toast(text);
            }
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------------ drawing: shared helpers

    private static int tw(String s) {
        return s == null ? 0 : PhoneFonts.get().width(s);
    }

    private static String ellipsize(String s, int maxW) {
        if (s == null || maxW <= 0) {
            return "";
        }
        if (tw(s) <= maxW) {
            return s;
        }
        String dots = "...";
        int room = maxW - tw(dots);
        if (room <= 0) {
            return "";
        }
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (tw(b.toString() + c) > room) {
                break;
            }
            b.append(c);
        }
        return b + dots;
    }

    private static void centerFit(Gfx g, String s, int cx, int y, int maxW, float maxScale, int color) {
        if (s == null || s.isEmpty() || maxW <= 0) {
            return;
        }
        int w = tw(s);
        float sc = Math.min(maxScale, (float) maxW / Math.max(1, w));
        String shown = s;
        if (sc < 0.45F) {
            sc = 0.45F;
            shown = ellipsize(s, (int) (maxW / sc));
        }
        g.textScaled(shown, cx - tw(shown) * sc / 2.0F, y, sc, color);
    }

    private static void leftFit(Gfx g, String s, int x, int y, int maxW, float maxScale, int color) {
        if (s == null || s.isEmpty() || maxW <= 0) {
            return;
        }
        int w = tw(s);
        float sc = Math.min(maxScale, (float) maxW / Math.max(1, w));
        String shown = s;
        if (sc < 0.45F) {
            sc = 0.45F;
            shown = ellipsize(s, (int) (maxW / sc));
        }
        g.textScaled(shown, x, y, sc, color);
    }

    private static void label(Gfx g, String s, int x, int y, int maxW) {
        leftFit(g, s, x, y, maxW, 0.5F, MUTED);
    }

    private static void roundRect(Gfx g, int x, int y, int w, int h, int r, int color) {
        if (w <= 0 || h <= 0) {
            return;
        }
        int rr = Math.min(r, Math.min(w, h) / 2);
        if (rr <= 0) {
            g.fill(x, y, x + w, y + h, color);
            return;
        }
        g.fill(x, y + rr, x + w, y + h - rr, color);
        for (int i = 0; i < rr; i++) {
            double dy = rr - i - 0.5;
            int inset = (int) Math.round(rr - Math.sqrt(Math.max(0.0, rr * rr - dy * dy)));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - 1 - i, x + w - inset, y + h - i, color);
        }
    }

    private static void circle(Gfx g, int cx, int cy, int r, int color) {
        if (r <= 0) {
            return;
        }
        int r2 = r * r;
        for (int dy = -r; dy <= r; dy++) {
            int span = (int) Math.sqrt(Math.max(0, r2 - dy * dy));
            g.fill(cx - span, cy + dy, cx + span + 1, cy + dy + 1, color);
        }
    }

    private static void glyph(Gfx g, String[] icon, int x, int y, int size, int color) {
        if (icon == null) {
            return;
        }
        g.push(x, y, size / 16.0F);
        for (int row = 0; row < icon.length; row++) {
            String line = icon[row];
            int start = -1;
            for (int col = 0; col <= line.length(); col++) {
                boolean on = col < line.length() && line.charAt(col) == '#';
                if (on && start < 0) {
                    start = col;
                }
                if (!on && start >= 0) {
                    g.fill(start, row, col, row + 1, color);
                    start = -1;
                }
            }
        }
        g.pop();
    }

    private static void segment(Gfx g, int x1, int y1, int x2, int y2, int thickness, int color) {
        int dx = x2 - x1;
        int dy = y2 - y1;
        int steps = Math.max(Math.abs(dx), Math.abs(dy));
        int half = Math.max(0, thickness / 2);
        if (steps == 0) {
            g.fill(x1 - half, y1 - half, x1 + half + 1, y1 + half + 1, color);
            return;
        }
        for (int i = 0; i <= steps; i++) {
            int x = x1 + dx * i / steps;
            int y = y1 + dy * i / steps;
            g.fill(x - half, y - half, x + half + 1, y + half + 1, color);
        }
    }

    private static void arrow(Gfx g, int cx, int cy, double relativeDeg, int length, int color, int thickness) {
        double a = Math.toRadians(relativeDeg);
        double ux = Math.sin(a);
        double uy = -Math.cos(a);
        int x1 = (int) Math.round(cx + ux * 3.0);
        int y1 = (int) Math.round(cy + uy * 3.0);
        int tx = (int) Math.round(cx + ux * length);
        int ty = (int) Math.round(cy + uy * length);
        segment(g, x1, y1, tx, ty, thickness, color);
        double wing = Math.toRadians(150.0);
        for (int side = -1; side <= 1; side += 2) {
            double wa = a + side * wing;
            int wx = (int) Math.round(tx + Math.sin(wa) * 6.0);
            int wy = (int) Math.round(ty - Math.cos(wa) * 6.0);
            segment(g, tx, ty, wx, wy, thickness, color);
        }
    }

    private static void drawCompass(Gfx g, int cx, int cy, int r, float heading, boolean hasTarget,
                                    float relativeBearing, int targetColor, boolean mini) {
        circle(g, cx, cy, r + 1, LINE);
        circle(g, cx, cy, r, DIAL);
        for (int deg = 0; deg < 360; deg += 30) {
            float rel = NavigatorMath.normalizeDegrees(deg - heading);
            double a = Math.toRadians(rel);
            boolean cardinal = deg % 90 == 0;
            int inner = rx(r, cardinal ? 5 : 3);
            int x1 = cx + (int) Math.round(Math.sin(a) * inner);
            int y1 = cy - (int) Math.round(Math.cos(a) * inner);
            int x2 = cx + (int) Math.round(Math.sin(a) * (r - 2));
            int y2 = cy - (int) Math.round(Math.cos(a) * (r - 2));
            segment(g, x1, y1, x2, y2, 1, cardinal ? WHITE : MUTED);
        }
        if (r >= 18 && !mini) {
            drawCardinal(g, cx, cy, r, heading, 0.0F, "N", RED);
            drawCardinal(g, cx, cy, r, heading, 90.0F, "E", WHITE);
            drawCardinal(g, cx, cy, r, heading, 180.0F, "S", WHITE);
            drawCardinal(g, cx, cy, r, heading, 270.0F, "W", WHITE);
        } else {
            // Mini compass: a small red north tick instead of text labels.
            double a = Math.toRadians(NavigatorMath.normalizeDegrees(-heading));
            int nx = cx + (int) Math.round(Math.sin(a) * (r - 3));
            int ny = cy - (int) Math.round(Math.cos(a) * (r - 3));
            g.fill(nx - 1, ny - 1, nx + 2, ny + 2, RED);
        }
        if (hasTarget) {
            arrow(g, cx, cy, relativeBearing, Math.max(8, r - 7), targetColor, 2);
            circle(g, cx, cy, 2, WHITE);
        } else {
            arrow(g, cx, cy, 0.0, Math.max(8, (int) (r * 0.66)), BLUE, 2);
            circle(g, cx, cy, 2, WHITE);
        }
    }

    private static int rx(int r, int subtract) {
        return Math.max(0, r - subtract);
    }

    private static void drawCardinal(Gfx g, int cx, int cy, int r, float heading, float bearing, String text, int color) {
        float rel = NavigatorMath.normalizeDegrees(bearing - heading);
        double a = Math.toRadians(rel);
        int dist = r - 9;
        int tx = cx + (int) Math.round(Math.sin(a) * dist);
        int ty = cy - (int) Math.round(Math.cos(a) * dist);
        float scale = 0.55F;
        g.textScaled(text, tx - tw(text) * scale / 2.0F, ty - 8.0F * scale / 2.0F, scale, color);
    }

    private static void beginScroll(Gfx g, int headerBottom) {
        if (NavigatorUiState.scroll < 0) {
            NavigatorUiState.scroll = 0;
        }
        if (NavigatorUiState.scroll > NavigatorUiState.scrollMax) {
            NavigatorUiState.scroll = NavigatorUiState.scrollMax;
        }
        viewTop = headerBottom + 3;
        contentLimit = sy + sh - 10;
        viewBottom = contentLimit - SCROLL_ROW - 1;
        clipped = true;
        g.scissor(sx, viewTop, sx + sw, viewBottom);
    }

    private static int contentY(int headerBottom) {
        return viewTop - NavigatorUiState.scroll;
    }

    private static void endScroll(Gfx g, int y) {
        g.endScissor();
        clipped = false;
        int viewHeight = Math.max(1, viewBottom - viewTop);
        int contentHeight = y + NavigatorUiState.scroll - viewTop;
        NavigatorUiState.scrollMax = Math.max(0, contentHeight - viewHeight);
        if (NavigatorUiState.scroll > NavigatorUiState.scrollMax) {
            NavigatorUiState.scroll = NavigatorUiState.scrollMax;
        }
        if (NavigatorUiState.scrollMax > 0) {
            drawScrollButtons(g);
        }
    }

    private static void drawScrollButtons(Gfx g) {
        int y = viewBottom + 2;
        int h = SCROLL_ROW - 2;
        int w = (sw - 14) / 2;
        boolean up = NavigatorUiState.scroll > 0;
        boolean down = NavigatorUiState.scroll < NavigatorUiState.scrollMax;
        button(g, sx + 4, y, w, h, "Up", up ? BLUE : CARD2, up ? WHITE : DIM, ACT_SCROLL_UP, false);
        button(g, sx + sw - 4 - w, y, w, h, "Down", down ? BLUE : CARD2, down ? WHITE : DIM, ACT_SCROLL_DOWN, false);
    }

    private static int header(Gfx g, String title, boolean back, String rightLabel, int rightCode, int rightW) {
        int y = sy + 15;
        int leftRoom = back ? 21 : 4;
        int rightRoom = rightLabel != null ? rightW + 5 : 4;
        if (back) {
            g.textScaled("<", sx + 7, y + 2, 0.95F, BLUE);
            addHit(ACT_BACK, null, sx, y - 1, sx + 20, y + 15);
        }
        int room = sw - leftRoom - rightRoom;
        int cx = sx + leftRoom + room / 2;
        centerFit(g, "§l" + title, cx, y + 2, room, 0.85F, WHITE);
        if (rightLabel != null) {
            int bx = sx + sw - rightW - 4;
            roundRect(g, bx, y - 1, rightW, 13, 4, BLUE);
            centerFit(g, rightLabel, bx + rightW / 2, y + 2, rightW - 4, 0.62F, WHITE);
            addHit(rightCode, null, bx, y - 1, bx + rightW, y + 12);
        }
        g.fill(sx, y + 15, sx + sw, y + 16, LINE);
        return y + 16;
    }

    private static void card(Gfx g, int x, int y, int w, int h) {
        roundRect(g, x, y, w, h, 5, CARD);
    }

    private static void button(Gfx g, int x, int y, int w, int h, String text, int bg, int fg, int code, boolean clip) {
        roundRect(g, x, y, w, h, Math.min(5, h / 2), bg);
        int textW = tw(text);
        float sc = Math.min(0.72F, (float) (w - 5) / Math.max(1, textW));
        if (sc < 0.42F) {
            sc = 0.42F;
        }
        String shown = sc < 0.72F && tw(text) * sc > w - 5 ? ellipsize(text, (int) ((w - 5) / sc)) : text;
        float ty = y + (h - 8.0F * sc) / 2.0F;
        g.textScaled(shown, x + (w - tw(shown) * sc) / 2.0F, ty, sc, fg);
        if (code != ACT_NONE) {
            if (clip) {
                addHitClipped(code, null, x, y, x + w, y + h);
            } else {
                addHit(code, null, x, y, x + w, y + h);
            }
        }
    }

    private static void drawField(Gfx g, int x, int y, int w, int h, String current, String placeholder, boolean editing) {
        roundRect(g, x, y, w, h, 5, editing ? BLUE : LINE);
        roundRect(g, x + 1, y + 1, w - 2, h - 2, 4, CARD3);
        String shown = editing ? NavigatorInput.text() : current;
        int maxW = w - 10;
        float sc = 0.72F;
        if (shown == null || shown.isEmpty()) {
            if (!editing) {
                leftFit(g, placeholder, x + 5, Math.round(y + (h - 8.0F * sc) / 2.0F), maxW, sc, DIM);
                return;
            }
            boolean blink = System.currentTimeMillis() / 500L % 2L == 0L;
            if (blink) {
                g.textScaled("_", x + 5, y + (h - 8.0F * sc) / 2.0F, sc, WHITE);
            }
            return;
        }
        String text = shown;
        if (editing) {
            boolean blink = System.currentTimeMillis() / 500L % 2L == 0L;
            text = shown + (blink ? "_" : "");
        }
        int start = 0;
        while (start < text.length() - 1 && tw(text.substring(start)) * sc > maxW) {
            start++;
        }
        String visible = text.substring(start);
        g.textScaled(visible, x + 5, y + (h - 8.0F * sc) / 2.0F, sc, WHITE);
    }

    private static void addHit(int code, String arg, int x1, int y1, int x2, int y2) {
        if (hitCount >= MAX_HITS || x2 <= x1 || y2 <= y1) {
            return;
        }
        HX1[hitCount] = x1;
        HY1[hitCount] = y1;
        HX2[hitCount] = x2;
        HY2[hitCount] = y2;
        HCODE[hitCount] = code;
        HARG[hitCount] = arg;
        hitCount++;
    }

    private static void addHitClipped(int code, String arg, int x1, int y1, int x2, int y2) {
        if (!clipped) {
            addHit(code, arg, x1, y1, x2, y2);
            return;
        }
        if (y2 <= viewTop || y1 >= viewBottom || x2 <= sx || x1 >= sx + sw) {
            return;
        }
        addHit(code, arg, Math.max(x1, sx), Math.max(y1, viewTop), Math.min(x2, sx + sw), Math.min(y2, viewBottom));
    }

    // ------------------------------------------------------------------ screens

    private static void drawMain(Gfx g, Object ui) {
        int hb = header(g, "Navigator", false, null, 0, 0);
        beginScroll(g, hb);
        int x = sx + 4;
        int w = sw - 8;
        int y = contentY(hb);
        if (!NavigatorManager.hasWorld) {
            card(g, x, y, w, 46);
            centerFit(g, "World not available", sx + sw / 2, y + 10, w - 10, 0.72F, WHITE);
            centerFit(g, "Open a world to use the Navigator.", sx + sw / 2, y + 23, w - 10, 0.55F, MUTED);
            endScroll(g, y + 46);
            return;
        }
        if (NavigatorConfig.miniCompass) {
            drawMiniCard(g, x, y, w, 26);
            y += 28;
        }
        // Position card.
        card(g, x, y, w, 30);
        int colW = w / 3;
        drawPositionCell(g, x, y, colW, "X", NavigatorManager.coordX);
        drawPositionCell(g, x + colW, y, colW, "Y", NavigatorManager.coordY);
        drawPositionCell(g, x + colW * 2, y, w - colW * 2, "Z", NavigatorManager.coordZ);
        y += 32;

        // Info card.
        card(g, x, y, w, 34);
        int cellW = w / 2;
        int halfH = 17;
        drawInfoCell(g, x, y, cellW, halfH, "FACING", NavigatorManager.facingLine);
        drawInfoCell(g, x + cellW, y, w - cellW, halfH, "BIOME", NavigatorManager.biomeName);
        drawInfoCell(g, x, y + halfH, cellW, halfH, "DIMENSION", NavigatorManager.dimensionName);
        drawInfoCell(g, x + cellW, y + halfH, w - cellW, halfH, "TIME", NavigatorManager.timeLine);
        y += 36;

        // Compass card.
        int ch = 62;
        card(g, x, y, w, ch);
        NavigatorWaypoint active = NavigatorManager.active();
        boolean hasTarget = active != null && !NavigatorManager.navCrossDim;
        int r = 22;
        int ccx = sx + sw / 2;
        int ccy = y + 25;
        drawCompass(g, ccx, ccy, r, NavigatorManager.heading, hasTarget, NavigatorManager.navRel,
                active != null ? (0xFF000000 | active.color) : BLUE, false);
        String compassLine = NavigatorManager.headingLine;
        if (active != null) {
            if (NavigatorManager.navCrossDim) {
                compassLine = "Target in another dimension";
            } else {
                compassLine = NavigatorManager.navDistText + " · " + NavigatorManager.navDirectionText;
            }
        }
        centerFit(g, compassLine, ccx, y + 49, w - 8, 0.55F, hasTarget ? 0xFFDDEEFF : MUTED);
        y += ch + 2;

        button(g, x, y, w, 16, "+ Add Waypoint", BLUE, WHITE, ACT_ADD, true);
        y += 18;
        int half = (w - 4) / 2;
        button(g, x, y, half, 15, "Waypoints", CARD2, WHITE, ACT_WAYPOINTS, true);
        button(g, x + half + 4, y, half, 15, "Last Death", CARD2, WHITE, ACT_LAST_DEATH, true);
        y += 17;
        button(g, x, y, half, 15, "Converter", CARD2, WHITE, ACT_CONVERTER, true);
        button(g, x + half + 4, y, half, 15, "Backups", CARD2, WHITE, ACT_BACKUP, true);
        y += 17;
        button(g, x, y, w, 15, "Settings", CARD2, WHITE, ACT_SETTINGS, true);
        y += 15;
        endScroll(g, y);
    }

    private static void drawPositionCell(Gfx g, int x, int y, int w, String label, String value) {
        centerFit(g, label, x + w / 2, y + 3, w - 4, 0.5F, MUTED);
        centerFit(g, value, x + w / 2, y + 13, w - 4, 0.85F, WHITE);
    }

    private static void drawInfoCell(Gfx g, int x, int y, int w, int h, String label, String value) {
        label(g, label, x + 4, y + 1, w - 8);
        leftFit(g, value == null || value.isEmpty() ? "—" : value, x + 4, y + 8, w - 8, 0.62F, WHITE);
    }

    private static void drawMiniCard(Gfx g, int x, int y, int w, int h) {
        roundRect(g, x, y, w, h, 5, 0xFF1A2630);
        int cx = x + 16;
        int cy = y + h / 2;
        NavigatorWaypoint active = NavigatorManager.active();
        boolean hasTarget = active != null && !NavigatorManager.navCrossDim;
        drawCompass(g, cx, cy, 10, NavigatorManager.heading, hasTarget, NavigatorManager.navRel,
                active != null ? (0xFF000000 | active.color) : BLUE, true);
        int tx = x + 31;
        int textW = w - 35;
        if (active != null && hasTarget) {
            leftFit(g, active.name, tx, y + 4, textW, 0.62F, WHITE);
            String line = NavigatorManager.navDistText + " · " + NavigatorMath.directionName(NavigatorManager.navBearing);
            leftFit(g, line, tx, y + 13, textW, 0.52F, 0xFF9FD4FF);
        } else if (active != null) {
            leftFit(g, active.name, tx, y + 4, textW, 0.62F, WHITE);
            String line = "In " + NavigatorMath.dimensionDisplayName(active.dimension);
            leftFit(g, line, tx, y + 13, textW, 0.52F, AMBER);
        } else {
            leftFit(g, "Facing " + NavigatorManager.facingName, tx, y + 4, textW, 0.62F, WHITE);
            leftFit(g, "Heading " + NavigatorManager.headingDeg + "°", tx, y + 13, textW, 0.52F, MUTED);
        }
        if (active != null) {
            addHitClipped(ACT_OPEN_NAV, null, x, y, x + w, y + h);
        }
    }

    private static void drawList(Gfx g, Object ui) {
        int hb = header(g, "Waypoints", true, "+ Add", ACT_ADD, 32);
        beginScroll(g, hb);
        int x = sx + 4;
        int w = sw - 8;
        int y = contentY(hb);
        drawField(g, x, y, w, 17, NavigatorUiState.searchQuery, "Search waypoints",
                NavigatorUiState.editingField == NavigatorUiState.FIELD_SEARCH);
        addHitClipped(ACT_FOCUS_SEARCH, null, x, y, x + w, y + 17);
        y += 20;
        int half = (w - 4) / 2;
        button(g, x, y, half, 15, NavigatorUiState.sortDistance ? "Sort: Distance" : "Sort: Name",
                NavigatorUiState.sortDistance ? BLUE : CARD2, WHITE, ACT_SORT_TOGGLE, true);
        button(g, x + half + 4, y, half, 15, NavigatorUiState.favoritesOnly ? "Favorites: ON" : "Favorites: All",
                NavigatorUiState.favoritesOnly ? GOLD : CARD2, NavigatorUiState.favoritesOnly ? 0xFF1B1400 : WHITE,
                ACT_FAV_FILTER, true);
        y += 18;
        if (NavigatorUiState.filterDirty) {
            NavigatorUiState.rebuildView();
        }
        if (!NavigatorManager.hasWorld) {
            centerFit(g, "World not available", sx + sw / 2, y + 10, w - 8, 0.68F, WHITE);
            centerFit(g, "Open a world to manage waypoints.", sx + sw / 2, y + 22, w - 8, 0.52F, MUTED);
            endScroll(g, y + 34);
            return;
        }
        if (NavigatorUiState.view.isEmpty()) {
            String msg = NavigatorUiState.favoritesOnly || !NavigatorUiState.searchQuery.trim().isEmpty()
                    ? "No waypoints match." : "No waypoints yet.";
            centerFit(g, msg, sx + sw / 2, y + 12, w - 8, 0.65F, MUTED);
            if (NavigatorUiState.favoritesOnly || !NavigatorUiState.searchQuery.trim().isEmpty()) {
                centerFit(g, "Clear the filter or search.", sx + sw / 2, y + 24, w - 8, 0.5F, DIM);
            } else {
                centerFit(g, "Tap + Add to save this place.", sx + sw / 2, y + 24, w - 8, 0.5F, DIM);
            }
            endScroll(g, y + 36);
            return;
        }
        int rowH = 24;
        for (int i = 0; i < NavigatorUiState.view.size(); i++) {
            int ry = y;
            y += rowH + 2;
            if (ry + rowH <= viewTop || ry >= viewBottom) {
                continue;
            }
            NavigatorWaypoint wp = NavigatorUiState.view.get(i);
            String dist = NavigatorUiState.viewDist.get(i);
            String sub = NavigatorUiState.viewSub.get(i);
            roundRect(g, x, ry, w, rowH, 5, CARD);
            int color = 0xFF000000 | NavigatorWaypoint.defaultColor(wp.color);
            glyph(g, NavigatorIcons.glyph(wp.icon), x + 4, ry + 6, 12, color);
            int distW = Math.max(30, Math.min(46, (int) (tw(dist) * 0.55F) + 2));
            int nameW = w - 24 - distW - (wp.favorite ? 6 : 0);
            leftFit(g, wp.name, x + 20, ry + 3, Math.max(10, nameW), 0.68F, WHITE);
            leftFit(g, sub, x + 20, ry + 12, w - 28 - (wp.favorite ? 8 : 0), 0.5F, MUTED);
            g.textScaled(dist, x + w - 4 - tw(dist) * 0.55F, ry + 4, 0.55F, 0xFFB8D4FF);
            if (wp.favorite) {
                glyph(g, NavigatorIcons.glyph("custom"), x + w - 10, ry + 13, 8, GOLD);
            }
            addHitClipped(ACT_WP_ROW, wp.id, x, ry, x + w, ry + rowH);
        }
        endScroll(g, y);
    }

    private static void drawEdit(Gfx g, Object ui) {
        int hb = header(g, NavigatorUiState.editNew ? "Add Waypoint" : "Edit Waypoint", true, null, 0, 0);
        beginScroll(g, hb);
        int x = sx + 4;
        int w = sw - 8;
        int y = contentY(hb);
        card(g, x, y, w, 26);
        label(g, "POSITION", x + 4, y + 2, w - 8);
        leftFit(g, "X " + NavigatorUiState.editX + "  Y " + NavigatorUiState.editY + "  Z " + NavigatorUiState.editZ,
                x + 4, y + 8, w - 8, 0.7F, WHITE);
        leftFit(g, "Dimension: " + NavigatorMath.dimensionDisplayName(NavigatorUiState.editDim),
                x + 4, y + 17, w - 8, 0.5F, MUTED);
        y += 29;
        label(g, "NAME", x + 1, y, w - 2);
        y += 8;
        drawField(g, x, y, w, 18, NavigatorUiState.editName, "Waypoint name",
                NavigatorUiState.editingField == NavigatorUiState.FIELD_NAME);
        addHitClipped(ACT_FOCUS_NAME, null, x, y, x + w, y + 18);
        y += 21;
        int half = (w - 4) / 2;
        button(g, x, y, half, 17, "Save", BLUE, WHITE, ACT_SAVE_EDIT, true);
        button(g, x + half + 4, y, half, 17, "Cancel", CARD2, MUTED, ACT_CANCEL_EDIT, true);
        y += 21;

        label(g, "ICON", x + 1, y, w - 2);
        y += 8;
        int cols = 4;
        int gap = 3;
        int cellW = (w - (cols - 1) * gap) / cols;
        int cellH = 25;
        for (int i = 0; i < NavigatorIcons.IDS.length; i++) {
            int col = i % cols;
            int row = i / cols;
            int bx = x + col * (cellW + gap);
            int by = y + row * (cellH + gap);
            boolean selected = NavigatorIcons.IDS[i].equals(NavigatorUiState.editIcon);
            roundRect(g, bx, by, cellW, cellH, 4, selected ? 0xFF1F3A6B : CARD);
            if (selected) {
                roundRect(g, bx, by, cellW, 1, 0, BLUE);
                roundRect(g, bx, by + cellH - 1, cellW, 1, 0, BLUE);
            }
            int icol = 0xFF000000 | NavigatorWaypoint.defaultColor(NavigatorUiState.editColor);
            glyph(g, NavigatorIcons.GLYPHS[i], bx + (cellW - 12) / 2, by + 3, 12, icol);
            centerFit(g, NavigatorIcons.LABELS[i], bx + cellW / 2, by + 16, cellW - 2, 0.5F,
                    selected ? WHITE : MUTED);
            addHitClipped(ACT_ICON_BASE + i, null, bx, by, bx + cellW, by + cellH);
        }
        y += ((NavigatorIcons.IDS.length + cols - 1) / cols) * (cellH + gap);
        label(g, "COLOR", x + 1, y, w - 2);
        y += 8;
        int swatchW = w / NavigatorIcons.COLORS.length;
        int sy0 = y + 9;
        for (int i = 0; i < NavigatorIcons.COLORS.length; i++) {
            int cx = x + i * swatchW + swatchW / 2;
            boolean selected = NavigatorIcons.COLORS[i] == (NavigatorUiState.editColor & 0xFFFFFF);
            if (selected) {
                circle(g, cx, sy0, 8, WHITE);
            }
            circle(g, cx, sy0, 6, 0xFF000000 | NavigatorIcons.COLORS[i]);
            addHitClipped(ACT_COLOR_BASE + i, null, x + i * swatchW, y, x + (i + 1) * swatchW, y + 18);
        }
        y += 20;
        endScroll(g, y);
    }

    private static void drawNav(Gfx g, Object ui) {
        NavigatorWaypoint wp = NavigatorManager.active();
        int hb = header(g, wp == null ? "Navigator" : "Navigate", true, null, 0, 0);
        beginScroll(g, hb);
        int x = sx + 4;
        int w = sw - 8;
        int y = contentY(hb);
        if (wp == null) {
            if (NavigatorManager.lastArrivalName != null) {
                card(g, x, y, w, 60);
                centerFit(g, "Arrived!", sx + sw / 2, y + 5, w - 8, 0.8F, GREEN);
                centerFit(g, NavigatorManager.lastArrivalName, sx + sw / 2, y + 17, w - 8, 0.65F, WHITE);
                centerFit(g, "Navigation stopped automatically.", sx + sw / 2, y + 28, w - 8, 0.5F, MUTED);
                centerFit(g, "X " + NavigatorManager.lastArrivalX + " Y " + NavigatorManager.lastArrivalY
                        + " Z " + NavigatorManager.lastArrivalZ, sx + sw / 2, y + 38, w - 8, 0.5F, MUTED);
                y += 64;
                if (NavigatorManager.lastArrivalId != null
                        && NavigatorManager.byId(NavigatorManager.lastArrivalId) != null) {
                    button(g, x, y, w, 16, "Navigate Again", BLUE, WHITE, ACT_NAV_AGAIN, true);
                    y += 18;
                }
                button(g, x, y, w, 15, "Back", CARD2, WHITE, ACT_BACK, true);
                y += 15;
            } else {
                card(g, x, y, w, 36);
                centerFit(g, "No active destination.", sx + sw / 2, y + 8, w - 8, 0.65F, WHITE);
                centerFit(g, "Pick a waypoint to start.", sx + sw / 2, y + 19, w - 8, 0.5F, MUTED);
                y += 40;
                button(g, x, y, w, 15, "Back", CARD2, WHITE, ACT_BACK, true);
                y += 15;
            }
            endScroll(g, y);
            return;
        }
        // Destination card.
        card(g, x, y, w, 34);
        int color = 0xFF000000 | NavigatorWaypoint.defaultColor(wp.color);
        glyph(g, NavigatorIcons.glyph(wp.icon), x + 5, y + 10, 13, color);
        leftFit(g, wp.name, x + 22, y + 3, w - 27, 0.7F, WHITE);
        leftFit(g, "X " + wp.x + "  Y " + wp.y + "  Z " + wp.z, x + 22, y + 12, w - 27, 0.56F, MUTED);
        leftFit(g, "Dimension: " + NavigatorMath.dimensionDisplayName(wp.dimension), x + 22, y + 21,
                w - 27, 0.5F, WHITE);
        y += 37;

        if (NavigatorManager.navCrossDim) {
            card(g, x, y, w, 46);
            leftFit(g, "In another dimension", x + 5, y + 4, w - 10, 0.68F, AMBER);
            leftFit(g, "This waypoint is in " + NavigatorMath.dimensionDisplayName(wp.dimension) + ".",
                    x + 5, y + 15, w - 10, 0.56F, WHITE);
            leftFit(g, "Distances are hidden across dimensions.", x + 5, y + 24, w - 10, 0.52F, MUTED);
            leftFit(g, "Travel there before navigating.", x + 5, y + 33, w - 10, 0.52F, MUTED);
            y += 49;
            if (NavigatorMath.isNetherPair(NavigatorManager.snapshotDim, wp.dimension)) {
                boolean targetInNether = NavigatorMath.isNether(wp.dimension);
                double ex = targetInNether
                        ? Math.round(NavigatorMath.netherToOverworld(wp.x))
                        : Math.round(NavigatorMath.overworldToNether(wp.x));
                double ez = targetInNether
                        ? Math.round(NavigatorMath.netherToOverworld(wp.z))
                        : Math.round(NavigatorMath.overworldToNether(wp.z));
                card(g, x, y, w, 45);
                label(g, "ESTIMATE IN THIS DIMENSION", x + 5, y + 2, w - 10);
                leftFit(g, "X " + Long.toString((long) ex) + "  Z " + Long.toString((long) ez),
                        x + 5, y + 10, w - 10, 0.7F, WHITE);
                leftFit(g, "Y " + wp.y + " (reference)", x + 5, y + 20, w - 10, 0.52F, MUTED);
                leftFit(g, "Estimate only, not a guaranteed portal.", x + 5, y + 28, w - 10, 0.46F, AMBER);
                y += 48;
                button(g, x, y, w, 15, "Open Converter", CARD2, WHITE, ACT_NAV_CONVERT, true);
                // register with waypoint id below
                if (hitCount > 0 && HCODE[hitCount - 1] == ACT_NAV_CONVERT) {
                    HARG[hitCount - 1] = wp.id;
                }
                y += 17;
            } else {
                leftFit(g, "No standard coordinate conversion for these dimensions.",
                        x + 2, y, w - 4, 0.48F, MUTED);
                y += 12;
            }
        } else {
            // Compass.
            card(g, x, y, w, 76);
            int r = 28;
            int ccx = sx + sw / 2;
            int ccy = y + 34;
            drawCompass(g, ccx, ccy, r, NavigatorManager.heading, true, NavigatorManager.navRel, color, false);
            centerFit(g, NavigatorManager.headingLine, sx + sw / 2, y + 62, w - 8, 0.5F, MUTED);
            y += 78;

            if (NavigatorManager.navArrived) {
                roundRect(g, x, y, w, 13, 4, 0xFF1E4630);
                centerFit(g, "ARRIVED AT DESTINATION", sx + sw / 2, y + 3, w - 8, 0.55F, GREEN);
                y += 15;
            } else if (NavigatorManager.nav3d >= 0.0
                    && NavigatorManager.nav3d <= NavigatorConfig.arrivalRadius + 3.0) {
                roundRect(g, x, y, w, 13, 4, 0xFF473216);
                centerFit(g, "ALMOST THERE", sx + sw / 2, y + 3, w - 8, 0.55F, AMBER);
                y += 15;
            }

            // Distances card.
            card(g, x, y, w, 42);
            navRow(g, x, y, w, "Horizontal", NavigatorManager.navHorizText);
            navRow(g, x, y + 14, w, "Vertical", NavigatorManager.navVertText);
            navRow(g, x, y + 28, w, "Total 3D", NavigatorManager.nav3dText);
            y += 44;

            // Current position and direction.
            card(g, x, y, w, 32);
            leftFit(g, "Current: " + NavigatorManager.coordLine, x + 5, y + 3, w - 10, 0.56F, WHITE);
            leftFit(g, "Direction: " + NavigatorManager.navDirectionText, x + 5, y + 12, w - 10, 0.56F, 0xFFB8D4FF);
            leftFit(g, "Required bearing from your position", x + 5, y + 21, w - 10, 0.46F, MUTED);
            y += 34;
        }

        // Arrival radius row (always available).
        card(g, x, y, w, 32);
        label(g, "ARRIVAL RADIUS", x + 5, y + 2, w - 10);
        button(g, x + 4, y + 12, 26, 16, "-", CARD2, WHITE, ACT_RADIUS_MINUS, true);
        centerFit(g, NavigatorConfig.arrivalRadius + " blocks", sx + sw / 2, y + 16, w - 64, 0.62F, WHITE);
        button(g, x + w - 30, y + 12, 26, 16, "+", CARD2, WHITE, ACT_RADIUS_PLUS, true);
        y += 35;

        // Waypoint buttons.
        int third = (w - 8) / 3;
        String favLabel = wp.favorite ? "Favorited" : "Favorite";
        button(g, x, y, third, 15, "Edit", CARD2, WHITE, ACT_NAV_EDIT, true);
        if (hitCount > 0 && HCODE[hitCount - 1] == ACT_NAV_EDIT) {
            HARG[hitCount - 1] = wp.id;
        }
        button(g, x + third + 4, y, third, 15, favLabel, wp.favorite ? 0xFF4A3A10 : CARD2,
                wp.favorite ? GOLD : WHITE, ACT_NAV_FAV, true);
        if (hitCount > 0 && HCODE[hitCount - 1] == ACT_NAV_FAV) {
            HARG[hitCount - 1] = wp.id;
        }
        button(g, x + (third + 4) * 2, y, w - (third + 4) * 2, 15, "Delete", 0xFF4A1F1F, 0xFFFFB4B4,
                ACT_NAV_DELETE, true);
        if (hitCount > 0 && HCODE[hitCount - 1] == ACT_NAV_DELETE) {
            HARG[hitCount - 1] = wp.id;
        }
        y += 18;
        if (!NavigatorManager.navCrossDim) {
            button(g, x, y, w, 16, "Stop Navigation", CARD2, 0xFFFFB4B4, ACT_NAV_STOP, true);
            y += 16;
        } else {
            button(g, x, y, w, 16, "Stop Navigation", CARD2, 0xFFFFB4B4, ACT_NAV_STOP, true);
            y += 16;
        }
        endScroll(g, y);
    }

    private static void navRow(Gfx g, int x, int y, int w, String label, String value) {
        leftFit(g, label, x + 5, y + 3, w / 2 - 6, 0.55F, MUTED);
        String shown = value == null || value.isEmpty() ? "—" : value;
        float sc = Math.min(0.62F, (float) (w / 2 - 8) / Math.max(1, tw(shown)));
        if (sc < 0.42F) {
            sc = 0.42F;
        }
        g.textScaled(shown, x + w - 5 - tw(shown) * sc, y + 3, sc, WHITE);
    }

    private static void drawConverter(Gfx g, Object ui) {
        int hb = header(g, "Nether Converter", true, null, 0, 0);
        beginScroll(g, hb);
        int x = sx + 4;
        int w = sw - 8;
        int y = contentY(hb);
        int half = (w - 4) / 2;
        boolean toNether = NavigatorUiState.converterMode == 0;
        button(g, x, y, half, 17, "Overworld > Nether", toNether ? BLUE : CARD2, WHITE, ACT_CONV_MODE_0, true);
        button(g, x + half + 4, y, half, 17, "Nether > Overworld", toNether ? CARD2 : BLUE, WHITE, ACT_CONV_MODE_1, true);
        y += 20;
        label(g, "X", x + 1, y, half);
        label(g, "Z", x + half + 5, y, half);
        y += 8;
        drawField(g, x, y, half, 18, NavigatorUiState.convX, "X", NavigatorUiState.editingField == NavigatorUiState.FIELD_CONV_X);
        addHitClipped(ACT_FOCUS_X, null, x, y, x + half, y + 18);
        drawField(g, x + half + 4, y, half, 18, NavigatorUiState.convZ, "Z", NavigatorUiState.editingField == NavigatorUiState.FIELD_CONV_Z);
        addHitClipped(ACT_FOCUS_Z, null, x + half + 4, y, x + w, y + 18);
        y += 21;
        button(g, x, y, w, 15, "Fill from my position", CARD2, WHITE, ACT_CONV_FILL, true);
        y += 17;
        double[] result = converterResult();
        if (result != null) {
            card(g, x, y, w, 44);
            label(g, toNether ? "ESTIMATED NETHER" : "ESTIMATED OVERWORLD", x + 5, y + 2, w - 10);
            leftFit(g, "X " + NavigatorMath.formatEstimate(result[0]) + "   Z " + NavigatorMath.formatEstimate(result[1]),
                    x + 5, y + 10, w - 10, 0.78F, WHITE);
            String yRef = NavigatorManager.hasWorld ? Integer.toString(NavigatorManager.py) : "unchanged";
            leftFit(g, "Y " + yRef + " (kept as reference)", x + 5, y + 22, w - 10, 0.52F, MUTED);
            leftFit(g, "Estimate only", x + 5, y + 31, w - 10, 0.5F, AMBER);
            y += 47;
        } else {
            card(g, x, y, w, 26);
            centerFit(g, "Enter X and Z coordinates", sx + sw / 2, y + 9, w - 10, 0.6F, MUTED);
            y += 29;
        }
        leftFit(g, "Scale: 8 Overworld blocks = 1 Nether block", x + 2, y, w - 4, 0.5F, MUTED);
        y += 8;
        leftFit(g, "on the horizontal X and Z axes.", x + 2, y, w - 4, 0.5F, MUTED);
        y += 8;
        leftFit(g, "Not a guaranteed matching portal.", x + 2, y, w - 4, 0.5F, AMBER);
        y += 13;
        button(g, x, y, w, 17, "Copy coordinates", result != null ? BLUE : CARD2,
                result != null ? WHITE : DIM, ACT_CONV_COPY, true);
        y += 17;
        endScroll(g, y);
    }

    private static void drawLastDeath(Gfx g, Object ui) {
        int hb = header(g, "Last Death", true, null, 0, 0);
        beginScroll(g, hb);
        int x = sx + 4;
        int w = sw - 8;
        int y = contentY(hb);
        NavigatorWaypoint wp = NavigatorManager.death();
        if (wp == null) {
            card(g, x, y, w, 54);
            centerFit(g, "No last death recorded", sx + sw / 2, y + 7, w - 10, 0.68F, WHITE);
            centerFit(g, "in this world.", sx + sw / 2, y + 17, w - 10, 0.6F, MUTED);
            String note = NavigatorManager.deathDataUnavailable
                    ? "Death location was not available." : "It is saved here when you die.";
            centerFit(g, note, sx + sw / 2, y + 30, w - 10, 0.5F, NavigatorManager.deathDataUnavailable ? AMBER : MUTED);
            centerFit(g, "No commands or permissions needed.", sx + sw / 2, y + 40, w - 10, 0.46F, DIM);
            y += 58;
            endScroll(g, y);
            return;
        }
        card(g, x, y, w, 34);
        int color = 0xFF000000 | NavigatorWaypoint.defaultColor(wp.color);
        glyph(g, NavigatorIcons.glyph(wp.icon), x + 5, y + 10, 13, color);
        leftFit(g, "Last Death", x + 22, y + 3, w - 27, 0.7F, WHITE);
        leftFit(g, "X " + wp.x + "  Y " + wp.y + "  Z " + wp.z, x + 22, y + 12, w - 27, 0.56F, MUTED);
        leftFit(g, "Dimension: " + NavigatorMath.dimensionDisplayName(wp.dimension), x + 22, y + 21,
                w - 27, 0.5F, WHITE);
        y += 37;

        boolean same = wp.dimension.equals(NavigatorManager.snapshotDim) && NavigatorManager.hasWorld;
        if (same) {
            double h = NavigatorMath.horizontalDistance(NavigatorManager.exactX, NavigatorManager.exactZ,
                    wp.x + 0.5, wp.z + 0.5);
            double dy = wp.y - NavigatorManager.exactY;
            double d3 = Math.sqrt(h * h + dy * dy);
            float bearing = NavigatorMath.bearingDegrees(NavigatorManager.exactX, NavigatorManager.exactZ,
                    wp.x + 0.5, wp.z + 0.5);
            card(g, x, y, w, 76);
            int r = 28;
            int ccx = sx + sw / 2;
            int ccy = y + 34;
            float rel = NavigatorMath.relativeBearing(bearing, NavigatorManager.heading);
            drawCompass(g, ccx, ccy, r, NavigatorManager.heading, true, rel, color, false);
            centerFit(g, NavigatorMath.directionName(bearing) + " · " + NavigatorMath.formatBlocks(h),
                    sx + sw / 2, y + 62, w - 8, 0.52F, MUTED);
            y += 78;
            card(g, x, y, w, 42);
            navRow(g, x, y, w, "Horizontal", NavigatorMath.formatBlocks(h));
            navRow(g, x, y + 14, w, "Vertical", NavigatorMath.formatVertical(dy));
            navRow(g, x, y + 28, w, "Total 3D", NavigatorMath.formatBlocks(d3));
            y += 44;
        } else if (!NavigatorManager.hasWorld) {
            centerFit(g, "Open a world to navigate to this death.", sx + sw / 2, y + 4, w - 8, 0.52F, MUTED);
            y += 14;
        } else {
            card(g, x, y, w, 32);
            leftFit(g, "In another dimension", x + 5, y + 4, w - 10, 0.66F, AMBER);
            leftFit(g, "Distances are hidden across dimensions.", x + 5, y + 15, w - 10, 0.5F, MUTED);
            y += 35;
            if (NavigatorMath.isNetherPair(NavigatorManager.snapshotDim, wp.dimension)) {
                boolean targetInNether = NavigatorMath.isNether(wp.dimension);
                double ex = targetInNether
                        ? Math.round(NavigatorMath.netherToOverworld(wp.x))
                        : Math.round(NavigatorMath.overworldToNether(wp.x));
                double ez = targetInNether
                        ? Math.round(NavigatorMath.netherToOverworld(wp.z))
                        : Math.round(NavigatorMath.overworldToNether(wp.z));
                card(g, x, y, w, 32);
                label(g, "ESTIMATE IN THIS DIMENSION", x + 5, y + 2, w - 10);
                leftFit(g, "X " + (long) ex + "  Z " + (long) ez, x + 5, y + 10, w - 10, 0.7F, WHITE);
                leftFit(g, "Estimate only, not a guaranteed portal.", x + 5, y + 21, w - 10, 0.46F, AMBER);
                y += 35;
            }
        }
        button(g, x, y, w, 16, "Navigate to Last Death", BLUE, WHITE, ACT_DEATH_NAV, true);
        y += 18;
        button(g, x, y, w, 15, "Clear Marker", 0xFF4A1F1F, 0xFFFFB4B4, ACT_DEATH_CLEAR, true);
        y += 15;
        endScroll(g, y);
    }

    private static void drawSettings(Gfx g, Object ui) {
        int hb = header(g, "Navigator Settings", true, null, 0, 0);
        beginScroll(g, hb);
        int x = sx + 4;
        int w = sw - 8;
        int y = contentY(hb);
        card(g, x, y, w, 34);
        label(g, "ARRIVAL RADIUS", x + 5, y + 2, w - 10);
        button(g, x + 4, y + 13, 26, 17, "-", CARD2, WHITE, ACT_RADIUS_MINUS, true);
        centerFit(g, NavigatorConfig.arrivalRadius + " blocks", sx + sw / 2, y + 17, w - 64, 0.62F, WHITE);
        button(g, x + w - 30, y + 13, 26, 17, "+", CARD2, WHITE, ACT_RADIUS_PLUS, true);
        y += 37;
        settingRow(g, x, y, w, "Arrival sound", NavigatorConfig.soundOn, ACT_TOGGLE_SOUND);
        y += 22;
        settingRow(g, x, y, w, "Stop nav on arrival", NavigatorConfig.autoStop, ACT_TOGGLE_AUTOSTOP);
        y += 22;
        settingRow(g, x, y, w, "Mini compass", NavigatorConfig.miniCompass, ACT_TOGGLE_MINICOMPASS);
        y += 24;
        leftFit(g, "Settings and waypoints are stored locally", x + 2, y, w - 4, 0.48F, MUTED);
        y += 8;
        leftFit(g, "in the extension folder.", x + 2, y, w - 4, 0.48F, MUTED);
        y += 8;
        endScroll(g, y);
    }

    private static void settingRow(Gfx g, int x, int y, int w, String title, boolean on, int code) {
        card(g, x, y, w, 19);
        leftFit(g, title, x + 5, y + 5, w - 48, 0.62F, WHITE);
        String state = on ? "ON" : "OFF";
        g.textScaled(state, x + w - 5 - tw(state) * 0.6F, y + 5, 0.6F, on ? GREEN : MUTED);
        addHitClipped(code, null, x, y, x + w, y + 19);
    }

    private static void drawBackup(Gfx g, Object ui) {
        int hb = header(g, "Backups", true, null, 0, 0);
        beginScroll(g, hb);
        int x = sx + 4;
        int w = sw - 8;
        int y = contentY(hb);
        leftFit(g, "Backups stay on this device and are never uploaded.", x + 2, y, w - 4, 0.48F, MUTED);
        y += 7;
        leftFit(g, "Import replaces the waypoints of the current world.", x + 2, y, w - 4, 0.48F, DIM);
        y += 11;
        button(g, x, y, w, 17, "Export current waypoints", NavigatorManager.hasWorld ? BLUE : CARD2,
                NavigatorManager.hasWorld ? WHITE : DIM, ACT_EXPORT, true);
        y += 20;
        if (NavigatorUiState.backups.isEmpty()) {
            centerFit(g, "No backups yet.", sx + sw / 2, y + 10, w - 8, 0.62F, MUTED);
            centerFit(g, "Tap Export to create one.", sx + sw / 2, y + 21, w - 8, 0.5F, DIM);
            y += 34;
        } else {
            int rowH = 22;
            for (int i = 0; i < NavigatorUiState.backups.size(); i++) {
                int ry = y;
                y += rowH + 2;
                if (ry + rowH <= viewTop || ry >= viewBottom) {
                    continue;
                }
                roundRect(g, x, ry, w, rowH, 5, CARD);
                String name = NavigatorUiState.backupLabels.get(i);
                String meta = NavigatorUiState.backupMeta.get(i);
                leftFit(g, name, x + 5, ry + 3, w - 10, 0.58F, WHITE);
                leftFit(g, meta, x + 5, ry + 12, w - 10, 0.5F, MUTED);
                addHitClipped(ACT_BACKUP_ROW, NavigatorUiState.backups.get(i), x, ry, x + w, ry + rowH);
            }
        }
        endScroll(g, y);
    }

    private static void drawConfirm(Gfx g) {
        g.fill(sx, sy + 14, sx + sw, sy + sh - 9, 0xB0000000);
        int w = Math.min(sw - 16, 132);
        int h = 82;
        int x = sx + (sw - w) / 2;
        int y = sy + (sh - h) / 2 - 8;
        roundRect(g, x, y, w, h, 7, 0xFF22222B);
        String title;
        String body;
        String confirmLabel;
        int confirmBg = RED;
        int code = confirmCode();
        if (NavigatorUiState.confirmKind == NavigatorUiState.CONFIRM_DELETE) {
            NavigatorWaypoint wp = NavigatorManager.byId(NavigatorUiState.confirmArg);
            title = "Delete waypoint?";
            body = "Delete \"" + (wp == null ? "waypoint" : wp.name) + "\"? This cannot be undone.";
            confirmLabel = "Delete";
        } else if (NavigatorUiState.confirmKind == NavigatorUiState.CONFIRM_CLEAR_DEATH) {
            title = "Clear Last Death?";
            body = "Remove the Last Death marker from this world?";
            confirmLabel = "Clear";
        } else {
            title = "Import backup?";
            body = "Replace this world's waypoints with " + NavigatorUiState.confirmCount
                    + (NavigatorUiState.confirmCount == 1 ? " waypoint" : " waypoints") + " from the backup?";
            confirmLabel = "Import";
            confirmBg = BLUE;
        }
        centerFit(g, title, x + w / 2, y + 6, w - 12, 0.72F, WHITE);
        String[] lines = wrap(body, (int) ((w - 12) / 0.52F), 3);
        float ty = y + 19;
        for (String line : lines) {
            centerFit(g, line, x + w / 2, (int) ty, w - 12, 0.52F, MUTED);
            ty += 8.5F;
        }
        int bw = (w - 18) / 2;
        button(g, x + 6, y + h - 23, bw, 17, "Cancel", CARD2, WHITE, ACT_CANCEL_DIALOG, false);
        button(g, x + 12 + bw, y + h - 23, bw, 17, confirmLabel, confirmBg, WHITE, code, false);
    }

    private static String[] wrap(String text, int maxWidth, int maxLines) {
        java.util.ArrayList<String> lines = new java.util.ArrayList<>();
        if (text == null) {
            return new String[0];
        }
        String[] words = text.split(" ");
        StringBuilder line = new StringBuilder();
        for (String word : words) {
            String trial = line.length() == 0 ? word : line + " " + word;
            if (tw(trial) <= maxWidth || line.length() == 0) {
                line.setLength(0);
                line.append(trial);
            } else {
                lines.add(line.toString());
                line.setLength(0);
                line.append(word);
                if (lines.size() >= maxLines) {
                    break;
                }
            }
        }
        if (line.length() > 0 && lines.size() < maxLines) {
            lines.add(line.toString());
        }
        return lines.toArray(new String[0]);
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }
}
