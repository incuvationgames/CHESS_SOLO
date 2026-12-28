package com.ittus.ichess;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.widget.TextView;

/** Solve puzzles: rated, daily, themed packs and Puzzle Rush. */
public class PuzzleActivity extends Activity implements ChessBoardView.Listener {

	static final String EXTRA_MODE = "mode", EXTRA_THEME = "theme";
	static final int MODE_RATED = 0, MODE_DAILY = 1, MODE_PACK = 2, MODE_RUSH = 3;
	private static final long RUSH_MS = 180000;

	private final Handler h = new Handler(Looper.getMainLooper());
	private final Random rnd = new Random();
	private Profile profile;
	private int mode;
	private String theme;
	private List<PuzzleDb.Puzzle> pack;
	private int packIndex;

	private PuzzleDb.Puzzle puzzle;
	private Game game;
	private int step;            // index of the next expected move in puzzle.moves
	private boolean playerWhite, failed, solved, busy, hinted;
	private int token;

	private ChessBoardView board;
	private TextView prompt, info, banner;

	// rush
	private int rushScore, rushStrikes;
	private long rushEnd;
	private boolean rushOver;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_puzzle);
		SystemBars.apply(this);
		Sounds.init(this);
		profile = Profile.get(this);
		try { PuzzleDb.load(getAssets().open("puzzles.txt")); } catch (Exception e) { finish(); return; }
		board = (ChessBoardView) findViewById(R.id.board);
		board.setListener(this);
		board.loadPreferences();
		prompt = (TextView) findViewById(R.id.puzzle_prompt);
		info = (TextView) findViewById(R.id.puzzle_info);
		banner = (TextView) findViewById(R.id.toast_banner);
		mode = getIntent().getIntExtra(EXTRA_MODE, MODE_RATED);
		theme = getIntent().getStringExtra(EXTRA_THEME);
		String title = mode == MODE_DAILY ? "Daily Puzzle" : mode == MODE_RUSH ? "Puzzle Rush" : mode == MODE_RATED ? "Rated Puzzles" : "Puzzles";
		if (mode == MODE_PACK) {
			for (String[] p : PuzzleDb.PACKS) if (p[0].equals(theme)) title = p[1];
			pack = PuzzleDb.pack(theme);
			Set<String> solvedSet = profile.solvedPuzzles();
			packIndex = 0;
			while (packIndex < pack.size() - 1 && solvedSet.contains(pack.get(packIndex).id)) packIndex++;
		}
		((TextView) findViewById(R.id.puzzle_title)).setText(title);
		if (mode == MODE_RUSH) startRush(); else loadNext();
	}

	@Override
	protected void onDestroy() {
		h.removeCallbacksAndMessages(null);
		super.onDestroy();
	}

	public void goBack(View v) { finish(); }

	private void updateRatingBadge() {
		TextView r = (TextView) findViewById(R.id.puzzle_rating);
		if (mode == MODE_RUSH) r.setText("Best " + profile.rushBest());
		else r.setText("Rating " + profile.puzzleRating());
	}

	// ------------------------------------------------------------ loading

	private PuzzleDb.Puzzle pick() {
		switch (mode) {
		case MODE_DAILY: return PuzzleDb.daily(Profile.today());
		case MODE_PACK: return pack.get(Math.min(packIndex, pack.size() - 1));
		case MODE_RUSH: return PuzzleDb.near(500 + rushScore * 75, 100, profile.solvedPuzzles(), rnd);
		default: return PuzzleDb.near(profile.puzzleRating(), 75, profile.solvedPuzzles(), rnd);
		}
	}

	private void loadNext() {
		load(pick());
	}

	private void load(PuzzleDb.Puzzle p) {
		puzzle = p;
		token++;
		failed = false;
		solved = false;
		hinted = false;
		game = new Game(Engine.STANDARD, p.fen);
		playerWhite = !game.whiteToMove();
		board.setFlipped(!playerWhite);
		board.setInteractive(false);
		board.setPosition(game.grid(), -1, 0, -1, 0, false);
		board.setCheckSquare(-1, -1);
		findViewById(R.id.button_next).setVisibility(View.GONE);
		findViewById(R.id.puzzle_actions).setVisibility(View.VISIBLE);
		prompt.setTextColor(getResources().getColor(R.color.text));
		prompt.setText("Get ready…");
		info.setText(mode == MODE_RUSH ? "" : "Puzzle rating " + p.rating);
		updateRatingBadge();
		updateButtons();
		final int t = token;
		busy = true;
		h.postDelayed(new Runnable() {
			@Override public void run() {
				if (t != token) return;
				playOpponent(0);
				step = 1;
				busy = false;
				board.setInteractive(true);
				yourTurn(false);
			}
		}, mode == MODE_RUSH ? 350 : 650);
	}

	private void yourTurn(boolean keepGoing) {
		String side = playerWhite ? "White" : "Black";
		String goal = puzzle.hasTheme("mateIn1") ? " · Mate in 1" : puzzle.hasTheme("mateIn2") ? " · Mate in 2"
				: puzzle.hasTheme("mateIn3") ? " · Mate in 3" : "";
		prompt.setTextColor(getResources().getColor(R.color.text));
		prompt.setText(keepGoing ? "Correct! Keep going…" : "Your turn: find the best move for " + side + goal);
		updateButtons();
	}

	private void playOpponent(int index) {
		int m = game.pos.parseUci(puzzle.moves[index]);
		int captured = game.pos.b[Engine.to(m)];
		game.play(m);
		show(true);
		Sounds.playMove(game.pos, m, captured);
	}

	private void show(boolean animate) {
		int lm = game.lastMove();
		if (lm != 0) board.setPosition(game.grid(), Engine.row(Engine.from(lm)), Engine.col(Engine.from(lm)),
				Engine.row(Engine.to(lm)), Engine.col(Engine.to(lm)), animate);
		else board.setPosition(game.grid(), -1, 0, -1, 0, false);
		if (game.pos.inCheck()) { int k = game.pos.kingSquare(); board.setCheckSquare(Engine.row(k), Engine.col(k)); }
		else board.setCheckSquare(-1, -1);
	}

	private void updateButtons() {
		boolean active = !solved && !busy && !rushOver;
		Ui.setTileEnabled(findViewById(R.id.button_hint), active);
		Ui.setTileEnabled(findViewById(R.id.button_solution), active && mode != MODE_RUSH);
		Ui.setTileEnabled(findViewById(R.id.button_retry), !busy && mode != MODE_RUSH && step > 1 || failed && mode != MODE_RUSH);
	}

	// ------------------------------------------------------------ board listener

	@Override
	public boolean canSelect(int row, int col) {
		if (busy || solved || rushOver) return false;
		int p = game.pos.b[Engine.sq(row, col)];
		return p != 0 && (p > 0) == playerWhite && game.whiteToMove() == playerWhite;
	}

	@Override
	public List<int[]> legalTargets(int row, int col) {
		List<int[]> out = new ArrayList<int[]>();
		int from = Engine.sq(row, col);
		for (int m : game.legalMoves()) {
			if (Engine.from(m) != from) continue;
			int t = Engine.to(m);
			boolean dup = false;
			for (int[] x : out) if (x[0] == Engine.row(t) && x[1] == Engine.col(t)) dup = true;
			if (!dup) out.add(new int[] { Engine.row(t), Engine.col(t) });
		}
		return out;
	}

	@Override
	public void onMoveRequested(int orow, int ocol, int nrow, int ncol) {
		int from = Engine.sq(orow, ocol), to = Engine.sq(nrow, ncol);
		final List<Integer> options = new ArrayList<Integer>();
		for (int m : game.legalMoves()) if (Engine.from(m) == from && Engine.to(m) == to) options.add(m);
		if (options.isEmpty()) return;
		if (options.size() == 1) { attempt(options.get(0)); return; }
		final String[] names = { "Queen", "Knight", "Rook", "Bishop" };
		new AlertDialog.Builder(this).setTitle("Promote to").setItems(names, new DialogInterface.OnClickListener() {
			@Override public void onClick(DialogInterface d, int which) {
				int want = new int[] { Engine.Q, Engine.N, Engine.R, Engine.B }[which];
				for (int m : options) if (Engine.promo(m) == want) attempt(m);
			}
		}).show();
	}

	// ------------------------------------------------------------ solving

	private void attempt(int m) {
		board.clearHint();
		int expected = game.pos.parseUci(puzzle.moves[step]);
		boolean last = step == puzzle.moves.length - 1;
		boolean ok = m == expected;
		if (!ok && last) {
			// Any checkmate on the final move also counts.
			Engine e = game.pos.copy();
			e.make(m);
			int[] buf = new int[256];
			ok = e.inCheck() && e.legalMoves(buf) == 0;
		}
		int captured = game.pos.b[Engine.to(m)];
		game.play(m);
		show(true);
		Sounds.playMove(game.pos, m, captured);
		if (ok) {
			step++;
			if (step >= puzzle.moves.length || game.isOver()) { onSolved(); return; }
			busy = true;
			board.setInteractive(false);
			final int t = token;
			h.postDelayed(new Runnable() {
				@Override public void run() {
					if (t != token) return;
					playOpponent(step);
					step++;
					busy = false;
					board.setInteractive(true);
					if (step >= puzzle.moves.length) onSolved(); else yourTurn(true);
				}
			}, 450);
		} else {
			onWrong();
		}
	}

	private void onWrong() {
		Sounds.play("wrong");
		Sounds.buzz(board, true);
		prompt.setTextColor(getResources().getColor(R.color.danger));
		if (mode == MODE_RUSH) {
			rushStrikes++;
			prompt.setText("Wrong move");
			updateRushBar();
			busy = true;
			board.setInteractive(false);
			final int t = token;
			h.postDelayed(new Runnable() {
				@Override public void run() {
					if (t != token) return;
					if (rushStrikes >= 3) endRush(); else loadNext();
				}
			}, 700);
			return;
		}
		if (mode == MODE_RATED && !failed) {
			int r = profile.puzzleRating();
			int nr = (int) Math.round(r + 24 * (0 - expected(r, puzzle.rating)));
			profile.setPuzzleRating(nr);
			info.setText("Puzzle rating " + puzzle.rating + " · your rating " + (nr - r));
			updateRatingBadge();
		}
		failed = true;
		prompt.setText("Not quite. Try again!");
		busy = true;
		board.setInteractive(false);
		final int t = token;
		h.postDelayed(new Runnable() {
			@Override public void run() {
				if (t != token) return;
				game.undo();
				show(false);
				busy = false;
				board.setInteractive(true);
				updateButtons();
			}
		}, 750);
	}

	private static double expected(int me, int opp) { return 1.0 / (1.0 + Math.pow(10, (opp - me) / 400.0)); }

	private void onSolved() {
		solved = true;
		busy = false;
		board.setInteractive(false);
		Sounds.play("correct");
		prompt.setTextColor(getResources().getColor(R.color.good));
		if (mode == MODE_RUSH) {
			rushScore++;
			profile.markSolved(puzzle.id);
			prompt.setText("Correct!");
			updateRushBar();
			final int t = token;
			h.postDelayed(new Runnable() { @Override public void run() { if (t == token && !rushOver) loadNext(); } }, 400);
			return;
		}
		StringBuilder msg = new StringBuilder(failed || hinted ? "Solved!" : "Perfect! Solved on the first try.");
		if (mode == MODE_RATED && !failed) {
			int r = profile.puzzleRating();
			int nr = (int) Math.round(r + 24 * (1 - expected(r, puzzle.rating)));
			profile.setPuzzleRating(nr);
			msg.append("  Rating ").append(nr).append(" (+").append(nr - r).append(")");
		}
		prompt.setText(msg.toString());
		boolean firstTime = !profile.solvedPuzzles().contains(puzzle.id);
		profile.markSolved(puzzle.id);
		if (firstTime) Monetization.get(this).onPuzzleSolved();
		info.setText("Puzzle rating " + puzzle.rating + " · " + puzzle.themes.replace(" ", ", "));
		int xp = firstTime ? (failed ? 5 : 10) : 2;
		if (mode == MODE_DAILY && !profile.dailySolvedToday()) {
			profile.setDailySolved();
			xp += 20;
			final ConfettiView cv = (ConfettiView) findViewById(R.id.confetti);
			cv.setVisibility(View.VISIBLE);
			cv.post(new Runnable() { @Override public void run() { cv.burst(); } });
		}
		int lvl = profile.addXp(xp);
		if (lvl > 0) Ui.banner(banner, "Level up! You reached level " + lvl);
		checkAchievements();
		updateRatingBadge();
		findViewById(R.id.puzzle_actions).setVisibility(View.GONE);
		View next = findViewById(R.id.button_next);
		next.setVisibility(View.VISIBLE);
		((TextView) next).setText(mode == MODE_DAILY ? "Back to puzzles" : "Next puzzle");
	}

	private void checkAchievements() {
		List<String> ids = new ArrayList<String>();
		if (profile.puzzlesSolved() >= 10) ids.add("puzzles_10");
		if (profile.puzzlesSolved() >= 100) ids.add("puzzles_100");
		if (profile.dayStreak() >= 7) ids.add("daily_7");
		for (Achievements.Def d : Achievements.unlock(profile, ids.toArray(new String[0]))) {
			Sounds.play("achievement");
			Ui.banner(banner, "Achievement unlocked: " + d.title);
			profile.addXp(100);
		}
	}

	// ------------------------------------------------------------ buttons

	public void next(View v) {
		if (mode == MODE_DAILY) { finish(); return; }
		Monetization.get(this).maybeShowInterstitial(this, new Runnable() { @Override public void run() { goNext(); } });
	}

	private void goNext() {
		if (mode == MODE_PACK) {
			packIndex++;
			if (packIndex >= pack.size()) { Ui.banner(banner, "Pack complete!"); packIndex = 0; }
		}
		loadNext();
	}

	public void hint(View v) {
		if (busy || solved) return;
		int m = game.pos.parseUci(puzzle.moves[step]);
		if (!hinted) {
			hinted = true;
			board.setHint(Engine.row(Engine.from(m)), Engine.col(Engine.from(m)), -1, -1);
			prompt.setText("Hint: move your " + Coach.PIECE_NAMES[Math.abs(game.pos.b[Engine.from(m)])]);
		} else {
			board.setHint(Engine.row(Engine.from(m)), Engine.col(Engine.from(m)), Engine.row(Engine.to(m)), Engine.col(Engine.to(m)));
			prompt.setText("Try " + game.pos.san(m));
		}
		if (mode == MODE_RUSH) rushEnd -= 10000; // a hint in Rush costs 10 seconds
	}

	public void solution(View v) {
		if (busy || solved || mode == MODE_RUSH) return;
		if (mode == MODE_RATED && !failed) {
			int r = profile.puzzleRating();
			profile.setPuzzleRating((int) Math.round(r + 24 * (0 - expected(r, puzzle.rating))));
		}
		failed = true;
		busy = true;
		board.setInteractive(false);
		playSolutionStep(token);
	}

	private void playSolutionStep(final int t) {
		if (t != token) return;
		if (step >= puzzle.moves.length) {
			busy = false;
			solved = true;
			prompt.setText("That's the solution. Try the next one!");
			info.setText("Puzzle rating " + puzzle.rating + " · " + puzzle.themes.replace(" ", ", "));
			updateRatingBadge();
			findViewById(R.id.puzzle_actions).setVisibility(View.GONE);
			View next = findViewById(R.id.button_next);
			next.setVisibility(View.VISIBLE);
			((TextView) next).setText(mode == MODE_DAILY ? "Back to puzzles" : "Next puzzle");
			return;
		}
		h.postDelayed(new Runnable() {
			@Override public void run() {
				if (t != token) return;
				playOpponent(step);
				step++;
				playSolutionStep(t);
			}
		}, 600);
	}

	public void retry(View v) {
		if (busy || mode == MODE_RUSH) return;
		boolean wasFailed = failed;
		load(puzzle);
		failed = wasFailed;
	}

	// ------------------------------------------------------------ rush

	private final Runnable rushTick = new Runnable() {
		@Override public void run() {
			if (rushOver) return;
			long left = rushEnd - SystemClock.uptimeMillis();
			if (left <= 0) { endRush(); return; }
			((TextView) findViewById(R.id.rush_time)).setText(Ui.clock(left));
			h.postDelayed(this, 100);
		}
	};

	private void startRush() {
		rushScore = 0;
		rushStrikes = 0;
		rushOver = false;
		rushEnd = SystemClock.uptimeMillis() + RUSH_MS;
		findViewById(R.id.rush_bar).setVisibility(View.VISIBLE);
		updateRushBar();
		h.post(rushTick);
		loadNext();
	}

	private void updateRushBar() {
		((TextView) findViewById(R.id.rush_score)).setText(String.valueOf(rushScore));
		((TextView) findViewById(R.id.rush_strikes)).setText(rushStrikes == 0 ? "No misses" : "Misses " + rushStrikes + "/3");
	}

	private void endRush() {
		if (rushOver) return;
		rushOver = true;
		token++;
		busy = false;
		board.setInteractive(false);
		boolean best = rushScore > profile.rushBest();
		profile.setRushBest(rushScore);
		profile.touchDay();
		int lvl = profile.addXp(rushScore * 5);
		if (lvl > 0) Ui.banner(banner, "Level up! You reached level " + lvl);
		List<String> ids = new ArrayList<String>();
		if (rushScore >= 10) ids.add("rush_10");
		if (rushScore >= 20) ids.add("rush_20");
		for (Achievements.Def d : Achievements.unlock(profile, ids.toArray(new String[0]))) {
			Sounds.play("achievement");
			Ui.banner(banner, "Achievement unlocked: " + d.title);
			profile.addXp(100);
		}
		checkAchievements();
		Sounds.play(best && rushScore > 0 ? "win" : "draw");
		if (best && rushScore > 0) {
			final ConfettiView cv = (ConfettiView) findViewById(R.id.confetti);
			cv.setVisibility(View.VISIBLE);
			cv.post(new Runnable() { @Override public void run() { cv.burst(); } });
		}
		new AlertDialog.Builder(this).setTitle(best && rushScore > 0 ? "New best: " + rushScore + "!" : "Rush over: " + rushScore)
				.setMessage("You solved " + rushScore + " puzzle" + (rushScore == 1 ? "" : "s") + ". Best: " + profile.rushBest() + ".\n+" + rushScore * 5 + " XP")
				.setCancelable(false)
				.setPositiveButton("Play again", new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int w) { startRush(); }
				})
				.setNegativeButton("Done", new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int w) { finish(); }
				}).show();
	}
}
