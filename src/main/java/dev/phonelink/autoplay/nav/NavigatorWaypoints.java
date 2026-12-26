package dev.phonelink.autoplay.nav;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** Filtering and sorting for waypoints. Pure Java. */
public final class NavigatorWaypoints {
    private NavigatorWaypoints() {
    }

    public static List<NavigatorWaypoint> view(List<NavigatorWaypoint> source, boolean favoritesOnly,
                                               String query, boolean byDistance,
                                               double playerX, double playerZ, String playerDimension) {
        List<NavigatorWaypoint> out = new ArrayList<>();
        if (source == null) {
            return out;
        }
        String q = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (NavigatorWaypoint w : source) {
            if (w == null) {
                continue;
            }
            if (favoritesOnly && !w.favorite) {
                continue;
            }
            if (!q.isEmpty() && !w.name.toLowerCase(Locale.ROOT).contains(q)) {
                continue;
            }
            out.add(w);
        }
        if (byDistance) {
            out.sort((a, b) -> {
                double da = distanceForSort(a, playerX, playerZ, playerDimension);
                double db = distanceForSort(b, playerX, playerZ, playerDimension);
                int cmp = Double.compare(da, db);
                return cmp != 0 ? cmp : compareNames(a, b);
            });
        } else {
            out.sort(NavigatorWaypoints::compareNames);
        }
        return out;
    }

    private static int compareNames(NavigatorWaypoint a, NavigatorWaypoint b) {
        int cmp = a.name.compareToIgnoreCase(b.name);
        if (cmp != 0) {
            return cmp;
        }
        return a.id.compareTo(b.id);
    }

    public static double distanceForSort(NavigatorWaypoint w, double playerX, double playerZ, String playerDimension) {
        if (w.dimension == null || playerDimension == null || !w.dimension.equals(playerDimension)) {
            return Double.MAX_VALUE;
        }
        return NavigatorMath.horizontalDistance(playerX, playerZ, w.x + 0.5, w.z + 0.5);
    }

    public static NavigatorWaypoint findById(List<NavigatorWaypoint> list, String id) {
        if (list == null || id == null) {
            return null;
        }
        for (NavigatorWaypoint w : list) {
            if (w != null && id.equals(w.id)) {
                return w;
            }
        }
        return null;
    }

    public static NavigatorWaypoint deathWaypoint(List<NavigatorWaypoint> list) {
        if (list == null) {
            return null;
        }
        for (NavigatorWaypoint w : list) {
            if (w != null && w.death) {
                return w;
            }
        }
        return null;
    }
}
