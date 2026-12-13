package com.wasif.gambit.chess;

/** Immutable move. Two moves are equal when from, to and promotion match. */
public final class Move {
    public static final int QUIET = 0, CAPTURE = 1, DOUBLE_PUSH = 2, EN_PASSANT = 4, CASTLE = 8, PROMOTION = 16;

    public final int from, to, piece, captured, promotion, flags;

    Move(int from, int to, int piece, int captured, int promotion, int flags) {
        this.from = from; this.to = to; this.piece = piece;
        this.captured = captured; this.promotion = promotion; this.flags = flags;
    }

    public boolean is(int flag) { return (flags & flag) != 0; }

    public boolean isCapture() { return is(CAPTURE); }

    /** UCI notation as used by Stockfish, e.g. e2e4, e7e8q. */
    public String toUci() {
        String s = Square.name(from) + Square.name(to);
        return promotion == 0 ? s : s + "  nbrq".charAt(promotion);
    }

    @Override public boolean equals(Object o) {
        if (!(o instanceof Move)) return false;
        Move m = (Move) o;
        return m.from == from && m.to == to && m.promotion == promotion;
    }

    @Override public int hashCode() { return (from * 64 + to) * 8 + promotion; }

    @Override public String toString() { return toUci(); }
}
