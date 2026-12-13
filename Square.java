package com.wasif.gambit.chess;

/** Squares are 0..63 with a1 = 0, h1 = 7, a8 = 56, h8 = 63. */
public final class Square {
    private Square() {}

    public static int file(int sq) { return sq & 7; }

    public static int rank(int sq) { return sq >> 3; }

    public static int of(int file, int rank) {
        return (file < 0 || file > 7 || rank < 0 || rank > 7) ? -1 : rank * 8 + file;
    }

    public static boolean isLight(int sq) { return ((file(sq) + rank(sq)) & 1) == 1; }

    public static String name(int sq) { return "" + (char) ('a' + file(sq)) + (char) ('1' + rank(sq)); }

    public static int parse(String s) {
        if (s == null || s.length() != 2) throw new IllegalArgumentException("Bad square: " + s);
        int f = s.charAt(0) - 'a', r = s.charAt(1) - '1';
        int sq = of(f, r);
        if (sq < 0) throw new IllegalArgumentException("Bad square: " + s);
        return sq;
    }
}
