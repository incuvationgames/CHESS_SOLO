package com.ittus.ichess;

/**
 * Rates moves (Brilliant .. Blunder), explains them in one line and
 * computes accuracy, using win-percentage loss like popular chess sites.
 */
final class Coach {

	static final int BRILLIANT = 0, BEST = 1, EXCELLENT = 2, GOOD = 3, INACCURACY = 4, MISTAKE = 5, BLUNDER = 6;
	static final String[] LABEL = { "Brilliant", "Best", "Excellent", "Good", "Inaccuracy", "Mistake", "Blunder" };
	static final String[] SYMBOL = { "!!", "*", "!", "+", "?!", "?", "??" };
	static final int[] COLOR = { 0xFF26C2A3, 0xFF7FC96B, 0xFF98BC4B, 0xFF97AF8B, 0xFFF7C631, 0xFFFFA459, 0xFFE5534B };
	static final String[] PIECE_NAMES = { "", "pawn", "knight", "bishop", "rook", "queen", "king" };

	/** Analysis depth used for coaching and reviews. */
	static final int DEPTH = 5;
	static final long TIME_MS = 1200;

	static final class Verdict {
		int cls;
		String text;
		double loss;     // win% lost by this move
		double accuracy; // 0..100
		int bestMove;
		String bestSan;
		boolean isBad() { return cls >= INACCURACY; }
	}

	static double winPct(int score) {
		int cp;
		if (score > Engine.MATE - 1000) cp = 2000;
		else if (score < -Engine.MATE + 1000) cp = -2000;
		else cp = Math.max(-2000, Math.min(2000, score));
		return 50 + 50 * (2 / (1 + Math.exp(-0.00368208 * cp)) - 1);
	}

	static double accuracy(double loss) {
		return Math.max(0, Math.min(100, 103.1668 * Math.exp(-0.04354 * loss) - 3.1669));
	}

	/** Score of a position for the side to move, handling positions where the game is already over. */
	static Engine.Result analyzePosition(Engine e, int depth, long timeMs) {
		if (e.variantWinner() != 0) {
			Engine.Result r = new Engine.Result();
			r.score = -Engine.MATE; // the side that just moved has won
			return r;
		}
		if (e.repetitions() >= 2 || e.halfmove >= 100 || e.insufficientMaterial()) {
			Engine.Result r = new Engine.Result();
			r.score = 0;
			int[] ms = new int[256];
			if (e.legalMoves(ms) > 0) r.move = ms[0];
			return r;
		}
		return e.searcher().analyze(depth, timeMs);
	}

	/**
	 * Judge a move.
	 * @param before position before the move (not modified)
	 * @param played the move played
	 * @param best   analysis of the position before the move
	 * @param after  analysis of the position after the move (opponent's point of view)
	 */
	static Verdict judge(Engine before, int played, Engine.Result best, Engine.Result after) {
		Verdict v = new Verdict();
		Engine e = before.copy();
		v.bestMove = best.move;
		v.bestSan = best.move != 0 ? e.san(best.move) : "";
		int bestScore = best.score;
		int playedScore = -after.score;
		if (played == best.move) playedScore = Math.max(playedScore, bestScore);
		double wpBest = winPct(bestScore), wpPlayed = winPct(playedScore);
		v.loss = Math.max(0, wpBest - wpPlayed);
		v.accuracy = accuracy(v.loss);

		if (played == best.move || v.loss < 0.5) v.cls = BEST;
		else if (v.loss < 2) v.cls = EXCELLENT;
		else if (v.loss < 5) v.cls = GOOD;
		else if (v.loss < 10) v.cls = INACCURACY;
		else if (v.loss < 20) v.cls = MISTAKE;
		else v.cls = BLUNDER;
		if (v.cls == BEST && wpPlayed >= 50 && wpBest < 97 && isSacrifice(e, played)) v.cls = BRILLIANT;

		// explanation
		int moverPiece = Math.abs(e.b[Engine.from(played)]);
		e.make(played);
		boolean mateDelivered = false;
		int[] ms = new int[256];
		if (e.inCheck() && e.legalMoves(ms) == 0) mateDelivered = true;
		if (e.variantWinner() != 0) mateDelivered = true;
		if (v.cls <= GOOD) {
			if (mateDelivered) v.text = e.variantWinner() != 0 ? "That wins the game!" : "Checkmate!";
			else if (v.cls == BRILLIANT) v.text = "Brilliant sacrifice! The " + PIECE_NAMES[moverPiece] + " can be taken, but it works.";
			else if (v.cls == BEST) v.text = "Best move!";
			else if (v.cls == EXCELLENT) v.text = "Excellent move.";
			else v.text = "Good move. Best was " + v.bestSan + ".";
		} else {
			String text = null;
			if (after.score > Engine.MATE - 300) {
				int n = (Engine.MATE - after.score + 1) / 2;
				text = n <= 1 ? "This allows checkmate in one." : "This allows a forced checkmate in " + n + ".";
			} else if (bestScore > Engine.MATE - 300) {
				int n = (Engine.MATE - bestScore + 1) / 2;
				text = "You missed a checkmate: " + v.bestSan + (n > 1 ? " (mate in " + n + ")." : ".");
			} else if (after.move != 0 && e.b[Engine.to(after.move)] != 0 && Engine.flag(after.move) != 3) {
				int victim = Math.abs(e.b[Engine.to(after.move)]);
				text = "Your " + PIECE_NAMES[victim] + " on " + Engine.sqName(Engine.to(after.move)) + " can be captured.";
			}
			e.unmake(played);
			if (text == null && best.move != 0 && e.b[Engine.to(best.move)] != 0 && Engine.flag(best.move) != 3) {
				int victim = Math.abs(e.b[Engine.to(best.move)]);
				text = "You could have taken the " + PIECE_NAMES[victim] + " on " + Engine.sqName(Engine.to(best.move))
						+ " with " + v.bestSan + ".";
			}
			if (text == null) text = "Better was " + v.bestSan + ".";
			v.text = LABEL[v.cls] + ". " + text;
			return v;
		}
		e.unmake(played);
		return v;
	}

	/** True if the moved piece (knight or bigger) is left where the opponent can win it. */
	private static boolean isSacrifice(Engine e, int m) {
		int value = Engine.VALUE[Math.abs(e.b[Engine.from(m)])];
		if (value < Engine.VALUE[Engine.N] || Engine.promo(m) != 0) return false;
		int captured = Engine.VALUE[Math.abs(e.b[Engine.to(m)])];
		if (captured >= value) return false;
		e.make(m);
		boolean sac = false;
		int t = Engine.to(m);
		int[] ms = new int[256];
		int n = e.legalMoves(ms);
		int cheapest = Integer.MAX_VALUE;
		for (int i = 0; i < n; i++) {
			if (Engine.to(ms[i]) != t) continue;
			cheapest = Math.min(cheapest, Engine.VALUE[Math.abs(e.b[Engine.from(ms[i])])] + (Math.abs(e.b[Engine.from(ms[i])]) == Engine.K ? 10000 : 0));
		}
		if (cheapest != Integer.MAX_VALUE) {
			boolean defended = e.attacked(t, e.b[t] > 0);
			sac = !defended ? cheapest < 10000 : cheapest < value;
		}
		e.unmake(m);
		return sac;
	}

	/** Per-ply review of a finished game. */
	static final class Review {
		Verdict[] verdicts;      // one per ply
		int[] evalWhite;         // score from white's point of view after each ply (index 0 = start)
		double accuracyWhite, accuracyBlack;
		int done;                // plies analysed so far
	}

	interface Progress { void onProgress(Review r); }

	/** Analyse a whole game (slow: call from a background thread). */
	static Review review(Game g, Progress progress, java.util.concurrent.atomic.AtomicBoolean cancel) {
		int n = g.moves.size();
		Review rv = new Review();
		rv.verdicts = new Verdict[n];
		rv.evalWhite = new int[n + 1];
		Engine e = Engine.fromFen(g.startFen, g.variant);
		Engine.Result[] res = new Engine.Result[n + 1];
		res[0] = analyzePosition(e, DEPTH - 1, 600);
		rv.evalWhite[0] = e.whiteToMove ? res[0].score : -res[0].score;
		double sumW = 0, sumB = 0; int cw = 0, cb = 0;
		for (int i = 0; i < n; i++) {
			if (cancel != null && cancel.get()) return rv;
			Engine before = e.copy();
			int m = g.moves.get(i);
			e.make(m);
			int[] ms = new int[256];
			if (e.legalMoves(ms) == 0 && e.variantWinner() == 0) {
				res[i + 1] = new Engine.Result();
				res[i + 1].score = e.inCheck() ? -Engine.MATE : 0;
			} else {
				res[i + 1] = analyzePosition(e, DEPTH - 1, 600);
			}
			Verdict v = judge(before, m, res[i], res[i + 1]);
			rv.verdicts[i] = v;
			rv.evalWhite[i + 1] = e.whiteToMove ? res[i + 1].score : -res[i + 1].score;
			if (before.whiteToMove) { sumW += v.accuracy; cw++; } else { sumB += v.accuracy; cb++; }
			rv.accuracyWhite = cw == 0 ? 100 : sumW / cw;
			rv.accuracyBlack = cb == 0 ? 100 : sumB / cb;
			rv.done = i + 1;
			if (progress != null) progress.onProgress(rv);
		}
		return rv;
	}
}
