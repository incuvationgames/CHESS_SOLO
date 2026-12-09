package com.ittus.ichess;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

/** The bundled Lichess puzzles (CC0), sorted by rating. */
final class PuzzleDb {

	static final class Puzzle {
		final String id, fen, themes;
		final String[] moves; // UCI; moves[0] is the opponent's move, then the solution
		final int rating;
		Puzzle(String id, String fen, String[] moves, int rating, String themes) {
			this.id = id; this.fen = fen; this.moves = moves; this.rating = rating; this.themes = themes;
		}
		boolean hasTheme(String t) { return (" " + themes + " ").contains(" " + t + " "); }
	}

	/** Themed packs: {theme id, title, description}. */
	static final String[][] PACKS = {
		{ "mateIn1", "Mate in 1", "Find the checkmate" },
		{ "mateIn2", "Mate in 2", "Checkmate in two moves" },
		{ "mateIn3", "Mate in 3", "Three-move checkmates" },
		{ "backRankMate", "Back-rank Mates", "Trap the king on its first row" },
		{ "fork", "Forks", "Attack two pieces at once" },
		{ "pin", "Pins", "Freeze a piece in front of a bigger one" },
		{ "skewer", "Skewers", "Attack through a valuable piece" },
		{ "discoveredAttack", "Discovered Attacks", "Move one piece to unleash another" },
		{ "hangingPiece", "Hanging Pieces", "Grab what is left undefended" },
		{ "sacrifice", "Sacrifices", "Give material to win more" },
		{ "deflection", "Deflection", "Lure a defender away" },
		{ "advancedPawn", "Pawn Power", "Push and promote" },
		{ "defensiveMove", "Defence", "Find the only saving move" },
		{ "opening", "Opening Traps", "Punish early mistakes" },
		{ "endgame", "Endgames", "Convert with few pieces left" },
	};

	private static List<Puzzle> all;

	static synchronized List<Puzzle> load(InputStream in) throws IOException {
		if (all != null) return all;
		List<Puzzle> list = new ArrayList<Puzzle>();
		BufferedReader br = new BufferedReader(new InputStreamReader(in, "UTF-8"));
		String line;
		while ((line = br.readLine()) != null) {
			if (line.startsWith("#") || line.trim().isEmpty()) continue;
			String[] f = line.split("\\|", -1);
			if (f.length < 5) continue;
			list.add(new Puzzle(f[0], f[1], f[2].split(" "), Integer.parseInt(f[3]), f[4]));
		}
		br.close();
		all = list;
		return all;
	}

	static List<Puzzle> all() { return all; }

	static List<Puzzle> pack(String theme) {
		List<Puzzle> out = new ArrayList<Puzzle>();
		for (Puzzle p : all) if (p.hasTheme(theme)) out.add(p);
		return out;
	}

	/** Puzzle of the day: same for everyone on a given date, moderate difficulty. */
	static Puzzle daily(int day) {
		List<Puzzle> pool = new ArrayList<Puzzle>();
		for (Puzzle p : all) if (p.rating >= 900 && p.rating <= 1700) pool.add(p);
		return pool.get(new Random(day * 2654435761L).nextInt(pool.size()));
	}

	/** An unsolved puzzle near the given rating. */
	static Puzzle near(int rating, int spread, Set<String> exclude, Random rnd) {
		List<Puzzle> pool = new ArrayList<Puzzle>();
		for (int s = spread; pool.isEmpty() && s < 3000; s *= 2) {
			for (Puzzle p : all) if (Math.abs(p.rating - rating) <= s && !exclude.contains(p.id)) pool.add(p);
		}
		if (pool.isEmpty()) return all.get(rnd.nextInt(all.size()));
		return pool.get(rnd.nextInt(pool.size()));
	}
}
