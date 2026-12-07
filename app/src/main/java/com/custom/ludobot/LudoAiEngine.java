package com.custom.ludobot;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Deterministic on-device Ludo decision engine.
 *
 * Positions are relative to each player's own start:
 * -1 = in yard, 0..51 = common track, 52..56 = home lane, 57 = finished.
 *
 * The engine never guesses an unrecognised board. The vision layer must provide
 * a complete, high-confidence BoardState before a move is executed.
 */
public final class LudoAiEngine {
    private LudoAiEngine() {}

    public static final int RED = 0;
    public static final int GREEN = 1;
    public static final int YELLOW = 2;
    public static final int BLUE = 3;

    private static final int[] START_OFFSET = {0, 13, 26, 39};
    private static final int[] SAFE_GLOBAL = {0, 8, 13, 21, 26, 34, 39, 47};

    public static final class Token {
        public final int progress;
        public Token(int progress) { this.progress = progress; }
    }

    public static final class Player {
        public final int color;
        public final Token[] tokens;
        public Player(int color, Token[] tokens) {
            this.color = color;
            this.tokens = tokens == null ? new Token[0] : tokens.clone();
        }
    }

    public static final class BoardState {
        public final int myColor;
        public final int dice;
        public final Player[] players;
        public final boolean highConfidence;

        public BoardState(int myColor, int dice, Player[] players, boolean highConfidence) {
            this.myColor = myColor;
            this.dice = dice;
            this.players = players == null ? new Player[0] : players.clone();
            this.highConfidence = highConfidence;
        }
    }

    public static final class Decision {
        public final int tokenIndex;
        public final int score;
        public final String reason;
        public final boolean safe;
        public final boolean kill;
        public final boolean finish;

        Decision(int tokenIndex, int score, String reason,
                 boolean safe, boolean kill, boolean finish) {
            this.tokenIndex = tokenIndex;
            this.score = score;
            this.reason = reason;
            this.safe = safe;
            this.kill = kill;
            this.finish = finish;
        }
    }

    /** Returns null when state is incomplete or no legal token can move. */
    public static Decision chooseMove(BoardState state) {
        if (state == null || !state.highConfidence || state.myColor < 0
                || state.myColor > 3 || state.dice < 1 || state.dice > 6
                || state.players.length != 4) return null;

        Player mine = playerFor(state, state.myColor);
        if (mine == null || mine.tokens.length != 4) return null;

        List<Decision> candidates = new ArrayList<>();
        for (int i = 0; i < mine.tokens.length; i++) {
            int old = mine.tokens[i].progress;
            int next = nextProgress(old, state.dice);
            if (next == Integer.MIN_VALUE) continue;

            boolean finish = next == 57;
            boolean safe = !finish && isSafe(state.myColor, next);
            boolean kill = !finish && !safe && countOpponentsAt(state, state.myColor, next) > 0;
            int score = 0;
            List<String> why = new ArrayList<>();

            if (finish) { score += 10000; why.add("FINISH TOKEN"); }
            if (kill) {
                int victims = countOpponentsAt(state, state.myColor, next);
                score += 7000 + victims * 500;
                why.add("KILL " + victims);
            }
            if (safe) { score += 1800; why.add("SAFE SQUARE"); }

            if (old == -1 && state.dice == 6) {
                score += 1100;
                why.add("BRING TOKEN OUT");
            }

            if (!finish) {
                int danger = threatCount(state, state.myColor, next);
                if (!safe && danger > 0) {
                    score -= danger * 850;
                    why.add("THREAT -" + danger);
                }
            }

            // Prefer useful progress, but do not let distance outweigh a kill or finish.
            score += Math.max(0, next - Math.max(old, 0)) * 8;
            if (old >= 52 && next > old) {
                score += 450;
                why.add("HOME LANE");
            }
            if (old == -1) score += 20;

            if (why.isEmpty()) why.add("ADVANCE");
            candidates.add(new Decision(i, score, join(why), safe, kill, finish));
        }

        if (candidates.isEmpty()) return null;
        Collections.sort(candidates, (a, b) -> Integer.compare(b.score, a.score));
        return candidates.get(0);
    }

    private static int nextProgress(int old, int dice) {
        if (old == 57 || old < -1 || old > 57) return Integer.MIN_VALUE;
        if (old == -1) return dice == 6 ? 0 : Integer.MIN_VALUE;
        int next = old + dice;
        return next <= 57 ? next : Integer.MIN_VALUE;
    }

    private static Player playerFor(BoardState state, int color) {
        for (Player p : state.players) if (p != null && p.color == color) return p;
        return null;
    }

    private static int globalSquare(int color, int progress) {
        if (progress < 0 || progress >= 52) return -1;
        return (START_OFFSET[color] + progress) % 52;
    }

    private static boolean isSafe(int color, int progress) {
        int square = globalSquare(color, progress);
        if (square < 0) return false;
        for (int safe : SAFE_GLOBAL) if (safe == square) return true;
        return false;
    }

    private static int countOpponentsAt(BoardState state, int myColor, int myProgress) {
        int target = globalSquare(myColor, myProgress);
        if (target < 0) return 0;
        int count = 0;
        for (Player p : state.players) {
            if (p == null || p.color == myColor) continue;
            for (Token token : p.tokens) {
                if (token != null && globalSquare(p.color, token.progress) == target) count++;
            }
        }
        return count;
    }

    private static int threatCount(BoardState state, int myColor, int myProgress) {
        int target = globalSquare(myColor, myProgress);
        if (target < 0) return 0;
        int threats = 0;
        for (Player p : state.players) {
            if (p == null || p.color == myColor) continue;
            for (Token token : p.tokens) {
                if (token == null || token.progress < 0 || token.progress >= 52) continue;
                for (int roll = 1; roll <= 6; roll++) {
                    if ((START_OFFSET[p.color] + token.progress + roll) % 52 == target) {
                        threats++;
                        break;
                    }
                }
            }
        }
        return threats;
    }

    private static String join(List<String> values) {
        StringBuilder out = new StringBuilder();
        for (String value : values) {
            if (out.length() > 0) out.append(" · ");
            out.append(value);
        }
        return out.toString();
    }
}
