package com.ittus.ichess;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * A game in progress or finished: start position, moves (with SAN),
 * result, and PGN import/export. All rules come from {@link Engine}.
 */
final class Game {

	static final int ONGOING = 0, WHITE_WINS = 1, BLACK_WINS = 2, DRAW = 3;

	final int variant;
	final String startFen;
	final Engine pos;
	final List<Integer> moves = new ArrayList<Integer>();
	final List<String> sans = new ArrayList<String>();
	final Map<String, String> tags = new LinkedHashMap<String, String>();
	int result = ONGOING;
	String reason = "";

	Game(int variant, String fen) {
		this.variant = variant;
		this.startFen = fen;
		this.pos = Engine.fromFen(fen, variant);
	}

	static Game create(int variant, Random rnd) {
		String fen = variant == Engine.CHESS960 ? Engine.fen960(rnd.nextInt(960)) : Engine.START_FEN;
		return new Game(variant, fen);
	}

	// ------------------------------------------------------------ moves

	int[] legalMoves() {
		int[] buf = new int[256];
		int n = pos.legalMoves(buf);
		int[] out = new int[n];
		System.arraycopy(buf, 0, out, 0, n);
		return out;
	}

	boolean isLegal(int m) {
		for (int x : legalMoves()) if (x == m) return true;
		return false;
	}

	/** Play a legal move. Returns false (and does nothing) if it is not legal or the game is over. */
	boolean play(int m) {
		if (result != ONGOING || m == 0 || !isLegal(m)) return false;
		sans.add(pos.san(m));
		moves.add(m);
		pos.make(m);
		updateResult();
		return true;
	}

	boolean undo() {
		if (moves.isEmpty()) return false;
		int m = moves.remove(moves.size() - 1);
		sans.remove(sans.size() - 1);
		pos.unmake(m);
		result = ONGOING;
		reason = "";
		return true;
	}

	int lastMove() { return moves.isEmpty() ? 0 : moves.get(moves.size() - 1); }
	int ply() { return moves.size(); }
	boolean whiteToMove() { return pos.whiteToMove; }
	boolean isOver() { return result != ONGOING; }

	void updateResult() {
		int vw = pos.variantWinner();
		if (vw != 0) {
			result = vw == 1 ? WHITE_WINS : BLACK_WINS;
			reason = variant == Engine.KING_OF_THE_HILL ? "King reached the hill" : "Three checks";
			return;
		}
		int[] buf = new int[256];
		if (pos.legalMoves(buf) == 0) {
			if (pos.inCheck()) {
				result = pos.whiteToMove ? BLACK_WINS : WHITE_WINS;
				reason = "Checkmate";
			} else {
				result = DRAW;
				reason = "Stalemate";
			}
			return;
		}
		if (pos.insufficientMaterial()) { result = DRAW; reason = "Insufficient material"; return; }
		if (pos.repetitions() >= 2) { result = DRAW; reason = "Threefold repetition"; return; }
		if (pos.halfmove >= 100) { result = DRAW; reason = "50-move rule"; }
	}

	void finish(int result, String reason) {
		this.result = result;
		this.reason = reason;
	}

	String resultText() {
		switch (result) {
		case WHITE_WINS: return "1-0";
		case BLACK_WINS: return "0-1";
		case DRAW: return "1/2-1/2";
		default: return "*";
		}
	}

	// ------------------------------------------------------------ board view helpers

	/** Pieces as [row][col] with Engine codes (+white / -black). */
	int[][] grid() {
		int[][] g = new int[9][9];
		for (int r = 1; r <= 8; r++)
			for (int c = 1; c <= 8; c++) g[r][c] = pos.b[Engine.sq(r, c)];
		return g;
	}

	/** Square the player taps to castle: the rook in Chess960, the king's destination otherwise. */
	int uiTarget(int m) {
		if (Engine.flag(m) == 3 && variant == Engine.CHESS960) {
			int idx = (pos.b[Engine.from(m)] > 0 ? 0 : 2) + ((Engine.to(m) & 7) == 6 ? 0 : 1);
			return pos.rookSq[idx];
		}
		return Engine.to(m);
	}

	/** Copy of the game replayed up to (but not including) ply n. */
	Game prefix(int n) {
		Game g = new Game(variant, startFen);
		for (int i = 0; i < n && i < moves.size(); i++) {
			g.sans.add(sans.get(i));
			g.moves.add(moves.get(i));
			g.pos.make(moves.get(i));
		}
		return g;
	}

	// ------------------------------------------------------------ PGN

	String toPgn() {
		StringBuilder sb = new StringBuilder();
		Map<String, String> t = new LinkedHashMap<String, String>();
		t.put("Event", "Casual game");
		t.put("Site", "Chess Game app");
		t.put("Date", new SimpleDateFormat("yyyy.MM.dd", Locale.US).format(new Date()));
		t.put("White", "White");
		t.put("Black", "Black");
		t.putAll(tags);
		t.put("Result", resultText());
		if (variant != Engine.STANDARD) t.put("Variant", Engine.VARIANT_NAMES[variant]);
		if (!startFen.equals(Engine.START_FEN)) { t.put("SetUp", "1"); t.put("FEN", startFen); }
		if (reason.length() > 0) t.put("Termination", reason);
		for (Map.Entry<String, String> e : t.entrySet())
			sb.append('[').append(e.getKey()).append(" \"").append(e.getValue().replace("\"", "'")).append("\"]\n");
		sb.append('\n');
		Engine e = Engine.fromFen(startFen, variant);
		int line = 0;
		for (int i = 0; i < sans.size(); i++) {
			String tok = "";
			boolean white = e.whiteToMove;
			if (white) tok = e.fullmove + ". ";
			else if (i == 0) tok = e.fullmove + "... ";
			tok += sans.get(i) + " ";
			if (line + tok.length() > 80) { sb.append('\n'); line = 0; }
			sb.append(tok);
			line += tok.length();
			e.make(moves.get(i));
		}
		sb.append(resultText()).append('\n');
		return sb.toString();
	}

	private static final Pattern TAG = Pattern.compile("\\[(\\w+)\\s+\"(.*)\"\\]");

	/** Parse a PGN written by this app (or any simple single-game PGN). Returns null if invalid. */
	static Game fromPgn(String pgn) {
		Map<String, String> tags = new LinkedHashMap<String, String>();
		StringBuilder text = new StringBuilder();
		for (String line : pgn.split("\n")) {
			Matcher m = TAG.matcher(line.trim());
			if (m.matches()) tags.put(m.group(1), m.group(2));
			else text.append(line).append(' ');
		}
		int variant = Engine.STANDARD;
		String vname = tags.get("Variant");
		if (vname != null) {
			for (int i = 0; i < Engine.VARIANT_NAMES.length; i++)
				if (Engine.VARIANT_NAMES[i].equalsIgnoreCase(vname)) variant = i;
			if (vname.equalsIgnoreCase("Fischerandom") || vname.equalsIgnoreCase("Chess 960")) variant = Engine.CHESS960;
		}
		String fen = tags.containsKey("FEN") ? tags.get("FEN") : Engine.START_FEN;
		Game g = new Game(variant, fen);
		String body = text.toString().replaceAll("\\{[^}]*\\}", " ").replaceAll("\\([^)]*\\)", " ");
		for (String tok : body.trim().split("\\s+")) {
			if (tok.isEmpty() || tok.matches("\\d+\\.+") || tok.matches("\\$\\d+")) continue;
			tok = tok.replaceAll("^\\d+\\.+", "");
			if (tok.isEmpty()) continue;
			if (tok.equals("1-0") || tok.equals("0-1") || tok.equals("1/2-1/2") || tok.equals("*")) break;
			int mv = g.pos.parseMove(tok);
			if (mv == 0) return g.moves.isEmpty() ? null : g;
			g.sans.add(g.pos.san(mv));
			g.moves.add(mv);
			g.pos.make(mv);
		}
		for (String k : new String[] { "White", "Black", "Event", "Date", "Mode", "Level", "Opponent" })
			if (tags.containsKey(k)) g.tags.put(k, tags.get(k));
		g.updateResult();
		String res = tags.get("Result");
		if (g.result == ONGOING && res != null) {
			String term = tags.containsKey("Termination") ? tags.get("Termination") : "";
			if (res.equals("1-0")) g.finish(WHITE_WINS, term);
			else if (res.equals("0-1")) g.finish(BLACK_WINS, term);
			else if (res.equals("1/2-1/2")) g.finish(DRAW, term);
		} else if (tags.containsKey("Termination") && g.result != ONGOING) {
			g.reason = tags.get("Termination");
		}
		return g;
	}
}
