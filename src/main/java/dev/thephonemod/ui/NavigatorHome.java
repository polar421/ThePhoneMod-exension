package dev.thephonemod.ui;

import dev.phonelink.autoplay.nav.NavigatorIcons;
import dev.phonelink.autoplay.nav.NavigatorUiState;

import java.util.ArrayList;
import java.util.List;

/** Host-package helper that builds the Navigator home screen entry and recognises its launch. */
public final class NavigatorHome {
    public static final String KEY = "navigator";

    private NavigatorHome() {
    }

    public static List<?> withNavigatorApp(List<?> base) {
        List<Object> list = new ArrayList<>();
        if (base != null) {
            for (Object entry : base) {
                if (entry instanceof PhoneUi.HomeApp app && KEY.equals(app.key())) {
                    return base;
                }
                list.add(entry);
            }
        }
        list.add(new PhoneUi.HomeApp(KEY, "Navigator", NavigatorIcons.COMPASS_APP,
                0xFF0E9AA7, PhoneUiBase.App.GAMES));
        return List.copyOf(list);
    }

    public static void onLaunch(Object app) {
        if (app instanceof PhoneUi.HomeApp entry && KEY.equals(entry.key())) {
            NavigatorUiState.openFromHome();
        }
    }
}
