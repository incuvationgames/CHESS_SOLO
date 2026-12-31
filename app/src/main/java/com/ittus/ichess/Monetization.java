package com.ittus.ichess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import android.app.Activity;
import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.DisplayMetrics;
import android.util.Log;
import android.view.View;
import android.widget.FrameLayout;

import com.android.billingclient.api.AcknowledgePurchaseParams;
import com.android.billingclient.api.BillingClient;
import com.android.billingclient.api.BillingClientStateListener;
import com.android.billingclient.api.BillingFlowParams;
import com.android.billingclient.api.BillingResult;
import com.android.billingclient.api.PendingPurchasesParams;
import com.android.billingclient.api.ProductDetails;
import com.android.billingclient.api.Purchase;
import com.android.billingclient.api.PurchasesUpdatedListener;
import com.android.billingclient.api.QueryProductDetailsParams;
import com.android.billingclient.api.QueryProductDetailsResult;
import com.android.billingclient.api.QueryPurchasesParams;
import com.google.android.gms.ads.AdError;
import com.google.android.gms.ads.AdRequest;
import com.google.android.gms.ads.AdSize;
import com.google.android.gms.ads.AdView;
import com.google.android.gms.ads.FullScreenContentCallback;
import com.google.android.gms.ads.LoadAdError;
import com.google.android.gms.ads.MobileAds;
import com.google.android.gms.ads.interstitial.InterstitialAd;
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback;
import com.google.android.gms.ads.rewarded.RewardedAd;
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback;
import com.google.android.ump.ConsentInformation;
import com.google.android.ump.ConsentRequestParameters;
import com.google.android.ump.UserMessagingPlatform;

/**
 * All money-making code in one place:
 *  - Consent (Google UMP) before any ad request.
 *  - Gentle ads: banners on menu screens only, an occasional interstitial
 *    between games, and optional rewarded videos for extra hints.
 *  - "Premium": a one-time in-app purchase that removes ads, gives unlimited
 *    hints and unlocks every theme and piece set.
 */
final class Monetization implements PurchasesUpdatedListener {

	interface Listener { void onPremiumChanged(boolean premium); }
	interface PriceCallback { void onPrice(String formattedPrice); }

	private static final String TAG = "Monetization";
	/** Interstitial at most every N finished games, and at least this long apart. */
	private static final int GAMES_BETWEEN_INTERSTITIALS = 2;
	private static final long MIN_INTERSTITIAL_GAP_MS = 3 * 60 * 1000;
	/** No interstitials during a new player's first games. */
	private static final int GRACE_GAMES = 2;
	static final int FREE_HINTS_PER_DAY = 5;
	static final int HINTS_PER_REWARD = 3;

	private static Monetization instance;

	private final Context app;
	private final Handler main = new Handler(Looper.getMainLooper());
	private final List<Listener> listeners = new ArrayList<Listener>();
	private ConsentInformation consent;
	private boolean adsInitialized;
	private InterstitialAd interstitial;
	private RewardedAd rewarded;
	private boolean loadingInterstitial, loadingRewarded;
	private long lastInterstitialAt;

	private BillingClient billing;
	private ProductDetails premiumDetails;
	private boolean billingReady;

	private Monetization(Context c) {
		app = c.getApplicationContext();
	}

	static synchronized Monetization get(Context c) {
		if (instance == null) {
			instance = new Monetization(c);
			instance.connectBilling();
		}
		return instance;
	}

	// ------------------------------------------------------------ premium state

	boolean isPremium() { return Profile.get(app).getBool("premium", false); }

	private void setPremium(final boolean premium) {
		if (premium == isPremium()) return;
		Profile.get(app).set("premium", premium);
		main.post(new Runnable() {
			@Override public void run() {
				if (premium) { interstitial = null; rewarded = null; }
				for (Listener l : new ArrayList<Listener>(listeners)) l.onPremiumChanged(premium);
			}
		});
	}

	void addListener(Listener l) { if (!listeners.contains(l)) listeners.add(l); }
	void removeListener(Listener l) { listeners.remove(l); }

	// ------------------------------------------------------------ consent + init

	/** Call from the first screen. Shows Google's consent form where required, then starts ads. */
	void start(final Activity a) {
		if (consent == null) consent = UserMessagingPlatform.getConsentInformation(app);
		if (consent.canRequestAds()) initAds();
		ConsentRequestParameters params = new ConsentRequestParameters.Builder().build();
		consent.requestConsentInfoUpdate(a, params,
				new ConsentInformation.OnConsentInfoUpdateSuccessListener() {
					@Override public void onConsentInfoUpdateSuccess() {
						UserMessagingPlatform.loadAndShowConsentFormIfRequired(a,
								new com.google.android.ump.ConsentForm.OnConsentFormDismissedListener() {
									@Override public void onConsentFormDismissed(com.google.android.ump.FormError error) {
										if (error != null) Log.w(TAG, "Consent form: " + error.getMessage());
										if (consent.canRequestAds()) initAds();
									}
								});
					}
				},
				new ConsentInformation.OnConsentInfoUpdateFailureListener() {
					@Override public void onConsentInfoUpdateFailure(com.google.android.ump.FormError error) {
						Log.w(TAG, "Consent info: " + error.getMessage());
						if (consent.canRequestAds()) initAds();
					}
				});
	}

	/** True if the player must be offered a way to change their ad consent (Settings). */
	boolean privacyOptionsRequired() {
		return consent != null && consent.getPrivacyOptionsRequirementStatus()
				== ConsentInformation.PrivacyOptionsRequirementStatus.REQUIRED;
	}

	void showPrivacyOptions(Activity a) {
		UserMessagingPlatform.showPrivacyOptionsForm(a, new com.google.android.ump.ConsentForm.OnConsentFormDismissedListener() {
			@Override public void onConsentFormDismissed(com.google.android.ump.FormError error) {
				if (consent.canRequestAds()) initAds();
			}
		});
	}

	private synchronized void initAds() {
		if (adsInitialized || isPremium() || !adsConfigured()) return;
		adsInitialized = true;
		new Thread(new Runnable() {
			@Override public void run() {
				MobileAds.initialize(app, new com.google.android.gms.ads.initialization.OnInitializationCompleteListener() {
					@Override public void onInitializationComplete(com.google.android.gms.ads.initialization.InitializationStatus s) {
						main.post(new Runnable() {
							@Override public void run() {
								preloadInterstitial();
								preloadRewarded();
								// Let open screens show their banner now that ads are ready.
								for (Listener l : new ArrayList<Listener>(listeners)) l.onPremiumChanged(isPremium());
							}
						});
					}
				});
			}
		}, "ads-init").start();
	}

	private boolean canShowAds() {
		return adsInitialized && !isPremium() && consent != null && consent.canRequestAds();
	}

	private boolean testAds() { return app.getResources().getBoolean(R.bool.use_test_ads); }

	/**
	 * A release build never shows Google's test ads: until the real_ IDs in
	 * res/values/ads.xml are replaced with your own AdMob IDs, ads stay off.
	 */
	boolean adsConfigured() {
		return testAds() || !unit("banner").contains(GOOGLE_TEST_PUBLISHER);
	}
	private static final String GOOGLE_TEST_PUBLISHER = "3940256099942544";
	private String unit(String name) {
		int id = app.getResources().getIdentifier((testAds() ? "test_" : "real_") + name + "_id", "string", app.getPackageName());
		return app.getString(id);
	}

	// ------------------------------------------------------------ banner (menu screens only)

	/** Shows an adaptive banner in the container, or hides it for Premium players. */
	AdView attachBanner(Activity a, final FrameLayout container) {
		container.removeAllViews();
		if (!canShowAds()) { container.setVisibility(View.GONE); return null; }
		container.setVisibility(View.VISIBLE);
		AdView view = new AdView(a);
		view.setAdUnitId(unit("banner"));
		DisplayMetrics dm = a.getResources().getDisplayMetrics();
		int widthDp = (int) (dm.widthPixels / dm.density);
		view.setAdSize(AdSize.getLargeAnchoredAdaptiveBannerAdSize(a, widthDp));
		container.addView(view);
		view.loadAd(new AdRequest.Builder().build());
		return view;
	}

	// ------------------------------------------------------------ interstitial (between games)

	private void preloadInterstitial() {
		if (!canShowAds() || interstitial != null || loadingInterstitial) return;
		loadingInterstitial = true;
		InterstitialAd.load(app, unit("interstitial"), new AdRequest.Builder().build(), new InterstitialAdLoadCallback() {
			@Override public void onAdLoaded(InterstitialAd ad) { interstitial = ad; loadingInterstitial = false; }
			@Override public void onAdFailedToLoad(LoadAdError e) { loadingInterstitial = false; Log.d(TAG, "Interstitial: " + e.getMessage()); }
		});
	}

	/** Call after a finished game. Counts games for the frequency cap. */
	void onGameFinished() {
		Profile p = Profile.get(app);
		p.set("games_since_ad", p.getInt("games_since_ad", 0) + 1);
		preloadInterstitial();
	}

	/**
	 * At a natural break (after a game, between puzzles), maybe show an
	 * interstitial, then run {@code next}. Never shows for Premium players.
	 */
	void maybeShowInterstitial(Activity a, final Runnable next) {
		Profile p = Profile.get(app);
		boolean due = p.gamesPlayed() + p.puzzlesSolved() / 10 > GRACE_GAMES
				&& p.getInt("games_since_ad", 0) >= GAMES_BETWEEN_INTERSTITIALS
				&& (lastInterstitialAt == 0 || SystemClock.elapsedRealtime() - lastInterstitialAt > MIN_INTERSTITIAL_GAP_MS);
		if (!canShowAds() || interstitial == null || !due) { next.run(); return; }
		InterstitialAd ad = interstitial;
		interstitial = null;
		ad.setFullScreenContentCallback(new FullScreenContentCallback() {
			@Override public void onAdDismissedFullScreenContent() { preloadInterstitial(); next.run(); }
			@Override public void onAdFailedToShowFullScreenContent(AdError e) { preloadInterstitial(); next.run(); }
		});
		p.set("games_since_ad", 0);
		lastInterstitialAt = SystemClock.elapsedRealtime();
		ad.show(a);
	}

	/** Puzzles count as a light "game" for the cap: one per 10 solved. */
	void onPuzzleSolved() {
		if (Profile.get(app).puzzlesSolved() % 10 == 0) onGameFinished();
	}

	// ------------------------------------------------------------ rewarded (extra hints)

	private void preloadRewarded() {
		if (!canShowAds() || rewarded != null || loadingRewarded) return;
		loadingRewarded = true;
		RewardedAd.load(app, unit("rewarded"), new AdRequest.Builder().build(), new RewardedAdLoadCallback() {
			@Override public void onAdLoaded(RewardedAd ad) { rewarded = ad; loadingRewarded = false; }
			@Override public void onAdFailedToLoad(LoadAdError e) { loadingRewarded = false; Log.d(TAG, "Rewarded: " + e.getMessage()); }
		});
	}

	boolean rewardedReady() {
		if (rewarded == null) preloadRewarded();
		return canShowAds() && rewarded != null;
	}

	/** Shows a rewarded video; {@code onReward} runs only if the player watched it. */
	void showRewarded(Activity a, final Runnable onReward, final Runnable onClosed) {
		if (!rewardedReady()) { if (onClosed != null) onClosed.run(); return; }
		RewardedAd ad = rewarded;
		rewarded = null;
		ad.setFullScreenContentCallback(new FullScreenContentCallback() {
			@Override public void onAdDismissedFullScreenContent() { preloadRewarded(); if (onClosed != null) onClosed.run(); }
			@Override public void onAdFailedToShowFullScreenContent(AdError e) { preloadRewarded(); if (onClosed != null) onClosed.run(); }
		});
		ad.show(a, new com.google.android.gms.ads.OnUserEarnedRewardListener() {
			@Override public void onUserEarnedReward(com.google.android.gms.ads.rewarded.RewardItem item) { onReward.run(); }
		});
	}

	// ------------------------------------------------------------ hints quota

	int hintsLeft() {
		if (isPremium()) return Integer.MAX_VALUE;
		Profile p = Profile.get(app);
		if (p.getInt("hint_day", 0) != Profile.today()) {
			p.set("hint_day", Profile.today());
			p.set("hints_left", FREE_HINTS_PER_DAY);
		}
		return p.getInt("hints_left", FREE_HINTS_PER_DAY);
	}

	void useHint() {
		if (isPremium()) return;
		int left = hintsLeft();
		Profile.get(app).set("hints_left", Math.max(0, left - 1));
	}

	void addHints(int n) {
		int left = hintsLeft();
		Profile.get(app).set("hints_left", left + n);
	}

	// ------------------------------------------------------------ billing: Premium

	private void connectBilling() {
		billing = BillingClient.newBuilder(app)
				.setListener(this)
				.enablePendingPurchases(PendingPurchasesParams.newBuilder().enableOneTimeProducts().build())
				.enableAutoServiceReconnection()
				.build();
		billing.startConnection(new BillingClientStateListener() {
			@Override public void onBillingSetupFinished(BillingResult r) {
				if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) {
					Log.w(TAG, "Billing setup: " + r.getDebugMessage());
					return;
				}
				billingReady = true;
				queryPremium(null);
				restore();
			}
			@Override public void onBillingServiceDisconnected() { billingReady = false; }
		});
	}

	private String productId() { return app.getString(R.string.premium_product_id); }

	/** Looks up the localized price for the Premium button. */
	void queryPremium(final PriceCallback cb) {
		if (premiumDetails != null && cb != null) { cb.onPrice(price(premiumDetails)); return; }
		if (!billingReady) { if (cb != null) cb.onPrice(null); return; }
		QueryProductDetailsParams params = QueryProductDetailsParams.newBuilder()
				.setProductList(Collections.singletonList(QueryProductDetailsParams.Product.newBuilder()
						.setProductId(productId()).setProductType(BillingClient.ProductType.INAPP).build()))
				.build();
		billing.queryProductDetailsAsync(params, new com.android.billingclient.api.ProductDetailsResponseListener() {
			@Override public void onProductDetailsResponse(BillingResult r, QueryProductDetailsResult result) {
				if (r.getResponseCode() == BillingClient.BillingResponseCode.OK && !result.getProductDetailsList().isEmpty())
					premiumDetails = result.getProductDetailsList().get(0);
				final String p = premiumDetails == null ? null : price(premiumDetails);
				if (cb != null) main.post(new Runnable() { @Override public void run() { cb.onPrice(p); } });
			}
		});
	}

	private static String price(ProductDetails d) {
		List<ProductDetails.OneTimePurchaseOfferDetails> offers = d.getOneTimePurchaseOfferDetailsList();
		return offers == null || offers.isEmpty() ? null : offers.get(0).getFormattedPrice();
	}

	/** Opens Google Play's purchase sheet. Returns false if the store is not available. */
	boolean buyPremium(Activity a) {
		if (!billingReady || premiumDetails == null) return false;
		List<ProductDetails.OneTimePurchaseOfferDetails> offers = premiumDetails.getOneTimePurchaseOfferDetailsList();
		if (offers == null || offers.isEmpty()) return false;
		BillingFlowParams.ProductDetailsParams pp = BillingFlowParams.ProductDetailsParams.newBuilder()
				.setProductDetails(premiumDetails)
				.setOfferToken(offers.get(0).getOfferToken())
				.build();
		BillingResult r = billing.launchBillingFlow(a, BillingFlowParams.newBuilder()
				.setProductDetailsParamsList(Collections.singletonList(pp)).build());
		return r.getResponseCode() == BillingClient.BillingResponseCode.OK;
	}

	/**
	 * Re-checks purchases with Google Play (on start and from "Restore").
	 * If Play answers and Premium is not owned (e.g. refunded), it is removed.
	 */
	void restore() {
		if (!billingReady) return;
		billing.queryPurchasesAsync(QueryPurchasesParams.newBuilder().setProductType(BillingClient.ProductType.INAPP).build(),
				new com.android.billingclient.api.PurchasesResponseListener() {
					@Override public void onQueryPurchasesResponse(BillingResult r, List<Purchase> purchases) {
						if (r.getResponseCode() != BillingClient.BillingResponseCode.OK) return; // offline: keep last known state
						boolean owned = false;
						for (Purchase p : purchases) {
							if (p.getProducts().contains(productId()) && p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
								owned = true;
								acknowledge(p);
							}
						}
						setPremium(owned);
					}
				});
	}

	@Override
	public void onPurchasesUpdated(BillingResult r, List<Purchase> purchases) {
		if (r.getResponseCode() == BillingClient.BillingResponseCode.OK && purchases != null) {
			for (Purchase p : purchases) {
				if (!p.getProducts().contains(productId())) continue;
				if (p.getPurchaseState() == Purchase.PurchaseState.PURCHASED) {
					acknowledge(p);
					setPremium(true);
				}
			}
		} else if (r.getResponseCode() == BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED) {
			restore();
		}
	}

	private void acknowledge(Purchase p) {
		if (p.isAcknowledged()) return;
		billing.acknowledgePurchase(AcknowledgePurchaseParams.newBuilder().setPurchaseToken(p.getPurchaseToken()).build(),
				new com.android.billingclient.api.AcknowledgePurchaseResponseListener() {
					@Override public void onAcknowledgePurchaseResponse(BillingResult res) {
						if (res.getResponseCode() != BillingClient.BillingResponseCode.OK) Log.w(TAG, "Acknowledge: " + res.getDebugMessage());
					}
				});
	}

	boolean storeAvailable() { return billingReady && premiumDetails != null; }
}
