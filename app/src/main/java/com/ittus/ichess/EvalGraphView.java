package com.ittus.ichess;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

/** Evaluation graph of a game (white advantage up). Tap to jump to a move. */
public class EvalGraphView extends View {

	public interface Listener { void onPick(int index); }

	private int[] evals = new int[0]; // from white's point of view, index = ply
	private int count, current = -1;
	private int[] marks = new int[0], markColors = new int[0];
	private Listener listener;
	private final Paint white = new Paint(Paint.ANTI_ALIAS_FLAG), mid = new Paint(), cur = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint dot = new Paint(Paint.ANTI_ALIAS_FLAG), bg = new Paint();

	public EvalGraphView(Context c) { this(c, null); }

	public EvalGraphView(Context c, AttributeSet a) {
		super(c, a);
		bg.setColor(Color.rgb(40, 44, 52));
		white.setColor(Color.rgb(235, 235, 228));
		mid.setColor(Color.argb(90, 255, 255, 255));
		cur.setColor(getResources().getColor(R.color.accent));
		cur.setStrokeWidth(3 * getResources().getDisplayMetrics().density);
	}

	public void setListener(Listener l) { listener = l; }

	/** count = number of valid entries in evals (analysis may still be running). */
	public void setData(int[] evals, int count) { this.evals = evals; this.count = count; invalidate(); }
	public void setCurrent(int i) { current = i; invalidate(); }
	public void setMarks(int[] plies, int[] colors) { marks = plies; markColors = colors; invalidate(); }

	private float yOf(int e, float h) {
		double wp = Coach.winPct(e) / 100.0;
		return (float) (h * (1 - wp));
	}

	@Override
	protected void onDraw(Canvas c) {
		float w = getWidth(), h = getHeight();
		c.drawRect(0, 0, w, h, bg);
		int n = Math.max(1, evals.length - 1);
		if (count > 0) {
			Path p = new Path();
			p.moveTo(0, h);
			for (int i = 0; i < count; i++) p.lineTo(w * i / n, yOf(evals[i], h));
			p.lineTo(w * (count - 1) / n, h);
			p.close();
			c.drawPath(p, white);
		}
		c.drawLine(0, h / 2, w, h / 2, mid);
		float r = 3.2f * getResources().getDisplayMetrics().density;
		for (int i = 0; i < marks.length; i++) {
			int ply = marks[i];
			if (ply < 0 || ply >= count) continue;
			dot.setColor(markColors[i]);
			c.drawCircle(w * ply / n, yOf(evals[ply], h), r, dot);
		}
		if (current >= 0) c.drawLine(w * current / n, 0, w * current / n, h, cur);
	}

	@Override
	public boolean onTouchEvent(MotionEvent e) {
		if (listener == null || evals.length < 2) return false;
		int n = evals.length - 1;
		int i = Math.round(e.getX() / getWidth() * n);
		i = Math.max(0, Math.min(Math.max(0, count - 1), i));
		if (e.getAction() == MotionEvent.ACTION_DOWN || e.getAction() == MotionEvent.ACTION_MOVE) listener.onPick(i);
		return true;
	}
}
