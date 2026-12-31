package com.ittus.ichess;

import java.util.Random;

import android.app.Activity;
import android.app.AlertDialog;
import android.app.Dialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.os.Bundle;
import android.view.View;
import android.view.Window;
import android.widget.ProgressBar;
import android.widget.TextView;

/** Home screen: profile, continue, campaign, play, puzzles and more. */
public class MainActivity extends Activity implements Monetization.Listener {

	private com.google.android.gms.ads.AdView banner;

	static final String[] LEVEL_INFO = { "",
			"Makes lots of mistakes. Perfect for learning how the pieces move.",
			"Plays loosely and often misses threats.",
			"Spots simple captures but still blunders regularly.",
			"Looks a move ahead. Makes the occasional mistake.",
			"A balanced opponent for casual players.",
			"Rarely leaves pieces hanging and punishes obvious errors.",
			"Calculates tactics several moves deep.",
			"Strong tactical play. Hard to trick.",
			"Deep calculation with very few weaknesses.",
			"Full strength. Thinks up to 5 seconds per move." };

	static final String[] VARIANT_INFO = {
			"Classic chess.",
			"The back-row pieces start in a random order (960 possible setups). Castling still works.",
			"Normal chess, but you also win by getting your king to one of the four centre squares.",
			"Normal chess, but giving check three times also wins.",
			"You only see the squares your pieces can move to. Enemy pieces hide in the fog." };

	private int pickOpp, pickLevel, pickColor, pickVariant, pickTc;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_main);
		SystemBars.apply(this);
		Sounds.init(this);
		new Thread(new Runnable() {
			@Override public void run() { try { PuzzleDb.load(getAssets().open("puzzles.txt")); } catch (Exception ignored) { } }
		}, "puzzles").start();
		Monetization.get(this).addListener(this);
		Monetization.get(this).start(this);
	}

	@Override
	public void onPremiumChanged(boolean premium) { refreshUi(); }

	@Override
	protected void onPause() {
		if (banner != null) banner.pause();
		super.onPause();
	}

	@Override
	protected void onDestroy() {
		Monetization.get(this).removeListener(this);
		if (banner != null) banner.destroy();
		super.onDestroy();
	}

	public void openPremium(View v) { startActivity(new Intent(this, PremiumActivity.class)); }

	private void updateBanner(boolean premium) {
		android.widget.FrameLayout slot = (android.widget.FrameLayout) findViewById(R.id.ad_banner);
		if (premium) {
			if (banner != null) { banner.destroy(); banner = null; }
			slot.removeAllViews();
			slot.setVisibility(View.GONE);
		} else if (banner == null) {
			banner = Monetization.get(this).attachBanner(this, slot);
		} else {
			banner.resume();
		}
	}

	@Override
	protected void onResume() {
		super.onResume();
		refreshUi();
	}

	private void refreshUi() {
		Profile p = Profile.get(this);
		int lvl = p.level(), xp = p.xp();
		int lo = Profile.xpForLevel(lvl), hi = Profile.xpForLevel(lvl + 1);
		((AvatarView) findViewById(R.id.me_avatar)).setPiece(Engine.K);
		((TextView) findViewById(R.id.me_level)).setText("Level " + lvl);
		ProgressBar bar = (ProgressBar) findViewById(R.id.me_xp);
		bar.setMax(hi - lo);
		bar.setProgress(xp - lo);
		((TextView) findViewById(R.id.me_xp_text)).setText((xp - lo) + " / " + (hi - lo) + " XP to level " + (lvl + 1));
		((TextView) findViewById(R.id.me_rating)).setText("Rating " + p.rating());
		((TextView) findViewById(R.id.me_streak)).setText(String.valueOf(p.dayStreak()));

		boolean has = GameActivity.hasSession(this);
		findViewById(R.id.button_continue).setVisibility(has ? View.VISIBLE : View.GONE);
		if (has) ((TextView) findViewById(R.id.continue_detail)).setText(GameActivity.sessionSummary(this));

		int beaten = p.campaignBeaten();
		((TextView) findViewById(R.id.campaign_sub)).setText(beaten == Campaign.OPPONENTS.length
				? "Champion! " + p.campaignStars() + " of 30 stars"
				: beaten + " of 10 opponents beaten · " + p.campaignStars() + " stars");
		int next = Math.min(beaten, Campaign.OPPONENTS.length - 1);
		Campaign.Opponent o = Campaign.OPPONENTS[next];
		((AvatarView) findViewById(R.id.next_opponent)).set(o.color, o.piece, false);

		((TextView) findViewById(R.id.play_sub)).setText("vs Computer or a friend · 5 variants · clocks");
		((TextView) findViewById(R.id.puzzles_sub)).setText((p.dailySolvedToday() ? "Daily puzzle solved" : "Daily puzzle waiting")
				+ " · rating " + p.puzzleRating());
		((TextView) findViewById(R.id.achievements_sub)).setText(p.achievements().size() + "/" + Achievements.ALL.length);
		((TextView) findViewById(R.id.saved_sub)).setText("Replay");
		((TextView) findViewById(R.id.settings_sub)).setText("Themes");
		boolean premium = Monetization.get(this).isPremium();
		findViewById(R.id.card_premium).setVisibility(premium ? View.GONE : View.VISIBLE);
		updateBanner(premium);
	}

	private boolean confirmReplace(final Runnable start) {
		if (!GameActivity.hasSession(this)) { start.run(); return true; }
		new AlertDialog.Builder(this).setTitle("Start a new game?")
				.setMessage("Your unfinished game will be lost.")
				.setPositiveButton("New game", new DialogInterface.OnClickListener() {
					@Override public void onClick(DialogInterface d, int w) { GameActivity.clearSession(MainActivity.this); start.run(); }
				}).setNegativeButton("Cancel", null).show();
		return false;
	}

	public void continueGame(View v) {
		Intent i = new Intent(this, GameActivity.class);
		i.putExtra(GameActivity.EXTRA_RESUME, true);
		startActivity(i);
	}

	public void openCampaign(View v) { startActivity(new Intent(this, CampaignActivity.class)); }
	public void openPuzzles(View v) { startActivity(new Intent(this, PuzzleHubActivity.class)); }
	public void openAchievements(View v) { startActivity(new Intent(this, AchievementsActivity.class)); }
	public void openSettings(View v) { startActivity(new Intent(this, SettingsActivity.class)); }
	public void openMoreApps(View v) { Sounds.play("select"); Ui.openMoreApps(this); }
	public void launchOpen(View v) { startActivity(new Intent(this, OpenActivity.class)); }

	public void playGame(View v) {
		final Profile prefs = Profile.get(this);
		pickOpp = prefs.getInt("last_opp", 0);
		pickLevel = prefs.getInt("last_level", 3);
		pickColor = prefs.getInt("last_color", 0);
		pickVariant = prefs.getInt("last_variant", 0);
		pickTc = prefs.getInt("last_tc", 0);

		final Dialog d = new Dialog(this);
		d.requestWindowFeature(Window.FEATURE_NO_TITLE);
		d.setContentView(R.layout.dialog_new_game);
		if (d.getWindow() != null) d.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));

		final TextView[] opp = { (TextView) d.findViewById(R.id.opp_ai), (TextView) d.findViewById(R.id.opp_friend) };
		final TextView[] levels = new TextView[11];
		for (int i = 1; i <= 10; i++) levels[i] = (TextView) d.findViewById(getResources().getIdentifier("level" + i, "id", getPackageName()));
		final TextView[] colors = { (TextView) d.findViewById(R.id.color_white), (TextView) d.findViewById(R.id.color_random), (TextView) d.findViewById(R.id.color_black) };
		final TextView[] vars = new TextView[5], tcs = new TextView[5];
		for (int i = 0; i < 5; i++) {
			vars[i] = (TextView) d.findViewById(getResources().getIdentifier("var" + i, "id", getPackageName()));
			tcs[i] = (TextView) d.findViewById(getResources().getIdentifier("tc" + i, "id", getPackageName()));
		}
		final Runnable refresh = new Runnable() {
			@Override public void run() {
				for (int i = 0; i < 2; i++) opp[i].setSelected(i == pickOpp);
				d.findViewById(R.id.level_section).setVisibility(pickOpp == 0 ? View.VISIBLE : View.GONE);
				for (int i = 1; i <= 10; i++) levels[i].setSelected(i == pickLevel);
				((TextView) d.findViewById(R.id.level_name)).setText("Level " + pickLevel + " · " + Engine.LEVEL_NAMES[pickLevel]);
				((TextView) d.findViewById(R.id.level_desc)).setText(LEVEL_INFO[pickLevel]);
				for (int i = 0; i < 3; i++) colors[i].setSelected(i == pickColor);
				for (int i = 0; i < 5; i++) { vars[i].setSelected(i == pickVariant); tcs[i].setSelected(i == pickTc); }
				((TextView) d.findViewById(R.id.variant_desc)).setText(VARIANT_INFO[pickVariant]
						+ (pickVariant == Engine.FOG && pickOpp == 1 ? " Pass the phone between turns." : ""));
			}
		};
		for (int i = 0; i < 2; i++) { final int k = i; opp[i].setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { pickOpp = k; refresh.run(); } }); }
		for (int i = 1; i <= 10; i++) { final int k = i; levels[i].setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { pickLevel = k; refresh.run(); } }); }
		for (int i = 0; i < 3; i++) { final int k = i; colors[i].setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { pickColor = k; refresh.run(); } }); }
		for (int i = 0; i < 5; i++) {
			final int k = i;
			vars[i].setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { pickVariant = k; refresh.run(); } });
			tcs[i].setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { pickTc = k; refresh.run(); } });
		}
		refresh.run();
		d.findViewById(R.id.cancel).setOnClickListener(new View.OnClickListener() { @Override public void onClick(View x) { d.dismiss(); } });
		d.findViewById(R.id.start).setOnClickListener(new View.OnClickListener() {
			@Override public void onClick(View x) {
				prefs.set("last_opp", pickOpp); prefs.set("last_level", pickLevel); prefs.set("last_color", pickColor);
				prefs.set("last_variant", pickVariant); prefs.set("last_tc", pickTc);
				d.dismiss();
				confirmReplace(new Runnable() {
					@Override public void run() {
						Intent i = new Intent(MainActivity.this, GameActivity.class);
						i.putExtra(GameActivity.EXTRA_MODE, pickOpp == 0 ? GameActivity.MODE_AI : GameActivity.MODE_FRIEND);
						i.putExtra(GameActivity.EXTRA_LEVEL, pickLevel);
						i.putExtra(GameActivity.EXTRA_WHITE, pickColor == 0 || (pickColor == 1 && new Random().nextBoolean()));
						i.putExtra(GameActivity.EXTRA_VARIANT, pickVariant);
						i.putExtra(GameActivity.EXTRA_TC, pickTc);
						startActivity(i);
					}
				});
			}
		});
		d.show();
		if (d.getWindow() != null) {
			d.getWindow().setLayout((int) Math.min(getResources().getDisplayMetrics().widthPixels * 0.95,
					getResources().getDisplayMetrics().density * 480), android.view.ViewGroup.LayoutParams.WRAP_CONTENT);
		}
	}
}
