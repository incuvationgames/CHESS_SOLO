package com.ittus.ichess;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

import android.content.Context;
import android.content.SharedPreferences;

/**
 * Everything the app remembers about the player: settings, rating, XP and
 * level, streaks, achievements, campaign stars and puzzle progress.
 */
final class Profile {

	private static Profile instance;
	private final SharedPreferences p;

	private Profile(Context c) {
		p = c.getApplicationContext().getSharedPreferences("profile", Context.MODE_PRIVATE);
	}

	static Profile get(Context c) {
		if (instance == null) instance = new Profile(c);
		return instance;
	}

	// ------------------------------------------------------------ settings
	boolean sound() { return p.getBoolean("sound", true); }
	boolean haptics() { return p.getBoolean("haptics", true); }
	boolean coach() { return p.getBoolean("coach", true); }
	boolean showMoves() { return p.getBoolean("show_moves", true); }
	boolean autoFlip() { return p.getBoolean("auto_flip", false); }
	boolean tabletop() { return p.getBoolean("tabletop", false); }
	String boardTheme() { return p.getString("board_theme", "green"); }
	String pieceSet() { return p.getString("piece_set", "classic"); }
	void set(String key, boolean v) { p.edit().putBoolean(key, v).apply(); }
	void set(String key, String v) { p.edit().putString(key, v).apply(); }
	void set(String key, int v) { p.edit().putInt(key, v).apply(); }
	int getInt(String key, int def) { return p.getInt(key, def); }
	boolean getBool(String key, boolean def) { return p.getBoolean(key, def); }
	String getString(String key, String def) { return p.getString(key, def); }

	// ------------------------------------------------------------ XP and level
	int xp() { return p.getInt("xp", 0); }

	/** Total XP needed to reach level L (L2 = 100, L3 = 300, L4 = 600 ...). */
	static int xpForLevel(int level) { return 50 * (level - 1) * level; }

	int level() {
		int xp = xp(), l = 1;
		while (xpForLevel(l + 1) <= xp) l++;
		return l;
	}

	/** Adds XP; returns the new level if the player levelled up, else 0. */
	int addXp(int amount) {
		int before = level();
		p.edit().putInt("xp", xp() + amount).apply();
		int after = level();
		return after > before ? after : 0;
	}

	// ------------------------------------------------------------ rating & results
	int rating() { return p.getInt("rating", 800); }

	/** Elo update after a game against a computer of the given rating. score: 1 win, 0.5 draw, 0 loss. */
	int updateRating(int opponent, double score) {
		int r = rating();
		double expected = 1.0 / (1.0 + Math.pow(10, (opponent - r) / 400.0));
		int k = gamesPlayed() < 20 ? 40 : 24;
		int nr = Math.max(100, (int) Math.round(r + k * (score - expected)));
		p.edit().putInt("rating", nr).apply();
		return nr - r;
	}

	int gamesPlayed() { return p.getInt("games", 0); }
	int gamesWon() { return p.getInt("wins", 0); }
	int winStreak() { return p.getInt("win_streak", 0); }
	int bestStreak() { return p.getInt("best_streak", 0); }

	void recordResult(boolean win, boolean draw) {
		SharedPreferences.Editor e = p.edit();
		e.putInt("games", gamesPlayed() + 1);
		if (win) {
			int s = winStreak() + 1;
			e.putInt("wins", gamesWon() + 1).putInt("win_streak", s).putInt("best_streak", Math.max(s, bestStreak()));
		} else if (!draw) {
			e.putInt("win_streak", 0);
		}
		e.apply();
		touchDay();
	}

	int counter(String key) { return p.getInt("c_" + key, 0); }
	int increment(String key) { int v = counter(key) + 1; p.edit().putInt("c_" + key, v).apply(); return v; }

	// ------------------------------------------------------------ daily streak
	static int today() {
		Calendar c = Calendar.getInstance();
		return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR);
	}

	private static int yesterday() {
		Calendar c = Calendar.getInstance();
		c.add(Calendar.DAY_OF_YEAR, -1);
		return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR);
	}

	/** Call whenever the player plays a game or solves a puzzle. */
	void touchDay() {
		int last = p.getInt("last_day", 0), t = today();
		if (last == t) return;
		int streak = last == yesterday() ? dayStreak() + 1 : 1;
		p.edit().putInt("last_day", t).putInt("day_streak", streak).apply();
	}

	int dayStreak() {
		int last = p.getInt("last_day", 0);
		if (last != today() && last != yesterday()) return 0;
		return p.getInt("day_streak", 0);
	}

	// ------------------------------------------------------------ achievements
	Set<String> achievements() { return new HashSet<String>(p.getStringSet("achievements", new HashSet<String>())); }
	boolean has(String id) { return achievements().contains(id); }

	/** Unlock an achievement. Returns true if it was newly unlocked. */
	boolean unlock(String id) {
		Set<String> s = achievements();
		if (!s.add(id)) return false;
		p.edit().putStringSet("achievements", s).apply();
		return true;
	}

	Set<String> wonVariants() { return new HashSet<String>(p.getStringSet("won_variants", new HashSet<String>())); }
	void addWonVariant(int v) {
		Set<String> s = wonVariants();
		s.add(String.valueOf(v));
		p.edit().putStringSet("won_variants", s).apply();
	}

	// ------------------------------------------------------------ campaign
	int stars(int opponent) { return p.getInt("stars_" + opponent, 0); }
	void setStars(int opponent, int stars) {
		if (stars > stars(opponent)) p.edit().putInt("stars_" + opponent, stars).apply();
	}
	/** Opponent i (0-based) is unlocked once the previous one is beaten. */
	boolean campaignUnlocked(int i) { return i == 0 || stars(i - 1) > 0; }
	int campaignBeaten() { int n = 0; for (int i = 0; i < Campaign.OPPONENTS.length; i++) if (stars(i) > 0) n++; return n; }
	int campaignStars() { int n = 0; for (int i = 0; i < Campaign.OPPONENTS.length; i++) n += stars(i); return n; }

	// ------------------------------------------------------------ puzzles
	int puzzleRating() { return p.getInt("puzzle_rating", 800); }
	void setPuzzleRating(int r) { p.edit().putInt("puzzle_rating", Math.max(100, r)).apply(); }
	int puzzlesSolved() { return p.getInt("puzzles_solved", 0); }
	Set<String> solvedPuzzles() { return new HashSet<String>(p.getStringSet("solved_ids", new HashSet<String>())); }
	void markSolved(String id) {
		Set<String> s = solvedPuzzles();
		boolean added = s.add(id);
		SharedPreferences.Editor e = p.edit().putStringSet("solved_ids", s);
		if (added) e.putInt("puzzles_solved", puzzlesSolved() + 1);
		e.apply();
		touchDay();
	}
	int rushBest() { return p.getInt("rush_best", 0); }
	void setRushBest(int v) { if (v > rushBest()) p.edit().putInt("rush_best", v).apply(); }
	boolean dailySolvedToday() { return p.getInt("daily_day", 0) == today(); }
	void setDailySolved() { p.edit().putInt("daily_day", today()).apply(); }
}
