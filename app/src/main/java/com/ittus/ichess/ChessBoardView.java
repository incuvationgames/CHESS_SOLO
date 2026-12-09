package com.ittus.ichess;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.StringTokenizer;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;
import android.view.animation.DecelerateInterpolator;

/**
 * Scalable chess board. Rows and columns use 1..8 (row 1 = white's back rank,
 * column 1 = file a). Supports tap and drag moves, themes, piece sets,
 * coach badges, hint arrows, fog of war and tabletop (face-to-face) mode.
 */
public class ChessBoardView extends View {

	public interface Listener {
		boolean canSelect(int row, int col);
		List<int[]> legalTargets(int row, int col);
		void onMoveRequested(int orow, int ocol, int nrow, int ncol);
	}

	private static final Map<String, Bitmap> bitmapCache = new HashMap<String, Bitmap>();

	private Themes.Board theme = Themes.BOARDS[0];
	private String piecePrefix = "piece_";

	private final Paint light = new Paint(), dark = new Paint();
	private final Paint lastMovePaint = new Paint(), selectPaint = new Paint(), hintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint dotPaint = new Paint(Paint.ANTI_ALIAS_FLAG), ringPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint checkPaint = new Paint(Paint.ANTI_ALIAS_FLAG), coordPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint bmpPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
	private final Paint framePaint = new Paint(Paint.ANTI_ALIAS_FLAG), fogPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint badgePaint = new Paint(Paint.ANTI_ALIAS_FLAG), badgeText = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint arrowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Rect src = new Rect();
	private final RectF dst = new RectF();

	private int[][] pieces = new int[9][9];
	private boolean hasPosition, flipped, tabletop, interactive = true, showTargets = true;
	private Listener listener;

	private int selRow = -1, selCol = -1;
	private List<int[]> targets = new ArrayList<int[]>();
	private int lastFromR = -1, lastFromC, lastToR = -1, lastToC;
	private final List<int[]> lastChanged = new ArrayList<int[]>();
	private int checkRow = -1, checkCol = -1;
	private float checkPulse = 1f;
	private ValueAnimator checkAnim;
	private int[] hint;                 // {orow, ocol, nrow, ncol}
	private int[] badge;                // {row, col, cls}
	private boolean[][] visible;        // fog of war: null = everything visible

	// slide animation
	private int animPiece, animFromR, animFromC, animToR, animToC;
	private float animProgress = 1f;
	private ValueAnimator animator;

	// dragging
	private boolean dragging;
	private float dragX, dragY;

	private float sq, ox, oy, frame;

	public ChessBoardView(Context c) { this(c, null); }

	public ChessBoardView(Context c, AttributeSet a) {
		super(c, a);
		lastMovePaint.setColor(Color.argb(115, 246, 222, 80));
		selectPaint.setColor(Color.argb(150, 246, 222, 80));
		hintPaint.setColor(Color.argb(130, 90, 170, 255));
		dotPaint.setColor(Color.argb(75, 0, 0, 0));
		ringPaint.setColor(Color.argb(75, 0, 0, 0));
		ringPaint.setStyle(Paint.Style.STROKE);
		coordPaint.setTypeface(Typeface.DEFAULT_BOLD);
		fogPaint.setColor(Color.argb(235, 40, 44, 58));
		badgeText.setColor(Color.WHITE);
		badgeText.setTypeface(Typeface.DEFAULT_BOLD);
		badgeText.setTextAlign(Paint.Align.CENTER);
		arrowPaint.setColor(Color.argb(200, 60, 140, 255));
		arrowPaint.setStrokeCap(Paint.Cap.ROUND);
		applyTheme();
	}

	// ------------------------------------------------------------ bitmaps

	static Bitmap bitmapFor(Resources res, String prefix, int code) {
		String name = prefix + (code > 0 ? "w" : "b") + " pnbrqk".charAt(Math.abs(code));
		Bitmap b = bitmapCache.get(name);
		if (b == null) {
			int id = res.getIdentifier(name, "drawable", "com.ittus.ichess");
			if (id == 0) id = res.getIdentifier("piece_" + name.substring(name.length() - 2), "drawable", "com.ittus.ichess");
			b = BitmapFactory.decodeResource(res, id);
			bitmapCache.put(name, b);
		}
		return b;
	}

	/** Bitmap in the player's chosen piece set. */
	static Bitmap bitmapFor(Context c, int code) {
		return bitmapFor(c.getResources(), Themes.pieces(Profile.get(c).pieceSet()).prefix, code);
	}

	// ------------------------------------------------------------ configuration

	public void setListener(Listener l) { listener = l; }
	public void setInteractive(boolean b) { interactive = b; if (!b) clearSelection(); }
	public boolean isFlipped() { return flipped; }
	public void setFlipped(boolean f) { flipped = f; invalidate(); }
	public void setTabletop(boolean t) { tabletop = t; invalidate(); }
	public void setShowTargets(boolean s) { showTargets = s; }
	public void setVisibility(boolean[][] v) { visible = v; invalidate(); }

	/** Apply the player's chosen theme and piece set. */
	public void loadPreferences() {
		Profile p = Profile.get(getContext());
		theme = Themes.board(p.boardTheme());
		piecePrefix = Themes.pieces(p.pieceSet()).prefix;
		showTargets = p.showMoves();
		applyTheme();
		invalidate();
	}

	private void applyTheme() {
		light.setShader(null);
		dark.setShader(null);
		light.setColor(theme.light);
		dark.setColor(theme.dark);
		framePaint.setColor(theme.frame);
		if (theme.texLight != 0 && sq > 0) {
			light.setShader(texture(theme.texLight));
			dark.setShader(texture(theme.texDark));
		}
	}

	private Shader texture(int resId) {
		Bitmap bm = BitmapFactory.decodeResource(getResources(), resId);
		BitmapShader s = new BitmapShader(bm, Shader.TileMode.MIRROR, Shader.TileMode.MIRROR);
		Matrix m = new Matrix();
		float scale = (sq * 4) / bm.getWidth();
		m.setScale(scale, scale);
		m.postTranslate(ox, oy);
		s.setLocalMatrix(m);
		return s;
	}

	public void setCheckSquare(int row, int col) {
		if (row == checkRow && col == checkCol) return;
		checkRow = row; checkCol = col;
		if (checkAnim != null) { checkAnim.cancel(); checkAnim = null; }
		if (row > 0) {
			checkAnim = ValueAnimator.ofFloat(0.55f, 1f);
			checkAnim.setDuration(650);
			checkAnim.setRepeatMode(ValueAnimator.REVERSE);
			checkAnim.setRepeatCount(5);
			checkAnim.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
				@Override public void onAnimationUpdate(ValueAnimator a) { checkPulse = (Float) a.getAnimatedValue(); invalidate(); }
			});
			checkAnim.start();
		} else {
			checkPulse = 1f;
		}
		invalidate();
	}

	public void setHint(int orow, int ocol, int nrow, int ncol) { hint = new int[] { orow, ocol, nrow, ncol }; invalidate(); }
	public void clearHint() { hint = null; invalidate(); }
	public void setBadge(int row, int col, int cls) { badge = new int[] { row, col, cls }; invalidate(); }
	public void clearBadge() { badge = null; invalidate(); }

	public void clearSelection() {
		selRow = selCol = -1;
		targets.clear();
		dragging = false;
		invalidate();
	}

	/** Show a position with an optional last move (rows/cols 1..8, -1 for none). */
	public void setPosition(int[][] grid, int fromR, int fromC, int toR, int toC, boolean animate) {
		lastChanged.clear();
		hint = null;
		badge = null;
		clearSelection();
		lastFromR = fromR; lastFromC = fromC; lastToR = toR; lastToC = toC;
		if (animate && hasPosition && fromR > 0 && toR > 0 && grid[toR][toC] != 0) {
			animPiece = grid[toR][toC];
			animFromR = fromR; animFromC = fromC; animToR = toR; animToC = toC;
			startAnim();
		} else {
			animProgress = 1f;
		}
		int[][] copy = new int[9][9];
		for (int r = 1; r <= 8; r++) System.arraycopy(grid[r], 0, copy[r], 0, 9);
		pieces = copy;
		hasPosition = true;
		invalidate();
	}

	/** Legacy text format (recordings made by version 1–3): highlights changed squares. */
	public void setPosition(String state, boolean animate) {
		int[][] next = parse(state);
		List<int[]> changed = new ArrayList<int[]>();
		if (hasPosition) {
			for (int r = 1; r <= 8; r++)
				for (int c = 1; c <= 8; c++)
					if (next[r][c] != pieces[r][c]) changed.add(new int[] { r, c });
		}
		int[] from = null, to = null;
		for (int[] s : changed) if (pieces[s[0]][s[1]] != 0 && next[s[0]][s[1]] == 0) from = s;
		if (from != null) {
			int moving = pieces[from[0]][from[1]];
			for (int[] s : changed) {
				int after = next[s[0]][s[1]];
				if (after != 0 && Integer.signum(after) == Integer.signum(moving)) to = s;
			}
		}
		if (changed.size() <= 4 && from != null && to != null) setPosition(next, from[0], from[1], to[0], to[1], animate);
		else setPosition(next, -1, 0, -1, 0, false);
		lastChanged.addAll(changed);
	}

	static int[][] parse(String state) {
		int[][] g = new int[9][9];
		StringTokenizer st = new StringTokenizer(state, "\n");
		int row = 8;
		while (st.hasMoreTokens() && row >= 1) {
			String line = st.nextToken();
			for (int c = 1; c <= 8 && c * 2 <= line.length(); c++) {
				char color = line.charAt((c - 1) * 2), kind = line.charAt((c - 1) * 2 + 1);
				if (color != 'w' && color != 'b') continue;
				int code = "pNBRQK".indexOf(kind) + 1;
				g[row][c] = color == 'w' ? code : -code;
			}
			row--;
		}
		return g;
	}

	private void startAnim() {
		if (animator != null) animator.cancel();
		animator = ValueAnimator.ofFloat(0f, 1f);
		animator.setDuration(200);
		animator.setInterpolator(new DecelerateInterpolator());
		animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
			@Override public void onAnimationUpdate(ValueAnimator a) { animProgress = (Float) a.getAnimatedValue(); invalidate(); }
		});
		animProgress = 0f;
		animator.start();
	}

	int[][] getPieces() { return pieces; }

	/** Snapshot of the board as a bitmap (for sharing). */
	Bitmap snapshot() {
		Bitmap bm = Bitmap.createBitmap(getWidth(), getHeight(), Bitmap.Config.ARGB_8888);
		draw(new Canvas(bm));
		return bm;
	}

	// ------------------------------------------------------------ layout & drawing

	@Override
	protected void onMeasure(int wSpec, int hSpec) {
		int w = MeasureSpec.getSize(wSpec), h = MeasureSpec.getSize(hSpec);
		int size = w;
		if (MeasureSpec.getMode(hSpec) != MeasureSpec.UNSPECIFIED && h > 0) size = Math.min(w, h);
		setMeasuredDimension(size, size);
	}

	@Override
	protected void onSizeChanged(int w, int h, int ow, int oh) {
		int size = Math.min(w, h);
		frame = size * 0.03f;
		sq = (size - 2 * frame) / 8f;
		ox = (w - size) / 2f + frame;
		oy = (h - size) / 2f + frame;
		coordPaint.setTextSize(sq * 0.21f);
		ringPaint.setStrokeWidth(sq * 0.08f);
		badgeText.setTextSize(sq * 0.24f);
		arrowPaint.setStrokeWidth(sq * 0.16f);
		applyTheme();
	}

	private float x(int col) { return ox + (flipped ? 8 - col : col - 1) * sq; }
	private float y(int row) { return oy + (flipped ? row - 1 : 8 - row) * sq; }

	private boolean isVisible(int r, int c) { return visible == null || visible[r][c]; }

	@Override
	protected void onDraw(Canvas canvas) {
		float size = sq * 8 + 2 * frame;
		dst.set(ox - frame, oy - frame, ox - frame + size, oy - frame + size);
		canvas.drawRoundRect(dst, frame, frame, framePaint);

		for (int r = 1; r <= 8; r++)
			for (int c = 1; c <= 8; c++)
				canvas.drawRect(x(c), y(r), x(c) + sq, y(r) + sq, (r + c) % 2 == 0 ? dark : light);

		if (lastFromR > 0 && isVisible(lastFromR, lastFromC)) fill(canvas, lastFromR, lastFromC, lastMovePaint);
		if (lastToR > 0 && isVisible(lastToR, lastToC)) fill(canvas, lastToR, lastToC, lastMovePaint);
		for (int[] s : lastChanged) fill(canvas, s[0], s[1], lastMovePaint);
		if (hint != null) { fill(canvas, hint[0], hint[1], hintPaint); if (hint[2] > 0) fill(canvas, hint[2], hint[3], hintPaint); }
		if (selRow > 0) fill(canvas, selRow, selCol, selectPaint);
		if (checkRow > 0) {
			float cx = x(checkCol) + sq / 2, cy = y(checkRow) + sq / 2;
			int alpha = (int) (230 * checkPulse);
			checkPaint.setShader(new android.graphics.RadialGradient(cx, cy, sq * 0.72f,
					Color.argb(alpha, 235, 40, 30), Color.argb(0, 235, 40, 30), Shader.TileMode.CLAMP));
			canvas.drawRect(x(checkCol), y(checkRow), x(checkCol) + sq, y(checkRow) + sq, checkPaint);
		}

		// coordinates
		for (int i = 1; i <= 8; i++) {
			int fileRow = flipped ? 8 : 1;
			coordPaint.setColor((fileRow + i) % 2 == 0 ? theme.coordDark : theme.coordLight);
			String file = String.valueOf((char) ('a' + i - 1));
			canvas.drawText(file, x(i) + sq - coordPaint.measureText(file) - sq * 0.06f, y(fileRow) + sq - sq * 0.07f, coordPaint);
			int rankCol = flipped ? 8 : 1;
			coordPaint.setColor((i + rankCol) % 2 == 0 ? theme.coordDark : theme.coordLight);
			canvas.drawText(String.valueOf(i), x(rankCol) + sq * 0.06f, y(i) + coordPaint.getTextSize() + sq * 0.02f, coordPaint);
		}

		boolean animating = animProgress < 1f;
		for (int r = 1; r <= 8; r++) {
			for (int c = 1; c <= 8; c++) {
				int p = pieces[r][c];
				if (p == 0 || !isVisible(r, c)) continue;
				if (animating && r == animToR && c == animToC) continue;
				if (dragging && r == selRow && c == selCol) continue;
				drawPiece(canvas, p, x(c), y(r), 1f);
			}
		}

		// fog
		if (visible != null) {
			for (int r = 1; r <= 8; r++)
				for (int c = 1; c <= 8; c++)
					if (!visible[r][c]) {
						canvas.drawRect(x(c), y(r), x(c) + sq, y(r) + sq, fogPaint);
					}
		}

		if (showTargets) {
			for (int[] t : targets) {
				float cx = x(t[1]) + sq / 2, cy = y(t[0]) + sq / 2;
				if (pieces[t[0]][t[1]] != 0 && isVisible(t[0], t[1])) canvas.drawCircle(cx, cy, sq * 0.44f, ringPaint);
				else canvas.drawCircle(cx, cy, sq * 0.15f, dotPaint);
			}
		}

		if (hint != null && hint[2] > 0) drawArrow(canvas, hint[0], hint[1], hint[2], hint[3]);

		if (animating) {
			float fx = x(animFromC), fy = y(animFromR), tx = x(animToC), ty = y(animToR);
			if (isVisible(animToR, animToC))
				drawPiece(canvas, animPiece, fx + (tx - fx) * animProgress, fy + (ty - fy) * animProgress, 1f);
		}
		if (badge != null) drawBadge(canvas, badge[0], badge[1], badge[2]);
		if (dragging && selRow > 0) {
			drawPiece(canvas, pieces[selRow][selCol], dragX - sq * 0.6f, dragY - sq * 0.9f, 1.2f);
		}
	}

	private void fill(Canvas canvas, int r, int c, Paint p) {
		canvas.drawRect(x(c), y(r), x(c) + sq, y(r) + sq, p);
	}

	private void drawPiece(Canvas canvas, int code, float left, float top, float scale) {
		Bitmap bm = bitmapFor(getResources(), piecePrefix, code);
		src.set(0, 0, bm.getWidth(), bm.getHeight());
		float s = sq * scale, pad = s * 0.03f;
		dst.set(left + pad, top + pad, left + s - pad, top + s - pad);
		boolean rotate = tabletop && (flipped ? code > 0 : code < 0);
		if (rotate) {
			canvas.save();
			canvas.rotate(180, dst.centerX(), dst.centerY());
			canvas.drawBitmap(bm, src, dst, bmpPaint);
			canvas.restore();
		} else {
			canvas.drawBitmap(bm, src, dst, bmpPaint);
		}
	}

	private void drawArrow(Canvas canvas, int r1, int c1, int r2, int c2) {
		float x1 = x(c1) + sq / 2, y1 = y(r1) + sq / 2, x2 = x(c2) + sq / 2, y2 = y(r2) + sq / 2;
		double ang = Math.atan2(y2 - y1, x2 - x1);
		float head = sq * 0.42f;
		float ex = (float) (x2 - Math.cos(ang) * head * 0.8), ey = (float) (y2 - Math.sin(ang) * head * 0.8);
		arrowPaint.setStyle(Paint.Style.STROKE);
		canvas.drawLine(x1, y1, ex, ey, arrowPaint);
		Path p = new Path();
		p.moveTo(x2, y2);
		p.lineTo((float) (x2 - head * Math.cos(ang - 0.5)), (float) (y2 - head * Math.sin(ang - 0.5)));
		p.lineTo((float) (x2 - head * Math.cos(ang + 0.5)), (float) (y2 - head * Math.sin(ang + 0.5)));
		p.close();
		arrowPaint.setStyle(Paint.Style.FILL);
		canvas.drawPath(p, arrowPaint);
	}

	private void drawBadge(Canvas canvas, int r, int c, int cls) {
		float rad = sq * 0.2f;
		float cx = x(c) + sq - rad * 0.55f, cy = y(r) + rad * 0.55f;
		badgePaint.setColor(Color.argb(90, 0, 0, 0));
		canvas.drawCircle(cx + rad * 0.08f, cy + rad * 0.12f, rad, badgePaint);
		badgePaint.setColor(Coach.COLOR[cls]);
		canvas.drawCircle(cx, cy, rad, badgePaint);
		if (cls == Coach.BEST) {
			Path star = new Path();
			for (int i = 0; i < 10; i++) {
				double a = -Math.PI / 2 + i * Math.PI / 5;
				float rr = i % 2 == 0 ? rad * 0.62f : rad * 0.26f;
				float px = (float) (cx + Math.cos(a) * rr), py = (float) (cy + Math.sin(a) * rr);
				if (i == 0) star.moveTo(px, py); else star.lineTo(px, py);
			}
			star.close();
			badgeText.setStyle(Paint.Style.FILL);
			canvas.drawPath(star, badgeText);
		} else if (cls == Coach.GOOD) {
			Paint p = new Paint(badgeText);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(rad * 0.2f);
			p.setStrokeCap(Paint.Cap.ROUND);
			Path tick = new Path();
			tick.moveTo(cx - rad * 0.42f, cy + rad * 0.02f);
			tick.lineTo(cx - rad * 0.1f, cy + rad * 0.34f);
			tick.lineTo(cx + rad * 0.45f, cy - rad * 0.3f);
			canvas.drawPath(tick, p);
		} else {
			badgeText.setStyle(Paint.Style.FILL);
			canvas.drawText(Coach.SYMBOL[cls], cx, cy + badgeText.getTextSize() * 0.36f, badgeText);
		}
	}

	// ------------------------------------------------------------ touch

	private int[] squareAt(float px, float py) {
		int cIdx = (int) Math.floor((px - ox) / sq), rIdx = (int) Math.floor((py - oy) / sq);
		if (cIdx < 0 || cIdx > 7 || rIdx < 0 || rIdx > 7) return null;
		return new int[] { flipped ? rIdx + 1 : 8 - rIdx, flipped ? 8 - cIdx : cIdx + 1 };
	}

	private boolean isTarget(int r, int c) {
		for (int[] t : targets) if (t[0] == r && t[1] == c) return true;
		return false;
	}

	private void select(int r, int c) {
		selRow = r; selCol = c;
		targets = listener.legalTargets(r, c);
		Sounds.play("select");
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		if (!interactive || listener == null || !hasPosition) return false;
		int[] s = squareAt(e.getX(), e.getY());
		switch (e.getActionMasked()) {
		case MotionEvent.ACTION_DOWN:
			if (s == null) { clearSelection(); return true; }
			if (selRow > 0 && isTarget(s[0], s[1])) return true; // handled on UP (tap to move)
			if (listener.canSelect(s[0], s[1])) {
				if (s[0] != selRow || s[1] != selCol) select(s[0], s[1]);
				dragging = true;
				dragX = e.getX(); dragY = e.getY();
				invalidate();
			}
			return true;
		case MotionEvent.ACTION_MOVE:
			if (dragging) { dragX = e.getX(); dragY = e.getY(); invalidate(); }
			return true;
		case MotionEvent.ACTION_UP:
			boolean wasDragging = dragging;
			dragging = false;
			if (s == null) { invalidate(); return true; }
			if (selRow > 0 && isTarget(s[0], s[1])) {
				int or = selRow, oc = selCol;
				selRow = selCol = -1;
				targets.clear();
				invalidate();
				listener.onMoveRequested(or, oc, s[0], s[1]);
				return true;
			}
			if (!wasDragging && !listener.canSelect(s[0], s[1])) clearSelection();
			invalidate();
			performClick();
			return true;
		case MotionEvent.ACTION_CANCEL:
			dragging = false;
			invalidate();
			return true;
		default:
			return true;
		}
	}

	@Override
	public boolean performClick() { return super.performClick(); }
}
