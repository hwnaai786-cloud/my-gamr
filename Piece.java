package com.wasif.gambit.chess;

/** Pieces are ints: positive = White, negative = Black, 0 = empty square. */
public final class Piece {
    public static final int EMPTY = 0, PAWN = 1, KNIGHT = 2, BISHOP = 3, ROOK = 4, QUEEN = 5, KING = 6;

    private Piece() {}

    public static int type(int piece) { return Math.abs(piece); }

    public static boolean isWhite(int piece) { return piece > 0; }

    public static char toChar(int piece) {
        char c = " pnbrqk".charAt(Math.abs(piece));
        return piece > 0 ? Character.toUpperCase(c) : c;
    }

    public static int fromChar(char c) {
        int t = "pnbrqk".indexOf(Character.toLowerCase(c)) + 1;
        if (t == 0) throw new IllegalArgumentException("Unknown piece letter: " + c);
        return Character.isUpperCase(c) ? t : -t;
    }

    /** Letter used in SAN for a piece type (empty for pawns). */
    public static String sanLetter(int type) { return type == PAWN ? "" : String.valueOf("  NBRQK".charAt(type)); }
}
