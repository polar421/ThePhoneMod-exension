package dev.thephonemod.net;

import com.google.gson.JsonObject;
import dev.thephonemod.media.Images;
import java.awt.image.BufferedImage;
import java.time.Instant;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.Map.Entry;
import net.minecraft.client.Minecraft;

public final class Videos {
    private static final Map<String, Images.LiveTexture> thumbs = new LinkedHashMap<String, Images.LiveTexture>(64, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Entry<String, Images.LiveTexture> e) {
            if (this.size() <= 60) {
                return false;
            }

            e.getValue().clear();
            return true;
        }
    };
    private static final Set<String> fetching = new HashSet<>();
    private static final Set<String> failed = new HashSet<>();
    private static int nextThumb;

    private Videos() {
    }

    public static boolean isTwitch(String id) {
        return id.startsWith("twitch:");
    }

    public static String thumbOf(JsonObject snippet) {
        JsonObject th = Web.obj(snippet, "thumbnails");

        for (String size : new String[]{"medium", "high", "default"}) {
            String u = Web.str(Web.obj(th, size), "url", "");
            if (!u.isEmpty()) {
                return u;
            }
        }

        return "";
    }

    public static String views(long n) {
        if (n < 0L) {
            return "";
        } else if (n < 1000L) {
            return n + (n == 1L ? " view" : " views");
        } else if (n < 1000000L) {
            return trim(n / 1000.0) + "K views";
        } else {
            return n < 1000000000L ? trim(n / 1000000.0) + "M views" : trim(n / 1.0E9) + "B views";
        }
    }

    private static String trim(double v) {
        return v >= 10.0 ? String.valueOf((long)v) : String.format(Locale.ROOT, "%.1f", v).replace(".0", "");
    }

    public static String age(String published) {
        try {
            long s = Math.max(0L, (System.currentTimeMillis() - Instant.parse(published).toEpochMilli()) / 1000L);
            if (s < 3600L) {
                return Math.max(1L, s / 60L) + " min ago";
            } else if (s < 86400L) {
                return s / 3600L + (s / 3600L == 1L ? " hour ago" : " hours ago");
            } else if (s < 2592000L) {
                return s / 86400L + (s / 86400L == 1L ? " day ago" : " days ago");
            } else {
                return s < 31536000L
                    ? s / 2592000L + (s / 2592000L == 1L ? " month ago" : " months ago")
                    : s / 31536000L + (s / 31536000L == 1L ? " year ago" : " years ago");
            }
        } catch (RuntimeException e) {
            return "";
        }
    }

    public static String watchUrl(String id) {
        return isTwitch(id) ? "https://www.twitch.tv/" + id.substring(7) : "https://www.youtube.com/watch?v=" + id;
    }

    public static Images.LiveTexture thumb(String url) {
        if (!url.isEmpty() && url.startsWith("https://")) {
            Images.LiveTexture t = thumbs.get(url);
            if (t != null) {
                return t.hasImage() ? t : null;
            } else if (!fetching.contains(url) && !failed.contains(url) && fetching.size() <= 6) {
                fetching.add(url);
                Images.LiveTexture tex = new Images.LiveTexture("thephonemod/thumb_" + nextThumb++, true);
                Web.bytes(url, 1048576, data -> {
                    BufferedImage img = null;

                    try {
                        if (data != null) {
                            img = Images.scaleToFit(Images.decode(data), 320, 180);
                        }
                    } catch (Exception ignored) {
                    }

                    BufferedImage done = img;
                    if (done != null) {
                        tex.set(done);
                    }

                    Minecraft.getInstance().execute(() -> {
                        fetching.remove(url);
                        if (done != null) {
                            thumbs.put(url, tex);
                        } else {
                            failed.add(url);
                        }
                    });
                });
                return null;
            } else {
                return null;
            }
        } else {
            return null;
        }
    }

    public record Video(
        String id, String title, String channel, String channelId, String published, String thumb, long views, String duration, String description
    ) {
    }
}
