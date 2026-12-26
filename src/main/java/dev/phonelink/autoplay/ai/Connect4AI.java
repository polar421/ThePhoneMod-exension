package dev.phonelink.autoplay.ai;

import dev.thephonemod.games.ConnectFour;

public final class Connect4AI {
    private Connect4AI() {
    }

    public static int choose(ConnectFour g, int depth) {
        if (g.winner != 0) {
            return -1;
        }
        return g.botMove(depth, null);
    }
}
