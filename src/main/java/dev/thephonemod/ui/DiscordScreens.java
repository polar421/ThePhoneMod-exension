package dev.thephonemod.ui;

import dev.thephonemod.Config;
import dev.thephonemod.media.WebCamera;
import dev.thephonemod.web.Safari;

abstract class DiscordScreens extends SafariScreens {
    private boolean turnedOutside;

    void drawDiscord(Gfx g) {
        Safari.discord(true);
        this.drawWeb(g);
        if (WebCamera.on()) {
            boolean wide = this.webWide();
            Symbols.circle(g, this.sx + this.sw - 5.0F, this.sy + (wide ? 5.0F : 14.0F), 3.0F, 0xFF34C759);
        }
    }

    @Override
    void go(PhoneUiBase.App next) {
        boolean was = this.app == PhoneUiBase.App.DISCORD;
        super.go(next);
        if (!was && this.app == PhoneUiBase.App.DISCORD) {
            this.turnedOutside = this.phoneTurned;
            this.phoneTurned = Config.flag("discord.across", false);
        }
    }

    @Override
    void onLeave(PhoneUiBase.App from) {
        super.onLeave(from);
        if (from == PhoneUiBase.App.DISCORD) {
            Safari.discord(false);
            this.phoneTurned = this.turnedOutside;
        }
    }

    @Override
    public void rotatePhone() {
        super.rotatePhone();
        if (this.app == PhoneUiBase.App.DISCORD) {
            Config.put("discord.across", this.phoneTurned);
        }
    }

    // links in Discord open as a Safari tab
    public void leaveDiscord() {
        if (this.app == PhoneUiBase.App.DISCORD) {
            this.go(PhoneUiBase.App.WEB);
        }
    }

    public void discordChanged(boolean has) {
        if (!has) {
            if (this.app == PhoneUiBase.App.DISCORD) {
                this.goHome();
            }

            Safari.endDiscord();
        }
    }
}
