package dev.phonelink.autoplay;

import dev.phonelink.autoplay.ScoreGames.GameDef;
import dev.thephonemod.games.Rhythm;
import dev.thephonemod.net.RhythmBoard;

import java.util.ArrayList;
import java.util.List;

/**
 * Online leaderboard viewing and deletion attempts.
 *
 * Keybeat is the only PhoneLink game with an online leaderboard request/submit protocol.
 * The protocol has no score-delete command, so every deletion attempt is reported as unsupported
 * and never claims that a server record was removed.
 */
public final class OnlineScores {
    public record OwnScore(String songId, String songName, boolean boardLoaded, boolean found,
                           int rank, int score, String detail, long at) {
    }

    private OnlineScores() {
    }

    public static List<OwnScore> rhythmOwnScores() {
        List<OwnScore> out = new ArrayList<>();
        for (Rhythm.Song song : Rhythm.SONGS) {
            RhythmBoard.Board board = RhythmBoard.boards.get(song.id());
            if (board == null) {
                out.add(new OwnScore(song.id(), song.name(), false, false, 0, 0,
                        "Not loaded", 0L));
                continue;
            }
            RhythmBoard.Entry you = board.you();
            if (you == null) {
                out.add(new OwnScore(song.id(), song.name(), true, false, board.yourRank(), 0,
                        "No submitted score", board.at()));
            } else {
                String detail = "Score " + String.format(java.util.Locale.ROOT, "%,d", you.score())
                        + (board.yourRank() > 0 ? " · rank " + board.yourRank() : "");
                out.add(new OwnScore(song.id(), song.name(), true, true, board.yourRank(),
                        you.score(), detail, board.at()));
            }
        }
        return out;
    }

    public static boolean rhythmAvailable() {
        try {
            return RhythmBoard.available();
        } catch (Throwable t) {
            return false;
        }
    }

    public static void refreshRhythm() {
        if (!rhythmAvailable()) {
            return;
        }
        for (Rhythm.Song song : Rhythm.SONGS) {
            try {
                RhythmBoard.request(song.id());
            } catch (Throwable ignored) {
            }
        }
    }

    public static LocalScoreManager.DeleteResult tryDeleteOnline(String gameId, String songId) {
        long now = System.currentTimeMillis();
        GameDef game = ScoreGames.byId(gameId);
        String gameName = game == null ? "Unknown game" : game.title();
        String msg;
        if (game != null && game.onlineUploadSupported()) {
            String song = songId == null ? "" : " for " + songId;
            msg = "NOT SUPPORTED: PhoneLink relay has no command to delete an online score"
                    + song + " (" + gameName + "). No online record was removed.";
        } else {
            msg = "NOT SUPPORTED: " + gameName
                    + " has no online score-delete path. No online record was removed.";
        }
        LocalScoreManager.DeleteResult result = new LocalScoreManager.DeleteResult(
                false, true, 0, 0, msg, now);
        ScorePrivacy.noteOnlineAttempt(result);
        return result;
    }

    public static LocalScoreManager.DeleteResult tryDeleteAllOnline() {
        long now = System.currentTimeMillis();
        String msg = "NOT SUPPORTED: PhoneLink relay has no score-delete command or official "
                + "account-data deletion request. 0 online scores were deleted; local scores were not changed.";
        LocalScoreManager.DeleteResult result = new LocalScoreManager.DeleteResult(
                false, true, 0, 0, msg, now);
        ScorePrivacy.noteOnlineAttempt(result);
        return result;
    }
}
