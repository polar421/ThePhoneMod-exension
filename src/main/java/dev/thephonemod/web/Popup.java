package dev.thephonemod.web;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;

final class Popup {
    final String id;
    final boolean asked;
    final boolean lone;
    Tab tab;
    private final Tab opener;
    private final WebPage page;
    private final String name;
    private final String url;
    private final String origin;
    private WebPage.Frame frame;
    private List<JsonObject> waiting = new ArrayList<>();

    Popup(Tab opener, WebPage page, JsonObject o) {
        this.opener = opener;
        this.page = page;
        this.id = o.get("id").getAsString();
        this.name = o.get("name").getAsString();
        this.asked = o.get("asked").getAsBoolean();
        this.lone = o.has("lone") && o.get("lone").getAsBoolean();
        this.origin = o.get("from").getAsString();
        this.url = opener.url;
        page.frame(o.get("f").getAsString(), f -> Minecraft.getInstance().execute(() -> {
            this.frame = f;
            this.waiting.forEach(m -> page.tell(f, m));
            this.waiting = List.of();
        }));
    }

    JsonObject about() {
        return WebPage.json("id", this.lone ? "" : this.id, "name", this.lone ? "" : this.name, "url", this.url, "origin", this.origin);
    }

    private void tell(JsonObject o) {
        if (this.frame != null) {
            this.page.tell(this.frame, o);
        } else if (this.waiting.size() < 100) {
            this.waiting.add(o);
        }
    }

    void heard(Tab from, JsonObject o) {
        String k = o.get("k").getAsString();
        boolean same = o.get("from").getAsString().equals(this.origin);
        switch (k) {
            case "close" -> Safari.close(from);
            case "focus" -> Safari.show(this.opener);
            case "message" -> this.tell(o);
            case "go" -> {
                if (Address.web(o.get("url").getAsString())) {
                    this.tell(o);
                }
            }
            case "reload", "call" -> {
                if (same) {
                    this.tell(o);
                }
            }
            default -> {
            }
        }
    }

    void moved(String to) {
        this.tell(WebPage.json("k", "at", "id", this.id, "url", Address.origin(to).equals(this.origin) ? to : ""));
    }

    void closed() {
        this.tell(WebPage.json("k", "closed", "id", this.id));
        this.opener.forget(this);
    }
}
