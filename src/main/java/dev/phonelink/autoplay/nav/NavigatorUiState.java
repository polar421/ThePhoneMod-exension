package dev.phonelink.autoplay.nav;

import java.util.ArrayList;
import java.util.List;

/** Screen navigation and cached list data for the Navigator UI. */
public final class NavigatorUiState {
    public enum Screen { MAIN, LIST, EDIT, NAV, CONVERTER, LAST_DEATH, SETTINGS, BACKUP }

    public static final int FIELD_NONE = 0;
    public static final int FIELD_SEARCH = 1;
    public static final int FIELD_NAME = 2;
    public static final int FIELD_CONV_X = 3;
    public static final int FIELD_CONV_Z = 4;

    public static final int CONFIRM_NONE = 0;
    public static final int CONFIRM_DELETE = 1;
    public static final int CONFIRM_CLEAR_DEATH = 2;
    public static final int CONFIRM_IMPORT = 3;

    static boolean active;
    static Screen screen = Screen.MAIN;
    private static final Screen[] BACK = new Screen[8];
    private static int backDepth;
    static int scroll;
    static int scrollMax;

    static boolean sortDistance;
    static boolean favoritesOnly;
    static boolean filterDirty = true;
    static String searchQuery = "";

    static String editId;
    static boolean editNew;
    static int editX;
    static int editY;
    static int editZ;
    static String editDim = "";
    static String editName = "";
    static String editIcon = NavigatorIcons.id(NavigatorIcons.DEFAULT_ICON);
    static int editColor = NavigatorIcons.DEFAULT_COLOR;

    static int editingField = FIELD_NONE;
    static int confirmKind = CONFIRM_NONE;
    static String confirmArg = "";
    static int confirmCount = 0;

    static final List<NavigatorWaypoint> view = new ArrayList<>();
    static final List<String> viewSub = new ArrayList<>();
    static final List<String> viewDist = new ArrayList<>();

    static final List<String> backups = new ArrayList<>();
    static final List<String> backupLabels = new ArrayList<>();
    static final List<String> backupMeta = new ArrayList<>();

    static int converterMode = 0; // 0 = Overworld to Nether, 1 = Nether to Overworld
    static String convX = "";
    static String convZ = "";

    private NavigatorUiState() {
    }

    public static boolean active() {
        return active;
    }

    public static void openFromHome() {
        active = true;
        screen = Screen.MAIN;
        backDepth = 0;
        scroll = 0;
        scrollMax = 0;
        confirmKind = CONFIRM_NONE;
        confirmArg = "";
        editingField = FIELD_NONE;
        filterDirty = true;
    }

    public static void deactivate() {
        active = false;
        screen = Screen.MAIN;
        backDepth = 0;
        scroll = 0;
        scrollMax = 0;
        confirmKind = CONFIRM_NONE;
        confirmArg = "";
        editingField = FIELD_NONE;
        filterDirty = true;
    }

    static void onWorldChanged() {
        screen = Screen.MAIN;
        backDepth = 0;
        scroll = 0;
        scrollMax = 0;
        confirmKind = CONFIRM_NONE;
        confirmArg = "";
        editingField = FIELD_NONE;
        editId = null;
        filterDirty = true;
        view.clear();
        viewSub.clear();
        viewDist.clear();
        backups.clear();
        backupLabels.clear();
        backupMeta.clear();
    }

    static void onSecond() {
        if (screen == Screen.LIST) {
            filterDirty = true;
        }
    }

    static void markDirty() {
        filterDirty = true;
    }

    static void push(Screen next) {
        if (backDepth < BACK.length) {
            BACK[backDepth++] = screen;
        }
        screen = next;
        scroll = 0;
        scrollMax = 0;
        confirmKind = CONFIRM_NONE;
        confirmArg = "";
        editingField = FIELD_NONE;
        filterDirty = true;
    }

    static void goBack() {
        if (backDepth > 0) {
            screen = BACK[--backDepth];
        } else {
            screen = Screen.MAIN;
        }
        scroll = 0;
        scrollMax = 0;
        confirmKind = CONFIRM_NONE;
        confirmArg = "";
        editingField = FIELD_NONE;
        filterDirty = true;
    }

    static void openAdd() {
        editId = null;
        editNew = true;
        editX = NavigatorManager.px;
        editY = NavigatorManager.py;
        editZ = NavigatorManager.pz;
        editDim = NavigatorManager.snapshotDim;
        editName = "";
        editIcon = NavigatorIcons.id(NavigatorIcons.DEFAULT_ICON);
        editColor = NavigatorIcons.DEFAULT_COLOR;
        editingField = FIELD_NONE;
        push(Screen.EDIT);
    }

    static void openEdit(String id) {
        NavigatorWaypoint w = NavigatorManager.byId(id);
        if (w == null) {
            return;
        }
        editId = w.id;
        editNew = false;
        editX = w.x;
        editY = w.y;
        editZ = w.z;
        editDim = w.dimension;
        editName = w.name;
        editIcon = w.icon;
        editColor = w.color;
        editingField = FIELD_NONE;
        push(Screen.EDIT);
    }

    static void refreshBackups() {
        backups.clear();
        backupLabels.clear();
        backupMeta.clear();
        List<String> files = NavigatorStore.listBackups(NavigatorManager.backupsDir());
        for (String f : files) {
            backups.add(f);
            String label = f;
            if (label.startsWith("nav-backup-")) {
                label = label.substring("nav-backup-".length());
            }
            if (label.endsWith(".txt")) {
                label = label.substring(0, label.length() - 4);
            }
            backupLabels.add(label);
            List<NavigatorWaypoint> parsed = NavigatorStore.loadBackup(NavigatorManager.backupsDir(), f);
            if (parsed == null) {
                backupMeta.add("Invalid backup");
            } else {
                backupMeta.add(parsed.size() + (parsed.size() == 1 ? " waypoint" : " waypoints"));
            }
        }
    }

    static void rebuildView() {
        view.clear();
        viewSub.clear();
        viewDist.clear();
        if (!NavigatorManager.hasWorld) {
            filterDirty = false;
            return;
        }
        List<NavigatorWaypoint> sorted = NavigatorWaypoints.view(
                NavigatorManager.waypoints,
                favoritesOnly,
                searchQuery,
                sortDistance,
                NavigatorManager.exactX,
                NavigatorManager.exactZ,
                NavigatorManager.snapshotDim);
        String dim = NavigatorManager.snapshotDim;
        double px = NavigatorManager.exactX;
        double pz = NavigatorManager.exactZ;
        for (NavigatorWaypoint w : sorted) {
            view.add(w);
            boolean cross = !w.dimension.equals(dim);
            if (cross) {
                viewSub.add("Other dimension: " + NavigatorMath.dimensionDisplayName(w.dimension));
                viewDist.add("Other dim");
            } else {
                viewSub.add("X " + w.x + " Y " + w.y + " Z " + w.z);
                double d = NavigatorMath.horizontalDistance(px, pz, w.x + 0.5, w.z + 0.5);
                viewDist.add(NavigatorMath.formatBlocks(d));
            }
        }
        filterDirty = false;
    }
}
