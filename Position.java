package com.wasif.gambit.chess;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static com.wasif.gambit.chess.Piece.*;

/** Mutable chess position with FEN I/O, legal move generation and make/unmake. */
public final class Position {
    public static final String START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";
    public static final int WHITE_KINGSIDE = 1, WHITE_QUEENSIDE = 2, BLACK_KINGSIDE = 4, BLACK_QUEENSIDE = 8;

    private static final int[][] KNIGHT_STEPS = {{1, 2}, {2, 1}, {2, -1}, {1, -2}, {-1, -2}, {-2, -1}, {-2, 1}, {-1, 2}};
    private static final int[][] KING_STEPS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};
    private static final int[][] ROOK_DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] BISHOP_DIRS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    private static final int[] PROMOTIONS = {QUEEN, ROOK, BISHOP, KNIGHT};
    private static final int[] CASTLE_MASK = new int[64];

    static {
        Arrays.fill(CASTLE_MASK, 15);
        CASTLE_MASK[0] &= ~WHITE_QUEENSIDE;
        CASTLE_MASK[7] &= ~WHITE_KINGSIDE;
        CASTLE_MASK[4] &= ~(WHITE_KINGSIDE | WHITE_QUEENSIDE);
        CASTLE_MASK[56] &= ~BLACK_QUEENSIDE;
        CASTLE_MASK[63] &= ~BLACK_KINGSIDE;
        CASTLE_MASK[60] &= ~(BLACK_KINGSIDE | BLACK_QUEENSIDE);
    }

    /** State needed to take a move back. */
    public static final class Undo {
        final int castling, epSquare, halfmoveClock;
        Undo(int castling, int epSquare, int halfmoveClock) {
            this.castling = castling; this.epSquare = epSquare; this.halfmoveClock = halfmoveClock;
        }
    }

    private final int[] board = new int[64];
    private boolean whiteToMove = true;
    private int castling;
    private int epSquare = -1;
    private int halfmoveClock;
    private int fullmoveNumber = 1;

    private Position() {}

    public static Position start() { return fromFen(START_FEN); }

    public Position copy() {
        Position p = new Position();
        System.arraycopy(board, 0, p.board, 0, 64);
        p.whiteToMove = whiteToMove; p.castling = castling; p.epSquare = epSquare;
        p.halfmoveClock = halfmoveClock; p.fullmoveNumber = fullmoveNumber;
        return p;
    }

    // ---------------------------------------------------------------- accessors
    public int pieceAt(int sq) { return board[sq]; }
    public boolean isWhiteToMove() { return whiteToMove; }
    public int getCastlingRights() { return castling; }
    public int getEpSquare() { return epSquare; }
    public int getHalfmoveClock() { return halfmoveClock; }
    public int getFullmoveNumber() { return fullmoveNumber; }

    // ---------------------------------------------------------------- FEN
    public static Position fromFen(String fen) {
        if (fen == null) throw new IllegalArgumentException("FEN is empty");
        String[] parts = fen.trim().split("\\s+");
        if (parts.length < 2) throw new IllegalArgumentException("FEN needs at least the board and the side to move");
        String[] ranks = parts[0].split("/");
        if (ranks.length != 8) throw new IllegalArgumentException("FEN board must have 8 ranks");
        Position p = new Position();
        for (int i = 0; i < 8; i++) {
            int r = 7 - i, f = 0;
            for (char c : ranks[i].toCharArray()) {
                if (c >= '1' && c <= '8') f += c - '0';
                else {
                    if (f > 7) throw new IllegalArgumentException("Rank " + (r + 1) + " has more than 8 squares");
                    p.board[r * 8 + f] = Piece.fromChar(c);
                    f++;
                }
            }
            if (f != 8) throw new IllegalArgumentException("Rank " + (r + 1) + " does not have exactly 8 squares");
        }
        if (parts[1].equals("w")) p.whiteToMove = true;
        else if (parts[1].equals("b")) p.whiteToMove = false;
        else throw new IllegalArgumentException("Side to move must be w or b");

        String cr = parts.length > 2 ? parts[2] : "-";
        if (!cr.equals("-")) {
            for (char c : cr.toCharArray()) {
                switch (c) {
                    case 'K': p.castling |= WHITE_KINGSIDE; break;
                    case 'Q': p.castling |= WHITE_QUEENSIDE; break;
                    case 'k': p.castling |= BLACK_KINGSIDE; break;
                    case 'q': p.castling |= BLACK_QUEENSIDE; break;
                    default: throw new IllegalArgumentException("Bad castling field: " + cr);
                }
            }
        }
        // Drop castling rights that the pieces on the board cannot support.
        if (p.board[4] != KING) p.castling &= ~(WHITE_KINGSIDE | WHITE_QUEENSIDE);
        if (p.board[7] != ROOK) p.castling &= ~WHITE_KINGSIDE;
        if (p.board[0] != ROOK) p.castling &= ~WHITE_QUEENSIDE;
        if (p.board[60] != -KING) p.castling &= ~(BLACK_KINGSIDE | BLACK_QUEENSIDE);
        if (p.board[63] != -ROOK) p.castling &= ~BLACK_KINGSIDE;
        if (p.board[56] != -ROOK) p.castling &= ~BLACK_QUEENSIDE;

        if (parts.length > 3 && !parts[3].equals("-")) {
            int ep = Square.parse(parts[3]);
            int expectedRank = p.whiteToMove ? 5 : 2;
            int pawnSq = ep + (p.whiteToMove ? -8 : 8);
            if (Square.rank(ep) == expectedRank && p.board[pawnSq] == (p.whiteToMove ? -PAWN : PAWN)) p.epSquare = ep;
        }
        try {
            if (parts.length > 4) p.halfmoveClock = Math.max(0, Integer.parseInt(parts[4]));
            if (parts.length > 5) p.fullmoveNumber = Math.max(1, Integer.parseInt(parts[5]));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Move counters in FEN must be numbers");
        }
        return p;
    }

    public String toFen() {
        StringBuilder sb = new StringBuilder();
        for (int r = 7; r >= 0; r--) {
            int empty = 0;
            for (int f = 0; f < 8; f++) {
                int pc = board[r * 8 + f];
                if (pc == 0) { empty++; continue; }
                if (empty > 0) { sb.append(empty); empty = 0; }
                sb.append(Piece.toChar(pc));
            }
            if (empty > 0) sb.append(empty);
            if (r > 0) sb.append('/');
        }
        sb.append(whiteToMove ? " w " : " b ");
        if (castling == 0) sb.append('-');
        else {
            if ((castling & WHITE_KINGSIDE) != 0) sb.append('K');
            if ((castling & WHITE_QUEENSIDE) != 0) sb.append('Q');
            if ((castling & BLACK_KINGSIDE) != 0) sb.append('k');
            if ((castling & BLACK_QUEENSIDE) != 0) sb.append('q');
        }
        sb.append(' ').append(epSquare < 0 ? "-" : Square.name(epSquare));
        sb.append(' ').append(halfmoveClock).append(' ').append(fullmoveNumber);
        return sb.toString();
    }

    /** Returns null if the position is legal to play from, otherwise a human-readable reason. */
    public String validate() {
        int wk = 0, bk = 0, wp = 0, bp = 0, wAll = 0, bAll = 0;
        for (int sq = 0; sq < 64; sq++) {
            int pc = board[sq];
            if (pc == 0) continue;
            if (pc > 0) wAll++; else bAll++;
            if (pc == KING) wk++;
            if (pc == -KING) bk++;
            if (pc == PAWN) wp++;
            if (pc == -PAWN) bp++;
            if (Math.abs(pc) == PAWN && (Square.rank(sq) == 0 || Square.rank(sq) == 7))
                return "Pawns cannot stand on the first or last rank";
        }
        if (wk != 1) return "White must have exactly one king";
        if (bk != 1) return "Black must have exactly one king";
        if (wp > 8 || bp > 8) return "A side cannot have more than 8 pawns";
        if (wAll > 16 || bAll > 16) return "A side cannot have more than 16 pieces";
        if (isAttacked(kingSquare(!whiteToMove), whiteToMove))
            return "The side not to move is in check";
        return null;
    }

    // ---------------------------------------------------------------- attacks
    public int kingSquare(boolean white) {
        int k = white ? KING : -KING;
        for (int sq = 0; sq < 64; sq++) if (board[sq] == k) return sq;
        return -1;
    }

    public boolean inCheck() {
        int k = kingSquare(whiteToMove);
        return k >= 0 && isAttacked(k, !whiteToMove);
    }

    /** Is square sq attacked by the given side? */
    public boolean isAttacked(int sq, boolean byWhite) {
        if (sq < 0) return false;
        int f = Square.file(sq), r = Square.rank(sq), s = byWhite ? 1 : -1;
        int pr = r - s;
        if (pr >= 0 && pr < 8) {
            if (f > 0 && board[pr * 8 + f - 1] == s * PAWN) return true;
            if (f < 7 && board[pr * 8 + f + 1] == s * PAWN) return true;
        }
        for (int[] d : KNIGHT_STEPS) {
            int t = Square.of(f + d[0], r + d[1]);
            if (t >= 0 && board[t] == s * KNIGHT) return true;
        }
        for (int[] d : KING_STEPS) {
            int t = Square.of(f + d[0], r + d[1]);
            if (t >= 0 && board[t] == s * KING) return true;
        }
        if (slideHits(f, r, ROOK_DIRS, s * ROOK, s * QUEEN)) return true;
        return slideHits(f, r, BISHOP_DIRS, s * BISHOP, s * QUEEN);
    }

    private boolean slideHits(int f, int r, int[][] dirs, int a, int b) {
        for (int[] d : dirs) {
            int x = f + d[0], y = r + d[1];
            while (x >= 0 && x < 8 && y >= 0 && y < 8) {
                int pc = board[y * 8 + x];
                if (pc != 0) { if (pc == a || pc == b) return true; break; }
                x += d[0]; y += d[1];
            }
        }
        return false;
    }

    // ---------------------------------------------------------------- move generation
    public List<Move> legalMoves() {
        List<Move> pseudo = new ArrayList<>(64);
        generatePseudo(pseudo);
        List<Move> legal = new ArrayList<>(pseudo.size());
        boolean us = whiteToMove;
        for (Move m : pseudo) {
            Undo u = makeMove(m);
            if (!isAttacked(kingSquare(us), !us)) legal.add(m);
            unmakeMove(m, u);
        }
        return legal;
    }

    private void generatePseudo(List<Move> out) {
        boolean w = whiteToMove;
        for (int sq = 0; sq < 64; sq++) {
            int pc = board[sq];
            if (pc == 0 || (pc > 0) != w) continue;
            int f = Square.file(sq), r = Square.rank(sq);
            switch (Math.abs(pc)) {
                case PAWN: genPawn(out, sq, pc, f, r, w); break;
                case KNIGHT: genSteps(out, sq, pc, f, r, KNIGHT_STEPS); break;
                case BISHOP: genSlides(out, sq, pc, f, r, BISHOP_DIRS); break;
                case ROOK: genSlides(out, sq, pc, f, r, ROOK_DIRS); break;
                case QUEEN: genSlides(out, sq, pc, f, r, BISHOP_DIRS); genSlides(out, sq, pc, f, r, ROOK_DIRS); break;
                case KING: genSteps(out, sq, pc, f, r, KING_STEPS); genCastles(out, sq, pc, w); break;
                default: break;
            }
        }
    }

    private void genPawn(List<Move> out, int sq, int pc, int f, int r, boolean w) {
        int dir = w ? 1 : -1, r1 = r + dir;
        if (r1 < 0 || r1 > 7) return;
        int to = r1 * 8 + f;
        if (board[to] == 0) {
            addPawn(out, sq, to, pc, 0, Move.QUIET);
            int startRank = w ? 1 : 6;
            int to2 = to + 8 * dir;
            if (r == startRank && board[to2] == 0) out.add(new Move(sq, to2, pc, 0, 0, Move.DOUBLE_PUSH));
        }
        for (int df = -1; df <= 1; df += 2) {
            int f2 = f + df;
            if (f2 < 0 || f2 > 7) continue;
            int t = r1 * 8 + f2, target = board[t];
            if (target != 0 && (target > 0) != w) addPawn(out, sq, t, pc, target, Move.CAPTURE);
            else if (t == epSquare && target == 0) out.add(new Move(sq, t, pc, -pc, 0, Move.CAPTURE | Move.EN_PASSANT));
        }
    }

    private void addPawn(List<Move> out, int from, int to, int pc, int captured, int flags) {
        int rank = Square.rank(to);
        if (rank == 0 || rank == 7) {
            for (int promo : PROMOTIONS) out.add(new Move(from, to, pc, captured, promo, flags | Move.PROMOTION));
        } else out.add(new Move(from, to, pc, captured, 0, flags));
    }

    private void genSteps(List<Move> out, int sq, int pc, int f, int r, int[][] steps) {
        for (int[] d : steps) {
            int t = Square.of(f + d[0], r + d[1]);
            if (t < 0) continue;
            int target = board[t];
            if (target == 0) out.add(new Move(sq, t, pc, 0, 0, Move.QUIET));
            else if ((target > 0) != (pc > 0)) out.add(new Move(sq, t, pc, target, 0, Move.CAPTURE));
        }
    }

    private void genSlides(List<Move> out, int sq, int pc, int f, int r, int[][] dirs) {
        for (int[] d : dirs) {
            int x = f + d[0], y = r + d[1];
            while (x >= 0 && x < 8 && y >= 0 && y < 8) {
                int t = y * 8 + x, target = board[t];
                if (target == 0) out.add(new Move(sq, t, pc, 0, 0, Move.QUIET));
                else {
                    if ((target > 0) != (pc > 0)) out.add(new Move(sq, t, pc, target, 0, Move.CAPTURE));
                    break;
                }
                x += d[0]; y += d[1];
            }
        }
    }

    private void genCastles(List<Move> out, int sq, int pc, boolean w) {
        int home = w ? 4 : 60;
        if (sq != home || castling == 0) return;
        int ks = w ? WHITE_KINGSIDE : BLACK_KINGSIDE, qs = w ? WHITE_QUEENSIDE : BLACK_QUEENSIDE;
        int rook = w ? ROOK : -ROOK;
        boolean them = !w;
        if ((castling & (ks | qs)) == 0 || isAttacked(home, them)) return;
        if ((castling & ks) != 0 && board[home + 1] == 0 && board[home + 2] == 0 && board[home + 3] == rook
                && !isAttacked(home + 1, them) && !isAttacked(home + 2, them))
            out.add(new Move(home, home + 2, pc, 0, 0, Move.CASTLE));
        if ((castling & qs) != 0 && board[home - 1] == 0 && board[home - 2] == 0 && board[home - 3] == 0
                && board[home - 4] == rook && !isAttacked(home - 1, them) && !isAttacked(home - 2, them))
            out.add(new Move(home, home - 2, pc, 0, 0, Move.CASTLE));
    }

    // ---------------------------------------------------------------- make / unmake
    /** Plays a move that came from this position's move generator. */
    public Undo makeMove(Move m) {
        Undo u = new Undo(castling, epSquare, halfmoveClock);
        board[m.from] = 0;
        board[m.to] = m.promotion != 0 ? (m.piece > 0 ? m.promotion : -m.promotion) : m.piece;
        if (m.is(Move.EN_PASSANT)) board[m.to + (m.piece > 0 ? -8 : 8)] = 0;
        if (m.is(Move.CASTLE)) {
            if (m.to > m.from) { board[m.from + 1] = board[m.from + 3]; board[m.from + 3] = 0; }
            else { board[m.from - 1] = board[m.from - 4]; board[m.from - 4] = 0; }
        }
        castling &= CASTLE_MASK[m.from] & CASTLE_MASK[m.to];
        epSquare = m.is(Move.DOUBLE_PUSH) ? (m.from + m.to) / 2 : -1;
        halfmoveClock = (Math.abs(m.piece) == PAWN || m.isCapture()) ? 0 : halfmoveClock + 1;
        if (!whiteToMove) fullmoveNumber++;
        whiteToMove = !whiteToMove;
        return u;
    }

    public void unmakeMove(Move m, Undo u) {
        whiteToMove = !whiteToMove;
        if (!whiteToMove) fullmoveNumber--;
        board[m.from] = m.piece;
        if (m.is(Move.EN_PASSANT)) {
            board[m.to] = 0;
            board[m.to + (m.piece > 0 ? -8 : 8)] = m.captured;
        } else board[m.to] = m.captured;
        if (m.is(Move.CASTLE)) {
            if (m.to > m.from) { board[m.from + 3] = board[m.from + 1]; board[m.from + 1] = 0; }
            else { board[m.from - 4] = board[m.from - 1]; board[m.from - 1] = 0; }
        }
        castling = u.castling; epSquare = u.epSquare; halfmoveClock = u.halfmoveClock;
    }

    // ---------------------------------------------------------------- draw helpers
    /** Key for threefold repetition: placement, side, castling, and en passant only if a capture is really possible. */
    public String repetitionKey() {
        StringBuilder sb = new StringBuilder(72);
        for (int pc : board) sb.append(pc == 0 ? '.' : Piece.toChar(pc));
        sb.append(whiteToMove ? 'w' : 'b').append(castling);
        if (epSquare >= 0) {
            for (Move m : legalMoves()) if (m.is(Move.EN_PASSANT)) { sb.append(Square.name(epSquare)); break; }
        }
        return sb.toString();
    }

    /** Neither side can possibly deliver mate (K v K, K+minor v K, bishops all on one colour). */
    public boolean isInsufficientMaterial() {
        int minors = 0, knights = 0, lightBishops = 0, darkBishops = 0;
        for (int sq = 0; sq < 64; sq++) {
            int t = Math.abs(board[sq]);
            if (t == PAWN || t == ROOK || t == QUEEN) return false;
            if (t == KNIGHT) { minors++; knights++; }
            if (t == BISHOP) { minors++; if (Square.isLight(sq)) lightBishops++; else darkBishops++; }
        }
        if (minors <= 1) return true;
        return knights == 0 && (lightBishops == 0 || darkBishops == 0);
    }

    /** Could this side ever mate? Used when the opponent's clock runs out. */
    public boolean hasMatingMaterial(boolean white) {
        int s = white ? 1 : -1, minors = 0, opponentPieces = 0;
        for (int pc : board) {
            if (pc == 0) continue;
            if ((pc > 0) == white) {
                int t = Math.abs(pc);
                if (t == PAWN || t == ROOK || t == QUEEN) return true;
                if (t == KNIGHT || t == BISHOP) minors++;
            } else if (pc != -s * KING) opponentPieces++;
        }
        if (minors >= 2) return true;
        return minors == 1 && opponentPieces > 0;
    }
}
