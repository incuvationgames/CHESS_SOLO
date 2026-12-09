package com.ittus.ichess;

import java.util.Random;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.util.AttributeSet;
import android.view.View;

/** Celebration confetti drawn over the screen for a couple of seconds. */
public class ConfettiView extends View {

	private static final int[] COLORS = { 0xFFF2B33D, 0xFF7FC96B, 0xFF5AA9FF, 0xFFE5634F, 0xFFB57BFF, 0xFFFFFFFF };
	private float[] x, y, vx, vy, rot, vr, size;
	private int[] color;
	private long start;
	private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Random rnd = new Random();

	public ConfettiView(Context c) { this(c, null); }
	public ConfettiView(Context c, AttributeSet a) { super(c, a); setWillNotDraw(false); }

	public void burst() {
		int n = 160;
		x = new float[n]; y = new float[n]; vx = new float[n]; vy = new float[n];
		rot = new float[n]; vr = new float[n]; size = new float[n]; color = new int[n];
		float w = getWidth(), d = getResources().getDisplayMetrics().density;
		for (int i = 0; i < n; i++) {
			x[i] = w / 2 + (rnd.nextFloat() - 0.5f) * w * 0.3f;
			y[i] = getHeight() * 0.35f;
			double ang = -Math.PI / 2 + (rnd.nextFloat() - 0.5f) * 2.2;
			float speed = (6 + rnd.nextFloat() * 12) * d;
			vx[i] = (float) Math.cos(ang) * speed;
			vy[i] = (float) Math.sin(ang) * speed;
			rot[i] = rnd.nextFloat() * 360;
			vr[i] = (rnd.nextFloat() - 0.5f) * 30;
			size[i] = (4 + rnd.nextFloat() * 5) * d;
			color[i] = COLORS[rnd.nextInt(COLORS.length)];
		}
		start = System.currentTimeMillis();
		setVisibility(VISIBLE);
		postInvalidateOnAnimation();
	}

	@Override
	protected void onDraw(Canvas canvas) {
		if (x == null) return;
		long t = System.currentTimeMillis() - start;
		if (t > 3200) { x = null; setVisibility(GONE); return; }
		float d = getResources().getDisplayMetrics().density;
		int alpha = t < 2400 ? 255 : (int) (255 * (3200 - t) / 800f);
		for (int i = 0; i < x.length; i++) {
			x[i] += vx[i]; y[i] += vy[i];
			vy[i] += 0.35f * d; vx[i] *= 0.99f; rot[i] += vr[i];
			paint.setColor(color[i]);
			paint.setAlpha(alpha);
			canvas.save();
			canvas.rotate(rot[i], x[i], y[i]);
			canvas.drawRect(x[i] - size[i] / 2, y[i] - size[i] / 4, x[i] + size[i] / 2, y[i] + size[i] / 4, paint);
			canvas.restore();
		}
		postInvalidateOnAnimation();
	}
}
