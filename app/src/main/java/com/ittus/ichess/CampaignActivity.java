package com.ittus.ichess;

import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** The ladder of ten opponents. */
public class CampaignActivity extends ListScreen {

	@Override
	protected boolean wantsBanner() { return true; }

	@Override
	protected void build() {
		Profile p = Profile.get(this);
		setTitleText("Campaign");
		setBadge(p.campaignStars() + " / 30 stars");
		TextView intro = text("Beat each opponent to unlock the next. Earn stars: 1 for a win, 2 for a win without undo or hints, 3 if you also play with 75% accuracy.", 14, R.color.text_dim, false);
		intro.setPadding(0, (int) (4 * dp), 0, (int) (8 * dp));
		container.addView(intro);
		for (int i = 0; i < Campaign.OPPONENTS.length; i++) {
			final int idx = i;
			final Campaign.Opponent o = Campaign.OPPONENTS[i];
			boolean unlocked = p.campaignUnlocked(i);
			AvatarView av = new AvatarView(this);
			av.set(o.color, o.piece, !unlocked);
			LinearLayout stars = new LinearLayout(this);
			Ui.stars(stars, p.stars(i), 3);
			stars.setScaleX(0.8f); stars.setScaleY(0.8f);
			String sub = unlocked ? "Level " + o.level + " · " + o.styleText : "Locked · beat " + Campaign.OPPONENTS[i - 1].name + " first";
			card(av, (i + 1) + ". " + o.name, sub, stars, unlocked ? new View.OnClickListener() {
				@Override public void onClick(View v) { showOpponent(idx); }
			} : null).setAlpha(unlocked ? 1f : 0.55f);
		}
	}

	private void showOpponent(final int i) {
		final Campaign.Opponent o = Campaign.OPPONENTS[i];
		final Dialog d = new Dialog(this);
		d.requestWindowFeature(Window.FEATURE_NO_TITLE);
		LinearLayout box = new LinearLayout(this);
		box.setOrientation(LinearLayout.VERTICAL);
		box.setGravity(Gravity.CENTER_HORIZONTAL);
		box.setBackgroundResource(R.drawable.card);
		box.setPadding((int) (22 * dp), (int) (22 * dp), (int) (22 * dp), (int) (18 * dp));
		AvatarView av = new AvatarView(this);
		av.set(o.color, o.piece, false);
		box.addView(av, new LinearLayout.LayoutParams((int) (96 * dp), (int) (96 * dp)));
		TextView name = text(o.name, 24, R.color.text, true);
		name.setPadding(0, (int) (10 * dp), 0, 0);
		box.addView(name);
		box.addView(text(o.title + " · Level " + o.level, 14, R.color.accent, true));
		TextView quote = text("“" + o.quote + "”", 16, R.color.text, false);
		quote.setGravity(Gravity.CENTER);
		quote.setTypeface(null, android.graphics.Typeface.ITALIC);
		quote.setPadding(0, (int) (14 * dp), 0, (int) (8 * dp));
		box.addView(quote);
		TextView bio = text(o.bio + "\n\nStyle: " + o.styleText, 14, R.color.text_dim, false);
		bio.setGravity(Gravity.CENTER);
		box.addView(bio);
		LinearLayout stars = new LinearLayout(this);
		stars.setPadding(0, (int) (12 * dp), 0, 0);
		Ui.stars(stars, Profile.get(this).stars(i), 3);
		box.addView(stars);
		Button play = new Button(this, null, 0, R.style.BigButton_Primary);
		play.setText(Profile.get(this).stars(i) > 0 ? "Play again" : "Challenge " + o.name.split(" ")[0]);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, (int) (60 * dp));
		lp.topMargin = (int) (16 * dp);
		box.addView(play, lp);
		play.setOnClickListener(new View.OnClickListener() {
			@Override public void onClick(View v) {
				d.dismiss();
				GameActivity.clearSession(CampaignActivity.this);
				Intent in = new Intent(CampaignActivity.this, GameActivity.class);
				in.putExtra(GameActivity.EXTRA_MODE, GameActivity.MODE_CAMPAIGN);
				in.putExtra(GameActivity.EXTRA_CAMPAIGN, i);
				startActivity(in);
			}
		});
		d.setContentView(box);
		if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
		d.show();
		if (d.getWindow() != null) d.getWindow().setLayout((int) Math.min(getResources().getDisplayMetrics().widthPixels * 0.9, 420 * dp), -2);
	}
}
