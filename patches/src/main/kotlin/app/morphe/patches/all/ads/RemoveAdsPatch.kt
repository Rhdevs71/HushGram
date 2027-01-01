/*
 * Copyright (C) 2026 piko <https://github.com/crimera/piko>
 * Ported from https://github.com/Rhdevs71/dududu (v1.29.0), expanded in this fork
 * into a layered universal ad blocker.
 *
 * See the included NOTICE file for GPLv3 §7(b) terms that apply to this code.
 */

package app.morphe.patches.all.ads

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.classDefByOrNull
import app.morphe.patcher.patch.classDefForEach
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.patch.patch
import app.morphe.util.returnEarly
import java.util.logging.Logger

/**
 * One ad SDK entry point to neutralise.
 *
 * [collapseView] marks banner view classes: besides refusing to load, the view
 * is set GONE so no empty banner box is left in the layout.
 */
private data class AdMethodTarget(
    val classType: String,
    val methodNames: Set<String>,
    val collapseView: Boolean = false,
)

/**
 * Mediation first: killing the mediator's load/show entry points stops every
 * network underneath it at once. Direct SDKs follow for apps that integrate a
 * network without mediation. Rewarded and app-open formats live in their own
 * patches below so each behaviour has its own switch.
 */
private val bannerInterstitialTargets =
    listOf(
        // --- Mediation: AppLovin MAX ---
        AdMethodTarget("Lcom/applovin/mediation/ads/MaxAdView;", setOf("loadAd"), collapseView = true),
        AdMethodTarget("Lcom/applovin/mediation/ads/MaxInterstitialAd;", setOf("loadAd", "showAd")),
        AdMethodTarget("Lcom/applovin/mediation/ads/MaxNativeAdLoader;", setOf("loadAd")),
        // --- Mediation: ironSource / LevelPlay ---
        AdMethodTarget(
            "Lcom/ironsource/mediationsdk/IronSource;",
            setOf("loadBanner", "loadInterstitial", "showInterstitial"),
        ),
        AdMethodTarget("Lcom/unity3d/mediation/banner/LevelPlayBannerAdView;", setOf("loadAd"), collapseView = true),
        AdMethodTarget("Lcom/unity3d/mediation/interstitial/LevelPlayInterstitialAd;", setOf("loadAd", "showAd")),
        AdMethodTarget("Lcom/unity3d/mediation/nativead/LevelPlayNativeAd;", setOf("loadAd")),
        // --- Google Mobile Ads / AdMob (also the AdMob mediation entry) ---
        AdMethodTarget("Lcom/google/android/gms/ads/BaseAdView;", setOf("loadAd"), collapseView = true),
        AdMethodTarget("Lcom/google/android/gms/ads/AdView;", setOf("loadAd"), collapseView = true),
        AdMethodTarget("Lcom/google/android/gms/ads/admanager/AdManagerAdView;", setOf("loadAd"), collapseView = true),
        AdMethodTarget("Lcom/google/android/gms/ads/AdLoader;", setOf("loadAd", "loadAds")),
        AdMethodTarget("Lcom/google/android/gms/ads/InterstitialAd;", setOf("loadAd", "show")),
        AdMethodTarget("Lcom/google/android/gms/ads/interstitial/InterstitialAd;", setOf("load", "show")),
        AdMethodTarget("Lcom/google/android/gms/ads/admanager/AdManagerInterstitialAd;", setOf("load", "show")),
        // --- AppLovin direct ---
        AdMethodTarget("Lcom/applovin/adview/AppLovinAdView;", setOf("loadNextAd"), collapseView = true),
        AdMethodTarget("Lcom/applovin/adview/AppLovinInterstitialAd;", setOf("show")),
        // --- Unity Ads ---
        AdMethodTarget("Lcom/unity3d/ads/UnityAds;", setOf("load", "show")),
        AdMethodTarget("Lcom/unity3d/services/banners/BannerView;", setOf("load"), collapseView = true),
        // --- Meta Audience Network ---
        AdMethodTarget("Lcom/facebook/ads/AdView;", setOf("loadAd"), collapseView = true),
        AdMethodTarget("Lcom/facebook/ads/InterstitialAd;", setOf("loadAd", "show")),
        AdMethodTarget("Lcom/facebook/ads/NativeAdBase;", setOf("loadAd")),
        AdMethodTarget("Lcom/facebook/ads/NativeAdsManager;", setOf("loadAds")),
        // --- Vungle / Liftoff ---
        AdMethodTarget("Lcom/vungle/ads/BaseAd;", setOf("load", "play")),
        AdMethodTarget("Lcom/vungle/ads/BannerAd;", setOf("load"), collapseView = true),
        // --- Pangle ---
        AdMethodTarget("Lcom/bytedance/sdk/openadsdk/api/banner/PAGBannerAd;", setOf("loadAd")),
        AdMethodTarget("Lcom/bytedance/sdk/openadsdk/api/interstitial/PAGInterstitialAd;", setOf("loadAd")),
        AdMethodTarget("Lcom/bytedance/sdk/openadsdk/api/nativead/PAGNativeAd;", setOf("loadAd")),
        // --- Mintegral ---
        AdMethodTarget("Lcom/mbridge/msdk/newinterstitial/out/MBBidNewInterstitialHandler;", setOf("load", "show")),
        AdMethodTarget("Lcom/mbridge/msdk/mbbanner/out/MBBannerView;", setOf("load"), collapseView = true),
        AdMethodTarget("Lcom/mbridge/msdk/nativex/view/MBNativeAdView;", setOf("loadAd"), collapseView = true),
        // --- Chartboost ---
        AdMethodTarget("Lcom/chartboost/sdk/Chartboost;", setOf("cacheInterstitial", "showInterstitial")),
        AdMethodTarget("Lcom/chartboost/sdk/ads/Interstitial;", setOf("cache", "show")),
        AdMethodTarget("Lcom/chartboost/sdk/ads/Banner;", setOf("cache", "show"), collapseView = true),
        // --- InMobi ---
        AdMethodTarget("Lcom/inmobi/ads/InMobiBanner;", setOf("load"), collapseView = true),
        AdMethodTarget("Lcom/inmobi/ads/InMobiInterstitial;", setOf("load", "show")),
        AdMethodTarget("Lcom/inmobi/ads/InMobiNative;", setOf("load")),
        // --- Yandex ---
        AdMethodTarget("Lcom/yandex/mobile/ads/banner/BannerAdView;", setOf("loadAd"), collapseView = true),
        AdMethodTarget("Lcom/yandex/mobile/ads/interstitial/InterstitialAd;", setOf("loadAd", "show")),
        AdMethodTarget("Lcom/yandex/mobile/ads/nativead/NativeAdLoader;", setOf("loadAd")),
    )

private val appOpenTargets =
    listOf(
        AdMethodTarget("Lcom/google/android/gms/ads/appopen/AppOpenAd;", setOf("load", "show")),
        AdMethodTarget("Lcom/applovin/mediation/ads/MaxAppOpenAd;", setOf("loadAd", "showAd")),
        AdMethodTarget("Lcom/bytedance/sdk/openadsdk/api/open/PAGAppOpenAd;", setOf("loadAd")),
        AdMethodTarget("Lcom/mbridge/msdk/splash/out/MBSplashHandler;", setOf("loadAndShow", "show")),
        AdMethodTarget("Lcom/yandex/mobile/ads/appopenad/AppOpenAdLoader;", setOf("loadAd")),
    )

/** Returns how many concrete methods were neutralised. */
private fun hookTargets(targets: List<AdMethodTarget>): Int {
    var hooked = 0
    targets.forEach { target ->
        val immutableClass = classDefByOrNull(target.classType) ?: return@forEach
        val hasConcrete =
            immutableClass.methods.any { method ->
                method.implementation != null &&
                    method.name in target.methodNames &&
                    (method.returnType == "V" || method.returnType == "Z")
            }
        if (!hasConcrete) return@forEach

        mutableClassDefBy(immutableClass).methods.forEach { method ->
            if (method.implementation == null || method.name !in target.methodNames) return@forEach
            when (method.returnType) {
                "V" -> {
                    if (target.collapseView) {
                        // GONE (8) so the empty banner box leaves the layout too.
                        method.addInstructions(
                            0,
                            """
                            const/16 v0, 0x8
                            invoke-virtual {p0, v0}, Landroid/view/View;->setVisibility(I)V
                            return-void
                            """.trimIndent(),
                        )
                    } else {
                        method.returnEarly()
                    }
                    hooked++
                }

                "Z" -> {
                    method.returnEarly(false)
                    hooked++
                }
            }
        }
    }
    return hooked
}

@Suppress("unused")
val removeAdsPatch = patch(
        name = "Remove ads",
        description = "Blocks banner, interstitial and native ads from common SDKs and mediators " +
            "(AdMob, AppLovin MAX, ironSource/LevelPlay, Unity Ads, Meta Audience Network, " +
            "Vungle, Pangle, Mintegral, Chartboost, InMobi, Yandex) and collapses empty banner views.",
        default = false,
) {
        category("Ads")
        execute {
            val hooked = hookTargets(bannerInterstitialTargets)
            if (hooked == 0) {
                Logger.getLogger("RemoveAdsPatch").info("No supported ad SDK methods found in target APK.")
            }
        }
    }

@Suppress("unused")
val blockAppOpenAdsPatch = patch(
        name = "Block app-open ads",
        description = "Blocks app-open and splash ads (AdMob, AppLovin MAX, Pangle, Mintegral, Yandex) " +
            "that appear when the app is opened or resumed.",
        default = false,
) {
        category("Ads")
        execute {
            val hooked = hookTargets(appOpenTargets)
            if (hooked == 0) {
                Logger.getLogger("BlockAppOpenAdsPatch").info("No app-open ad SDK methods found in target APK.")
            }
        }
    }

/**
 * One rewarded callback: [name] with [params] (smali types). Arguments are
 * generated as null/0, except boolean which is true (completed) and float 0.
 */
private data class RewardedCallback(val name: String, val params: List<String> = emptyList())

/**
 * A rewarded SDK whose listener is registered separately and stored in a
 * field of the ad object. [sequences] are candidate callback orders
 * (shown -> rewarded/completed -> closed); the first sequence whose every
 * callback actually exists on the listener interface in the target APK is
 * used, so a wrong signature guess never generates a broken invoke.
 */
private data class RewardedShowTarget(
    val classType: String,
    val showMethods: Set<String>,
    val listenerType: String,
    val sequences: List<List<RewardedCallback>>,
    val staticListener: Boolean = false,
)

private fun cb(name: String, vararg params: String) = RewardedCallback(name, params.toList())

private val rewardedShowTargets =
    listOf(
        // AppLovin MAX
        RewardedShowTarget(
            "Lcom/applovin/mediation/ads/MaxRewardedAd;",
            setOf("showAd"),
            "Lcom/applovin/mediation/MaxRewardedAdListener;",
            listOf(
                listOf(
                    cb("onAdDisplayed", "Lcom/applovin/mediation/MaxAd;"),
                    cb("onRewardedVideoStarted", "Lcom/applovin/mediation/MaxAd;"),
                    cb(
                        "onUserRewarded",
                        "Lcom/applovin/mediation/MaxAd;",
                        "Lcom/applovin/mediation/MaxReward;",
                    ),
                    cb("onRewardedVideoCompleted", "Lcom/applovin/mediation/MaxAd;"),
                    cb("onAdHidden", "Lcom/applovin/mediation/MaxAd;"),
                ),
            ),
        ),
        // ironSource (static API, listener held in a static field)
        RewardedShowTarget(
            "Lcom/ironsource/mediationsdk/IronSource;",
            setOf("showRewardedVideo"),
            "Lcom/ironsource/mediationsdk/sdk/RewardedVideoListener;",
            listOf(
                listOf(
                    cb("onRewardedVideoAdOpened"),
                    cb("onRewardedVideoAdStarted"),
                    cb("onRewardedVideoAdRewarded", "Lcom/ironsource/mediationsdk/model/Placement;"),
                    cb("onRewardedVideoAdEnded"),
                    cb("onRewardedVideoAdClosed"),
                ),
            ),
            staticListener = true,
        ),
        // LevelPlay rewarded
        RewardedShowTarget(
            "Lcom/unity3d/mediation/rewarded/LevelPlayRewardedAd;",
            setOf("showAd"),
            "Lcom/unity3d/mediation/rewarded/LevelPlayRewardedAdListener;",
            listOf(
                listOf(
                    cb("onAdDisplayed", "Lcom/unity3d/mediation/LevelPlayAdInfo;"),
                    cb(
                        "onAdRewarded",
                        "Lcom/unity3d/mediation/LevelPlayAdInfo;",
                        "Lcom/unity3d/mediation/LevelPlayReward;",
                    ),
                    cb("onAdClosed", "Lcom/unity3d/mediation/LevelPlayAdInfo;"),
                ),
            ),
        ),
        // Meta Audience Network
        RewardedShowTarget(
            "Lcom/facebook/ads/RewardedVideoAd;",
            setOf("show"),
            "Lcom/facebook/ads/RewardedVideoAdListener;",
            listOf(
                listOf(
                    cb("onLoggingImpression", "Lcom/facebook/ads/Ad;"),
                    cb("onRewardedVideoCompleted"),
                    cb("onRewardedVideoClosed"),
                ),
                listOf(cb("onRewardedVideoCompleted"), cb("onRewardedVideoClosed")),
            ),
        ),
        // Pangle
        RewardedShowTarget(
            "Lcom/bytedance/sdk/openadsdk/api/reward/PAGRewardedAd;",
            setOf("show"),
            "Lcom/bytedance/sdk/openadsdk/api/reward/PAGRewardedAdInteractionListener;",
            listOf(
                listOf(
                    cb("onAdShowed"),
                    cb(
                        "onUserEarnedReward",
                        "Lcom/bytedance/sdk/openadsdk/api/reward/PAGRewardItem;",
                    ),
                    cb("onAdDismissed"),
                ),
                listOf(cb("onAdShowed"), cb("onUserEarnedReward"), cb("onAdDismissed")),
            ),
        ),
        // Chartboost
        RewardedShowTarget(
            "Lcom/chartboost/sdk/ads/Rewarded;",
            setOf("show"),
            "Lcom/chartboost/sdk/callbacks/RewardedCallback;",
            listOf(
                listOf(
                    cb("willShowAd", "Lcom/chartboost/sdk/events/ShowEvent;"),
                    cb(
                        "didShowAd",
                        "Lcom/chartboost/sdk/events/ShowEvent;",
                        "Lcom/chartboost/sdk/events/ShowError;",
                    ),
                    cb("didEarnReward", "Lcom/chartboost/sdk/events/RewardEvent;"),
                    cb("didDismissAd", "Lcom/chartboost/sdk/events/DismissEvent;"),
                ),
                listOf(
                    cb("onAdShown", "Lcom/chartboost/sdk/events/ShowEvent;"),
                    cb("onRewardEarned", "Lcom/chartboost/sdk/events/RewardEvent;"),
                    cb("onAdDismissed", "Lcom/chartboost/sdk/events/DismissEvent;"),
                ),
            ),
        ),
        // Yandex
        RewardedShowTarget(
            "Lcom/yandex/mobile/ads/rewarded/RewardedAd;",
            setOf("show"),
            "Lcom/yandex/mobile/ads/rewarded/RewardedAdEventListener;",
            listOf(
                listOf(
                    cb("onAdShown"),
                    cb("onRewarded", "Lcom/yandex/mobile/ads/rewarded/Reward;"),
                    cb("onAdDismissed"),
                ),
            ),
        ),
        // Mintegral
        RewardedShowTarget(
            "Lcom/mbridge/msdk/newreward/out/MBBidRewardVideoHandler;",
            setOf("show"),
            "Lcom/mbridge/msdk/out/RewardVideoListener;",
            listOf(
                listOf(
                    cb("onVideoAdShow"),
                    cb("onVideoComplete"),
                    cb("onAdClose", "Z", "Ljava/lang/String;", "F"),
                ),
            ),
        ),
        // Vungle / Liftoff (rewarded is a BaseAd with an AdListener)
        RewardedShowTarget(
            "Lcom/vungle/ads/BaseAd;",
            setOf("play"),
            "Lcom/vungle/ads/AdListener;",
            listOf(
                listOf(
                    cb("onAdStart", "Ljava/lang/String;"),
                    cb("onAdRewarded", "Ljava/lang/String;"),
                    cb("onAdEnd", "Ljava/lang/String;"),
                ),
            ),
        ),
    )

/**
 * Intercepts show() for [target]: reads the listener from the ad object's
 * field (or the static field for ironSource), then fires the full callback
 * sequence in SDK order and returns without playing the ad. Load is never
 * touched, so the app still sees a loaded ad and does not report
 * "no video available". Returns how many show methods were hooked.
 */
private fun hookRewardedShow(target: RewardedShowTarget): Int {
    val immutableClass = classDefByOrNull(target.classType) ?: return 0
    val listenerClass = classDefByOrNull(target.listenerType) ?: return 0

    val sequence =
        target.sequences.firstOrNull { seq ->
            seq.all { callback ->
                listenerClass.methods.any { method ->
                    method.name == callback.name &&
                        method.parameterTypes.map { it.toString() } == callback.params
                }
            }
        } ?: return 0

    val listenerField =
        immutableClass.fields.firstOrNull { field ->
            field.type == target.listenerType &&
                ((field.accessFlags and 0x8 != 0) == target.staticListener)
        } ?: return 0

    var hooked = 0
    mutableClassDefBy(immutableClass).methods.forEach { method ->
        if (method.implementation == null || method.name !in target.showMethods) return@forEach
        if (method.returnType != "V" && method.returnType != "Z") return@forEach

        val smali = StringBuilder()
        if (target.staticListener) {
            smali.appendLine(
                "sget-object v1, ${target.classType}->${listenerField.name}:${target.listenerType}",
            )
        } else {
            smali.appendLine(
                "iget-object v1, p0, ${target.classType}->${listenerField.name}:${target.listenerType}",
            )
        }
        smali.appendLine("if-eqz v1, :rewarded_done")
        sequence.forEach { callback ->
            val registers = mutableListOf("v1")
            callback.params.forEachIndexed { i, type ->
                val reg = "v${i + 2}"
                when (type) {
                    "Z" -> smali.appendLine("const/4 $reg, 0x1")
                    "F", "I", "S", "B", "C" -> smali.appendLine("const/4 $reg, 0x0")
                    "J", "D" -> smali.appendLine("const-wide/16 $reg, 0x0")
                    else -> smali.appendLine("const/4 $reg, 0x0")
                }
                registers += reg
                if (type == "J" || type == "D") registers += "v${i + 3}"
            }
            val signature = callback.params.joinToString("") 
            smali.appendLine(
                "invoke-interface {${registers.joinToString(", ")}}, " +
                    "${target.listenerType}->${callback.name}($signature)V",
            )
        }
        smali.appendLine(":rewarded_done")
        if (method.returnType == "Z") {
            smali.appendLine("const/4 v0, 0x1")
            smali.appendLine("return v0")
        } else {
            smali.appendLine("return-void")
        }
        method.addInstructions(0, smali.toString())
        hooked++
    }
    return hooked
}

/**
 * Rewarded ads are completed instead of blocked where the SDK reports
 * completion through a listener passed to show(): the listener is told the
 * ad finished, in the SDK's own callback order, without the ad playing.
 * SDKs whose listener is registered separately (MAX, ironSource) cannot be
 * completed this way; their load is blocked by [removeAdsPatch] companions
 * only when this patch is off, so here we only stop their show from hanging
 * the UI. Server-verified rewards can still be refused by the app's server.
 */
@Suppress("unused")
val rewardedAdsAutoCompletePatch = patch(
        name = "Rewarded ads auto-complete",
        description = "Lets rewarded ads load normally, then completes them instantly at show time " +
            "with the SDK's full callback sequence (AdMob, Unity Ads, AppLovin MAX, ironSource/" +
            "LevelPlay, Meta, Pangle, Chartboost, Yandex, Mintegral, Vungle) so the reward is " +
            "granted without watching.",
        default = false,
) {
        category("Ads")
        execute {
            var hooked = rewardedShowTargets.sumOf { hookRewardedShow(it) }

            // Unity Ads: show(Activity, String, IUnityAdsShowListener) ->
            // listener.onUnityAdsShowComplete(placementId, COMPLETED), then return.
            classDefByOrNull("Lcom/unity3d/ads/UnityAds;")?.let { immutable ->
                mutableClassDefBy(immutable).methods.forEach { method ->
                    if (method.implementation == null || method.name != "show" || method.returnType != "V") {
                        return@forEach
                    }
                    val params = method.parameterTypes.map { it.toString() }
                    val listenerIndex = params.indexOf("Lcom/unity3d/ads/IUnityAdsShowListener;")
                    val placementIndex = params.indexOf("Ljava/lang/String;")
                    if (listenerIndex < 0 || placementIndex < 0) return@forEach
                    // p0 is `this` for instance methods; static show() has no this.
                    val shift = if (method.accessFlags and 0x8 != 0) 0 else 1
                    method.addInstructions(
                        0,
                        """
                        invoke-interface {p${listenerIndex + shift}, p${placementIndex + shift}}, Lcom/unity3d/ads/IUnityAdsShowListener;->onUnityAdsShowStart(Ljava/lang/String;)V
                        sget-object v0, Lcom/unity3d/ads/UnityAdsShowCompletionState;->COMPLETED:Lcom/unity3d/ads/UnityAdsShowCompletionState;
                        invoke-interface {p${listenerIndex + shift}, p${placementIndex + shift}, v0}, Lcom/unity3d/ads/IUnityAdsShowListener;->onUnityAdsShowComplete(Ljava/lang/String;Lcom/unity3d/ads/UnityAdsShowCompletionState;)V
                        return-void
                        """.trimIndent(),
                    )
                    hooked++
                }
            }

            // AdMob: RewardedAd.show(Activity, OnUserEarnedRewardListener) ->
            // listener.onUserEarnedReward(null). Apps that read the reward
            // item's amount/type may fail; that is preferable to hanging, and
            // server-verified rewards remain the server's decision.
            listOf(
                "Lcom/google/android/gms/ads/rewarded/RewardedAd;",
                "Lcom/google/android/gms/ads/rewardedinterstitial/RewardedInterstitialAd;",
            ).forEach { classType ->
                classDefByOrNull(classType)?.let { immutable ->
                    mutableClassDefBy(immutable).methods.forEach { method ->
                        if (method.implementation == null || method.name != "show" || method.returnType != "V") {
                            return@forEach
                        }
                        val params = method.parameterTypes.map { it.toString() }
                        val listenerIndex =
                            params.indexOf("Lcom/google/android/gms/ads/OnUserEarnedRewardListener;")
                        if (listenerIndex < 0) return@forEach
                        val shift = if (method.accessFlags and 0x8 != 0) 0 else 1
                        // FullScreenContentCallback lives in a field; fire
                        // showed -> earned (real reward item) -> dismissed.
                        val fsField = immutable.fields.firstOrNull {
                            it.type == "Lcom/google/android/gms/ads/FullScreenContentCallback;"
                        }
                        val fsShowed = if (fsField == null) "" else """
                            iget-object v1, p0, $classType->${fsField.name}:Lcom/google/android/gms/ads/FullScreenContentCallback;
                            if-eqz v1, :fs_skip_showed
                            invoke-virtual {v1}, Lcom/google/android/gms/ads/FullScreenContentCallback;->onAdShowedFullScreenContent()V
                            :fs_skip_showed
                        """.trimIndent()
                        val fsDismissed = if (fsField == null) "" else """
                            iget-object v1, p0, $classType->${fsField.name}:Lcom/google/android/gms/ads/FullScreenContentCallback;
                            if-eqz v1, :fs_skip_dismissed
                            invoke-virtual {v1}, Lcom/google/android/gms/ads/FullScreenContentCallback;->onAdDismissedFullScreenContent()V
                            :fs_skip_dismissed
                        """.trimIndent()
                        method.addInstructions(
                            0,
                            """
                            $fsShowed
                            invoke-virtual {p0}, $classType->getRewardItem()Lcom/google/android/gms/ads/rewarded/RewardItem;
                            move-result-object v0
                            invoke-interface {p${listenerIndex + shift}, v0}, Lcom/google/android/gms/ads/OnUserEarnedRewardListener;->onUserEarnedReward(Lcom/google/android/gms/ads/rewarded/RewardItem;)V
                            $fsDismissed
                            return-void
                            """.trimIndent(),
                        )
                        hooked++
                    }
                }
            }

            if (hooked == 0) {
                Logger.getLogger("RewardedAdsAutoCompletePatch")
                    .info("No rewarded ad SDK methods found in target APK.")
            }
        }
    }

private val webViewAdDomains =
    listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "admob.com",
        "applovin.com",
        "unityads.unity3d.com",
        "ironsrc.com",
        "facebook.com/ads",
        "vungle.com",
        "pangleglobal.com",
        "mintegral.com",
        "chartboost.com",
        "inmobi.com",
        "yandexadexchange.net",
        "amazon-adsystem.com",
        "adnxs.com",
        "criteo.com",
        "taboola.com",
        "outbrain.com",
    )

/**
 * Filters ad URLs inside app WebViews by hooking every app subclass of
 * WebViewClient.shouldOverrideUrlLoading. Framework classes cannot be
 * patched, so apps that never subclass WebViewClient are not covered.
 */
@Suppress("unused")
val blockWebViewAdsPatch = patch(
        name = "Block WebView ads",
        description = "Blocks known ad-network URLs from loading inside app WebViews.",
        default = false,
) {
        category("Ads")
        execute {
            var hooked = 0
            val candidates = mutableListOf<String>()
            classDefForEach { classDef ->
                if (classDef.superclass == "Landroid/webkit/WebViewClient;") candidates += classDef.type
            }
            candidates.forEach { type ->
                val immutable = classDefByOrNull(type) ?: return@forEach
                mutableClassDefBy(immutable).methods.forEach { method ->
                    if (method.implementation == null ||
                        method.name != "shouldOverrideUrlLoading" ||
                        method.returnType != "Z"
                    ) {
                        return@forEach
                    }
                    val params = method.parameterTypes.map { it.toString() }
                    val checks = StringBuilder()
                    when {
                        params == listOf("Landroid/webkit/WebView;", "Ljava/lang/String;") -> {
                            webViewAdDomains.forEachIndexed { i, domain ->
                                checks.append(
                                    """
                                    const-string v0, "$domain"
                                    invoke-virtual {p2, v0}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
                                    move-result v0
                                    if-eqz v0, :ad_next_$i
                                    const/4 v0, 0x1
                                    return v0
                                    :ad_next_$i
                                    """.trimIndent(),
                                ).append('\n')
                            }
                        }

                        params == listOf("Landroid/webkit/WebView;", "Landroid/webkit/WebResourceRequest;") -> {
                            checks.append(
                                """
                                invoke-interface {p2}, Landroid/webkit/WebResourceRequest;->getUrl()Landroid/net/Uri;
                                move-result-object v0
                                invoke-virtual {v0}, Landroid/net/Uri;->toString()Ljava/lang/String;
                                move-result-object v1
                                """.trimIndent(),
                            ).append('\n')
                            webViewAdDomains.forEachIndexed { i, domain ->
                                checks.append(
                                    """
                                    const-string v0, "$domain"
                                    invoke-virtual {v1, v0}, Ljava/lang/String;->contains(Ljava/lang/CharSequence;)Z
                                    move-result v0
                                    if-eqz v0, :ad_next_$i
                                    const/4 v0, 0x1
                                    return v0
                                    :ad_next_$i
                                    """.trimIndent(),
                                ).append('\n')
                            }
                        }

                        else -> return@forEach
                    }
                    method.addInstructions(0, checks.toString())
                    hooked++
                }
            }
            if (hooked == 0) {
                Logger.getLogger("BlockWebViewAdsPatch")
                    .info("No app WebViewClient subclasses found in target APK.")
            }
        }
    }
