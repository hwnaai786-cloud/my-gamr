package com.wasif.gambit.chess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** A game in progress: move history, undo, results and PGN export. */
public final class Game {
    public enum Result { ONGOING, WHITE_WINS, BLACK_WINS, DRAW }

    public enum Termination {
        NONE, CHECKMATE, STALEMATE, INSUFFICIENT_MATERIAL, THREEFOLD_REPETITION, FIFTY_MOVE_RULE,
        RESIGNATION, DRAW_AGREED, TIMEOUT, TIMEOUT_VS_INSUFFICIENT_MATERIAL
    }

    private final String startFen;
    private final Position pos;
    private final List<Move> moves = new ArrayList<>();
    private final List<String> sans = new ArrayList<>();
    private final List<Position.Undo> undos = new ArrayList<>();
    private final List<String> keys = new ArrayList<>();
    private List<Move> legalCache;
    private Result result = Result.ONGOING;
    private Termination termination = Termination.NONE;

    public Game() { this(Position.START_FEN); }

    /** Throws IllegalArgumentException with a readable message if the FEN is malformed or illegal. */
    public Game(String fen) {
        Position p = Position.fromFen(fen);
        String problem = p.validate();
        if (problem != null) throw new IllegalArgumentException(problem);
        this.pos = p;
        this.startFen = p.toFen();
        keys.add(pos.repetitionKey());
        updateStatus();
    }

    // ---------------------------------------------------------------- queries
    public Position getPosition() { return pos.copy(); }
    public String getFen() { return pos.toFen(); }
    public String getStartFen() { return startFen; }
    public boolean isWhiteToMove() { return pos.isWhiteToMove(); }
    public boolean inCheck() { return pos.inCheck(); }
    public List<Move> getMoves() { return Collections.unmodifiableList(moves); }
    public List<String> getSanMoves() { return Collections.unmodifiableList(sans); }
    public Move getLastMove() { return moves.isEmpty() ? null : moves.get(moves.size() - 1); }
    public Result getResult() { return result; }
    public Termination getTermination() { return termination; }
    public boolean isOver() { return result != Result.ONGOING; }

    public List<Move> legalMoves() {
        if (legalCache == null) legalCache = Collections.unmodifiableList(pos.legalMoves());
        return isOver() ? Collections.<Move>emptyList() : legalCache;
    }

    /** Legal moves from one square, for highlighting targets when a piece is tapped. */
    public List<Move> legalMovesFrom(int square) {
        List<Move> out = new ArrayList<>();
        for (Move m : legalMoves()) if (m.from == square) out.add(m);
        return out;
    }

    /** Position after the first `ply` moves (0 = start), for replaying games. */
    public Position positionAt(int ply) {
        Position p = Position.fromFen(startFen);
        for (int i = 0; i < ply && i < moves.size(); i++) p.makeMove(Notation.fromUci(p, moves.get(i).toUci()));
        return p;
    }

    // ---------------------------------------------------------------- playing
    /** Finds a legal move from a tap pair; promotion is a Piece type or 0. Null if illegal. */
    public Move findMove(int from, int to, int promotion) {
        for (Move m : legalMoves()) {
            if (m.from == from && m.to == to && (m.promotion == promotion || (promotion == 0 && m.promotion == Piece.QUEEN)))
                return m;
        }
        return null;
    }

    public boolean needsPromotionChoice(int from, int to) {
        for (Move m : legalMoves()) if (m.from == from && m.to == to && m.promotion != 0) return true;
        return false;
    }

    public boolean play(Move m) {
        if (m == null || isOver() || !legalMoves().contains(m)) return false;
        Move real = legalCache.get(legalCache.indexOf(m));
        sans.add(Notation.toSan(pos, real));
        undos.add(pos.makeMove(real));
        moves.add(real);
        keys.add(pos.repetitionKey());
        legalCache = null;
        updateStatus();
        return true;
    }

    public boolean playSan(String san) { return play(Notation.fromSan(pos, san)); }
    public boolean playUci(String uci) { return play(Notation.fromUci(pos, uci)); }

    /** Takes back the last move. Also clears a result, so undo works after mate, resignation or flag. */
    public boolean undo() {
        if (moves.isEmpty()) {
            if (termination == Termination.RESIGNATION || termination == Termination.DRAW_AGREED
                    || termination == Termination.TIMEOUT || termination == Termination.TIMEOUT_VS_INSUFFICIENT_MATERIAL) {
                result = Result.ONGOING; termination = Termination.NONE; updateStatus();
                return true;
            }
            return false;
        }
        int last = moves.size() - 1;
        pos.unmakeMove(moves.remove(last), undos.remove(last));
        sans.remove(last);
        keys.remove(keys.size() - 1);
        legalCache = null;
        result = Result.ONGOING; termination = Termination.NONE;
        updateStatus();
        return true;
    }

    public void resign(boolean whiteResigns) {
        if (isOver()) return;
        result = whiteResigns ? Result.BLACK_WINS : Result.WHITE_WINS;
        termination = Termination.RESIGNATION;
    }

    public void agreeDraw() {
        if (isOver()) return;
        result = Result.DRAW;
        termination = Termination.DRAW_AGREED;
    }

    /** A clock reached zero. The other side wins unless it has no way to mate. */
    public void flagFall(boolean whiteFlagged) {
        if (isOver()) return;
        if (pos.hasMatingMaterial(!whiteFlagged)) {
            result = whiteFlagged ? Result.BLACK_WINS : Result.WHITE_WINS;
            termination = Termination.TIMEOUT;
        } else {
            result = Result.DRAW;
            termination = Termination.TIMEOUT_VS_INSUFFICIENT_MATERIAL;
        }
    }

    private void updateStatus() {
        List<Move> legal = pos.legalMoves();
        legalCache = Collections.unmodifiableList(legal);
        if (legal.isEmpty()) {
            if (pos.inCheck()) {
                result = pos.isWhiteToMove() ? Result.BLACK_WINS : Result.WHITE_WINS;
                termination = Termination.CHECKMATE;
            } else { result = Result.DRAW; termination = Termination.STALEMATE; }
        } else if (pos.isInsufficientMaterial()) {
            result = Result.DRAW; termination = Termination.INSUFFICIENT_MATERIAL;
        } else if (Collections.frequency(keys, keys.get(keys.size() - 1)) >= 3) {
            result = Result.DRAW; termination = Termination.THREEFOLD_REPETITION;
        } else if (pos.getHalfmoveClock() >= 100) {
            result = Result.DRAW; termination = Termination.FIFTY_MOVE_RULE;
        }
    }

    // ---------------------------------------------------------------- PGN
    public String resultString() {
        switch (result) {
            case WHITE_WINS: return "1-0";
            case BLACK_WINS: return "0-1";
            case DRAW: return "1/2-1/2";
            default: return "*";
        }
    }

    public String toPgn(String white, String black, String date) {
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put("Event", "Wasif's Gambit game");
        tags.put("Site", "Wasif's Gambit (offline)");
        tags.put("Date", date == null ? "????.??.??" : date);
        tags.put("White", white == null ? "White" : white);
        tags.put("Black", black == null ? "Black" : black);
        tags.put("Result", resultString());
        if (termination != Termination.NONE) tags.put("Termination", termination.name().toLowerCase().replace('_', ' '));
        if (!startFen.equals(Position.START_FEN)) { tags.put("SetUp", "1"); tags.put("FEN", startFen); }
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, String> e : tags.entrySet())
            sb.append('[').append(e.getKey()).append(" \"").append(e.getValue().replace("\"", "'")).append("\"]\n");
        sb.append('\n');
        Position p = Position.fromFen(startFen);
        boolean whiteMoves = p.isWhiteToMove();
        int number = p.getFullmoveNumber();
        for (int i = 0; i < sans.size(); i++) {
            if (whiteMoves) sb.append(number).append(". ");
            else if (i == 0) sb.append(number).append("... ");
            sb.append(sans.get(i)).append(' ');
            if (!whiteMoves) number++;
            whiteMoves = !whiteMoves;
        }
        sb.append(resultString());
        return sb.toString();
    }
}
