package dev.thephonemod.ui;

import dev.thephonemod.chat.Rich;
import dev.thephonemod.media.Images;
import dev.thephonemod.net.Videos;

abstract class VideoScreens extends StreamScreens {
    void drawThumb(Gfx g, String url, int x, int y, int w, int h) {
        Images.LiveTexture t = Videos.thumb(url);
        if (t != null && t.prepare()) {
            CallScreens.cover(g, t, x, y, w, h);
        } else {
            g.fill(x, y, x + w, y + h, 0xFF1E1E24);
        }
    }

    int sideButton(Gfx g, int cx, int y, String[] icon, String label, boolean on, Runnable r) {
        circle(g, cx, y + 6, 6, on ? -1 : -2013265920);
        Icons.centered(g, icon, cx, y + 6, 8.0F, on ? 0xFF111111 : -1);
        String text = this.ellipsize(label, 44);
        int tw = (int)Math.ceil(this.font().width(text) * 0.45F);
        g.fill(cx - tw / 2 - 1, y + 14, cx + (tw + 1) / 2 + 1, y + 19, -2013265920);
        this.centeredScaled(g, text, cx, y + 15, 0.45F, -1);
        this.hit(cx - 9, y - 1, cx + 9, y + 20, r);
        return y + 26;
    }

    void shareVideo(Videos.Video v) {
        if (!v.id().matches("[A-Za-z0-9_-]{11}")) {
            this.toast("This one can't be shared");
        } else {
            this.shareInMessage(Rich.shareText('v', v.id(), v.title(), v.channel()), v.title());
        }
    }
}
