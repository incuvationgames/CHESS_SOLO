package com.ittus.ichess;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

public class GameActivity extends Activity implements ChessBoardView.Listener {

	static final String EXTRA_MODE = "mode", EXTRA_LEVEL = "level", EXTRA_WHITE = "human_white",
			EXTRA_VARIANT = "variant", EXTRA_CAMPAIGN = "campaign", EXTRA_TC = "tc", EXTRA_RESUME = "resume";
	static final int MODE_AI = 0, MODE_FRIEND = 1, MODE_CAMPAIGN = 2;
	static final String[] TC_LABELS = { "No clock", "3 + 2", "5 min", "10 min", "15 + 10" };
	static final int[][] TC = { { 0, 0 }, { 180, 2 }, { 300, 0 }, { 600, 0 }, { 900, 10 } };
	static final String SESSION = "session.pgn";

	private final Handler h = new Handler(Looper.getMainLooper());
	private final Random rnd = new Random();
	private ExecutorService worker;
	private Profile profile;

	private Game game;
	private int mode, level = 3, variant, campaign = -1, tc;
	private boolean humanWhite = true;
	private long wMs, bMs, incMs, lastTick;
	private boolean clockRunning;

	private ChessBoardView board;
	private TextView status, coachText, banner, cover;
	private View coachBanner, coachActions;

	private volatile int version;
	private int aiToken;
	private boolean aiThinking, hintBusy, coachPaused, ended, usedHelp, saved, coverShown;
	private volatile Engine runningEngine;
	private volatile Engine.Result pre;
	private volatile int preVersion = -1;
	private final Map<Integer, Coach.Verdict> verdicts = new HashMap<Integer, Coach.Verdict>();
	private int finalStars;

	// ------------------------------------------------------------ lifecycle

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_game);
		SystemBars.apply(this);
		Sounds.init(this);
		profile = Profile.get(this);
		worker = Executors.newSingleThreadExecutor();
		board = (ChessBoardView) findViewById(R.id.board);
		status = (TextView) findViewById(R.id.whose_turn);
		coachText = (TextView) findViewById(R.id.coach_text);
		coachBanner = findViewById(R.id.coach_banner);
		coachActions = findViewById(R.id.coach_actions);
		banner = (TextView) findViewById(R.id.toast_banner);
		cover = (TextView) findViewById(R.id.pass_cover);
		board.setListener(this);
		board.loadPreferences();

		Intent i = getIntent();
		if (!(i.getBooleanExtra(EXTRA_RESUME, false) && loadSession())) {
			mode = i.getIntExtra(EXTRA_MODE, MODE_AI);
			level = i.getIntExtra(EXTRA_LEVEL, 3);
			humanWhite = i.getBooleanExtra(EXTRA_WHITE, true);
			variant = i.getIntExtra(EXTRA_VARIANT, Engine.STANDARD);
			campaign = i.getIntExtra(EXTRA_CAMPAIGN, -1);
			tc = i.getIntExtra(EXTRA_TC, 0);
			if (mode == MODE_CAMPAIGN) { level = Campaign.OPPONENTS[campaign].level; variant = Engine.STANDARD; tc = 0; humanWhite = true; }
			newGame();
		}
		setupOrientation();
		updateTitle();
		render(false);
		hideCoach();
		startTurn();
	}

	private void submit(Runnable r) {
		if (worker.isShutdown() || isFinishing()) return;
		try { worker.submit(r); } catch (java.util.concurrent.RejectedExecutionException ignored) { }
	}

	private void newGame() {
		game = Game.create(variant, rnd);
		wMs = bMs = TC[tc][0] * 1000L;
		incMs = TC[tc][1] * 1000L;
		usedHelp = false;
		ended = false;
		saved = false;
		verdicts.clear();
		version++;
		Sounds.play("start");
	}

	@Override
	protected void onPause() {
		super.onPause();
		stopClock();
		if (!ended && game.ply() > 0) saveSession();
	}

	@Override
	protected void onResume() {
		super.onResume();
		board.loadPreferences();
		if (!ended && !coachPaused) startClock();
	}

	@Override
	protected void onDestroy() {
		aiToken++;
		Engine e = runningEngine;
		if (e != null) e.stop = true;
		worker.shutdownNow();
		h.removeCallbacksAndMessages(null);
		super.onDestroy();
	}

	public void goBack(View v) { finish(); }

	@Override
	public void onBackPressed() { finish(); }

	// ------------------------------------------------------------ session (continue later)

	private void saveSession() {
		try {
			File dir = new File(getFilesDir(), "state");
			dir.mkdirs();
			FileOutputStream fos = new FileOutputStream(new File(dir, SESSION));
			fos.write(game.toPgn().getBytes("UTF-8"));
			fos.close();
			getSharedPreferences("session", MODE_PRIVATE).edit()
					.putInt("mode", mode).putInt("level", level).putBoolean("white", humanWhite)
					.putInt("variant", variant).putInt("campaign", campaign).putInt("tc", tc)
					.putLong("wMs", wMs).putLong("bMs", bMs).putBoolean("help", usedHelp).apply();
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	static boolean hasSession(Activity a) {
		return new File(new File(a.getFilesDir(), "state"), SESSION).exists();
	}

	static String sessionSummary(Activity a) {
		SharedPreferences p = a.getSharedPreferences("session", MODE_PRIVATE);
		int m = p.getInt("mode", MODE_AI);
		String v = p.getInt("variant", 0) == 0 ? "" : " · " + Engine.VARIANT_NAMES[p.getInt("variant", 0)];
		if (m == MODE_CAMPAIGN) return "Campaign · " + Campaign.OPPONENTS[Math.max(0, p.getInt("campaign", 0))].name;
		if (m == MODE_FRIEND) return "Two players" + v;
		return "vs Computer · Level " + p.getInt("level", 3) + v;
	}

	static void clearSession(Activity a) {
		new File(new File(a.getFilesDir(), "state"), SESSION).delete();
	}

	private boolean loadSession() {
		try {
			File f = new File(new File(getFilesDir(), "state"), SESSION);
			byte[] data = new byte[(int) f.length()];
			FileInputStream in = new FileInputStream(f);
			int n = 0;
			while (n < data.length) { int r = in.read(data, n, data.length - n); if (r < 0) break; n += r; }
			in.close();
			Game g = Game.fromPgn(new String(data, 0, n, "UTF-8"));
			if (g == null || g.isOver()) return false;
			SharedPreferences p = getSharedPreferences("session", MODE_PRIVATE);
			mode = p.getInt("mode", MODE_AI); level = p.getInt("level", 3); humanWhite = p.getBoolean("white", true);
			variant = g.variant; campaign = p.getInt("campaign", -1); tc = p.getInt("tc", 0);
			wMs = p.getLong("wMs", 0); bMs = p.getLong("bMs", 0); incMs = TC[tc][1] * 1000L;
			usedHelp = p.getBoolean("help", false);
			game = g;
			return true;
		} catch (Exception e) {
			return false;
		}
	}

	// ------------------------------------------------------------ setup

	private boolean timed() { return TC[tc][0] > 0; }
	private boolean fog() { return variant == Engine.FOG; }
	private boolean tabletopMode() { return mode == MODE_FRIEND && profile.tabletop(); }
	private boolean autoFlipMode() { return mode == MODE_FRIEND && profile.autoFlip() && !tabletopMode(); }
	private boolean coachOn() { return profile.coach() && !fog(); }

	private void setupOrientation() {
		board.setTabletop(tabletopMode());
		findViewById(R.id.top_card).setRotation(tabletopMode() ? 180 : 0);
		if (mode == MODE_FRIEND) board.setFlipped(autoFlipMode() && !game.whiteToMove());
		else board.setFlipped(!humanWhite);
	}

	private void updateTitle() {
		String t;
		if (mode == MODE_CAMPAIGN) t = "Campaign · " + Campaign.OPPONENTS[campaign].name;
		else if (mode == MODE_FRIEND) t = "Two Players";
		else t = "vs Computer · Level " + level;
		if (variant != Engine.STANDARD) t += " · " + Engine.VARIANT_NAMES[variant];
		if (timed()) t += " · " + TC_LABELS[tc];
		((TextView) findViewById(R.id.game_title)).setText(t);
	}

	private String opponentName() {
		if (mode == MODE_CAMPAIGN) return Campaign.OPPONENTS[campaign].name;
		return "Computer";
	}

	// ------------------------------------------------------------ rendering

	private void render(boolean animate) {
		renderBoard(animate);
		renderPanels();
	}

	private void renderPanels() {
		renderCards();
		renderMoves();
		renderStatus();
		renderButtons();
		renderClocks();
	}

	private void updateFog() {
		if (fog() && !ended) {
			boolean viewer = mode == MODE_FRIEND ? game.whiteToMove() : humanWhite;
			board.setVisibility(game.pos.visibleFor(viewer));
		} else {
			board.setVisibility(null);
		}
	}

	private void renderBoard(boolean animate) {
		int lm = game.lastMove();
		int fr = -1, fc = 0, tr = -1, tcc = 0;
		if (lm != 0) {
			fr = Engine.row(Engine.from(lm)); fc = Engine.col(Engine.from(lm));
			tr = Engine.row(Engine.to(lm)); tcc = Engine.col(Engine.to(lm));
		}
		board.setPosition(game.grid(), fr, fc, tr, tcc, animate);
		if (game.pos.inCheck()) {
			int k = game.pos.kingSquare();
			board.setCheckSquare(Engine.row(k), Engine.col(k));
		} else {
			board.setCheckSquare(-1, -1);
		}
		updateFog();
	}

	private void renderCards() {
		boolean bottomWhite = !board.isFlipped();
		fillCard("bottom", bottomWhite);
		fillCard("top", !bottomWhite);
	}

	private int id(String name) { return getResources().getIdentifier(name, "id", getPackageName()); }

	private void fillCard(String p, boolean white) {
		View card = findViewById(id(p + "_card"));
		AvatarView avatar = (AvatarView) findViewById(id(p + "_avatar"));
		TextView name = (TextView) findViewById(id(p + "_name"));
		CapturedView captured = (CapturedView) findViewById(id(p + "_captured"));
		View thinking = findViewById(id(p + "_thinking"));
		boolean computer = mode != MODE_FRIEND && white != humanWhite;
		if (computer && mode == MODE_CAMPAIGN) {
			Campaign.Opponent o = Campaign.OPPONENTS[campaign];
			avatar.set(o.color, o.piece, false);
			name.setText(o.name + " · " + o.title);
		} else if (computer) {
			avatar.set(getResources().getColor(R.color.surface_pressed), Engine.K, false);
			name.setText("Computer · " + Engine.LEVEL_NAMES[level]);
		} else {
			avatar.setPiece(white ? Engine.K : -Engine.K);
			if (mode == MODE_FRIEND) name.setText(white ? "White" : "Black");
			else name.setText("You · " + profile.rating());
		}
		if (variant == Engine.THREE_CHECK) name.append("  · checks " + game.pos.checks[white ? 0 : 1] + "/3");
		boolean toMove = !ended && game.whiteToMove() == white;
		card.setBackgroundResource(toMove ? R.drawable.card_active : R.drawable.card);
		thinking.setVisibility(computer && aiThinking ? View.VISIBLE : View.GONE);

		int[][] g = game.grid();
		int[] start = { 0, 8, 2, 2, 2, 1, 1 }, worth = { 0, 1, 3, 3, 5, 9, 0 };
		int[] wc = new int[7], bc = new int[7];
		int wm = 0, bm = 0;
		for (int r = 1; r <= 8; r++)
			for (int c = 1; c <= 8; c++) {
				int x = g[r][c];
				if (x > 0) { wc[x]++; wm += worth[x]; } else if (x < 0) { bc[-x]++; bm += worth[-x]; }
			}
		int[] opp = white ? bc : wc;
		List<Integer> list = new ArrayList<Integer>();
		for (int t = Engine.P; t <= Engine.Q; t++)
			for (int k = 0; k < Math.max(0, start[t] - opp[t]); k++) list.add(white ? -t : t);
		int[] codes = new int[list.size()];
		for (int k = 0; k < codes.length; k++) codes[k] = list.get(k);
		boolean hide = fog() && !ended;
		captured.set(hide ? new int[0] : codes, hide ? 0 : Math.max(0, white ? wm - bm : bm - wm));
	}

	private void renderMoves() {
		LinearLayout row = (LinearLayout) findViewById(R.id.moves);
		row.removeAllViews();
		boolean hide = fog() && !ended;
		Engine e = Engine.fromFen(game.startFen, variant);
		float d = getResources().getDisplayMetrics().density;
		for (int i = 0; i < game.sans.size(); i++) {
			if (e.whiteToMove || i == 0) {
				TextView num = new TextView(this);
				num.setText(e.fullmove + (e.whiteToMove ? "." : "..."));
				num.setTextColor(getResources().getColor(R.color.text_dim));
				num.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
				num.setPadding((int) (8 * d), 0, (int) (2 * d), 0);
				row.addView(num);
			}
			TextView t = new TextView(this);
			boolean mine = mode == MODE_FRIEND || e.whiteToMove == humanWhite;
			t.setText(hide && !mine ? "???" : game.sans.get(i));
			t.setTextColor(getResources().getColor(R.color.text));
			t.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
			t.setTypeface(null, android.graphics.Typeface.BOLD);
			t.setPadding((int) (6 * d), (int) (3 * d), (int) (6 * d), (int) (3 * d));
			t.setBackgroundResource(R.drawable.move_chip);
			Coach.Verdict v = verdicts.get(i);
			if (v != null && v.cls != Coach.BEST && v.cls != Coach.EXCELLENT) t.setTextColor(Coach.COLOR[v.cls]);
			if (i == game.sans.size() - 1) { t.setSelected(true); t.setTextColor(getResources().getColor(R.color.on_accent)); }
			row.addView(t);
			e.make(game.moves.get(i));
		}
		final HorizontalScrollView sv = (HorizontalScrollView) findViewById(R.id.moves_scroll);
		sv.post(new Runnable() { @Override public void run() { sv.fullScroll(View.FOCUS_RIGHT); } });
	}

	private void renderStatus() {
		if (ended) return;
		boolean check = game.pos.inCheck();
		String s;
		if (aiThinking) s = opponentName() + " is thinking…";
		else if (hintBusy) s = "Looking for a good move…";
		else if (coachPaused) s = "Take another look?";
		else if (mode == MODE_FRIEND) s = (game.whiteToMove() ? "White" : "Black") + (check ? " is in check!" : " to move");
		else s = check ? "Check! Your move" : "Your move";
		if (variant == Engine.KING_OF_THE_HILL && !aiThinking) s += " · get your king to the centre";
		status.setText(s);
		status.setTextColor(getResources().getColor(check && !aiThinking ? R.color.danger : R.color.text));
	}

	private void renderButtons() {
		boolean idle = !ended && !aiThinking && !coachPaused;
		Ui.setTileEnabled(findViewById(R.id.button_undo), !ended && !coachPaused && game.ply() > (mode == MODE_FRIEND ? 0 : (humanWhite ? 0 : 1)));
		Ui.setTileEnabled(findViewById(R.id.button_hint), idle && !hintBusy && !fog());
		Ui.setTileEnabled(findViewById(R.id.button_draw), idle && game.ply() >= 2);
		Ui.setTileEnabled(findViewById(R.id.button_resign), idle);
		findViewById(R.id.panel_actions).setVisibility(ended ? View.GONE : View.VISIBLE);
		int hl = Monetization.get(this).hintsLeft();
		((TextView) findViewById(R.id.hint_label)).setText(hl == Integer.MAX_VALUE ? "Hint" : "Hint (" + hl + ")");
		findViewById(R.id.panel_gameover).setVisibility(ended ? View.VISIBLE : View.GONE);
	}

	// ------------------------------------------------------------ clock

	private final Runnable tick = new Runnable() {
		@Override public void run() {
			if (!clockRunning) return;
			long now = SystemClock.uptimeMillis();
			long dt = now - lastTick;
			lastTick = now;
			boolean white = game.whiteToMove();
			long before = white ? wMs : bMs;
			if (white) wMs -= dt; else bMs -= dt;
			long after = white ? wMs : bMs;
			boolean humanSide = mode == MODE_FRIEND || white == humanWhite;
			if (humanSide && after < 10000 && before / 1000 != after / 1000 && after > 0) Sounds.play("tick");
			renderClocks();
			if (after <= 0) { flag(white); return; }
			h.postDelayed(this, 100);
		}
	};

	private void startClock() {
		if (!timed() || ended || game.ply() == 0 && !game.whiteToMove()) return;
		if (clockRunning) return;
		clockRunning = true;
		lastTick = SystemClock.uptimeMillis();
		h.postDelayed(tick, 100);
	}

	private void stopClock() {
		if (clockRunning) {
			long dt = SystemClock.uptimeMillis() - lastTick;
			if (game.whiteToMove()) wMs -= dt; else bMs -= dt;
		}
		clockRunning = false;
		h.removeCallbacks(tick);
	}

	private void renderClocks() {
		boolean bottomWhite = !board.isFlipped();
		TextView bottom = (TextView) findViewById(R.id.bottom_clock), top = (TextView) findViewById(R.id.top_clock);
		if (!timed()) { bottom.setVisibility(View.GONE); top.setVisibility(View.GONE); return; }
		bottom.setVisibility(View.VISIBLE);
		top.setVisibility(View.VISIBLE);
		setClockText(bottom, bottomWhite ? wMs : bMs, !ended && game.whiteToMove() == bottomWhite);
		setClockText(top, bottomWhite ? bMs : wMs, !ended && game.whiteToMove() != bottomWhite);
	}

	private void setClockText(TextView t, long ms, boolean active) {
		t.setText(Ui.clock(ms));
		t.setTextColor(ms < 20000 && active ? getResources().getColor(R.color.danger) : getResources().getColor(active ? R.color.text : R.color.text_dim));
		t.setAlpha(active ? 1f : 0.6f);
	}

	private void flag(boolean whiteFlagged) {
		stopClock();
		if (whiteFlagged) wMs = 0; else bMs = 0;
		// Opponent with a bare king cannot win on time.
		boolean oppHasMaterial = false;
		for (int r = 1; r <= 8; r++)
			for (int c = 1; c <= 8; c++) {
				int p = game.grid()[r][c];
				if (p != 0 && Math.abs(p) != Engine.K && (p > 0) != whiteFlagged) oppHasMaterial = true;
			}
		if (oppHasMaterial) game.finish(whiteFlagged ? Game.BLACK_WINS : Game.WHITE_WINS, "Time out");
		else game.finish(Game.DRAW, "Time out vs insufficient material");
		endGame();
	}

	private void addIncrement(boolean moverWhite) {
		if (!timed()) return;
		if (moverWhite) wMs += incMs; else bMs += incMs;
	}

	// ------------------------------------------------------------ turns

	private boolean isAiTurn() { return mode != MODE_FRIEND && !game.isOver() && game.whiteToMove() != humanWhite; }

	private void startTurn() {
		renderPanels();
		updateFog();
		if (game.isOver()) { endGame(); return; }
		startClock();
		if (isAiTurn()) { queueAi(); return; }
		board.setInteractive(true);
		if (coachOn()) precompute();
	}

	private void precompute() {
		final int ver = version;
		final Engine e = game.pos.copy();
		submit(new Runnable() {
			@Override public void run() {
				Engine.Result r = Coach.analyzePosition(e, Coach.DEPTH, Coach.TIME_MS);
				if (ver == version) { pre = r; preVersion = ver; }
			}
		});
	}

	private void queueAi() {
		aiThinking = true;
		board.setInteractive(false);
		renderStatus(); renderCards(); renderButtons();
		final int token = ++aiToken;
		final Engine e = game.pos.copy();
		if (mode == MODE_CAMPAIGN) e.style = Campaign.OPPONENTS[campaign].style;
		final int lvl = level;
		long cap = 0;
		if (timed()) {
			long left = game.whiteToMove() ? wMs : bMs;
			cap = Math.max(100, left / 30 + incMs * 3 / 4);
		}
		final long timeCap = cap;
		final long started = SystemClock.uptimeMillis();
		submit(new Runnable() {
			@Override public void run() {
				Engine s = e.searcher();
				runningEngine = s;
				final int mv = s.bestMove(lvl, rnd, timeCap);
				long wait = Math.max(0, 550 - (SystemClock.uptimeMillis() - started));
				if (timed()) wait = Math.min(wait, 150);
				h.postDelayed(new Runnable() { @Override public void run() { onAiMove(token, mv); } }, wait);
			}
		});
	}

	private void onAiMove(int token, int mv) {
		if (token != aiToken || isFinishing() || game.isOver()) return;
		aiThinking = false;
		runningEngine = null;
		boolean white = game.whiteToMove();
		int captured = mv == 0 ? 0 : game.pos.b[Engine.to(mv)];
		if (!game.play(mv)) {
			int[] ms = game.legalMoves();
			if (ms.length == 0) { startTurn(); return; }
			mv = ms[0];
			captured = game.pos.b[Engine.to(mv)];
			game.play(mv);
		}
		version++;
		stopClock();
		addIncrement(white);
		afterMove(mv, captured);
		startTurn();
	}

	private void afterMove(int m, int captured) {
		render(true);
		Sounds.playMove(game.pos, m, captured);
		Sounds.buzz(board, false);
		if (autoFlipMode() && !game.isOver()) {
			h.postDelayed(new Runnable() { @Override public void run() { board.setFlipped(!game.whiteToMove()); renderCards(); renderClocks(); } }, 450);
		}
		if (fog() && mode == MODE_FRIEND && !game.isOver()) {
			coverShown = true;
			cover.setText("Pass the phone to " + (game.whiteToMove() ? "White" : "Black") + "\n\nTap when ready");
			h.postDelayed(new Runnable() { @Override public void run() { if (coverShown) cover.setVisibility(View.VISIBLE); } }, 350);
		}
	}

	public void revealBoard(View v) {
		coverShown = false;
		cover.setVisibility(View.GONE);
	}

	// ------------------------------------------------------------ board listener

	@Override
	public boolean canSelect(int row, int col) {
		if (ended || aiThinking || coachPaused || coverShown) return false;
		int p = game.pos.b[Engine.sq(row, col)];
		if (p == 0 || (p > 0) != game.whiteToMove()) return false;
		return mode == MODE_FRIEND || (p > 0) == humanWhite;
	}

	@Override
	public List<int[]> legalTargets(int row, int col) {
		List<int[]> out = new ArrayList<int[]>();
		int from = Engine.sq(row, col);
		for (int m : game.legalMoves()) {
			if (Engine.from(m) != from) continue;
			int t = game.uiTarget(m);
			boolean dup = false;
			for (int[] x : out) if (x[0] == Engine.row(t) && x[1] == Engine.col(t)) dup = true;
			if (!dup) out.add(new int[] { Engine.row(t), Engine.col(t) });
		}
		return out;
	}

	@Override
	public void onMoveRequested(int orow, int ocol, int nrow, int ncol) {
		int from = Engine.sq(orow, ocol), target = Engine.sq(nrow, ncol);
		final List<Integer> options = new ArrayList<Integer>();
		for (int m : game.legalMoves()) if (Engine.from(m) == from && game.uiTarget(m) == target) options.add(m);
		if (options.isEmpty()) return;
		if (options.size() == 1) { humanMove(options.get(0)); return; }
		// promotion choice (castling never collides because of uiTarget)
		final String[] names = new String[options.size()];
		for (int i = 0; i < names.length; i++) names[i] = Coach.PIECE_NAMES[Engine.promo(options.get(i))];
		for (int i = 0; i < names.length; i++) names[i] = Character.toUpperCase(names[i].charAt(0)) + names[i].substring(1);
		new AlertDialog.Builder(this).setTitle("Promote to")
				.setItems(names, new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int which) { humanMove(options.get(which)); }
				}).show();
	}

	private void humanMove(final int m) {
		board.clearHint();
		hideCoach();
		final Engine before = game.pos.copy();
		final int verBefore = version;
		boolean white = game.whiteToMove();
		int captured = game.pos.b[Engine.to(m)];
		if (!game.play(m)) return;
		version++;
		stopClock();
		addIncrement(white);
		afterMove(m, captured);
		if (game.isOver()) { endGame(); return; }
		if (coachOn() && mode != MODE_FRIEND) {
			runCoach(before, m, verBefore, true);
			return;
		}
		if (coachOn()) runCoach(before, m, verBefore, false);
		startTurn();
	}

	// ------------------------------------------------------------ coach

	private void runCoach(final Engine before, final int m, final int verBefore, final boolean blocking) {
		final Engine after = game.pos.copy();
		final int ply = game.ply() - 1;
		if (blocking) { board.setInteractive(false); status.setText("Coach is checking your move…"); }
		submit(new Runnable() {
			@Override public void run() {
				Engine.Result known = preVersion == verBefore ? pre : null;
				Engine.Result best = known != null ? known : Coach.analyzePosition(before, Coach.DEPTH, 700);
				Engine.Result afterRes = Coach.analyzePosition(after, Coach.DEPTH, 700);
				final Coach.Verdict v = Coach.judge(before, m, best, afterRes);
				h.post(new Runnable() {
					@Override public void run() {
						if (isFinishing() || version != verBefore + 1) { if (blocking && version == verBefore + 1) startTurn(); return; }
						verdicts.put(ply, v);
						showVerdict(v, m);
						if (v.cls == Coach.BRILLIANT) announce(Achievements.unlock(profile, "brilliant"));
						if (!blocking) return;
						if (v.cls >= Coach.MISTAKE) {
							coachPaused = true;
							coachActions.setVisibility(View.VISIBLE);
							stopClock();
							renderStatus(); renderButtons();
						} else {
							startTurn();
						}
					}
				});
			}
		});
	}

	private void showVerdict(Coach.Verdict v, int m) {
		coachBanner.setVisibility(View.VISIBLE);
		coachActions.setVisibility(View.GONE);
		coachText.setTextColor(getResources().getColor(R.color.text));
		String label = Coach.LABEL[v.cls];
		String text = v.text.startsWith(label) ? v.text : label + " · " + v.text;
		SpannableString s = new SpannableString(text);
		s.setSpan(new ForegroundColorSpan(Coach.COLOR[v.cls]), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		s.setSpan(new StyleSpan(android.graphics.Typeface.BOLD), 0, label.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
		coachText.setText(s);
		board.setBadge(Engine.row(Engine.to(m)), Engine.col(Engine.to(m)), v.cls);
		renderMoves();
	}

	private void hideCoach() {
		// Keep the panel's space while the coach is on so the board doesn't jump in size.
		coachBanner.setVisibility(coachOn() && !ended ? View.VISIBLE : View.GONE);
		coachActions.setVisibility(View.GONE);
		coachText.setTextColor(getResources().getColor(R.color.text_dim));
		coachText.setText(mode == MODE_FRIEND ? "Coach is watching both players." : "Coach is watching. Make your move!");
		board.clearBadge();
	}

	public void coachTryAgain(View v) {
		if (!coachPaused) return;
		coachPaused = false;
		usedHelp = true;
		game.undo();
		verdicts.remove(game.ply());
		version++;
		hideCoach();
		renderBoard(false);
		startTurn();
	}

	public void coachKeep(View v) {
		if (!coachPaused) return;
		coachPaused = false;
		coachActions.setVisibility(View.GONE);
		startTurn();
	}

	// ------------------------------------------------------------ buttons

	public void flipBoard(View v) {
		board.setFlipped(!board.isFlipped());
		renderCards();
		renderClocks();
	}

	public void undo(View view) {
		if (ended || coachPaused) return;
		if (aiThinking) {
			aiToken++;
			Engine e = runningEngine;
			if (e != null) e.stop = true;
			aiThinking = false;
		}
		stopClock();
		if (mode == MODE_FRIEND) {
			game.undo();
		} else {
			if (!game.moves.isEmpty()) game.undo();
			while (!game.moves.isEmpty() && game.whiteToMove() != humanWhite) game.undo();
		}
		for (int k = game.ply(); k < game.ply() + 3; k++) verdicts.remove(k);
		usedHelp = true;
		version++;
		hideCoach();
		board.clearHint();
		if (mode == MODE_FRIEND && autoFlipMode()) board.setFlipped(!game.whiteToMove());
		renderBoard(false);
		startTurn();
	}

	public void hint(View view) {
		if (ended || aiThinking || hintBusy || coachPaused || fog()) return;
		final Monetization money = Monetization.get(this);
		if (money.hintsLeft() <= 0) { offerMoreHints(); return; }
		money.useHint();
		hintBusy = true;
		usedHelp = true;
		renderStatus(); renderButtons();
		final int ver = version;
		final Engine e = game.pos.copy();
		submit(new Runnable() {
			@Override public void run() {
				final Engine.Result r = e.searcher().analyze(6, 1500);
				h.post(new Runnable() {
					@Override public void run() {
						hintBusy = false;
						renderStatus(); renderButtons();
						if (ver != version || r.move == 0) return;
						int t = game.uiTarget(r.move);
						board.setHint(Engine.row(Engine.from(r.move)), Engine.col(Engine.from(r.move)), Engine.row(t), Engine.col(t));
						status.setText("Hint: try " + game.pos.san(r.move));
					}
				});
			}
		});
	}

	private void offerMoreHints() {
		final Monetization money = Monetization.get(this);
		AlertDialog.Builder b = new AlertDialog.Builder(this).setTitle("Out of hints for today")
				.setMessage("You get " + Monetization.FREE_HINTS_PER_DAY + " free hints every day."
						+ (money.rewardedReady() ? " Watch a short video for " + Monetization.HINTS_PER_REWARD + " more," : "")
						+ " or go Premium for unlimited hints and no ads.")
				.setNegativeButton("Go Premium", new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int w) { startActivity(new Intent(GameActivity.this, PremiumActivity.class)); }
				})
				.setNeutralButton("Not now", null);
		if (money.rewardedReady()) {
			b.setPositiveButton("Watch video", new DialogInterface.OnClickListener() {
				@Override public void onClick(DialogInterface d, int w) {
					stopClock();
					money.showRewarded(GameActivity.this, new Runnable() {
						@Override public void run() {
							money.addHints(Monetization.HINTS_PER_REWARD);
							Ui.banner(banner, "+" + Monetization.HINTS_PER_REWARD + " hints");
						}
					}, new Runnable() {
						@Override public void run() { renderButtons(); if (!ended && !coachPaused) startClock(); }
					});
				}
			});
		}
		b.show();
	}

	public void offerDraw(View view) {
		if (ended || aiThinking || coachPaused) return;
		if (mode != MODE_FRIEND) {
			final Engine e = game.pos.copy();
			submit(new Runnable() {
				@Override public void run() {
					final int humanScore = e.searcher().analyze(4, 600).score;
					h.post(new Runnable() {
						@Override public void run() {
							int aiScore = -humanScore;
							if (aiScore < -150 || (game.ply() >= 80 && Math.abs(aiScore) < 40)) {
								Ui.banner(banner, opponentName() + " accepts the draw");
								game.finish(Game.DRAW, "Draw by agreement");
								endGame();
							} else {
								Ui.banner(banner, opponentName() + " declines the draw");
							}
						}
					});
				}
			});
			return;
		}
		String side = game.whiteToMove() ? "White" : "Black", other = game.whiteToMove() ? "Black" : "White";
		new AlertDialog.Builder(this).setTitle("Draw offered")
				.setMessage(side + " offers a draw.\n" + other + ", do you accept?")
				.setPositiveButton("Accept", new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int w) { game.finish(Game.DRAW, "Draw by agreement"); endGame(); }
				}).setNegativeButton("Decline", null).show();
	}

	public void resign(View view) {
		if (ended || aiThinking || coachPaused) return;
		final boolean whiteResigns = mode == MODE_FRIEND ? game.whiteToMove() : humanWhite;
		String q = mode == MODE_FRIEND ? (whiteResigns ? "White" : "Black") + " resigns?" : "Resign this game?";
		new AlertDialog.Builder(this).setTitle(q)
				.setPositiveButton("Resign", new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int w) {
						game.finish(whiteResigns ? Game.BLACK_WINS : Game.WHITE_WINS, (whiteResigns ? "White" : "Black") + " resigned");
						endGame();
					}
				}).setNegativeButton("Keep playing", null).show();
	}

	public void share(View view) {
		new AlertDialog.Builder(this).setTitle("Share")
				.setItems(new String[] { "Picture of the board", "Game moves (PGN)" }, new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int which) {
						String caption = ((TextView) findViewById(R.id.game_title)).getText().toString();
						if (ended) caption = ((TextView) findViewById(R.id.result_title)).getText().toString();
						if (which == 0) Ui.shareImage(GameActivity.this, board.snapshot(), caption);
						else Ui.shareText(GameActivity.this, "Chess game", pgnWithNames());
					}
				}).show();
	}

	private String pgnWithNames() {
		String me = mode == MODE_FRIEND ? "White" : "You", them = mode == MODE_FRIEND ? "Black"
				: mode == MODE_CAMPAIGN ? Campaign.OPPONENTS[campaign].name + " (campaign)" : "Computer (level " + level + ")";
		game.tags.put("White", mode == MODE_FRIEND || humanWhite ? me : them);
		game.tags.put("Black", mode == MODE_FRIEND ? them : humanWhite ? them : me);
		game.tags.put("Event", mode == MODE_CAMPAIGN ? "Campaign" : mode == MODE_FRIEND ? "Two players" : "vs Computer");
		return game.toPgn();
	}

	// ------------------------------------------------------------ end of game

	private void endGame() {
		if (ended) return;
		ended = true;
		aiToken++;
		aiThinking = false;
		stopClock();
		clearSession(this);
		coachActions.setVisibility(View.GONE);
		coachPaused = false;
		board.setInteractive(false);
		cover.setVisibility(View.GONE);
		coverShown = false;
		board.setVisibility(null);
		renderPanels();

		int res = game.result;
		boolean draw = res == Game.DRAW;
		boolean whiteWon = res == Game.WHITE_WINS;
		boolean humanWon = mode != MODE_FRIEND && !draw && whiteWon == humanWhite;
		boolean humanLost = mode != MODE_FRIEND && !draw && !humanWon;

		String title;
		if (mode == MODE_FRIEND) title = draw ? "Draw" : (whiteWon ? "White wins!" : "Black wins!");
		else if (humanWon) title = "You won!";
		else if (draw) title = "Draw";
		else title = mode == MODE_CAMPAIGN ? Campaign.OPPONENTS[campaign].name + " wins" : "You lost";
		((TextView) findViewById(R.id.result_title)).setText(title);
		status.setText(game.reason);
		status.setTextColor(getResources().getColor(R.color.text_dim));

		if (draw) Sounds.play("draw");
		else if (humanLost) Sounds.play("lose");
		else {
			Sounds.play("win");
			final ConfettiView cv = (ConfettiView) findViewById(R.id.confetti);
			cv.setVisibility(View.VISIBLE);
			cv.post(new Runnable() { @Override public void run() { cv.burst(); } });
		}
		Sounds.buzz(board, true);

		Monetization.get(this).onGameFinished();
		StringBuilder details = new StringBuilder(game.reason);
		List<Achievements.Def> unlocked = new ArrayList<Achievements.Def>();
		int xp;
		if (mode == MODE_FRIEND) {
			xp = 15;
			profile.touchDay();
		} else {
			profile.recordResult(humanWon, draw);
			int delta = profile.updateRating(Engine.LEVEL_RATING[level], humanWon ? 1 : draw ? 0.5 : 0);
			details.append("\nRating ").append(profile.rating()).append(" (").append(delta >= 0 ? "+" : "").append(delta).append(")");
			xp = humanWon ? 30 + 10 * level : draw ? 15 + 3 * level : 10;
			unlocked.addAll(checkAchievements(humanWon));
		}
		if (profile.dayStreak() >= 7) unlocked.addAll(Achievements.unlock(profile, "daily_7"));
		xp += 100 * unlocked.size();
		int newLevel = profile.addXp(xp);
		details.append("\n+").append(xp).append(" XP");
		if (newLevel > 0) {
			details.append(" · Level up! You are now level ").append(newLevel);
			Ui.banner(banner, "Level up! You reached level " + newLevel);
			for (Themes.Board b : Themes.BOARDS) if (b.unlockLevel == newLevel) Ui.banner(banner, "New board unlocked: " + b.name);
			for (Themes.Pieces p : Themes.PIECES) if (p.unlockLevel == newLevel) Ui.banner(banner, "New pieces unlocked: " + p.name);
		}
		announce(unlocked);

		if (mode == MODE_CAMPAIGN && humanWon) {
			finalStars = usedHelp ? 1 : 2;
			profile.setStars(campaign, finalStars);
			LinearLayout stars = (LinearLayout) findViewById(R.id.result_stars);
			stars.setVisibility(View.VISIBLE);
			Ui.stars(stars, finalStars, 3);
			if (profile.campaignBeaten() == Campaign.OPPONENTS.length) announce(Achievements.unlock(profile, "campaign_done"));
		}
		((TextView) findViewById(R.id.result_details)).setText(details.toString());
		renderButtons();
		if (game.ply() >= 2) startReview(humanWon);
	}

	private List<Achievements.Def> checkAchievements(boolean won) {
		List<String> ids = new ArrayList<String>();
		if (won) {
			ids.add("first_win");
			if (level >= 5) ids.add("beat_5");
			if (level >= 10) ids.add("beat_10");
			if (profile.winStreak() >= 3) ids.add("streak_3");
			if (profile.winStreak() >= 5) ids.add("streak_5");
			if (timed()) ids.add("blitz_win");
			if (game.reason.equals("Checkmate")) {
				Game prev = game.prefix(game.ply() - 1);
				int mover = Math.abs(prev.pos.b[Engine.from(game.lastMove())]);
				if (mover == Engine.N) ids.add("knight_mate");
				if (mover == Engine.P) ids.add("pawn_mate");
			}
			if (variant == Engine.KING_OF_THE_HILL && game.reason.startsWith("King")) ids.add("koth_win");
			if (variant == Engine.THREE_CHECK && game.reason.startsWith("Three")) ids.add("three_check_win");
			profile.addWonVariant(variant);
			if (profile.wonVariants().size() >= 5) ids.add("explorer");
		}
		Engine e = Engine.fromFen(game.startFen, variant);
		for (int m : game.moves) {
			if (e.whiteToMove == humanWhite && Engine.promo(m) != 0) ids.add("promote");
			e.make(m);
		}
		return Achievements.unlock(profile, ids.toArray(new String[0]));
	}

	private void announce(List<Achievements.Def> defs) {
		for (Achievements.Def d : defs) {
			Sounds.play("achievement");
			Ui.banner(banner, "Achievement unlocked: " + d.title);
		}
	}

	private void startReview(final boolean humanWon) {
		final Game copy = Game.fromPgn(game.toPgn());
		if (copy == null) return;
		final String pgn = game.toPgn();
		final TextView det = (TextView) findViewById(R.id.result_details);
		det.append("\nAnalysing your game…");
		submit(new Runnable() {
			@Override public void run() {
				final Coach.Review rv = Coach.review(copy, null, null);
				ReviewCache.put(pgn, rv);
				h.post(new Runnable() {
					@Override public void run() {
						if (isFinishing()) return;
						String txt = det.getText().toString().replace("\nAnalysing your game…", "");
						if (mode == MODE_FRIEND) {
							txt += String.format("\nAccuracy: White %.0f%% · Black %.0f%%", rv.accuracyWhite, rv.accuracyBlack);
						} else {
							double acc = humanWhite ? rv.accuracyWhite : rv.accuracyBlack;
							txt += String.format("\nYour accuracy: %.0f%%", acc);
							if (humanWon && acc >= 90) announce(Achievements.unlock(profile, "accurate_90"));
							if (mode == MODE_CAMPAIGN && humanWon && !usedHelp && acc >= 75) {
								finalStars = 3;
								profile.setStars(campaign, 3);
								Ui.stars((LinearLayout) findViewById(R.id.result_stars), 3, 3);
								announce(Achievements.unlock(profile, "three_stars"));
							}
						}
						det.setText(txt);
					}
				});
			}
		});
	}

	public void review(View v) {
		Monetization.get(this).maybeShowInterstitial(this, new Runnable() { @Override public void run() { openReview(); } });
	}

	private void openReview() {
		Intent i = new Intent(this, ReviewActivity.class);
		i.putExtra(ReviewActivity.EXTRA_PGN, pgnWithNames());
		i.putExtra(ReviewActivity.EXTRA_FLIPPED, mode != MODE_FRIEND && !humanWhite);
		startActivity(i);
	}

	public void rematch(View v) {
		Monetization.get(this).maybeShowInterstitial(this, new Runnable() { @Override public void run() { doRematch(); } });
	}

	private void doRematch() {
		aiToken++;
		findViewById(R.id.result_stars).setVisibility(View.GONE);
		newGame();
		hideCoach();
		setupOrientation();
		renderBoard(false);
		startTurn();
	}

	public void exitGame(View v) {
		Monetization.get(this).maybeShowInterstitial(this, new Runnable() { @Override public void run() { doExit(); } });
	}

	private void doExit() {
		if (saved || game.ply() < 2) { finish(); return; }
		new AlertDialog.Builder(this).setTitle("Save this game?")
				.setMessage("Saved games can be replayed and reviewed later.")
				.setPositiveButton("Save", new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int w) {
						Intent i = new Intent(GameActivity.this, RenameActivity.class);
						i.putExtra(RenameActivity.EXTRA_PGN, pgnWithNames());
						saved = true;
						startActivity(i);
						finish();
					}
				})
				.setNegativeButton("Don't save", new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int w) { finish(); }
				}).show();
	}

	@SuppressWarnings("unused")
	private static int dim(int color) { return Color.argb(150, Color.red(color), Color.green(color), Color.blue(color)); }

	@SuppressWarnings("unused")
	private static final int CENTER = Gravity.CENTER;
}
