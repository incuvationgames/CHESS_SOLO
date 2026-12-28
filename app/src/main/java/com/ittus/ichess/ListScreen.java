package com.ittus.ichess;

import android.app.Activity;
import android.graphics.Typeface;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Base for simple scrolling screens built in code. */
public abstract class ListScreen extends Activity {

	protected LinearLayout container;
	private com.google.android.gms.ads.AdView banner;
	private boolean bannerPremium;
	protected float dp;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_list);
		SystemBars.apply(this);
		Sounds.init(this);
		dp = getResources().getDisplayMetrics().density;
		container = (LinearLayout) findViewById(R.id.list_container);
	}

	@Override
	protected void onResume() {
		super.onResume();
		refresh();
		if (wantsBanner()) updateBanner();
	}

	@Override
	protected void onPause() {
		if (banner != null) banner.pause();
		super.onPause();
	}

	@Override
	protected void onDestroy() {
		if (banner != null) banner.destroy();
		super.onDestroy();
	}

	/** Menu screens show a banner ad for free players. Never on the board. */
	protected boolean wantsBanner() { return false; }

	private void updateBanner() {
		Monetization m = Monetization.get(this);
		android.widget.FrameLayout slot = (android.widget.FrameLayout) findViewById(R.id.ad_banner);
		if (m.isPremium()) {
			if (banner != null) { banner.destroy(); banner = null; }
			slot.removeAllViews();
			slot.setVisibility(View.GONE);
		} else if (banner == null || bannerPremium) {
			banner = m.attachBanner(this, slot);
		} else {
			banner.resume();
		}
		bannerPremium = m.isPremium();
	}

	protected void refresh() {
		container.removeAllViews();
		build();
	}

	protected abstract void build();

	public void goBack(View v) { finish(); }

	protected void setTitleText(String t) { ((TextView) findViewById(R.id.list_title)).setText(t); }

	protected void setBadge(String t) {
		TextView b = (TextView) findViewById(R.id.list_badge);
		b.setVisibility(View.VISIBLE);
		b.setText(t);
	}

	protected TextView section(String text) {
		TextView t = text(text, 12, R.color.text_dim, true);
		t.setAllCaps(true);
		t.setPadding(0, (int) (18 * dp), 0, (int) (6 * dp));
		container.addView(t);
		return t;
	}

	protected TextView text(String s, int sp, int colorRes, boolean bold) {
		TextView t = new TextView(this);
		t.setText(s);
		t.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
		t.setTextColor(getResources().getColor(colorRes));
		if (bold) t.setTypeface(null, Typeface.BOLD);
		return t;
	}

	/** A card row: [icon view] title / subtitle [right view]. */
	protected LinearLayout card(View icon, String title, String sub, View right, View.OnClickListener click) {
		LinearLayout row = new LinearLayout(this);
		row.setOrientation(LinearLayout.HORIZONTAL);
		row.setGravity(Gravity.CENTER_VERTICAL);
		row.setBackgroundResource(click != null ? R.drawable.btn_secondary : R.drawable.card);
		row.setPadding((int) (12 * dp), (int) (10 * dp), (int) (12 * dp), (int) (10 * dp));
		row.setMinimumHeight((int) (68 * dp));
		if (icon != null) row.addView(icon, new LinearLayout.LayoutParams((int) (48 * dp), (int) (48 * dp)));
		LinearLayout col = new LinearLayout(this);
		col.setOrientation(LinearLayout.VERTICAL);
		col.setPadding((int) (12 * dp), 0, (int) (8 * dp), 0);
		col.addView(text(title, 16, R.color.text, true));
		if (sub != null) {
			TextView s = text(sub, 13, R.color.text_dim, false);
			s.setPadding(0, (int) (2 * dp), 0, 0);
			col.addView(s);
		}
		row.addView(col, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
		if (right != null) row.addView(right);
		if (click != null) row.setOnClickListener(click);
		LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
		lp.setMargins(0, (int) (5 * dp), 0, (int) (5 * dp));
		container.addView(row, lp);
		return row;
	}
}
