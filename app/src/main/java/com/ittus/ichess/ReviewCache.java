package com.ittus.ichess;

/** Holds the latest game review so the review screen can open instantly. */
final class ReviewCache {
	static String pgnKey;
	static Coach.Review review;

	static synchronized void put(String pgn, Coach.Review r) { pgnKey = movesOnly(pgn); review = r; }
	static synchronized Coach.Review get(String pgn) { return pgnKey != null && pgnKey.equals(movesOnly(pgn)) ? review : null; }

	private static String movesOnly(String pgn) {
		Game g = Game.fromPgn(pgn);
		return g == null ? "" : g.startFen + "|" + g.sans.toString();
	}
}
