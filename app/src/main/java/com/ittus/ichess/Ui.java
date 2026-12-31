package com.ittus.ichess;

import java.io.File;
import java.io.FileOutputStream;
import java.util.ArrayDeque;
import java.util.Locale;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Small shared UI helpers. */
final class Ui {

	private static final ArrayDeque<String> queue = new ArrayDeque<String>();
	private static boolean showing;
	private static TextView lastView;
	private static final Handler h = new Handler(Looper.getMainLooper());

	/** Show a short banner (e.g. "Achievement unlocked"); messages queue up. */
	static void banner(final TextView view, String text) {
		if (view == null) return;
		if (view != lastView) { queue.clear(); showing = false; lastView = view; }
		queue.add(text);
		if (!showing) next(view);
	}

	private static void next(final TextView view) {
		final String t = queue.poll();
		if (t == null) { showing = false; return; }
		showing = true;
		view.setText(t);
		view.setAlpha(0f);
		view.setTranslationY(-20);
		view.setVisibility(View.VISIBLE);
		view.animate().alpha(1f).translationY(0).setDuration(250).start();
		h.postDelayed(new Runnable() {
			@Override public void run() {
				view.animate().alpha(0f).setDuration(250).withEndAction(new Runnable() {
					@Override public void run() { view.setVisibility(View.GONE); next(view); }
				}).start();
			}
		}, 2300);
	}

	static void setTileEnabled(View v, boolean enabled) {
		if (v == null) return;
		v.setEnabled(enabled);
		v.setAlpha(enabled ? 1f : 0.4f);
	}

	static String clock(long ms) {
		if (ms < 0) ms = 0;
		long s = ms / 1000;
		if (ms < 10000) return String.format(Locale.US, "%d.%d", s, (ms % 1000) / 100);
		return String.format(Locale.US, "%d:%02d", s / 60, s % 60);
	}

	static void stars(LinearLayout row, int filled, int total) {
		row.removeAllViews();
		float d = row.getResources().getDisplayMetrics().density;
		for (int i = 0; i < total; i++) {
			ImageView iv = new ImageView(row.getContext());
			iv.setImageResource(i < filled ? R.drawable.ic_star : R.drawable.ic_star_outline);
			iv.setColorFilter(i < filled ? row.getResources().getColor(R.color.accent) : Color.argb(120, 255, 255, 255));
			LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams((int) (28 * d), (int) (28 * d));
			lp.setMargins((int) (2 * d), 0, (int) (2 * d), 0);
			row.addView(iv, lp);
		}
	}

	/** Share a board picture with a caption underneath. */
	static void shareImage(Activity a, Bitmap board, String caption) {
		try {
			int pad = board.getWidth() / 24, capH = board.getWidth() / 9;
			Bitmap out = Bitmap.createBitmap(board.getWidth() + 2 * pad, board.getHeight() + capH + 2 * pad, Bitmap.Config.ARGB_8888);
			Canvas c = new Canvas(out);
			c.drawColor(a.getResources().getColor(R.color.bg_top));
			c.drawBitmap(board, pad, pad, null);
			Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
			p.setColor(Color.WHITE);
			p.setTextSize(capH * 0.38f);
			p.setFakeBoldText(true);
			p.setTextAlign(Paint.Align.CENTER);
			c.drawText(caption, out.getWidth() / 2f, board.getHeight() + pad + capH * 0.62f, p);
			File dir = new File(a.getCacheDir(), "shared");
			dir.mkdirs();
			File f = new File(dir, "chess.png");
			FileOutputStream fos = new FileOutputStream(f);
			out.compress(Bitmap.CompressFormat.PNG, 100, fos);
			fos.close();
			Intent i = new Intent(Intent.ACTION_SEND);
			i.setType("image/png");
			i.putExtra(Intent.EXTRA_STREAM, Uri.parse("content://" + ShareProvider.authority(a) + "/chess.png"));
			i.putExtra(Intent.EXTRA_TEXT, caption);
			i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
			a.startActivity(Intent.createChooser(i, "Share position"));
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	static void shareText(Activity a, String subject, String text) {
		Intent i = new Intent(Intent.ACTION_SEND);
		i.setType("text/plain");
		i.putExtra(Intent.EXTRA_SUBJECT, subject);
		i.putExtra(Intent.EXTRA_TEXT, text);
		a.startActivity(Intent.createChooser(i, "Share game"));
	}

	/** Opens the developer's page on Google Play (falls back to the browser). */
	static void openMoreApps(Activity a) {
		try {
			Intent i = new Intent(Intent.ACTION_VIEW, Uri.parse(a.getString(R.string.more_apps_market)));
			i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
			a.startActivity(i);
		} catch (Exception e) {
			try {
				a.startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(a.getString(R.string.more_apps_web))));
			} catch (Exception ignored) { }
		}
	}
}
