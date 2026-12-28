package com.ittus.ichess;

import java.util.List;
import java.util.Set;

import android.content.Intent;
import android.view.View;
import android.widget.ImageView;

/** Puzzle menu: rated, daily, rush and themed packs. */
public class PuzzleHubActivity extends ListScreen {

	@Override
	protected boolean wantsBanner() { return true; }

	@Override
	protected void build() {
		Profile p = Profile.get(this);
		try { PuzzleDb.load(getAssets().open("puzzles.txt")); } catch (Exception e) { finish(); return; }
		setTitleText("Puzzles");
		setBadge("Rating " + p.puzzleRating());
		section("Play");
		card(icon(R.drawable.ic_calendar), "Daily Puzzle", p.dailySolvedToday() ? "Solved today. Come back tomorrow!" : "A new puzzle every day",
				null, open(PuzzleActivity.MODE_DAILY, null));
		card(icon(R.drawable.ic_bolt), "Puzzle Rush", "Solve as many as you can in 3 minutes · 3 strikes · best " + p.rushBest(),
				null, open(PuzzleActivity.MODE_RUSH, null));
		card(icon(R.drawable.ic_puzzle), "Rated Puzzles", "Puzzles matched to your rating (" + p.puzzleRating() + ") · " + p.puzzlesSolved() + " solved",
				null, open(PuzzleActivity.MODE_RATED, null));
		section("Themes");
		Set<String> solved = p.solvedPuzzles();
		for (String[] pack : PuzzleDb.PACKS) {
			List<PuzzleDb.Puzzle> list = PuzzleDb.pack(pack[0]);
			if (list.isEmpty()) continue;
			int done = 0;
			for (PuzzleDb.Puzzle z : list) if (solved.contains(z.id)) done++;
			card(icon(R.drawable.ic_school), pack[1], pack[2] + " · " + done + "/" + list.size(), null, open(PuzzleActivity.MODE_PACK, pack[0]));
		}
	}

	private ImageView icon(int res) {
		ImageView iv = new ImageView(this);
		iv.setImageResource(res);
		iv.setColorFilter(getResources().getColor(R.color.accent));
		int pad = (int) (10 * dp);
		iv.setPadding(pad, pad, pad, pad);
		iv.setBackgroundResource(R.drawable.badge_pill);
		return iv;
	}

	private View.OnClickListener open(final int mode, final String theme) {
		return new View.OnClickListener() {
			@Override public void onClick(View v) {
				Intent i = new Intent(PuzzleHubActivity.this, PuzzleActivity.class);
				i.putExtra(PuzzleActivity.EXTRA_MODE, mode);
				if (theme != null) i.putExtra(PuzzleActivity.EXTRA_THEME, theme);
				startActivity(i);
			}
		};
	}
}
