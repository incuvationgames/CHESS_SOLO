package com.ittus.ichess;

import java.io.File;
import java.io.FileOutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import android.app.Activity;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.Toast;

/** Name and save a finished game. */
public class RenameActivity extends Activity {

	static final String EXTRA_PGN = "pgn";
	private String pgn;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_rename);
		SystemBars.apply(this);
		pgn = getIntent().getStringExtra(EXTRA_PGN);
		if (pgn == null) { finish(); return; }
		EditText et = (EditText) findViewById(R.id.editText1);
		et.setText("Game " + new SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()).format(new Date()));
		et.selectAll();
	}

	public void name(View v) {
		String title = ((EditText) findViewById(R.id.editText1)).getText().toString().trim().replaceAll("[/\\\\:*?\"<>|]", "-");
		if (title.isEmpty()) { toast("Please enter a title."); return; }
		File target = new File(OpenActivity.gamesDir(this), title + ".pgn");
		if (target.exists()) { toast("Title already in use, try another."); return; }
		try {
			FileOutputStream fos = new FileOutputStream(target);
			fos.write(pgn.getBytes("UTF-8"));
			fos.close();
			toast("Game saved");
			finish();
		} catch (Exception e) {
			toast("Could not save the game.");
		}
	}

	public void cancel(View v) { finish(); }

	private void toast(String msg) {
		Toast t = Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_SHORT);
		t.setGravity(Gravity.CENTER, 0, 0);
		t.show();
	}
}
