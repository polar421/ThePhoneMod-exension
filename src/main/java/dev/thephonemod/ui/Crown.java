package dev.thephonemod.ui;

import dev.thephonemod.proto.Creators;
import java.util.UUID;
import java.util.function.ToIntFunction;

final class Crown {
    // gold, and room for the crown
    private static final String GOLD = "§r§6   ";
    private static final String[] SHAPE = {
        "o...o...o",
        "o...o...o",
        "oo.ooo.oo",
        "ooooooooo",
        "ooooooooo",
        "xxxxxxxxx"
    };

    private Crown() {
    }

    static String on(UUID id, String name) {
        return Creators.is(id) ? GOLD + name + "§r" : name;
    }

    static String bold(UUID id, String name) {
        return Creators.is(id) ? GOLD + "§l" + name + "§r" : "§l" + name;
    }

    static void draw(Gfx g, String s, float x, float y, float scale, ToIntFunction<String> width) {
        int at = s.indexOf(GOLD);
        if (at < 0) {
            return;
        }

        g.push(x + width.applyAsInt(s.substring(0, at)) * scale, y, scale);
        for (int row = 0; row < SHAPE.length; row++) {
            for (int col = 0; col < 9; col++) {
                char c = SHAPE[row].charAt(col);
                if (c != '.') {
                    g.fill(col, row + 1, col + 1, row + 2, c == 'x' ? 0xFFD08A12 : row == 0 ? 0xFFFFE58A : 0xFFFFC02E);
                }
            }
        }

        g.pop();
    }
}
