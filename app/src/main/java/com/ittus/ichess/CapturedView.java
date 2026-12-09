package com.ittus.ichess;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** A row of small piece icons (pieces captured by one player) plus "+N". */
public class CapturedView extends View {

	private int[] codes = new int[0];
	private int advantage;
	private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
	private final Paint text = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Rect src = new Rect();
	private final RectF dst = new RectF();

	public CapturedView(Context c) { this(c, null); }

	public CapturedView(Context c, AttributeSet a) {
		super(c, a);
		text.setColor(c.getResources().getColor(R.color.text_dim));
		text.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
	}

	public void set(int[] codes, int advantage) {
		this.codes = codes;
		this.advantage = advantage;
		invalidate();
	}

	@Override
	protected void onDraw(Canvas canvas) {
		float h = getHeight(), step = h * 0.55f, x = 0;
		int prev = 0;
		for (int code : codes) {
			if (prev != 0 && prev != code) x += h * 0.25f;
			Bitmap b = ChessBoardView.bitmapFor(getContext(), code);
			src.set(0, 0, b.getWidth(), b.getHeight());
			dst.set(x, 0, x + h, h);
			canvas.drawBitmap(b, src, dst, bmp);
			x += step;
			prev = code;
		}
		if (advantage > 0) {
			text.setTextSize(h * 0.62f);
			canvas.drawText("+" + advantage, x + (codes.length > 0 ? h * 0.55f : 0), h * 0.74f, text);
		}
	}
}
