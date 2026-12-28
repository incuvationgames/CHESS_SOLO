package com.ittus.ichess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

import android.app.Activity;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Move-by-move review of a game with the coach's verdicts and accuracy. */
public class ReviewActivity extends Activity {

	static final String EXTRA_PGN = "pgn", EXTRA_FLIPPED = "flipped";

	private final Handler h = new Handler(Looper.getMainLooper());
	private final AtomicBoolean cancel = new AtomicBoolean();
	private Game game;
	private Coach.Review review;
	private int index;
	private ChessBoardView board;
	private EvalGraphView graph;
	private TextView coachText;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_review);
		SystemBars.apply(this);
		Sounds.init(this);
		board = (ChessBoardView) findViewById(R.id.board);
		board.loadPreferences();
		board.setInteractive(false);
		board.setFlipped(getIntent().getBooleanExtra(EXTRA_FLIPPED, false));
		graph = (EvalGraphView) findViewById(R.id.graph);
		coachText = (TextView) findViewById(R.id.coach_text);
		final String pgn = getIntent().getStringExtra(EXTRA_PGN);
		game = pgn == null ? null : Game.fromPgn(pgn);
		if (game == null) { finish(); return; }
		String w = game.tags.get("White"), b = game.tags.get("Black");
		if (w != null) ((TextView) findViewById(R.id.acc_white_label)).setText(w + " accuracy");
		if (b != null) ((TextView) findViewById(R.id.acc_black_label)).setText(b + " accuracy");
		graph.setListener(new EvalGraphView.Listener() { @Override public void onPick(int i) { show(i, false); } });
		index = game.ply();
		show(index, false);

		Coach.Review cached = ReviewCache.get(pgn);
		if (cached != null && cached.done == game.ply()) {
			review = cached;
			onReviewUpdated();
		} else {
			final Game copy = Game.fromPgn(pgn);
			coachText.setText("Analysing the game…");
			new Thread(new Runnable() {
				@Override public void run() {
					final Coach.Review r = Coach.review(copy, new Coach.Progress() {
						@Override public void onProgress(final Coach.Review rv) {
							h.post(new Runnable() { @Override public void run() { review = rv; onReviewUpdated(); } });
						}
					}, cancel);
					if (!cancel.get()) ReviewCache.put(pgn, r);
				}
			}, "review").start();
		}
	}

	@Override
	protected void onDestroy() {
		cancel.set(true);
		super.onDestroy();
	}

	public void goBack(View v) { finish(); }
	public void flipBoard(View v) { board.setFlipped(!board.isFlipped()); }
	public void first(View v) { show(0, true); }
	public void prev(View v) { show(index - 1, true); }
	public void next(View v) { show(index + 1, true); }
	public void last(View v) { show(game.ply(), true); }

	private void onReviewUpdated() {
		if (review == null) return;
		boolean complete = review.done == game.ply();
		((TextView) findViewById(R.id.acc_white)).setText(complete ? String.format(Locale.US, "%.0f%%", review.accuracyWhite) : "…");
		((TextView) findViewById(R.id.acc_black)).setText(complete ? String.format(Locale.US, "%.0f%%", review.accuracyBlack) : "…");
		graph.setData(review.evalWhite, review.done + 1);
		List<Integer> bad = new ArrayList<Integer>();
		for (int i = 0; i < review.done; i++) if (review.verdicts[i] != null && review.verdicts[i].cls >= Coach.MISTAKE) bad.add(i);
		int[] plies = new int[bad.size()], colors = new int[bad.size()];
		for (int i = 0; i < plies.length; i++) { plies[i] = bad.get(i) + 1; colors[i] = Coach.COLOR[review.verdicts[bad.get(i)].cls]; }
		graph.setMarks(plies, colors);
		if (complete) buildMoments();
		show(index, false);
	}

	private void buildMoments() {
		LinearLayout row = (LinearLayout) findViewById(R.id.moments);
		row.removeAllViews();
		List<Integer> idx = new ArrayList<Integer>();
		for (int i = 0; i < review.verdicts.length; i++) if (review.verdicts[i] != null && review.verdicts[i].loss >= 8) idx.add(i);
		Collections.sort(idx, new Comparator<Integer>() {
			@Override public int compare(Integer a, Integer b) { return Double.compare(review.verdicts[b].loss, review.verdicts[a].loss); }
		});
		List<Integer> brilliant = new ArrayList<Integer>();
		for (int i = 0; i < review.verdicts.length; i++) if (review.verdicts[i] != null && review.verdicts[i].cls == Coach.BRILLIANT) brilliant.add(i);
		List<Integer> picks = new ArrayList<Integer>(brilliant);
		for (int i : idx) if (picks.size() < 4 && !picks.contains(i)) picks.add(i);
		Collections.sort(picks);
		float d = getResources().getDisplayMetrics().density;
		TextView label = new TextView(this);
		label.setText(picks.isEmpty() ? "No big swings in this game" : "Key moments:");
		label.setTextColor(getResources().getColor(R.color.text_dim));
		label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13);
		label.setPadding(0, 0, (int) (6 * d), 0);
		row.addView(label);
		for (final int i : picks) {
			TextView chip = new TextView(this);
			chip.setText(moveLabel(i) + " " + Coach.SYMBOL[review.verdicts[i].cls]);
			chip.setTextColor(Coach.COLOR[review.verdicts[i].cls]);
			chip.setTypeface(null, android.graphics.Typeface.BOLD);
			chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
			chip.setBackgroundResource(R.drawable.btn_secondary);
			chip.setPadding((int) (12 * d), (int) (6 * d), (int) (12 * d), (int) (6 * d));
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
			lp.setMargins((int) (3 * d), 0, (int) (3 * d), 0);
			chip.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View v) { show(i + 1, false); } });
			row.addView(chip, lp);
		}
	}

	private String moveLabel(int ply) {
		Engine e = Engine.fromFen(game.startFen, game.variant);
		int num = e.fullmove + (ply + (e.whiteToMove ? 0 : 1)) / 2;
		boolean white = (ply % 2 == 0) == e.whiteToMove;
		return num + (white ? ". " : "... ") + game.sans.get(ply);
	}

	private void show(int i, boolean sound) {
		i = Math.max(0, Math.min(game.ply(), i));
		boolean animate = i == index + 1;
		index = i;
		Game g = game.prefix(i);
		int lm = g.lastMove();
		if (lm != 0) board.setPosition(g.grid(), Engine.row(Engine.from(lm)), Engine.col(Engine.from(lm)),
				Engine.row(Engine.to(lm)), Engine.col(Engine.to(lm)), animate);
		else board.setPosition(g.grid(), -1, 0, -1, 0, false);
		if (g.pos.inCheck()) { int k = g.pos.kingSquare(); board.setCheckSquare(Engine.row(k), Engine.col(k)); }
		else board.setCheckSquare(-1, -1);
		if (sound && lm != 0) Sounds.playMove(g.pos, lm, 0);
		graph.setCurrent(i);

		Coach.Verdict v = review != null && i > 0 && i - 1 < review.done ? review.verdicts[i - 1] : null;
		if (i == 0) coachText.setText("Starting position. Tap the arrows or the graph to step through the game.");
		else if (v == null) coachText.setText(moveLabel(i - 1) + (review == null ? "" : "  (analysing…)"));
		else {
			board.setBadge(Engine.row(Engine.to(lm)), Engine.col(Engine.to(lm)), v.cls);
			String head = moveLabel(i - 1) + " · " + Coach.LABEL[v.cls];
			String body = v.text.startsWith(Coach.LABEL[v.cls]) ? v.text.substring(v.text.indexOf('.') + 1).trim() : v.text;
			SpannableString s = new SpannableString(head + "\n" + body);
			int start = head.length() - Coach.LABEL[v.cls].length();
			s.setSpan(new ForegroundColorSpan(Coach.COLOR[v.cls]), start, head.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			s.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0, head.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
			coachText.setText(s);
			if (v.isBad() && v.bestMove != 0) {
				// show where the better move would have gone (from the previous position)
				int t = game.prefix(i - 1).uiTarget(v.bestMove);
				board.setHint(Engine.row(Engine.from(v.bestMove)), Engine.col(Engine.from(v.bestMove)), Engine.row(t), Engine.col(t));
				board.setBadge(Engine.row(Engine.to(lm)), Engine.col(Engine.to(lm)), v.cls);
			}
		}
		renderMoves();
		Ui.setTileEnabled(findViewById(R.id.nav_first), i > 0);
		Ui.setTileEnabled(findViewById(R.id.nav_prev), i > 0);
		Ui.setTileEnabled(findViewById(R.id.nav_next), i < game.ply());
		Ui.setTileEnabled(findViewById(R.id.nav_last), i < game.ply());
		if (i == game.ply() && game.isOver() && v != null) coachText.append("\n" + game.resultText() + (game.reason.isEmpty() ? "" : " · " + game.reason));
	}

	private void renderMoves() {
		LinearLayout row = (LinearLayout) findViewById(R.id.moves);
		row.removeAllViews();
		float d = getResources().getDisplayMetrics().density;
		Engine e = Engine.fromFen(game.startFen, game.variant);
		View selected = null;
		for (int k = 0; k < game.sans.size(); k++) {
			if (e.whiteToMove || k == 0) {
				TextView num = new TextView(this);
				num.setText(e.fullmove + (e.whiteToMove ? "." : "..."));
				num.setTextColor(getResources().getColor(R.color.text_dim));
				num.setPadding((int) (8 * d), 0, (int) (2 * d), 0);
				row.addView(num);
			}
			final int target = k + 1;
			TextView t = new TextView(this);
			Coach.Verdict v = review != null && k < review.done ? review.verdicts[k] : null;
			t.setText(game.sans.get(k) + (v != null && v.cls != Coach.BEST && v.cls != Coach.EXCELLENT && v.cls != Coach.GOOD ? Coach.SYMBOL[v.cls] : ""));
			t.setTextColor(v != null && v.cls >= Coach.INACCURACY || v != null && v.cls == Coach.BRILLIANT ? Coach.COLOR[v.cls] : getResources().getColor(R.color.text));
			t.setTypeface(null, android.graphics.Typeface.BOLD);
			t.setPadding((int) (6 * d), (int) (3 * d), (int) (6 * d), (int) (3 * d));
			t.setBackgroundResource(R.drawable.move_chip);
			if (target == index) { t.setSelected(true); t.setTextColor(getResources().getColor(R.color.on_accent)); selected = t; }
			t.setOnClickListener(new View.OnClickListener() { @Override public void onClick(View vv) { show(target, false); } });
			row.addView(t);
			e.make(game.moves.get(k));
		}
		final View sel = selected;
		final HorizontalScrollView sv = (HorizontalScrollView) findViewById(R.id.moves_scroll);
		sv.post(new Runnable() { @Override public void run() { if (sel != null) sv.smoothScrollTo(Math.max(0, sel.getLeft() - sv.getWidth() / 2), 0); } });
	}
}
