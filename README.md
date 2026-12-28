# Chess Game – v5.0

Private backup of the Chess Game Android app. `releases/ChessGame-v4.0.apk` is the last build without ads. Version 5.0 (ads + Premium) is built in Android Studio; see MONETIZATION.md.

The original CodeCanyon package was a native Android app (Java, Eclipse ADT, API 19/21).
It was **not** a Unity project. This folder is the same game moved to a modern Android Studio / Gradle project.

## v5.0 – Monetization
- Free with gentle ads: banners on menu screens only, an occasional full-screen ad between games, and optional reward videos for extra hints.
- **Premium**, a one-time in-app purchase (Google Play Billing 9.1): no ads, unlimited hints, every theme and piece set.
- Google consent (UMP) before any ad, plus ad privacy choices in Settings.
- Targets Android 16 (API 36) with edge-to-edge layout handling. Minimum Android 7.0 (API 24), required by Google Mobile Ads 25.5.
- Build with Android Studio (AGP 9.5, Gradle 9.6). See **MONETIZATION.md** for AdMob and Play Console setup.

## v4.0 – Coach, campaign, puzzles, variants
- **Coach:** rates every move (Brilliant, Best, Excellent, Good, Inaccuracy, Mistake, Blunder) with a one-line explanation. After a mistake against the computer it offers "Try again". The post-game **Review** shows accuracy for each side, an evaluation graph, key moments and the better move for each error.
- **Campaign:** 10 opponents with names, portraits and playing styles (`Campaign.java`). Beat one to unlock the next and earn 1–3 stars.
- **Puzzles:** 10,000 bundled Lichess puzzles (CC0), with a daily puzzle, rated puzzles, a 3-minute Puzzle Rush and 15 themed packs.
- **Variants:** Chess960, King of the Hill, Three-check and Fog of War.
- **Progression:** estimated rating, XP and levels, win and daily streaks, and 21 achievements. Board themes (Wood, Marble, Ocean…) and piece sets (Flat, Wood, Neon) unlock as you level up.
- **Play features:**
  - Clocks: 3+2, 5, 10 and 15+10.
  - A move list, drag or tap to move, and sounds, vibration and confetti.
  - Two-player modes: auto-flip, tabletop mode, and pass-the-phone for Fog of War.
  - Sharing as a picture or as moves in PGN format.
  - Draws by repetition and the 50-move rule.
- **Engine:** rewritten (`Engine.java`) with a transposition table. It is checked against the standard perft suites (including all 960 Chess960 setups) and solves all of the bundled mate-in-1/2/3 puzzles that were tested.

## v3.0 – AI levels and new design
- **Computer opponent with 10 levels** (`Engine.java`): alpha-beta search with quiescence, check extension and move ordering. Strength comes from search depth, a time limit (5 s max at level 10) and random noise on lower levels, which makes them play more like a human. The engine runs on a background thread so the screen never freezes.
- Checked against the standard perft move-count tests, and cross-checked against the game's own rules on about 9,000 positions with no mismatches.
- **New board** (`ChessBoardView.java`): scales to the screen width and uses high-resolution pieces. Shows legal-move dots, last-move and check highlights, coordinates and a slide animation, and flips automatically when you play Black.
- **New screens:** dark theme, big rounded buttons, a level and colour picker, player cards with captured pieces and material lead, and a "Continue game" option.
- **Game buttons:** Undo (now also vs the computer, multi-step), Hint, Draw (the computer accepts only when it is worse) and Resign, plus Rematch and Exit at the end of a game.
- **Fixes:**
  - Kings and queens were drawn with each other's images.
  - Saved games with spaces in the name could not be replayed.
  - Draw by insufficient material is now detected.
- Saved games: long-press a game in the list to delete it.

## v2.0 – modernisation

- Moved from Eclipse ADT to the Android Studio / Gradle layout (`app/src/main/...`).
- `compileSdk 35`, `targetSdk 35` (Android 15), `minSdk 21` (Android 5.0+).
- Added `android:exported` to every activity, which Android 12+ requires.
- Theme changed from Holo to Material Light (DarkActionBar). On Android 15, edge-to-edge is turned off so the layout looks the same as before.
- **Ads turned off:** removed the AdMob banner (game and replay screens), the interstitial at game over, Google Play Services, and the INTERNET / ACCESS_NETWORK_STATE permissions. The app now works fully offline.
- Removed the `OpenFileActivity` manifest entry, which had no class behind it, plus the unused `android-support-v4.jar`.
- No third-party dependencies are left. The game uses only the Android framework.

## Build in Android Studio
Open this folder in Android Studio (Ladybug or newer). It will download Gradle 8.14.3 and AGP 8.13 and create the Gradle wrapper. Then use Build > Build APK(s), or Run.

## Re-enabling ads later
1. Add `implementation 'com.google.android.gms:play-services-ads:<latest>'` to `app/build.gradle`.
2. Add the INTERNET permission and the `com.google.android.gms.ads.APPLICATION_ID` meta-data to the manifest.
3. Put a `com.google.android.gms.ads.AdView` back at the bottom of `activity_game.xml` and `activity_replay.xml`.
4. Replace the no-op `displayInterstitial()` in `GameActivity` with the current `InterstitialAd.load(...)` API. The old `new InterstitialAd(this)` API used in v1.0 no longer exists.

The original ad unit IDs were:
- banner: `ca-app-pub-2789711413594452/9394758129`
- interstitial: `ca-app-pub-2789711413594452/3348224525`

Use your own AdMob IDs.

## Release signing
The included APK is signed with a debug key, which is fine for installing and testing. Before uploading to Google Play, create your own keystore and build a signed AAB in Android Studio (Build > Generate Signed Bundle).
