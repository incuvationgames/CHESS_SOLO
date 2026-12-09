package com.ittus.ichess;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.view.View;

/** Round portrait: coloured disc with a chess piece, optionally locked. */
public class AvatarView extends View {

	private int color = Color.GRAY, piece = Engine.K;
	private boolean locked, whitePiece = true;
	private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG), ring = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Paint bmp = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG), lock = new Paint(Paint.ANTI_ALIAS_FLAG);
	private final Rect src = new Rect();
	private final RectF dst = new RectF();

	public AvatarView(Context c) { this(c, null); }

	public AvatarView(Context c, AttributeSet a) {
		super(c, a);
		ring.setStyle(Paint.Style.STROKE);
		ring.setColor(Color.argb(160, 255, 255, 255));
		lock.setColor(Color.argb(170, 15, 20, 26));
	}

	public void set(int color, int piece, boolean locked) {
		this.color = color; this.piece = piece; this.locked = locked; whitePiece = true;
		invalidate();
	}

	public void setPiece(int code) {
		this.piece = Math.abs(code); this.whitePiece = code > 0; this.color = code > 0 ? Color.rgb(70, 86, 100) : Color.rgb(200, 205, 210);
		invalidate();
	}

	@Override
	protected void onDraw(Canvas c) {
		float s = Math.min(getWidth(), getHeight()), r = s / 2;
		fill.setShader(new RadialGradient(r * 0.7f, r * 0.6f, r * 1.3f, lighten(color), color, Shader.TileMode.CLAMP));
		c.drawCircle(r, r, r - 1, fill);
		ring.setStrokeWidth(s * 0.04f);
		c.drawCircle(r, r, r - s * 0.03f, ring);
		Bitmap b = ChessBoardView.bitmapFor(getResources(), "piece_", whitePiece ? piece : -piece);
		src.set(0, 0, b.getWidth(), b.getHeight());
		dst.set(s * 0.14f, s * 0.12f, s * 0.86f, s * 0.84f);
		c.drawBitmap(b, src, dst, bmp);
		if (locked) {
			c.drawCircle(r, r, r - 1, lock);
			Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
			p.setColor(Color.WHITE);
			p.setStyle(Paint.Style.STROKE);
			p.setStrokeWidth(s * 0.07f);
			c.drawArc(new RectF(r - s * 0.13f, r - s * 0.25f, r + s * 0.13f, r + s * 0.02f), 180, 180, false, p);
			p.setStyle(Paint.Style.FILL);
			c.drawRoundRect(new RectF(r - s * 0.2f, r - s * 0.08f, r + s * 0.2f, r + s * 0.22f), s * 0.04f, s * 0.04f, p);
		}
	}

	private static int lighten(int c) {
		return Color.rgb(Math.min(255, Color.red(c) + 60), Math.min(255, Color.green(c) + 60), Math.min(255, Color.blue(c) + 60));
	}
}
