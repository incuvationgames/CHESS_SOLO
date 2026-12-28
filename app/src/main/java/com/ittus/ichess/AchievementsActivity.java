package com.ittus.ichess;

import java.util.Set;

/** Trophy cabinet. */
public class AchievementsActivity extends ListScreen {

	@Override
	protected boolean wantsBanner() { return true; }

	@Override
	protected void build() {
		Profile p = Profile.get(this);
		Set<String> have = p.achievements();
		setTitleText("Trophies");
		setBadge(have.size() + " / " + Achievements.ALL.length);
		section("Your stats");
		card(null, "Rating " + p.rating() + " · Level " + p.level(),
				p.gamesWon() + " wins in " + p.gamesPlayed() + " games · best win streak " + p.bestStreak()
						+ "\n" + p.puzzlesSolved() + " puzzles solved · puzzle rating " + p.puzzleRating()
						+ " · rush best " + p.rushBest() + "\nDaily streak " + p.dayStreak(), null, null);
		section("Achievements");
		for (Achievements.Def d : Achievements.ALL) {
			boolean got = have.contains(d.id);
			AvatarView av = new AvatarView(this);
			av.set(got ? getResources().getColor(R.color.accent) : getResources().getColor(R.color.surface_pressed), d.piece, !got);
			card(av, d.title, d.desc, null, null).setAlpha(got ? 1f : 0.6f);
		}
	}
}
