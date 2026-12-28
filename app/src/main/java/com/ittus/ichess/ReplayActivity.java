package com.ittus.ichess;

import java.io.File;
import java.io.FileInputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import android.app.Activity;
import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

public class ReplayActivity extends Activity implements ChessBoardView.Listener {

	/** Size of one recorded position: 8 lines of 16 characters plus newlines. */
	public static final int size = (64 * 2) + 8;

	private final List<String> frames = new ArrayList<String>();
	private String ending;
	private int index;
	private ChessBoardView board;
	private TextView status, counter;

	@Override
	protected void onCreate(Bundle savedInstanceState) {
		super.onCreate(savedInstanceState);
		setContentView(R.layout.activity_replay);
		SystemBars.apply(this);
		board = (ChessBoardView) findViewById(R.id.board);
		board.setListener(this);
		board.setInteractive(false);
		status = (TextView) findViewById(R.id.whose_turn);
		counter = (TextView) findViewById(R.id.move_counter);

		String name = getIntent().getStringExtra(OpenActivity.FILE_NAME);
		((TextView) findViewById(R.id.replay_title)).setText(name);
		load(new File(getFilesDir(), name));
		if (!frames.isEmpty()) board.setPosition(frames.get(0), false);
		update();
	}

	private void load(File f) {
		try {
			byte[] data = new byte[(int) f.length()];
			FileInputStream in = new FileInputStream(f);
			int read = 0;
			while (read < data.length) {
				int n = in.read(data, read, data.length - read);
				if (n < 0) break;
				read += n;
			}
			in.close();
			String all = new String(data, 0, read);
			int pos = 0;
			while (pos < all.length()) {
				if (all.charAt(pos) == '$') {
					ending = all.substring(pos + 1).trim();
					break;
				}
				if (pos + size > all.length()) break;
				String frame = all.substring(pos, pos + size);
				// Skip accidental duplicates of the same position.
				if (frames.isEmpty() || !frames.get(frames.size() - 1).equals(frame)) frames.add(frame);
				pos += size;
			}
		} catch (Exception e) {
			e.printStackTrace();
		}
	}

	private void update() {
		int moves = Math.max(0, frames.size() - 1);
		counter.setText("Move " + index + " of " + moves);
		if (index == moves && ending != null) {
			status.setText(ending);
			status.setTextColor(getResources().getColor(R.color.accent));
		} else {
			status.setText(index == 0 ? "Starting position" : (index % 2 == 0 ? "White to move" : "Black to move"));
			status.setTextColor(getResources().getColor(R.color.text));
		}
		setTile(R.id.button_back, index > 0);
		setTile(R.id.button_forward, index < moves);
	}

	private void setTile(int id, boolean enabled) {
		View v = findViewById(id);
		v.setEnabled(enabled);
		v.setAlpha(enabled ? 1f : 0.4f);
	}

	public void back(View v) {
		if (index <= 0) return;
		index--;
		board.setPosition(frames.get(index), true);
		update();
	}

	public void forward(View v) {
		if (index >= frames.size() - 1) return;
		index++;
		board.setPosition(frames.get(index), true);
		update();
	}

	public void goBack(View v) {
		finish();
	}

	public void flipBoard(View v) {
		board.setFlipped(!board.isFlipped());
	}

	@Override
	public boolean canSelect(int row, int col) {
		return false;
	}

	@Override
	public List<int[]> legalTargets(int row, int col) {
		return Collections.emptyList();
	}

	@Override
	public void onMoveRequested(int orow, int ocol, int nrow, int ncol) {
	}
}
