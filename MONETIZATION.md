# Monetization setup (v5.0)

The app is free with gentle ads, plus a one-time **Premium** purchase. All the code is done. The steps below happen in your own AdMob and Google Play Console accounts.

## How it works in the app

| | Free players | Premium (one-time purchase) |
|---|---|---|
| Banner ad | Bottom of menu screens only (home, puzzles, campaign, trophies, saved games). Never on the board. | None |
| Full-screen ad | At a break: tapping Review, Rematch or Exit after a game, or Next between puzzles. At most every 2nd finished game and at least 3 minutes apart. Never in a new player's first 2 games, and never during Puzzle Rush. | None |
| Game hints | 5 per day. A video ad gives 3 more. | Unlimited |
| Puzzle hints | Free | Free |
| Board themes and piece sets | Unlock with player level | All unlocked at once |

Everything ad-related lives in `app/src/main/java/com/ittus/ichess/Monetization.java`. The limits are constants at the top of that file (`GAMES_BETWEEN_INTERSTITIALS`, `MIN_INTERSTITIAL_GAP_MS`, `GRACE_GAMES`, `FREE_HINTS_PER_DAY`, `HINTS_PER_REWARD`).

Consent: on launch the app asks Google's User Messaging Platform whether a consent message is needed (EEA, UK, Switzerland, some US states) and shows it. No ad is requested before that. Settings shows **Ad privacy choices** where the law requires it.

Premium is checked with Google Play on every launch and from **Restore purchase**. A refunded purchase is removed. When the phone is offline, the last known state is kept.

## 1. AdMob

1. Sign in at admob.google.com and choose **Apps → Add app → Android**. You can add it before the app is on Google Play.
2. Create three ad units:
   - **Banner**
   - **Interstitial**
   - **Rewarded**, with reward amount 3 and type "hints"
3. Open `app/src/main/res/values/ads.xml` and fill in:
   - `admob_app_id` with your App ID (`ca-app-pub-…~…`)
   - `real_banner_id`, `real_interstitial_id` and `real_rewarded_id` with your three ad unit IDs (`ca-app-pub-…/…`)
4. In `app/build.gradle`, in the **release** block, change `use_test_ads` to `'false'`. Debug builds always show Google's test ads.
5. Under **Privacy & messaging**, create a **European regulations (GDPR)** message, and a **US state regulations** message if you want one. Without these, the consent form can't appear in the regions that need it.
6. Never tap your own real ads. Use debug builds (test ads) on your phone.

## 2. Google Play Console

1. Create the app with package name `com.ittus.ichess`.
2. Upload a build to the **Internal testing** track first. Play only shows in-app products after an upload.
3. Under **Monetize with Play → Products → One-time products**, create a product:
   - Product ID: `premium_unlock` (must match `premium_product_id` in `ads.xml`)
   - Name: "Chess Premium"
   - Description: "Removes ads, unlimited hints, unlocks every theme and piece set"
   - Price: your choice. One-time upgrades in chess apps are commonly a few dollars.
   - Activate the product.
4. Under **Setup → License testing**, add your Google account so you can test purchases without being charged.
5. Fill in the **App content** declarations:
   - **Ads:** "Yes, my app contains ads".
   - **Advertising ID:** declare that it is used for advertising. The ads SDK adds the permission automatically.
   - **Data safety:** declare the data the Google Mobile Ads SDK collects. Google publishes the exact answers for AdMob in its "data disclosure" help page.
   - **Privacy policy:** required for apps with ads. Host a simple page and enter its URL.
   - **Target audience:** choose ages 13 and over. Including children under 13 brings Google's Families policy, which allows only certified ad networks and needs extra settings.

## 3. Build

1. Open the project folder in the latest Android Studio and let Gradle sync.
2. **Run** on your phone: you should see test banners and test interstitials, and the Premium screen shows your price once the product is active.
3. For release: **Build → Generate Signed App Bundle** (Google Play requires an `.aab`). Keep the signing key safe and outside the repository.

## Test checklist

- First launch in the EEA (or set a debug geography): the consent form appears, and no ads load before it is answered.
- Play 3 games: an interstitial appears at most after every 2nd game, and only when you tap Review, Rematch or Exit.
- Use 5 hints, then tap Hint: the "Watch video" offer works and adds 3 hints.
- Buy Premium with a license tester: ads disappear immediately, hints show no counter, and all themes unlock.
- Reinstall, then tap **Restore purchase**: Premium comes back.
