package com.ittus.ichess;

import java.util.Random;

/**
 * Chess rules + AI for the app.
 *
 * Board: 0x88 layout, square = (row-1)*16 + (col-1). Pieces are positive for
 * white and negative for black (1 pawn .. 6 king).
 *
 * Variants: standard, Chess960 (any castling setup), King of the Hill,
 * Three-check, and Fog of War (standard rules; the fog is only visual).
 *
 * Search: iterative deepening alpha-beta with a transposition table,
 * quiescence search, check extension, killer + history move ordering,
 * repetition / 50-move draw detection. Difficulty 1..10 is controlled by
 * depth, time and root noise. A {@link Style} gives each campaign opponent
 * its own personality.
 */
final class Engine {

	// ------------------------------------------------------------ constants
	static final int STANDARD = 0, CHESS960 = 1, KING_OF_THE_HILL = 2, THREE_CHECK = 3, FOG = 4;
	static final String[] VARIANT_NAMES = { "Standard", "Chess960", "King of the Hill", "Three-check", "Fog of War" };

	static final int P = 1, N = 2, B = 3, R = 4, Q = 5, K = 6;
	static final int[] VALUE = { 0, 100, 320, 330, 500, 900, 0 };
	static final String START_FEN = "rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1";

	static final int INF = 1000000;
	static final int MATE = 100000;
	private static final int MAX_PLY = 96;
	private static final int MAX_HIST = 2048;

	private static final int[] KNIGHT = { 33, 31, 18, 14, -33, -31, -18, -14 };
	private static final int[] KING = { 1, -1, 16, -16, 17, 15, -17, -15 };
	private static final int[] DIAG = { 17, 15, -17, -15 };
	private static final int[] ORTHO = { 1, -1, 16, -16 };
	private static final int[] HILL = { 0x33, 0x34, 0x43, 0x44 }; // d4 e4 d5 e5

	// Piece-square tables from white's point of view, rank 8 first.
	private static final int[] PST_P = {
		 0,  0,  0,  0,  0,  0,  0,  0,
		50, 50, 50, 50, 50, 50, 50, 50,
		10, 10, 20, 30, 30, 20, 10, 10,
		 5,  5, 10, 25, 25, 10,  5,  5,
		 0,  0,  0, 20, 20,  0,  0,  0,
		 5, -5,-10,  0,  0,-10, -5,  5,
		 5, 10, 10,-20,-20, 10, 10,  5,
		 0,  0,  0,  0,  0,  0,  0,  0 };
	private static final int[] PST_N = {
		-50,-40,-30,-30,-30,-30,-40,-50,
		-40,-20,  0,  0,  0,  0,-20,-40,
		-30,  0, 10, 15, 15, 10,  0,-30,
		-30,  5, 15, 20, 20, 15,  5,-30,
		-30,  0, 15, 20, 20, 15,  0,-30,
		-30,  5, 10, 15, 15, 10,  5,-30,
		-40,-20,  0,  5,  5,  0,-20,-40,
		-50,-40,-30,-30,-30,-30,-40,-50 };
	private static final int[] PST_B = {
		-20,-10,-10,-10,-10,-10,-10,-20,
		-10,  0,  0,  0,  0,  0,  0,-10,
		-10,  0,  5, 10, 10,  5,  0,-10,
		-10,  5,  5, 10, 10,  5,  5,-10,
		-10,  0, 10, 10, 10, 10,  0,-10,
		-10, 10, 10, 10, 10, 10, 10,-10,
		-10,  5,  0,  0,  0,  0,  5,-10,
		-20,-10,-10,-10,-10,-10,-10,-20 };
	private static final int[] PST_R = {
		 0,  0,  0,  0,  0,  0,  0,  0,
		 5, 10, 10, 10, 10, 10, 10,  5,
		-5,  0,  0,  0,  0,  0,  0, -5,
		-5,  0,  0,  0,  0,  0,  0, -5,
		-5,  0,  0,  0,  0,  0,  0, -5,
		-5,  0,  0,  0,  0,  0,  0, -5,
		-5,  0,  0,  0,  0,  0,  0, -5,
		 0,  0,  0,  5,  5,  0,  0,  0 };
	private static final int[] PST_Q = {
		-20,-10,-10, -5, -5,-10,-10,-20,
		-10,  0,  0,  0,  0,  0,  0,-10,
		-10,  0,  5,  5,  5,  5,  0,-10,
		 -5,  0,  5,  5,  5,  5,  0, -5,
		  0,  0,  5,  5,  5,  5,  0, -5,
		-10,  5,  5,  5,  5,  5,  0,-10,
		-10,  0,  5,  0,  0,  0,  0,-10,
		-20,-10,-10, -5, -5,-10,-10,-20 };
	private static final int[] PST_K_MID = {
		-30,-40,-40,-50,-50,-40,-40,-30,
		-30,-40,-40,-50,-50,-40,-40,-30,
		-30,-40,-40,-50,-50,-40,-40,-30,
		-30,-40,-40,-50,-50,-40,-40,-30,
		-20,-30,-30,-40,-40,-30,-30,-20,
		-10,-20,-20,-20,-20,-20,-20,-10,
		 20, 20,  0,  0,  0,  0, 20, 20,
		 20, 30, 10,  0,  0, 10, 30, 20 };
	private static final int[] PST_K_END = {
		-50,-40,-30,-20,-20,-30,-40,-50,
		-30,-20,-10,  0,  0,-10,-20,-30,
		-30,-10, 20, 30, 30, 20,-10,-30,
		-30,-10, 30, 40, 40, 30,-10,-30,
		-30,-10, 30, 40, 40, 30,-10,-30,
		-30,-10, 20, 30, 30, 20,-10,-30,
		-30,-30,  0,  0,  0,  0,-30,-30,
		-50,-30,-30,-30,-30,-30,-30,-50 };
	private static final int[][] PST = { null, PST_P, PST_N, PST_B, PST_R, PST_Q, PST_K_MID };

	// Zobrist keys
	private static final long[][] Z_PIECE = new long[13][128];
	private static final long Z_SIDE;
	private static final long[] Z_CASTLE = new long[16];
	private static final long[] Z_EP = new long[8];
	private static final long[][] Z_CHECK = new long[2][4];
	static {
		Random r = new Random(0x5EEDC4E55L);
		for (int p = 0; p < 13; p++) for (int s = 0; s < 128; s++) Z_PIECE[p][s] = r.nextLong();
		Z_SIDE = r.nextLong();
		for (int i = 0; i < 16; i++) Z_CASTLE[i] = r.nextLong();
		for (int i = 0; i < 8; i++) Z_EP[i] = r.nextLong();
		for (int c = 0; c < 2; c++) for (int i = 0; i < 4; i++) Z_CHECK[c][i] = r.nextLong();
	}

	/** Personality of a campaign opponent (all zero = neutral). */
	static final class Style {
		int knight, bishop, rook, queen; // piece value adjustments (centipawns)
		int aggression;  // pieces near the enemy king
		int pawnPush;    // advanced pawns
		int kingSafety;  // pawn shield in front of own king
		int center;      // pieces/pawns on the 16 central squares
		Style() { }
		Style(int knight, int bishop, int rook, int queen, int aggression, int pawnPush, int kingSafety, int center) {
			this.knight = knight; this.bishop = bishop; this.rook = rook; this.queen = queen;
			this.aggression = aggression; this.pawnPush = pawnPush; this.kingSafety = kingSafety; this.center = center;
		}
	}

	// ------------------------------------------------------------ state
	final int[] b = new int[128];
	int variant = STANDARD;
	boolean whiteToMove = true;
	int castle;                                   // 1 W O-O, 2 W O-O-O, 4 B O-O, 8 B O-O-O
	final int[] rookSq = { 0x07, 0x00, 0x77, 0x70 }; // castling rook origin per right
	private final int[] castleMask = new int[128];
	int ep = -1;
	int halfmove, fullmove = 1;
	int wk = 4, bk = 0x74;
	final int[] checks = new int[2];               // checks given by white [0] / black [1]
	long hash;

	// undo stack
	private final int[] uCap = new int[MAX_HIST], uCastle = new int[MAX_HIST], uEp = new int[MAX_HIST];
	private final int[] uHalf = new int[MAX_HIST], uChecks = new int[MAX_HIST];
	final long[] hashHist = new long[MAX_HIST];
	int sp;

	// search
	private final int[][] moveBuf = new int[MAX_PLY + 2][256];
	private final int[][] scoreBuf = new int[MAX_PLY + 2][256];
	private final int[][] killers = new int[MAX_PLY + 2][2];
	private int[][] history;
	private long[] ttKey;
	private int[] ttMove, ttScore;
	private byte[] ttDepth, ttFlag;
	private static final int TT_BITS = 17;
	private long nodes, deadline;
	private boolean timeUp, canTimeOut;
	volatile boolean stop;
	Style style;
	private boolean styleWhite;

	// ------------------------------------------------------------ moves
	static int move(int from, int to, int promo, int flag) { return from | (to << 7) | (promo << 14) | (flag << 17); }
	static int from(int m) { return m & 127; }
	static int to(int m) { return (m >> 7) & 127; }
	static int promo(int m) { return (m >> 14) & 7; }
	static int flag(int m) { return (m >> 17) & 7; } // 0 normal, 1 double push, 2 en passant, 3 castle

	static int row(int sq) { return (sq >> 4) + 1; }
	static int col(int sq) { return (sq & 7) + 1; }
	static int sq(int row, int col) { return (row - 1) * 16 + (col - 1); }
	static String sqName(int s) { return "" + (char) ('a' + (s & 7)) + (char) ('1' + (s >> 4)); }

	// ------------------------------------------------------------ setup

	Engine() {
		java.util.Arrays.fill(castleMask, 15);
	}

	static Engine fromFen(String fen, int variant) {
		Engine e = new Engine();
		e.variant = variant;
		String[] f = fen.trim().split("\\s+");
		String[] ranks = f[0].split("/");
		for (int i = 0; i < 8; i++) {
			int r = 8 - i, c = 1;
			for (char ch : ranks[i].toCharArray()) {
				if (Character.isDigit(ch)) { c += ch - '0'; continue; }
				int v = "pnbrqk".indexOf(Character.toLowerCase(ch)) + 1;
				int s = sq(r, c);
				e.b[s] = Character.isUpperCase(ch) ? v : -v;
				if (ch == 'K') e.wk = s;
				if (ch == 'k') e.bk = s;
				c++;
			}
		}
		e.whiteToMove = f.length < 2 || f[1].equals("w");
		e.castle = 0;
		if (f.length > 2 && !f[2].equals("-")) {
			for (char ch : f[2].toCharArray()) {
				boolean white = Character.isUpperCase(ch);
				int kingSq = white ? e.wk : e.bk;
				int rank = white ? 0 : 0x70;
				int rookPc = white ? R : -R;
				char u = Character.toUpperCase(ch);
				int rs = -1;
				if (u == 'K') {
					for (int file = 7; file > (kingSq & 7); file--) if (e.b[rank + file] == rookPc) { rs = rank + file; break; }
				} else if (u == 'Q') {
					for (int file = 0; file < (kingSq & 7); file++) if (e.b[rank + file] == rookPc) { rs = rank + file; break; }
				} else if (u >= 'A' && u <= 'H') {
					rs = rank + (u - 'A');
				}
				if (rs < 0) continue;
				boolean kingside = (rs & 7) > (kingSq & 7);
				int idx = (white ? 0 : 2) + (kingside ? 0 : 1);
				e.rookSq[idx] = rs;
				e.castle |= 1 << idx;
			}
		}
		e.ep = -1;
		if (f.length > 3 && !f[3].equals("-") && f[3].length() == 2) {
			e.ep = sq(f[3].charAt(1) - '0', f[3].charAt(0) - 'a' + 1);
		}
		if (f.length > 4) try { e.halfmove = Integer.parseInt(f[4]); } catch (NumberFormatException ignored) { }
		if (f.length > 5) try { e.fullmove = Integer.parseInt(f[5]); } catch (NumberFormatException ignored) { }
		if (variant == THREE_CHECK && f.length > 6 && f[6].startsWith("+")) {
			String[] c = f[6].substring(1).split("\\+");
			try { e.checks[0] = Integer.parseInt(c[0]); e.checks[1] = Integer.parseInt(c[1]); } catch (Exception ignored) { }
		}
		e.initCastleMask();
		e.hash = e.computeHash();
		return e;
	}

	private void initCastleMask() {
		java.util.Arrays.fill(castleMask, 15);
		if ((castle & 3) != 0) castleMask[wk] &= ~3;
		if ((castle & 12) != 0) castleMask[bk] &= ~12;
		for (int i = 0; i < 4; i++) if ((castle & (1 << i)) != 0) castleMask[rookSq[i]] &= ~(1 << i);
	}

	/** Chess960 start position number 0..959 (518 = standard). */
	static String fen960(int n) {
		char[] r = new char[8];
		int b1 = n % 4; n /= 4;
		r[b1 * 2 + 1] = 'B';
		int b2 = n % 4; n /= 4;
		r[b2 * 2] = 'B';
		int q = n % 6; n /= 6;
		placeNth(r, q, 'Q');
		int[][] kn = { {0,1},{0,2},{0,3},{0,4},{1,2},{1,3},{1,4},{2,3},{2,4},{3,4} };
		int k1 = kn[n][0], k2 = kn[n][1];
		placeNth(r, k2, 'N'); // place the later one first so the index of the first stays valid
		placeNth(r, k1, 'N');
		placeNth(r, 0, 'R');
		placeNth(r, 0, 'K');
		placeNth(r, 0, 'R');
		String white = new String(r);
		String black = white.toLowerCase();
		// Shredder-style castling: rook files
		int ra = white.indexOf('R'), rh = white.lastIndexOf('R');
		String cr = "" + (char) ('A' + rh) + (char) ('A' + ra) + (char) ('a' + rh) + (char) ('a' + ra);
		return black + "/pppppppp/8/8/8/8/PPPPPPPP/" + white + " w " + cr + " - 0 1";
	}

	private static void placeNth(char[] r, int nth, char p) {
		for (int i = 0; i < 8; i++) {
			if (r[i] == 0) {
				if (nth == 0) { r[i] = p; return; }
				nth--;
			}
		}
	}

	private static final ThreadLocal<Engine> SEARCHER = new ThreadLocal<Engine>() {
		@Override protected Engine initialValue() { return new Engine(); }
	};

	/**
	 * A per-thread engine loaded with this position. It keeps its search tables
	 * between calls, so repeated analysis (coach, reviews) does not reallocate memory.
	 */
	Engine searcher() {
		Engine s = SEARCHER.get();
		s.setPosition(this);
		return s;
	}

	/** Load another engine's position (keeps this engine's search tables). */
	void setPosition(Engine o) {
		if (ttKey != null && (o.style != style || o.variant != variant)) java.util.Arrays.fill(ttKey, 0L);
		System.arraycopy(o.b, 0, b, 0, 128);
		variant = o.variant; whiteToMove = o.whiteToMove; castle = o.castle;
		System.arraycopy(o.rookSq, 0, rookSq, 0, 4);
		System.arraycopy(o.castleMask, 0, castleMask, 0, 128);
		ep = o.ep; halfmove = o.halfmove; fullmove = o.fullmove; wk = o.wk; bk = o.bk;
		checks[0] = o.checks[0]; checks[1] = o.checks[1];
		hash = o.hash;
		System.arraycopy(o.hashHist, 0, hashHist, 0, o.sp);
		sp = o.sp;
		style = o.style;
		stop = false;
	}

	Engine copy() {
		Engine c = new Engine();
		System.arraycopy(b, 0, c.b, 0, 128);
		c.variant = variant; c.whiteToMove = whiteToMove; c.castle = castle;
		System.arraycopy(rookSq, 0, c.rookSq, 0, 4);
		System.arraycopy(castleMask, 0, c.castleMask, 0, 128);
		c.ep = ep; c.halfmove = halfmove; c.fullmove = fullmove; c.wk = wk; c.bk = bk;
		c.checks[0] = checks[0]; c.checks[1] = checks[1];
		c.hash = hash;
		System.arraycopy(hashHist, 0, c.hashHist, 0, sp);
		c.sp = sp;
		c.style = style;
		return c;
	}

	String toFen() {
		StringBuilder sb = new StringBuilder();
		for (int r = 8; r >= 1; r--) {
			int empty = 0;
			for (int c = 1; c <= 8; c++) {
				int p = b[sq(r, c)];
				if (p == 0) { empty++; continue; }
				if (empty > 0) { sb.append(empty); empty = 0; }
				char ch = " pnbrqk".charAt(Math.abs(p));
				sb.append(p > 0 ? Character.toUpperCase(ch) : ch);
			}
			if (empty > 0) sb.append(empty);
			if (r > 1) sb.append('/');
		}
		sb.append(whiteToMove ? " w " : " b ");
		if (castle == 0) sb.append('-');
		else if (variant == CHESS960) {
			for (int i = 0; i < 4; i++) if ((castle & (1 << i)) != 0)
				sb.append((char) ((i < 2 ? 'A' : 'a') + (rookSq[i] & 7)));
		} else {
			if ((castle & 1) != 0) sb.append('K');
			if ((castle & 2) != 0) sb.append('Q');
			if ((castle & 4) != 0) sb.append('k');
			if ((castle & 8) != 0) sb.append('q');
		}
		sb.append(' ').append(ep < 0 ? "-" : sqName(ep));
		sb.append(' ').append(halfmove).append(' ').append(fullmove);
		if (variant == THREE_CHECK) sb.append(" +").append(checks[0]).append('+').append(checks[1]);
		return sb.toString();
	}

	long computeHash() {
		long h = 0;
		for (int s = 0; s < 128; s++) {
			if ((s & 0x88) != 0) { s += 7; continue; }
			if (b[s] != 0) h ^= Z_PIECE[b[s] + 6][s];
		}
		if (!whiteToMove) h ^= Z_SIDE;
		h ^= Z_CASTLE[castle];
		if (ep >= 0) h ^= Z_EP[ep & 7];
		if (variant == THREE_CHECK) h ^= Z_CHECK[0][Math.min(3, checks[0])] ^ Z_CHECK[1][Math.min(3, checks[1])];
		return h;
	}

	// ------------------------------------------------------------ rules

	boolean attacked(int s, boolean byWhite) {
		int sign = byWhite ? 1 : -1;
		int t;
		if (byWhite) {
			t = s - 15; if ((t & 0x88) == 0 && b[t] == P) return true;
			t = s - 17; if ((t & 0x88) == 0 && b[t] == P) return true;
		} else {
			t = s + 15; if ((t & 0x88) == 0 && b[t] == -P) return true;
			t = s + 17; if ((t & 0x88) == 0 && b[t] == -P) return true;
		}
		for (int d : KNIGHT) { t = s + d; if ((t & 0x88) == 0 && b[t] == sign * N) return true; }
		for (int d : KING) { t = s + d; if ((t & 0x88) == 0 && b[t] == sign * K) return true; }
		for (int d : DIAG) {
			t = s + d;
			while ((t & 0x88) == 0) {
				int pc = b[t];
				if (pc != 0) { if (pc == sign * B || pc == sign * Q) return true; break; }
				t += d;
			}
		}
		for (int d : ORTHO) {
			t = s + d;
			while ((t & 0x88) == 0) {
				int pc = b[t];
				if (pc != 0) { if (pc == sign * R || pc == sign * Q) return true; break; }
				t += d;
			}
		}
		return false;
	}

	boolean inCheck() { return whiteToMove ? attacked(wk, false) : attacked(bk, true); }
	int kingSquare() { return whiteToMove ? wk : bk; }
	private boolean moverInCheck() { return whiteToMove ? attacked(bk, true) : attacked(wk, false); }

	private int gen(int[] out, boolean capsOnly) {
		int n = 0;
		final int s = whiteToMove ? 1 : -1;
		final int fwd = 16 * s;
		final int startRank = whiteToMove ? 2 : 7;
		final int promoRank = whiteToMove ? 8 : 1;
		for (int f = 0; f < 128; f++) {
			if ((f & 0x88) != 0) { f += 7; continue; }
			int pc = b[f] * s;
			if (pc <= 0) continue;
			switch (pc) {
			case P: {
				int t = f + fwd;
				if ((t & 0x88) == 0 && b[t] == 0) {
					if (row(t) == promoRank) {
						out[n++] = move(f, t, Q, 0);
						if (!capsOnly) { out[n++] = move(f, t, N, 0); out[n++] = move(f, t, R, 0); out[n++] = move(f, t, B, 0); }
					} else if (!capsOnly) {
						out[n++] = move(f, t, 0, 0);
						int t2 = t + fwd;
						if (row(f) == startRank && b[t2] == 0) out[n++] = move(f, t2, 0, 1);
					}
				}
				for (int k = -1; k <= 1; k += 2) {
					t = f + fwd + k;
					if ((t & 0x88) != 0) continue;
					if (b[t] * s < 0) {
						if (row(t) == promoRank) {
							out[n++] = move(f, t, Q, 0);
							if (!capsOnly) { out[n++] = move(f, t, N, 0); out[n++] = move(f, t, R, 0); out[n++] = move(f, t, B, 0); }
						} else out[n++] = move(f, t, 0, 0);
					} else if (t == ep && b[t] == 0) {
						out[n++] = move(f, t, 0, 2);
					}
				}
				break;
			}
			case N:
			case K: {
				int[] dirs = pc == N ? KNIGHT : KING;
				for (int d : dirs) {
					int t = f + d;
					if ((t & 0x88) != 0) continue;
					int v = b[t] * s;
					if (v > 0 || (capsOnly && v == 0)) continue;
					out[n++] = move(f, t, 0, 0);
				}
				break;
			}
			default: {
				int[] dirs = pc == B ? DIAG : pc == R ? ORTHO : KING;
				for (int d : dirs) {
					int t = f + d;
					while ((t & 0x88) == 0) {
						int v = b[t] * s;
						if (v > 0) break;
						if (v < 0) { out[n++] = move(f, t, 0, 0); break; }
						if (!capsOnly) out[n++] = move(f, t, 0, 0);
						t += d;
					}
				}
			}
			}
		}
		if (!capsOnly) n = genCastles(out, n);
		return n;
	}

	private int genCastles(int[] out, int n) {
		int side = whiteToMove ? 0 : 1;
		int bits = (castle >> (side * 2)) & 3;
		if (bits == 0) return n;
		int k = whiteToMove ? wk : bk;
		int rank = whiteToMove ? 0 : 0x70;
		int rookPc = whiteToMove ? R : -R;
		for (int i = 0; i < 2; i++) {
			if ((bits & (1 << i)) == 0) continue;
			int r = rookSq[side * 2 + i];
			if (b[r] != rookPc) continue;
			int kd = rank + (i == 0 ? 6 : 2), rd = rank + (i == 0 ? 5 : 3);
			int lo = Math.min(Math.min(k, kd), Math.min(r, rd));
			int hi = Math.max(Math.max(k, kd), Math.max(r, rd));
			boolean ok = true;
			for (int s = lo; s <= hi && ok; s++) if (s != k && s != r && b[s] != 0) ok = false;
			if (!ok) continue;
			int a = Math.min(k, kd), z = Math.max(k, kd);
			for (int s = a; s <= z && ok; s++) if (attacked(s, !whiteToMove)) ok = false;
			if (ok) out[n++] = move(k, kd, 0, 3);
		}
		return n;
	}

	void make(int m) {
		int f = from(m), t = to(m), fl = flag(m);
		int pc = b[f];
		boolean white = whiteToMove;
		hashHist[sp] = hash;
		uCastle[sp] = castle;
		uEp[sp] = ep;
		uHalf[sp] = halfmove;
		uChecks[sp] = checks[0] | (checks[1] << 4);
		long h = hash;
		if (ep >= 0) h ^= Z_EP[ep & 7];
		h ^= Z_CASTLE[castle];

		if (fl == 3) {
			int idx = (white ? 0 : 2) + ((t & 7) == 6 ? 0 : 1);
			int r = rookSq[idx];
			int rd = (white ? 0 : 0x70) + ((t & 7) == 6 ? 5 : 3);
			int rp = b[r];
			uCap[sp] = 0;
			b[f] = 0; b[r] = 0;
			b[t] = pc; b[rd] = rp;
			h ^= Z_PIECE[pc + 6][f] ^ Z_PIECE[pc + 6][t] ^ Z_PIECE[rp + 6][r] ^ Z_PIECE[rp + 6][rd];
			castle &= white ? ~3 : ~12;
			halfmove++;
		} else {
			int cap = b[t];
			int capSq = t;
			if (fl == 2) { capSq = white ? t - 16 : t + 16; cap = b[capSq]; b[capSq] = 0; }
			uCap[sp] = cap;
			if (cap != 0) h ^= Z_PIECE[cap + 6][capSq];
			b[t] = pc; b[f] = 0;
			h ^= Z_PIECE[pc + 6][f] ^ Z_PIECE[pc + 6][t];
			int pr = promo(m);
			if (pr != 0) {
				int np = white ? pr : -pr;
				b[t] = np;
				h ^= Z_PIECE[pc + 6][t] ^ Z_PIECE[np + 6][t];
			}
			halfmove = (cap != 0 || pc == P || pc == -P) ? 0 : halfmove + 1;
			castle &= castleMask[f] & castleMask[t];
		}
		if (pc == K) wk = t; else if (pc == -K) bk = t;
		ep = -1;
		if (fl == 1) {
			int e = (f + t) / 2;
			int enemyPawn = white ? -P : P;
			if (((t - 1) & 0x88) == 0 && b[t - 1] == enemyPawn || ((t + 1) & 0x88) == 0 && b[t + 1] == enemyPawn) ep = e;
		}
		if (ep >= 0) h ^= Z_EP[ep & 7];
		h ^= Z_CASTLE[castle];
		h ^= Z_SIDE;
		whiteToMove = !white;
		if (!white) fullmove++;
		if (variant == THREE_CHECK && inCheck()) {
			int side = white ? 0 : 1;
			int old = Math.min(3, checks[side]);
			checks[side]++;
			h ^= Z_CHECK[side][old] ^ Z_CHECK[side][Math.min(3, checks[side])];
		}
		hash = h;
		sp++;
	}

	void unmake(int m) {
		sp--;
		whiteToMove = !whiteToMove;
		boolean white = whiteToMove;
		if (!white) fullmove--;
		int f = from(m), t = to(m), fl = flag(m);
		if (fl == 3) {
			int idx = (white ? 0 : 2) + ((t & 7) == 6 ? 0 : 1);
			int r = rookSq[idx];
			int rd = (white ? 0 : 0x70) + ((t & 7) == 6 ? 5 : 3);
			int kp = b[t], rp = b[rd];
			b[t] = 0; b[rd] = 0;
			b[f] = kp; b[r] = rp;
			if (white) wk = f; else bk = f;
		} else {
			int pc = b[t];
			if (promo(m) != 0) pc = white ? P : -P;
			b[f] = pc;
			if (fl == 2) {
				b[t] = 0;
				b[white ? t - 16 : t + 16] = uCap[sp];
			} else {
				b[t] = uCap[sp];
			}
			if (pc == K) wk = f; else if (pc == -K) bk = f;
		}
		castle = uCastle[sp];
		ep = uEp[sp];
		halfmove = uHalf[sp];
		checks[0] = uChecks[sp] & 15;
		checks[1] = uChecks[sp] >> 4;
		hash = hashHist[sp];
	}

	/** All fully legal moves for the side to move. */
	int legalMoves(int[] out) {
		int[] tmp = new int[256];
		int n = gen(tmp, false), k = 0;
		for (int i = 0; i < n; i++) {
			make(tmp[i]);
			if (!moverInCheck()) out[k++] = tmp[i];
			unmake(tmp[i]);
		}
		return k;
	}

	/** Fog of war: squares one side can see (own pieces + every square they could move to). [row][col] */
	boolean[][] visibleFor(boolean white) {
		boolean[][] v = new boolean[9][9];
		boolean saved = whiteToMove;
		whiteToMove = white;
		int[] buf = new int[256];
		int n = gen(buf, false);
		whiteToMove = saved;
		for (int i = 0; i < n; i++) {
			int t = to(buf[i]);
			v[row(t)][col(t)] = true;
		}
		for (int s = 0; s < 128; s++) {
			if ((s & 0x88) != 0) { s += 7; continue; }
			if (b[s] != 0 && (b[s] > 0) == white) v[row(s)][col(s)] = true;
		}
		return v;
	}

	/** Winner by variant rule (KotH / three-check): 1 white, 2 black, 0 none. */
	int variantWinner() {
		if (variant == KING_OF_THE_HILL) {
			for (int h : HILL) { if (wk == h) return 1; if (bk == h) return 2; }
		} else if (variant == THREE_CHECK) {
			if (checks[0] >= 3) return 1;
			if (checks[1] >= 3) return 2;
		}
		return 0;
	}

	boolean insufficientMaterial() {
		if (variant == KING_OF_THE_HILL || variant == THREE_CHECK) return false;
		int minors = 0, bishopsColor = -1; boolean mixed = false;
		for (int s = 0; s < 128; s++) {
			if ((s & 0x88) != 0) { s += 7; continue; }
			int a = Math.abs(b[s]);
			if (a == 0 || a == K) continue;
			if (a == P || a == R || a == Q) return false;
			minors++;
			if (a == B) {
				int c = ((s >> 4) + (s & 7)) & 1;
				if (bishopsColor >= 0 && bishopsColor != c) mixed = true;
				bishopsColor = c;
			}
		}
		if (minors <= 1) return true;
		// only bishops, all on one colour
		boolean onlyBishops = true;
		for (int s = 0; s < 128; s++) {
			if ((s & 0x88) != 0) { s += 7; continue; }
			if (Math.abs(b[s]) == N) onlyBishops = false;
		}
		return onlyBishops && !mixed;
	}

	/** How many times the current position occurred before (same side to move). */
	int repetitions() {
		int count = 0;
		for (int i = sp - 2; i >= 0 && i >= sp - halfmove; i -= 2) if (hashHist[i] == hash) count++;
		return count;
	}

	// ------------------------------------------------------------ notation

	boolean isCastle960Style() { return variant == CHESS960; }

	/** UCI notation; castling as king->rook in Chess960, king->destination otherwise. */
	String uci(int m) {
		int t = to(m);
		if (flag(m) == 3 && isCastle960Style()) {
			int idx = (b[from(m)] > 0 ? 0 : 2) + ((t & 7) == 6 ? 0 : 1);
			t = rookSq[idx];
		}
		String s = sqName(from(m)) + sqName(t);
		if (promo(m) != 0) s += " pnbrqk".charAt(promo(m));
		return s;
	}

	/** Find a legal move from UCI text (accepts both castling styles). */
	int parseUci(String u) {
		if (u == null || u.length() < 4) return 0;
		int f = sq(u.charAt(1) - '0', u.charAt(0) - 'a' + 1);
		int t = sq(u.charAt(3) - '0', u.charAt(2) - 'a' + 1);
		int pr = u.length() > 4 ? " pnbrqk".indexOf(Character.toLowerCase(u.charAt(4))) : 0;
		int[] ms = new int[256];
		int n = legalMoves(ms);
		for (int i = 0; i < n; i++) {
			int m = ms[i];
			if (from(m) != f) continue;
			if (flag(m) == 3) {
				int idx = (whiteToMove ? 0 : 2) + ((to(m) & 7) == 6 ? 0 : 1);
				if (t == to(m) && !isCastle960Style() || t == rookSq[idx]) return m;
				continue;
			}
			if (to(m) == t && promo(m) == Math.max(pr, 0)) return m;
		}
		return 0;
	}

	/** Standard algebraic notation of a legal move in the current position. */
	String san(int m) {
		int[] ms = new int[256];
		int n = legalMoves(ms);
		return san(m, ms, n);
	}

	String san(int m, int[] legal, int n) {
		String s;
		int f = from(m), t = to(m);
		if (flag(m) == 3) {
			s = (t & 7) == 6 ? "O-O" : "O-O-O";
		} else {
			int pc = Math.abs(b[f]);
			boolean capture = b[t] != 0 || flag(m) == 2;
			StringBuilder sb = new StringBuilder();
			if (pc == P) {
				if (capture) sb.append((char) ('a' + (f & 7))).append('x');
				sb.append(sqName(t));
				if (promo(m) != 0) sb.append('=').append(" PNBRQK".charAt(promo(m)));
			} else {
				sb.append(" PNBRQK".charAt(pc));
				boolean sameFile = false, sameRank = false, ambiguous = false;
				for (int i = 0; i < n; i++) {
					int o = legal[i];
					if (o == m || flag(o) == 3 || to(o) != t || from(o) == f) continue;
					if (Math.abs(b[from(o)]) != pc) continue;
					ambiguous = true;
					if ((from(o) & 7) == (f & 7)) sameFile = true;
					if ((from(o) >> 4) == (f >> 4)) sameRank = true;
				}
				if (ambiguous) {
					if (!sameFile) sb.append((char) ('a' + (f & 7)));
					else if (!sameRank) sb.append((char) ('1' + (f >> 4)));
					else sb.append(sqName(f));
				}
				if (capture) sb.append('x');
				sb.append(sqName(t));
			}
			s = sb.toString();
		}
		make(m);
		if (variantWinner() != 0) s += "#";
		else if (inCheck()) {
			int[] reply = new int[256];
			s += legalMoves(reply) == 0 ? "#" : "+";
		}
		unmake(m);
		return s;
	}

	/** Parse SAN (or UCI) text to a legal move, 0 if none matches. */
	int parseMove(String text) {
		String want = cleanSan(text);
		int[] ms = new int[256];
		int n = legalMoves(ms);
		for (int i = 0; i < n; i++) if (cleanSan(san(ms[i], ms, n)).equals(want)) return ms[i];
		return parseUci(text.trim());
	}

	private static String cleanSan(String s) {
		return s.trim().replace("0-0-0", "O-O-O").replace("0-0", "O-O").replaceAll("[+#!?]", "");
	}

	// ------------------------------------------------------------ evaluation

	int evaluate() {
		int score = 0, whiteMat = 0, blackMat = 0, wbish = 0, bbish = 0, phase = 0;
		Style st = style;
		int styleSign = styleWhite ? 1 : -1;
		int enemyKing = styleWhite ? bk : wk;
		int styleScore = 0;
		for (int s = 0; s < 128; s++) {
			if ((s & 0x88) != 0) { s += 7; continue; }
			int pc = b[s];
			if (pc == 0) continue;
			int a = pc > 0 ? pc : -pc;
			int r = s >> 4, f = s & 7;
			if (a == N || a == B) phase += 1;
			else if (a == R) phase += 2;
			else if (a == Q) phase += 4;
			if (pc > 0) {
				whiteMat += VALUE[a];
				if (a != K) score += VALUE[a] + PST[a][(7 - r) * 8 + f];
				if (a == B) wbish++;
			} else {
				blackMat += VALUE[a];
				if (a != K) score -= VALUE[a] + PST[a][r * 8 + f];
				if (a == B) bbish++;
			}
			if (st != null && (pc > 0) == styleWhite && a != K) {
				switch (a) {
				case N: styleScore += st.knight; break;
				case B: styleScore += st.bishop; break;
				case R: styleScore += st.rook; break;
				case Q: styleScore += st.queen; break;
				default: break;
				}
				if (a == P) {
					int adv = styleWhite ? r - 1 : 6 - r;
					styleScore += st.pawnPush * Math.max(0, adv);
				} else {
					int d = Math.max(Math.abs(r - (enemyKing >> 4)), Math.abs(f - (enemyKing & 7)));
					if (d <= 3) styleScore += st.aggression * (4 - d);
				}
				if (r >= 2 && r <= 5 && f >= 2 && f <= 5) styleScore += st.center;
			}
		}
		if (wbish >= 2) score += 30;
		if (bbish >= 2) score -= 30;

		int wr = wk >> 4, wf = wk & 7, br = bk >> 4, bf = bk & 7;
		int mid = Math.min(phase, 24);
		int kw = (PST_K_MID[(7 - wr) * 8 + wf] * mid + PST_K_END[(7 - wr) * 8 + wf] * (24 - mid)) / 24;
		int kb = (PST_K_MID[br * 8 + bf] * mid + PST_K_END[br * 8 + bf] * (24 - mid)) / 24;
		score += kw - kb;

		if (phase <= 8 && variant != KING_OF_THE_HILL) {
			int diff = whiteMat - blackMat;
			int dist = Math.abs(wr - br) + Math.abs(wf - bf);
			if (diff >= 300) score += 10 * centerDist(br, bf) + 4 * (14 - dist);
			else if (diff <= -300) score -= 10 * centerDist(wr, wf) + 4 * (14 - dist);
		}

		if (variant == KING_OF_THE_HILL) {
			int cw = centerDist(wr, wf), cb = centerDist(br, bf);
			score += (6 - cw) * (6 - cw) * 6 - (6 - cb) * (6 - cb) * 6;
		} else if (variant == THREE_CHECK) {
			int[] bonus = { 0, 70, 220, 0 };
			score += bonus[Math.min(3, checks[0])] - bonus[Math.min(3, checks[1])];
		}

		if (st != null && st.kingSafety != 0 && phase > 8) {
			int k = styleWhite ? wk : bk;
			int fwd = styleWhite ? 16 : -16;
			int pawn = styleWhite ? P : -P;
			int shield = 0;
			for (int d = -1; d <= 1; d++) {
				int s1 = k + fwd + d;
				if ((s1 & 0x88) == 0 && b[s1] == pawn) shield++;
			}
			styleScore += st.kingSafety * shield;
		}
		score += styleSign * styleScore;
		return whiteToMove ? score : -score;
	}

	private static int centerDist(int r, int f) {
		return Math.max(3 - r, r - 4) + Math.max(3 - f, f - 4);
	}

	// ------------------------------------------------------------ search

	private void ensureTables() {
		if (ttKey == null) {
			int size = 1 << TT_BITS;
			ttKey = new long[size];
			ttMove = new int[size];
			ttScore = new int[size];
			ttDepth = new byte[size];
			ttFlag = new byte[size];
			history = new int[2][128 * 128];
		}
	}

	private static final byte EXACT = 1, LOWER = 2, UPPER = 3;

	private void ttStore(int depth, int score, byte flag, int move, int ply) {
		int i = (int) (hash & ((1 << TT_BITS) - 1));
		if (ttKey[i] == hash && ttDepth[i] > depth && flag != EXACT) return;
		if (score > MATE - 500) score += ply;
		else if (score < -MATE + 500) score -= ply;
		ttKey[i] = hash; ttMove[i] = move; ttScore[i] = score;
		ttDepth[i] = (byte) Math.min(depth, 127); ttFlag[i] = flag;
	}

	private int ttBestMove() {
		int i = (int) (hash & ((1 << TT_BITS) - 1));
		return ttKey != null && ttKey[i] == hash ? ttMove[i] : 0;
	}

	private void order(int[] moves, int[] scores, int n, int ply, int ttm) {
		int side = whiteToMove ? 0 : 1;
		for (int i = 0; i < n; i++) {
			int m = moves[i];
			int victim = b[to(m)];
			int sc;
			if (m == ttm) sc = 4000000;
			else if (victim != 0 && flag(m) != 3) sc = 1000000 + 10 * VALUE[Math.abs(victim)] - VALUE[Math.abs(b[from(m)])];
			else if (flag(m) == 2) sc = 1000000 + 9 * VALUE[P];
			else if (promo(m) != 0) sc = 900000 + VALUE[promo(m)];
			else if (m == killers[ply][0]) sc = 800000;
			else if (m == killers[ply][1]) sc = 790000;
			else sc = Math.min(700000, history[side][from(m) * 128 + to(m)]);
			scores[i] = sc;
		}
	}

	private static int pickNext(int[] moves, int[] scores, int start, int n) {
		int best = start;
		for (int i = start + 1; i < n; i++) if (scores[i] > scores[best]) best = i;
		int m = moves[best]; moves[best] = moves[start]; moves[start] = m;
		int s = scores[best]; scores[best] = scores[start]; scores[start] = s;
		return m;
	}

	private boolean checkTime() {
		if ((++nodes & 1023) == 0 && canTimeOut && (stop || System.currentTimeMillis() > deadline)) timeUp = true;
		return timeUp;
	}

	private int quiesce(int alpha, int beta, int ply) {
		if (checkTime()) return 0;
		if (variant != STANDARD && variant != CHESS960 && variant != FOG && variantWinner() != 0) return -MATE + ply;
		int stand = evaluate();
		if (ply >= MAX_PLY) return stand;
		if (stand >= beta) return stand;
		if (stand > alpha) alpha = stand;
		int[] moves = moveBuf[ply], scores = scoreBuf[ply];
		int n = gen(moves, true);
		order(moves, scores, n, ply, 0);
		for (int i = 0; i < n; i++) {
			int m = pickNext(moves, scores, i, n);
			make(m);
			if (moverInCheck()) { unmake(m); continue; }
			int sc = -quiesce(-beta, -alpha, ply + 1);
			unmake(m);
			if (timeUp) return 0;
			if (sc >= beta) return sc;
			if (sc > alpha) alpha = sc;
		}
		return alpha;
	}

	private int negamax(int depth, int alpha, int beta, int ply) {
		if (checkTime()) return 0;
		if (variant != STANDARD && variant != CHESS960 && variant != FOG && variantWinner() != 0) return -MATE + ply;
		if (ply > 0) {
			if (halfmove >= 100) return 0;
			for (int i = sp - 2; i >= 0 && i >= sp - halfmove; i -= 2) if (hashHist[i] == hash) return 0;
		}
		boolean check = inCheck();
		if (check && ply < 40) depth++;
		if (depth <= 0 || ply >= MAX_PLY) return quiesce(alpha, beta, ply);

		int alphaOrig = alpha;
		int idx = (int) (hash & ((1 << TT_BITS) - 1));
		int ttm = 0;
		if (ttKey[idx] == hash) {
			ttm = ttMove[idx];
			if (ply > 0 && ttDepth[idx] >= depth) {
				int sc = ttScore[idx];
				if (sc > MATE - 500) sc -= ply;
				else if (sc < -MATE + 500) sc += ply;
				byte fl = ttFlag[idx];
				if (fl == EXACT) return sc;
				if (fl == LOWER && sc >= beta) return sc;
				if (fl == UPPER && sc <= alpha) return sc;
			}
		}

		int[] moves = moveBuf[ply], scores = scoreBuf[ply];
		int n = gen(moves, false);
		order(moves, scores, n, ply, ttm);
		int legal = 0, best = -INF, bestMove = 0;
		int side = whiteToMove ? 0 : 1;
		for (int i = 0; i < n; i++) {
			int m = pickNext(moves, scores, i, n);
			make(m);
			if (moverInCheck()) { unmake(m); continue; }
			legal++;
			int sc = -negamax(depth - 1, -beta, -alpha, ply + 1);
			unmake(m);
			if (timeUp) return 0;
			if (sc > best) { best = sc; bestMove = m; }
			if (sc > alpha) {
				alpha = sc;
				if (alpha >= beta) {
					if (b[to(m)] == 0 && promo(m) == 0 && flag(m) != 2) {
						if (killers[ply][0] != m) { killers[ply][1] = killers[ply][0]; killers[ply][0] = m; }
						history[side][from(m) * 128 + to(m)] += depth * depth;
					}
					break;
				}
			}
		}
		if (legal == 0) return check ? -MATE + ply : 0;
		ttStore(depth, best, best <= alphaOrig ? UPPER : best >= beta ? LOWER : EXACT, bestMove, ply);
		return best;
	}

	/** Result of a search. */
	static final class Result {
		int move;     // best move
		int score;    // from the side to move's point of view
		int depth;    // completed depth
		int reply;    // expected reply to the best move (0 if unknown)
	}

	/**
	 * Iterative deepening search.
	 * @param noise  random spread added to root scores (0 = play the best move)
	 */
	Result search(int maxDepth, long timeMs, int noise, Random rnd) {
		ensureTables();
		Result res = new Result();
		int[] root = new int[256];
		int n = legalMoves(root);
		if (n == 0) { res.score = inCheck() ? -MATE : 0; return res; }
		styleWhite = whiteToMove;
		deadline = timeMs > 0 ? System.currentTimeMillis() + timeMs : Long.MAX_VALUE;
		timeUp = false;
		nodes = 0;
		int[] scores = new int[n];
		res.move = root[0];
		for (int depth = 1; depth <= maxDepth; depth++) {
			canTimeOut = depth > 1 && timeMs > 0;
			int alpha = -INF;
			int iterBest = root[0], iterBestScore = -INF;
			int[] iterScores = new int[n];
			for (int i = 0; i < n; i++) {
				int m = root[i];
				make(m);
				int sc;
				if (variant != STANDARD && variant != CHESS960 && variant != FOG && variantWinner() != 0) sc = MATE - 1;
				else if (repetitions() >= 2 || halfmove >= 100) sc = 0;
				else sc = noise > 0 ? -negamax(depth - 1, -INF, INF, 1) : -negamax(depth - 1, -INF, -alpha, 1);
				unmake(m);
				if (timeUp) break;
				iterScores[i] = sc;
				if (sc > iterBestScore) { iterBestScore = sc; iterBest = m; }
				if (sc > alpha) alpha = sc;
			}
			if (timeUp) break;
			res.move = iterBest;
			res.score = iterBestScore;
			res.depth = depth;
			sortRoot(root, iterScores, n);
			System.arraycopy(iterScores, 0, scores, 0, n);
			if (iterBestScore > MATE - 200) break;
		}
		if (noise > 0 && rnd != null) {
			int pick = 0, pickScore = -INF;
			for (int i = 0; i < n; i++) {
				int noisy = scores[i] + rnd.nextInt(2 * noise + 1) - noise;
				if (noisy > pickScore) { pickScore = noisy; pick = i; }
			}
			res.move = root[pick];
			res.score = scores[pick];
		}
		make(res.move);
		int reply = ttBestMove();
		if (reply != 0) {
			int[] rs = new int[256];
			int rn = legalMoves(rs);
			boolean ok = false;
			for (int i = 0; i < rn; i++) if (rs[i] == reply) ok = true;
			if (!ok) reply = 0;
		}
		unmake(res.move);
		res.reply = reply;
		return res;
	}

	private static void sortRoot(int[] moves, int[] scores, int n) {
		for (int i = 1; i < n; i++) {
			int m = moves[i], s = scores[i], j = i - 1;
			while (j >= 0 && scores[j] < s) { moves[j + 1] = moves[j]; scores[j + 1] = scores[j]; j--; }
			moves[j + 1] = m; scores[j + 1] = s;
		}
	}

	// ------------------------------------------------------------ levels

	static final String[] LEVEL_NAMES = { "", "Novice", "Beginner", "Casual", "Learner", "Intermediate",
			"Club Player", "Advanced", "Expert", "Master", "Grandmaster" };
	/** Rough rating of each level, used for the player's estimated rating. */
	static final int[] LEVEL_RATING = { 0, 400, 600, 800, 1000, 1200, 1400, 1600, 1800, 2000, 2200 };

	//                               lvl:  1    2    3    4    5    6    7     8     9    10
	private static final int[] DEPTH =   { 0,   1,   1,   2,   2,   3,   3,   4,    5,    6,   30 };
	private static final int[] NOISE =   { 0, 350, 180,  90,  50,  25,  10,   0,    0,    0,    0 };
	private static final int[] RANDOM =  { 0,  30,  12,   5,   0,   0,   0,   0,    0,    0,    0 };
	private static final int[] TIME_MS = { 0, 300, 300, 500, 700, 900,1200,1800, 2500, 3500, 5000 };

	/**
	 * Move for the side to move at difficulty 1..10. maxTimeMs (if > 0) caps
	 * the thinking time, e.g. when playing with a clock.
	 */
	int bestMove(int level, Random rnd, long maxTimeMs) {
		level = Math.max(1, Math.min(10, level));
		int[] root = new int[256];
		int n = legalMoves(root);
		if (n == 0) return 0;
		if (n == 1) return root[0];
		if (rnd.nextInt(100) < RANDOM[level]) return root[rnd.nextInt(n)];
		long t = TIME_MS[level];
		if (maxTimeMs > 0) t = Math.min(t, maxTimeMs);
		return search(DEPTH[level], Math.max(50, t), NOISE[level], rnd).move;
	}

	int bestMove(int level, Random rnd) { return bestMove(level, rnd, 0); }

	/** Fixed-depth analysis (used by the coach and hints). */
	Result analyze(int depth, long timeMs) {
		return search(depth, timeMs, 0, null);
	}
}
