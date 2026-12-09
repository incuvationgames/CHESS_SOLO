package com.ittus.ichess;

import java.util.HashMap;
import java.util.Map;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.SoundPool;
import android.view.HapticFeedbackConstants;
import android.view.View;

/** Sound effects and haptic feedback, both respecting the player's settings. */
final class Sounds {

	private static SoundPool pool;
	private static final Map<String, Integer> ids = new HashMap<String, Integer>();
	private static Context app;

	static void init(Context c) {
		if (pool != null) return;
		app = c.getApplicationContext();
		AudioAttributes attrs = new AudioAttributes.Builder()
				.setUsage(AudioAttributes.USAGE_GAME)
				.setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
		pool = new SoundPool.Builder().setMaxStreams(4).setAudioAttributes(attrs).build();
		int[] res = { R.raw.snd_move, R.raw.snd_capture, R.raw.snd_castle, R.raw.snd_check, R.raw.snd_promote,
				R.raw.snd_start, R.raw.snd_win, R.raw.snd_lose, R.raw.snd_draw, R.raw.snd_correct,
				R.raw.snd_wrong, R.raw.snd_achievement, R.raw.snd_tick, R.raw.snd_select };
		String[] names = { "move", "capture", "castle", "check", "promote", "start", "win", "lose", "draw",
				"correct", "wrong", "achievement", "tick", "select" };
		for (int i = 0; i < res.length; i++) ids.put(names[i], pool.load(app, res[i], 1));
	}

	static void play(String name) {
		if (pool == null || app == null || !Profile.get(app).sound()) return;
		Integer id = ids.get(name);
		if (id != null) pool.play(id, 1f, 1f, 1, 0, 1f);
	}

	/** Sound for a move just played on engine position e (after the move). */
	static void playMove(Engine e, int move, int capturedPiece) {
		if (e.variantWinner() != 0) { play("check"); return; }
		if (e.inCheck()) play("check");
		else if (Engine.promo(move) != 0) play("promote");
		else if (Engine.flag(move) == 3) play("castle");
		else if (capturedPiece != 0 || Engine.flag(move) == 2) play("capture");
		else play("move");
	}

	static void buzz(View v, boolean strong) {
		if (v == null || app == null || !Profile.get(app).haptics()) return;
		v.performHapticFeedback(strong ? HapticFeedbackConstants.LONG_PRESS : HapticFeedbackConstants.KEYBOARD_TAP);
	}
}
