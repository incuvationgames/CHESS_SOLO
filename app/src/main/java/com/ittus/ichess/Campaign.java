package com.ittus.ichess;

import android.graphics.Color;

/** The ten campaign opponents, each with a level, a personality and a portrait. */
final class Campaign {

	static final class Opponent {
		final String name, title, bio, quote, styleText;
		final int level, piece, color;
		final Engine.Style style;
		Opponent(String name, String title, int level, int piece, int color, String styleText,
				String bio, String quote, Engine.Style style) {
			this.name = name; this.title = title; this.level = level; this.piece = piece; this.color = color;
			this.styleText = styleText; this.bio = bio; this.quote = quote; this.style = style;
		}
	}

	//                                       knight bishop rook queen aggr pawnPush kingSafety center
	static final Opponent[] OPPONENTS = {
		new Opponent("Pip", "The Eager Pawn", 1, Engine.P, Color.rgb(126, 200, 110), "Unpredictable",
				"Pip learned the rules last week and is thrilled to have someone to play.",
				"Wait, which way does the horsey jump?",
				new Engine.Style()),
		new Opponent("Rookie Rick", "Castle Collector", 2, Engine.R, Color.rgb(96, 170, 220), "Loves rooks",
				"Rick thinks rooks are the coolest pieces and refuses to trade them.",
				"Nobody touches my towers!",
				new Engine.Style(0, 0, 40, 0, 2, 0, 0, 0)),
		new Opponent("Nora", "The Knight Rider", 3, Engine.N, Color.rgb(170, 120, 220), "Knight jumps everywhere",
				"Nora brings her knights out early and hops them toward the middle.",
				"Two jumps and you won't see me coming.",
				new Engine.Style(60, -10, 0, 0, 2, 0, 0, 8)),
		new Opponent("Bishop Bea", "Diagonal Dreamer", 4, Engine.B, Color.rgb(240, 160, 80), "Long diagonals",
				"Bea keeps her bishop pair and aims them at your king from far away.",
				"Every diagonal leads somewhere.",
				new Engine.Style(-10, 50, 0, 0, 3, 0, 0, 6)),
		new Opponent("Pawnstorm Pete", "The Avalanche", 5, Engine.P, Color.rgb(220, 90, 90), "Pushes pawns",
				"Pete marches his pawns up the board like an unstoppable wave.",
				"Here they come!",
				new Engine.Style(0, 0, 0, 0, 3, 8, 0, 4)),
		new Opponent("The Wall", "Fortress Builder", 6, Engine.R, Color.rgb(130, 140, 150), "Rock-solid defence",
				"The Wall keeps a perfect pawn shield and waits for you to overreach.",
				"Go ahead. Attack. I'll wait.",
				new Engine.Style(0, 0, 0, 0, -1, 0, 22, 6)),
		new Opponent("Ada", "The Attacker", 7, Engine.Q, Color.rgb(235, 80, 140), "All-out attack",
				"Ada throws everything at your king. Defend well and she overextends.",
				"Your king looks lonely.",
				new Engine.Style(10, 10, 0, 40, 12, 2, 0, 0)),
		new Opponent("Professor Positional", "The Strategist", 8, Engine.B, Color.rgb(90, 180, 160), "Controls the centre",
				"The Professor quietly grabs space and squeezes you out of good squares.",
				"Strategy is what to do when there is nothing to do.",
				new Engine.Style(0, 10, 0, 0, 2, 2, 10, 14)),
		new Opponent("Tara", "The Tactician", 9, Engine.N, Color.rgb(250, 200, 60), "Sharp tactics",
				"Tara sees forks, pins and skewers a mile away.",
				"Every move is a trap if you look closely.",
				new Engine.Style(20, 0, 0, 0, 7, 0, 0, 4)),
		new Opponent("The Grandmaster", "Final Boss", 10, Engine.K, Color.rgb(242, 179, 61), "Plays perfectly",
				"Undefeated for decades. Beat the Grandmaster to become champion.",
				"Show me what you've learned.",
				new Engine.Style()),
	};
}
