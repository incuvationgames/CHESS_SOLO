package com.ittus.ichess;

import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

/** The Premium upgrade: one-time purchase, no subscription. */
public class PremiumActivity extends ListScreen implements Monetization.Listener {

	private Button buy;

	@Override
	protected void onStart() {
		super.onStart();
		Monetization.get(this).addListener(this);
	}

	@Override
	protected void onStop() {
		Monetization.get(this).removeListener(this);
		super.onStop();
	}

	@Override
	public void onPremiumChanged(boolean premium) {
		if (premium) {
			Sounds.play("achievement");
			Toast.makeText(this, "Premium unlocked. Thank you!", Toast.LENGTH_LONG).show();
		}
		refresh();
	}

	@Override
	protected void build() {
		final Monetization m = Monetization.get(this);
		boolean premium = m.isPremium();
		setTitleText("Premium");

		LinearLayout hero = new LinearLayout(this);
		hero.setOrientation(LinearLayout.VERTICAL);
		hero.setGravity(Gravity.CENTER_HORIZONTAL);
		hero.setBackgroundResource(R.drawable.card_active);
		hero.setPadding((int) (20 * dp), (int) (22 * dp), (int) (20 * dp), (int) (20 * dp));
		AvatarView av = new AvatarView(this);
		av.set(getResources().getColor(R.color.accent), Engine.K, false);
		hero.addView(av, new LinearLayout.LayoutParams((int) (88 * dp), (int) (88 * dp)));
		TextView title = text(premium ? "You're Premium!" : "Chess Premium", 26, R.color.text, true);
		title.setPadding(0, (int) (12 * dp), 0, 0);
		hero.addView(title);
		TextView sub = text(premium ? "Thank you for supporting the game." : "One-time purchase. No subscription.", 14, R.color.text_dim, false);
		sub.setGravity(Gravity.CENTER);
		hero.addView(sub);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
		lp.setMargins(0, (int) (8 * dp), 0, (int) (6 * dp));
		container.addView(hero, lp);

		section(premium ? "Included" : "What you get");
		benefit("No ads", "Every banner and video ad disappears for good.");
		benefit("Unlimited hints", "Free players get " + Monetization.FREE_HINTS_PER_DAY + " game hints a day.");
		benefit("Every theme and piece set", "Wood, Marble, Midnight, Neon and the rest, no level needed.");
		benefit("Support the developer", "Helps fund new puzzles, opponents and features.");

		if (premium) return;

		buy = new Button(this, null, 0, R.style.BigButton_Primary);
		buy.setText("Loading price…");
		buy.setEnabled(false);
		LinearLayout.LayoutParams bl = new LinearLayout.LayoutParams(-1, (int) (64 * dp));
		bl.topMargin = (int) (18 * dp);
		container.addView(buy, bl);
		buy.setOnClickListener(new View.OnClickListener() {
			@Override public void onClick(View v) {
				if (!m.buyPremium(PremiumActivity.this))
					Toast.makeText(PremiumActivity.this, "Google Play isn't available right now. Please try again later.", Toast.LENGTH_LONG).show();
			}
		});
		m.queryPremium(new Monetization.PriceCallback() {
			@Override public void onPrice(String price) {
				if (buy == null) return;
				if (price != null) { buy.setText("Unlock Premium · " + price); buy.setEnabled(true); }
				else { buy.setText("Store unavailable"); buy.setEnabled(false); }
			}
		});

		Button restore = new Button(this, null, 0, R.style.BigButton_Secondary);
		restore.setText("Restore purchase");
		LinearLayout.LayoutParams rl = new LinearLayout.LayoutParams(-1, (int) (52 * dp));
		rl.topMargin = (int) (10 * dp);
		container.addView(restore, rl);
		restore.setOnClickListener(new View.OnClickListener() {
			@Override public void onClick(View v) {
				m.restore();
				Toast.makeText(PremiumActivity.this, "Checking your purchases with Google Play…", Toast.LENGTH_SHORT).show();
			}
		});
		TextView fine = text("Payment is handled by Google Play. Premium stays on every device signed in to the same Google account.", 12, R.color.text_dim, false);
		fine.setGravity(Gravity.CENTER);
		fine.setPadding(0, (int) (14 * dp), 0, 0);
		container.addView(fine);
	}

	private void benefit(String title, String sub) {
		android.widget.ImageView check = new android.widget.ImageView(this);
		check.setImageResource(R.drawable.ic_check);
		check.setColorFilter(getResources().getColor(R.color.good));
		int pad = (int) (10 * dp);
		check.setPadding(pad, pad, pad, pad);
		card(check, title, sub, null, null);
	}
}
