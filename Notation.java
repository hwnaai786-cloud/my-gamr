package com.wasif.gambit.chess;

import java.util.List;

/** Standard Algebraic Notation (SAN) and UCI conversion. */
public final class Notation {
    private Notation() {}

    public static String toSan(Position pos, Move m) {
        StringBuilder sb = new StringBuilder();
        int type = Math.abs(m.piece);
        if (m.is(Move.CASTLE)) {
            sb.append(m.to > m.from ? "O-O" : "O-O-O");
        } else if (type == Piece.PAWN) {
            if (m.isCapture()) sb.append((char) ('a' + Square.file(m.from))).append('x');
            sb.append(Square.name(m.to));
            if (m.promotion != 0) sb.append('=').append(Piece.sanLetter(m.promotion));
        } else {
            sb.append(Piece.sanLetter(type));
            boolean ambiguous = false, sameFile = false, sameRank = false;
            for (Move o : pos.legalMoves()) {
                if (o.to != m.to || o.from == m.from || o.piece != m.piece) continue;
                ambiguous = true;
                if (Square.file(o.from) == Square.file(m.from)) sameFile = true;
                if (Square.rank(o.from) == Square.rank(m.from)) sameRank = true;
            }
            if (ambiguous) {
                if (!sameFile) sb.append((char) ('a' + Square.file(m.from)));
                else if (!sameRank) sb.append((char) ('1' + Square.rank(m.from)));
                else sb.append(Square.name(m.from));
            }
            if (m.isCapture()) sb.append('x');
            sb.append(Square.name(m.to));
        }
        Position.Undo u = pos.makeMove(m);
        if (pos.inCheck()) sb.append(pos.legalMoves().isEmpty() ? '#' : '+');
        pos.unmakeMove(m, u);
        return sb.toString();
    }

    /** Finds the legal move written in SAN (tolerates "0-0", missing "=", and +, #, !, ? marks). Null if none. */
    public static Move fromSan(Position pos, String san) {
        String want = clean(san);
        if (want.isEmpty()) return null;
        for (Move m : pos.legalMoves()) {
            String have = clean(toSan(pos, m));
            if (have.equals(want) || have.replace("=", "").equals(want)) return m;
        }
        return looseMatch(pos, want);
    }

    /** Fallback for over-disambiguated or loosely written SAN such as "Rad1", "Ng1-f3" or "exd6e.p.". */
    private static Move looseMatch(Position pos, String s) {
        s = s.replace("e.p.", "").replace("x", "").replace("-", "").replace(":", "");
        if (s.startsWith("O")) return null;
        int promo = 0;
        int eq = s.indexOf('=');
        if (eq >= 0 && eq + 1 < s.length()) { promo = "  NBRQ".indexOf(s.charAt(eq + 1)); s = s.substring(0, eq); }
        else if (s.length() > 2 && "NBRQ".indexOf(s.charAt(s.length() - 1)) >= 0 && Character.isDigit(s.charAt(s.length() - 2))) {
            promo = "  NBRQ".indexOf(s.charAt(s.length() - 1)); s = s.substring(0, s.length() - 1);
        }
        int type = Piece.PAWN;
        if (!s.isEmpty() && "NBRQK".indexOf(s.charAt(0)) >= 0) { type = "  NBRQK".indexOf(s.charAt(0)); s = s.substring(1); }
        if (s.length() < 2 || s.length() > 4 || promo < 0) return null;
        int to;
        try { to = Square.parse(s.substring(s.length() - 2)); } catch (IllegalArgumentException e) { return null; }
        String hint = s.substring(0, s.length() - 2);
        Move found = null;
        for (Move m : pos.legalMoves()) {
            if (Math.abs(m.piece) != type || m.to != to || m.promotion != promo) continue;
            boolean ok = true;
            for (char c : hint.toCharArray()) {
                if (c >= 'a' && c <= 'h') ok &= Square.file(m.from) == c - 'a';
                else if (c >= '1' && c <= '8') ok &= Square.rank(m.from) == c - '1';
                else ok = false;
            }
            if (!ok) continue;
            if (found != null) return null; // still ambiguous
            found = m;
        }
        return found;
    }

    /** Finds the legal move written in UCI (e.g. e2e4, e7e8q). Null if none. */
    public static Move fromUci(Position pos, String uci) {
        if (uci == null || uci.length() < 4) return null;
        try {
            int from = Square.parse(uci.substring(0, 2)), to = Square.parse(uci.substring(2, 4));
            int promo = uci.length() > 4 ? "  nbrq".indexOf(Character.toLowerCase(uci.charAt(4))) : 0;
            if (promo < 0) return null;
            for (Move m : pos.legalMoves()) if (m.from == from && m.to == to && m.promotion == promo) return m;
        } catch (IllegalArgumentException ignored) { }
        return null;
    }

    /** Converts a list of UCI moves (e.g. an engine's principal variation) to SAN from a position. */
    public static String uciLineToSan(Position start, List<String> uciMoves) {
        Position p = start.copy();
        StringBuilder sb = new StringBuilder();
        for (String uci : uciMoves) {
            Move m = fromUci(p, uci);
            if (m == null) break;
            if (p.isWhiteToMove()) sb.append(p.getFullmoveNumber()).append(". ");
            else if (sb.length() == 0) sb.append(p.getFullmoveNumber()).append("... ");
            sb.append(toSan(p, m)).append(' ');
            p.makeMove(m);
        }
        return sb.toString().trim();
    }

    private static String clean(String s) {
        return s == null ? "" : s.trim().replace("0", "O").replaceAll("[+#!?]", "");
    }
}
