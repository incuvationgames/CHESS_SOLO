package com.ittus.ichess;

import android.graphics.Color;

/** Board themes and piece sets, each unlocked at a player level. */
final class Themes {

	static final class Board {
		final String id, name;
		final int light, dark, frame, coordLight, coordDark;
		final int texLight, texDark; // drawable ids or 0
		final int unlockLevel;
		Board(String id, String name, int light, int dark, int frame, int texLight, int texDark, int unlockLevel) {
			this.id = id; this.name = name; this.light = light; this.dark = dark; this.frame = frame;
			this.texLight = texLight; this.texDark = texDark; this.unlockLevel = unlockLevel;
			this.coordLight = dark; this.coordDark = light;
		}
	}

	static final class Pieces {
		final String id, name, prefix;
		final int unlockLevel;
		Pieces(String id, String name, String prefix, int unlockLevel) {
			this.id = id; this.name = name; this.prefix = prefix; this.unlockLevel = unlockLevel;
		}
	}

	static final Board[] BOARDS = {
		new Board("green", "Classic Green", Color.rgb(238, 238, 210), Color.rgb(118, 150, 86), Color.rgb(45, 60, 72), 0, 0, 1),
		new Board("brown", "Tournament", Color.rgb(240, 217, 181), Color.rgb(181, 136, 99), Color.rgb(90, 60, 40), 0, 0, 1),
		new Board("ocean", "Ocean", Color.rgb(222, 235, 245), Color.rgb(91, 138, 178), Color.rgb(30, 55, 80), 0, 0, 2),
		new Board("wood", "Wood", Color.rgb(230, 200, 150), Color.rgb(150, 98, 54), Color.rgb(70, 42, 20),
				R.drawable.tex_wood_light, R.drawable.tex_wood_dark, 3),
		new Board("coral", "Coral", Color.rgb(250, 228, 214), Color.rgb(222, 120, 106), Color.rgb(110, 45, 50), 0, 0, 5),
		new Board("marble", "Marble", Color.rgb(240, 240, 238), Color.rgb(120, 128, 140), Color.rgb(50, 55, 64),
				R.drawable.tex_marble_light, R.drawable.tex_marble_dark, 7),
		new Board("midnight", "Midnight", Color.rgb(70, 72, 110), Color.rgb(36, 34, 64), Color.rgb(18, 16, 34), 0, 0, 9),
	};

	static final Pieces[] PIECES = {
		new Pieces("classic", "Classic", "piece_", 1),
		new Pieces("flat", "Flat", "piece_flat_", 2),
		new Pieces("wood", "Carved Wood", "piece_wood_", 4),
		new Pieces("neon", "Neon", "piece_neon_", 6),
	};

	static Board board(String id) {
		for (Board b : BOARDS) if (b.id.equals(id)) return b;
		return BOARDS[0];
	}

	static Pieces pieces(String id) {
		for (Pieces p : PIECES) if (p.id.equals(id)) return p;
		return PIECES[0];
	}
}
