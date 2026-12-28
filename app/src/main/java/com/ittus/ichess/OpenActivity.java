package com.ittus.ichess;

import java.io.File;
import java.io.FileInputStream;
import java.text.DateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.List;

import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.view.View;

/** Saved games: new PGN games (with review) and recordings from older versions. */
public class OpenActivity extends ListScreen {

	public static final String FILE_NAME = "com.ittus.ichess.FILE_NAME";

	static File gamesDir(android.content.Context c) {
		File d = new File(c.getFilesDir(), "games");
		d.mkdirs();
		return d;
	}

	static String read(File f) {
		try {
			byte[] data = new byte[(int) f.length()];
			FileInputStream in = new FileInputStream(f);
			int n = 0;
			while (n < data.length) { int r = in.read(data, n, data.length - n); if (r < 0) break; n += r; }
			in.close();
			return new String(data, 0, n, "UTF-8");
		} catch (Exception e) {
			return "";
		}
	}

	@Override
	protected boolean wantsBanner() { return true; }

	@Override
	protected void build() {
		setTitleText("Saved Games");
		List<File> files = new ArrayList<File>();
		File[] pgns = gamesDir(this).listFiles();
		if (pgns != null) for (File f : pgns) if (f.getName().endsWith(".pgn")) files.add(f);
		File[] root = getFilesDir().listFiles();
		if (root != null) for (File f : root) if (f.isFile() && !f.getName().endsWith("tmp")) files.add(f);
		Collections.sort(files, new Comparator<File>() {
			@Override public int compare(File a, File b) { return Long.valueOf(b.lastModified()).compareTo(a.lastModified()); }
		});
		setBadge(String.valueOf(files.size()));
		if (files.isEmpty()) {
			android.widget.TextView t = text("No saved games yet.\nFinish a game and choose Save to keep it here.", 16, R.color.text_dim, false);
			t.setPadding(0, (int) (40 * dp), 0, 0);
			t.setGravity(android.view.Gravity.CENTER);
			container.addView(t);
			return;
		}
		DateFormat df = DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT);
		for (final File f : files) {
			final boolean pgn = f.getName().endsWith(".pgn");
			String title = pgn ? f.getName().substring(0, f.getName().length() - 4) : f.getName();
			String sub = df.format(new Date(f.lastModified()));
			if (pgn) {
				Game g = Game.fromPgn(read(f));
				if (g != null) {
					String w = g.tags.containsKey("White") ? g.tags.get("White") : "White";
					String b = g.tags.containsKey("Black") ? g.tags.get("Black") : "Black";
					sub = w + " vs " + b + " · " + g.resultText() + (g.variant != 0 ? " · " + Engine.VARIANT_NAMES[g.variant] : "") + "\n" + sub;
				}
			} else {
				sub = "Older recording · " + sub;
			}
			card(null, title, sub, null, new View.OnClickListener() {
				@Override public void onClick(View v) { open(f, pgn); }
			}).setOnLongClickListener(new View.OnLongClickListener() {
				@Override public boolean onLongClick(View v) { confirmDelete(f); return true; }
			});
		}
		android.widget.TextView tip = text("Tip: long-press a game to delete it.", 13, R.color.text_dim, false);
		tip.setPadding(0, (int) (10 * dp), 0, 0);
		container.addView(tip);
	}

	private void open(File f, boolean pgn) {
		if (pgn) {
			Intent i = new Intent(this, ReviewActivity.class);
			i.putExtra(ReviewActivity.EXTRA_PGN, read(f));
			startActivity(i);
		} else {
			Intent i = new Intent(this, ReplayActivity.class);
			i.putExtra(FILE_NAME, f.getName());
			startActivity(i);
		}
	}

	private void confirmDelete(final File f) {
		new AlertDialog.Builder(this).setTitle("Delete this game?")
				.setPositiveButton("Delete", new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int w) { f.delete(); refresh(); }
				}).setNegativeButton("Cancel", null).show();
	}
}
