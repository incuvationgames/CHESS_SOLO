package com.ittus.ichess;

import java.util.ArrayList;
import java.util.List;

/** Achievement definitions. Unlocking happens in the game and puzzle screens. */
final class Achievements {

	static final class Def {
		final String id, title, desc;
		final int piece; // icon
		Def(String id, String title, String desc, int piece) { this.id = id; this.title = title; this.desc = desc; this.piece = piece; }
	}

	static final Def[] ALL = {
		new Def("first_win", "First Victory", "Win a game against the computer", Engine.P),
		new Def("beat_5", "Halfway There", "Beat the computer on level 5 or higher", Engine.N),
		new Def("beat_10", "Giant Slayer", "Beat the Grandmaster (level 10)", Engine.K),
		new Def("campaign_done", "Champion", "Defeat all 10 campaign opponents", Engine.K),
		new Def("three_stars", "Perfectionist", "Earn 3 stars against a campaign opponent", Engine.Q),
		new Def("streak_3", "Hat Trick", "Win 3 games in a row", Engine.B),
		new Def("streak_5", "Unstoppable", "Win 5 games in a row", Engine.R),
		new Def("knight_mate", "Knight Rider", "Deliver checkmate with a knight", Engine.N),
		new Def("pawn_mate", "Humble Hero", "Deliver checkmate with a pawn", Engine.P),
		new Def("promote", "Queen Me", "Promote a pawn", Engine.Q),
		new Def("brilliant", "Brilliant!", "Play a move the coach rates Brilliant", Engine.B),
		new Def("accurate_90", "Precision", "Win a game with 90% accuracy or more", Engine.R),
		new Def("puzzles_10", "Puzzle Solver", "Solve 10 puzzles", Engine.N),
		new Def("puzzles_100", "Puzzle Master", "Solve 100 puzzles", Engine.Q),
		new Def("rush_10", "Rush Hour", "Score 10 or more in Puzzle Rush", Engine.B),
		new Def("rush_20", "Lightning Mind", "Score 20 or more in Puzzle Rush", Engine.Q),
		new Def("daily_7", "Daily Habit", "Play or solve puzzles 7 days in a row", Engine.P),
		new Def("koth_win", "King of the Hill", "Win by marching your king to the centre", Engine.K),
		new Def("three_check_win", "Check, Check, Check", "Win a Three-check game", Engine.R),
		new Def("explorer", "Explorer", "Win a game in every variant", Engine.B),
		new Def("blitz_win", "Beat the Clock", "Win a timed game", Engine.N),
	};

	static Def find(String id) {
		for (Def d : ALL) if (d.id.equals(id)) return d;
		return null;
	}

	/** Unlock several ids, returning the definitions that were newly unlocked. */
	static List<Def> unlock(Profile p, String... ids) {
		List<Def> out = new ArrayList<Def>();
		for (String id : ids) if (id != null && p.unlock(id)) out.add(find(id));
		return out;
	}
}
