package com.ittus.ichess;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import android.graphics.RectF;
import android.view.View;
import android.widget.ImageView;
import android.widget.Switch;

/** Sound, coach and display options plus unlockable themes and pieces. */
public class SettingsActivity extends ListScreen {

	@Override
	protected void build() {
		final Profile p = Profile.get(this);
		setTitleText("Settings");
		setBadge("Level " + p.level());
		final Monetization money = Monetization.get(this);
		final boolean premium = money.isPremium();
		section("Premium");
		card(null, premium ? "Premium is active" : "Go Premium",
				premium ? "No ads, unlimited hints, every theme. Thank you!" : "Remove ads, unlimited hints, unlock every theme now",
				null, new View.OnClickListener() {
					@Override public void onClick(View v) { startActivity(new android.content.Intent(SettingsActivity.this, PremiumActivity.class)); }
				});
		if (money.privacyOptionsRequired()) {
			card(null, "Ad privacy choices", "Change how ads use your data", null, new View.OnClickListener() {
				@Override public void onClick(View v) { money.showPrivacyOptions(SettingsActivity.this); }
			});
		}
		section("Gameplay");
		toggle("coach", "Coach", "Rates your moves and offers a retry after mistakes", p.coach());
		toggle("show_moves", "Show legal moves", "Dots where the selected piece can go", p.showMoves());
		toggle("sound", "Sound effects", null, p.sound());
		toggle("haptics", "Vibration", "Small buzz on each move", p.haptics());
		section("Two players on one phone");
		toggle("auto_flip", "Auto-flip board", "Turn the board after each move", p.autoFlip());
		toggle("tabletop", "Tabletop mode", "Phone flat between you: Black's pieces face the other side", p.tabletop());

		section("Board theme");
		for (final Themes.Board b : Themes.BOARDS) {
			boolean unlocked = premium || p.level() >= b.unlockLevel;
			boolean selected = p.boardTheme().equals(b.id);
			ImageView sw = new ImageView(this);
			sw.setImageBitmap(boardSwatch(b));
			card(sw, b.name, unlocked ? (selected ? "In use" : "Tap to use") : "Unlocks at level " + b.unlockLevel,
					check(selected), unlocked ? new View.OnClickListener() {
						@Override public void onClick(View v) { p.set("board_theme", b.id); Sounds.play("select"); refresh(); }
					} : null).setAlpha(unlocked ? 1f : 0.5f);
		}
		section("Pieces");
		for (final Themes.Pieces ps : Themes.PIECES) {
			boolean unlocked = premium || p.level() >= ps.unlockLevel;
			boolean selected = p.pieceSet().equals(ps.id);
			ImageView sw = new ImageView(this);
			sw.setImageBitmap(pieceSwatch(ps));
			card(sw, ps.name, unlocked ? (selected ? "In use" : "Tap to use") : "Unlocks at level " + ps.unlockLevel,
					check(selected), unlocked ? new View.OnClickListener() {
						@Override public void onClick(View v) { p.set("piece_set", ps.id); Sounds.play("select"); refresh(); }
					} : null).setAlpha(unlocked ? 1f : 0.5f);
		}
		section("About");
		card(null, "More games", "Try our other free games on Google Play", null, new View.OnClickListener() {
			@Override public void onClick(View v) { Ui.openMoreApps(SettingsActivity.this); }
		});
 		card(null, "Chess Solo 5.0", "Puzzles from the Lichess puzzle database (public domain, CC0).", null, null);
	}

	private void toggle(final String key, String title, String sub, boolean on) {
		final Switch s = new Switch(this);
		s.setChecked(on);
		s.setClickable(false);
		card(null, title, sub, s, new View.OnClickListener() {
			@Override public void onClick(View v) {
				s.setChecked(!s.isChecked());
				Profile.get(SettingsActivity.this).set(key, s.isChecked());
				if (key.equals("tabletop") && s.isChecked()) Profile.get(SettingsActivity.this).set("auto_flip", false);
				if (key.equals("auto_flip") && s.isChecked()) Profile.get(SettingsActivity.this).set("tabletop", false);
				if (key.equals("tabletop") || key.equals("auto_flip")) refresh();
			}
		});
	}

	private View check(boolean selected) {
		ImageView iv = new ImageView(this);
		iv.setImageResource(R.drawable.ic_check);
		iv.setColorFilter(getResources().getColor(R.color.accent));
		iv.setVisibility(selected ? View.VISIBLE : View.INVISIBLE);
		return iv;
	}

	private Bitmap boardSwatch(Themes.Board b) {
		int s = (int) (48 * dp), q = s / 4;
		Bitmap bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(bm);
		Paint p = new Paint();
		Bitmap tl = b.texLight != 0 ? android.graphics.BitmapFactory.decodeResource(getResources(), b.texLight) : null;
		Bitmap td = b.texDark != 0 ? android.graphics.BitmapFactory.decodeResource(getResources(), b.texDark) : null;
		for (int r = 0; r < 4; r++)
			for (int col = 0; col < 4; col++) {
				boolean light = (r + col) % 2 == 0;
				Bitmap tex = light ? tl : td;
				RectF dst = new RectF(col * q, r * q, (col + 1) * q, (r + 1) * q);
				if (tex != null) c.drawBitmap(tex, new Rect(col * 60, r * 60, col * 60 + 60, r * 60 + 60), dst, null);
				else { p.setColor(light ? b.light : b.dark); c.drawRect(dst, p); }
			}
		return bm;
	}

	private Bitmap pieceSwatch(Themes.Pieces ps) {
		int s = (int) (48 * dp);
		Bitmap bm = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
		Canvas c = new Canvas(bm);
		Paint p = new Paint(Paint.FILTER_BITMAP_FLAG);
		p.setColor(ps.id.equals("neon") ? 0xFF201C3A : 0xFF8FA6B5);
		c.drawRoundRect(new RectF(0, 0, s, s), 8 * dp, 8 * dp, p);
		Bitmap k = ChessBoardView.bitmapFor(getResources(), ps.prefix, Engine.K);
		Bitmap n = ChessBoardView.bitmapFor(getResources(), ps.prefix, -Engine.N);
		c.drawBitmap(k, new Rect(0, 0, k.getWidth(), k.getHeight()), new RectF(0, s * 0.1f, s * 0.6f, s * 0.7f + s * 0.1f), p);
		c.drawBitmap(n, new Rect(0, 0, n.getWidth(), n.getHeight()), new RectF(s * 0.4f, s * 0.3f, s, s * 0.9f + s * 0.1f), p);
		return bm;
	}
}
