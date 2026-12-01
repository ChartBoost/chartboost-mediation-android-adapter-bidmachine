/*
 * Copyright 2023-2026 Chartboost, Inc.
 * 
 * Use of this source code is governed by an MIT-style
 * license that can be found in the LICENSE file.
 */

package com.chartboost.mediation.bidmachineadapter

import android.app.Activity
import android.content.Context
import android.util.Size
import com.chartboost.chartboostmediationsdk.ChartboostMediationSdk
import com.chartboost.chartboostmediationsdk.ad.ChartboostMediationBannerAdView.ChartboostMediationBannerSize.Companion.asSize
import com.chartboost.chartboostmediationsdk.domain.*
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.BIDDER_INFO_FETCH_FAILED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.BIDDER_INFO_FETCH_STARTED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.BIDDER_INFO_FETCH_SUCCEEDED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.CUSTOM
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.DID_CLICK
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.DID_DISMISS
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.DID_EXPIRE
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.DID_REWARD
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.DID_TRACK_IMPRESSION
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.GDPR_CONSENT_DENIED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.GDPR_CONSENT_GRANTED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.GDPR_CONSENT_UNKNOWN
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.INVALIDATE_FAILED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.INVALIDATE_STARTED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.INVALIDATE_SUCCEEDED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.LOAD_FAILED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.LOAD_STARTED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.LOAD_SUCCEEDED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.SETUP_FAILED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.SETUP_STARTED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.SETUP_SUCCEEDED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.SHOW_FAILED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.SHOW_STARTED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.SHOW_SUCCEEDED
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.USER_IS_NOT_UNDERAGE
import com.chartboost.chartboostmediationsdk.utils.PartnerLogController.PartnerAdapterEvents.USER_IS_UNDERAGE
import com.chartboost.core.consent.ConsentKey
import com.chartboost.core.consent.ConsentKeys
import com.chartboost.core.consent.ConsentValue
import com.chartboost.core.consent.ConsentValues
import io.bidmachine.Ad
import io.bidmachine.AdLoadCallback
import io.bidmachine.BMError
import io.bidmachine.BidMachine
import io.bidmachine.BidTokenCallback
import io.bidmachine.format.bannerad.BannerListener
import io.bidmachine.format.bannerad.BannerView
import io.bidmachine.format.interstitialad.InterstitialAd
import io.bidmachine.format.interstitialad.InterstitialListener
import io.bidmachine.format.rewardedad.RewardedAd
import io.bidmachine.format.rewardedad.RewardedListener
import io.bidmachine.model.BannerAdSize
import io.bidmachine.model.BidMachineConfiguration
import io.bidmachine.model.ConsentData
import io.bidmachine.model.MediationInfo
import io.bidmachine.model.Placement
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement
import kotlin.coroutines.resume

/**
 * The Chartboost Mediation BidMachine Ads SDK adapter.
 */
class BidMachineAdapter : PartnerAdapter {
    companion object {
        /**
         * Key for parsing the BidMachine SDK source ID.
         */
        private const val SOURCE_ID_KEY = "source_id"

        /**
         * Key of the BidMachine custom parameter that holds the encoded URL key sent with bid requests.
         */
        private const val ENCODED_URL_KEY = "chartboost_encoded_url_key"

        /**
         * Key of the BidMachine placement extra that holds the price floor.
         */
        private const val PRICE_FLOOR_KEY = "price_floor"

        /**
         * The mediation name reported to BidMachine.
         */
        private const val MEDIATION_NAME = "chartboost"

        /**
         * Key of the IAB TCF "GDPR applies" value in the default shared preferences.
         */
        private const val TCF_GDPR_APPLIES_KEY = "IABTCF_gdprApplies"
    }

    /**
     * The BidMachine adapter configuration.
     */
    override var configuration: PartnerAdapterConfiguration = BidMachineAdapterConfiguration

    /**
     * A map of BidMachine interstitial ads keyed by a request identifier. BidMachine does not hold
     * on to loaded ads, so the adapter keeps them until they are closed or destroyed.
     */
    private val bidMachineInterstitialAds = mutableMapOf<String, InterstitialAd>()

    /**
     * A map of BidMachine rewarded ads keyed by a request identifier. BidMachine does not hold
     * on to loaded ads, so the adapter keeps them until they are closed or destroyed.
     */
    private val bidMachineRewardedAds = mutableMapOf<String, RewardedAd>()

    /**
     * Guards the privacy signals below and the [BidMachine.setConsentData] call made from them.
     */
    private val consentLock = Any()

    /**
     * Whether GDPR applies, or null if unknown.
     */
    private var gdprApplies: Boolean? = null

    /**
     * Whether the user gave GDPR consent, or null if unknown.
     */
    private var gdprConsent: Boolean? = null

    /**
     * Whether the user is subject to COPPA, or null if unknown.
     */
    private var coppa: Boolean? = null

    /**
     * The IAB GPP string, or null if there is none.
     */
    private var gppString: String? = null

    /**
     * Initialize the BidMachine Ads SDK so that it is ready to request ads.
     *
     * BidMachine initializes in the background and queues requests made before it finishes, so
     * setup succeeds as soon as the BidMachine instance is created.
     *
     * @param context The current [Context].
     * @param partnerConfiguration Configuration object containing relevant data to initialize BidMachine.
     *
     * @return Result.success if BidMachine was initialized, Result.failure(Exception) otherwise.
     */
    override suspend fun setUp(
        context: Context,
        partnerConfiguration: PartnerConfiguration,
    ): Result<Map<String, Any>> {
        PartnerLogController.log(SETUP_STARTED)

        val sourceId =
            Json.decodeFromJsonElement<String>(
                (partnerConfiguration.credentials as JsonObject).getValue(SOURCE_ID_KEY),
            ).trim()

        if (sourceId.isEmpty()) {
            PartnerLogController.log(SETUP_FAILED, "Missing source ID.")
            return Result.failure(ChartboostMediationAdException(ChartboostMediationError.InitializationError.InvalidCredentials))
        }

        bidMachineInterstitialAds.clear()
        bidMachineRewardedAds.clear()

        BidMachineAdapterConfiguration.instance =
            BidMachine.initialize(
                context.applicationContext,
                sourceId,
                BidMachineConfiguration(
                    MediationInfo(
                        MEDIATION_NAME,
                        ChartboostMediationSdk.getVersion(),
                        configuration.adapterVersion,
                    ),
                ),
            )

        PartnerLogController.log(SETUP_SUCCEEDED)
        return Result.success(emptyMap())
    }

    /**
     * Get a bid token if network bidding is supported.
     *
     * @param context The current [Context].
     * @param request The [PartnerAdPreBidRequest] instance containing relevant data for the current bid request.
     *
     * @return A Map of biddable token Strings.
     */
    override suspend fun fetchBidderInformation(
        context: Context,
        request: PartnerAdPreBidRequest,
    ): Result<Map<String, String>> {
        PartnerLogController.log(BIDDER_INFO_FETCH_STARTED)

        when (request.format) {
            PartnerAdFormats.BANNER,
            PartnerAdFormats.INTERSTITIAL,
            PartnerAdFormats.REWARDED,
            PartnerAdFormats.REWARDED_INTERSTITIAL,
            -> Unit
            else -> return Result.success(emptyMap())
        }

        val bidMachine =
            BidMachineAdapterConfiguration.instance ?: run {
                PartnerLogController.log(BIDDER_INFO_FETCH_FAILED, "BidMachine is not initialized.")
                return Result.failure(ChartboostMediationAdException(ChartboostMediationError.PrebidError.Uninitialized))
            }

        return suspendCancellableCoroutine { continuation ->
            fun resumeWithToken(token: String) {
                if (continuation.isActive) {
                    val encodedKey = bidMachine.getCustomParams()[ENCODED_URL_KEY] as? String ?: ""
                    continuation.resume(
                        Result.success(
                            mapOf(
                                "encoded_key" to encodedKey,
                                "token" to token,
                            ),
                        ),
                    )
                }
            }

            bidMachine.collectToken(
                bidTokenCallback =
                    object : BidTokenCallback {
                        override fun onCollected(bidToken: String) {
                            PartnerLogController.log(if (bidToken.isEmpty()) BIDDER_INFO_FETCH_FAILED else BIDDER_INFO_FETCH_SUCCEEDED)
                            resumeWithToken(bidToken)
                        }

                        override fun onCollectionFailed(bmError: BMError) {
                            // Without a token BidMachine does not bid, which is not a prebid failure.
                            PartnerLogController.log(BIDDER_INFO_FETCH_FAILED, "Token collection failed: ${bmError.message}")
                            resumeWithToken("")
                        }
                    },
            )
        }
    }

    /**
     * Attempt to load a BidMachine ad.
     *
     * @param context The current [Context].
     * @param request An [PartnerAdLoadRequest] instance containing relevant data for the current ad load call.
     * @param partnerAdListener A [PartnerAdListener] to notify Chartboost Mediation of ad events.
     *
     * @return Result.success(PartnerAd) if the ad was successfully loaded, Result.failure(Exception) otherwise.
     */
    override suspend fun load(
        context: Context,
        request: PartnerAdLoadRequest,
        partnerAdListener: PartnerAdListener,
    ): Result<PartnerAd> {
        PartnerLogController.log(LOAD_STARTED)

        val bidMachine =
            BidMachineAdapterConfiguration.instance ?: run {
                PartnerLogController.log(LOAD_FAILED, "BidMachine is not initialized.")
                return Result.failure(ChartboostMediationAdException(ChartboostMediationError.LoadError.PartnerNotInitialized))
            }

        val adm = request.adm?.takeIf { it.isNotEmpty() }

        return suspendCancellableCoroutine { continuation ->
            when (request.format) {
                PartnerAdFormats.BANNER -> {
                    val size = getBidMachineBannerAdSize(request.bannerSize?.asSize())
                    val callback =
                        createAdLoadCallback<BannerView>(request, continuation) { ad ->
                            ad.setListener(createBannerViewListener(request, partnerAdListener))
                        }
                    if (adm != null) {
                        bidMachine.loadBanner(adm, size, callback)
                    } else {
                        bidMachine.loadBanner(buildPlacement(request), size, callback)
                    }
                }
                PartnerAdFormats.INTERSTITIAL -> {
                    val callback =
                        createAdLoadCallback<InterstitialAd>(request, continuation) { ad ->
                            ad.setListener(createInterstitialAdListener(request, partnerAdListener))
                            bidMachineInterstitialAds[request.identifier] = ad
                        }
                    if (adm != null) {
                        bidMachine.loadInterstitial(adm, callback)
                    } else {
                        bidMachine.loadInterstitial(buildPlacement(request), callback)
                    }
                }
                PartnerAdFormats.REWARDED, PartnerAdFormats.REWARDED_INTERSTITIAL -> {
                    val callback =
                        createAdLoadCallback<RewardedAd>(request, continuation) { ad ->
                            ad.setListener(createRewardedAdListener(request, partnerAdListener))
                            bidMachineRewardedAds[request.identifier] = ad
                        }
                    if (adm != null) {
                        bidMachine.loadRewarded(adm, callback)
                    } else {
                        bidMachine.loadRewarded(buildPlacement(request), callback)
                    }
                }
                else -> {
                    PartnerLogController.log(LOAD_FAILED)
                    continuation.resume(
                        Result.failure(ChartboostMediationAdException(ChartboostMediationError.LoadError.UnsupportedAdFormat)),
                    )
                }
            }
        }
    }

    /**
     * Attempt to show the currently loaded BidMachine ad.
     *
     * @param activity The current [Activity]
     * @param partnerAd The [PartnerAd] object containing the BidMachine ad to be shown.
     *
     * @return Result.success(PartnerAd) if the ad was successfully shown, Result.failure(Exception) otherwise.
     */
    override suspend fun show(
        activity: Activity,
        partnerAd: PartnerAd,
    ): Result<PartnerAd> {
        PartnerLogController.log(SHOW_STARTED)

        return when (partnerAd.request.format) {
            PartnerAdFormats.BANNER -> {
                // Banner ads do not have a separate "show" mechanism.
                PartnerLogController.log(SHOW_SUCCEEDED)
                Result.success(partnerAd)
            }
            PartnerAdFormats.INTERSTITIAL, PartnerAdFormats.REWARDED, PartnerAdFormats.REWARDED_INTERSTITIAL ->
                showFullscreenAd(
                    partnerAd,
                )
            else -> {
                PartnerLogController.log(SHOW_FAILED)
                Result.failure(ChartboostMediationAdException(ChartboostMediationError.ShowError.UnsupportedAdFormat))
            }
        }
    }

    /**
     * Discard unnecessary BidMachine ad objects and release resources.
     *
     * @param partnerAd The [PartnerAd] object containing the BidMachine ad to be discarded.
     *
     * @return Result.success(PartnerAd) if the ad was successfully discarded, Result.failure(Exception) otherwise.
     */
    override suspend fun invalidate(partnerAd: PartnerAd): Result<PartnerAd> {
        PartnerLogController.log(INVALIDATE_STARTED)
        bidMachineInterstitialAds.remove(partnerAd.request.identifier)
        bidMachineRewardedAds.remove(partnerAd.request.identifier)
        return destroyBidMachineAd(partnerAd)
    }

    override fun setConsents(
        context: Context,
        consents: Map<ConsentKey, ConsentValue>,
        modifiedKeys: Set<ConsentKey>,
    ) {
        val consent =
            consents[configuration.partnerId]?.takeIf { it.isNotBlank() }
                ?: consents[ConsentKeys.GDPR_CONSENT_GIVEN]?.takeIf { it.isNotBlank() }
        consent?.let {
            PartnerLogController.log(
                when (it) {
                    ConsentValues.GRANTED -> GDPR_CONSENT_GRANTED
                    ConsentValues.DENIED -> GDPR_CONSENT_DENIED
                    else -> GDPR_CONSENT_UNKNOWN
                },
            )
        }

        val tcfGdprApplies =
            context
                .getSharedPreferences("${context.packageName}_preferences", Context.MODE_PRIVATE)
                .getInt(TCF_GDPR_APPLIES_KEY, -1)

        val gpp = consents[ConsentKeys.GPP]?.takeIf { it.isNotBlank() }
        if (ConsentKeys.GPP in modifiedKeys) {
            PartnerLogController.log(CUSTOM, "GPP string: $gpp")
        }

        // BidMachine reads the TCF and US Privacy strings from the default shared preferences itself.
        updateConsentData {
            gdprConsent =
                when (consent) {
                    ConsentValues.GRANTED -> true
                    ConsentValues.DENIED -> false
                    else -> null
                }
            gdprApplies =
                when {
                    tcfGdprApplies != -1 -> tcfGdprApplies == 1
                    consents[ConsentKeys.GDPR_CONSENT_GIVEN] == ConsentValues.DOES_NOT_APPLY -> false
                    else -> null
                }
            gppString = gpp
        }
    }

    /**
     * Notify BidMachine of the COPPA subjectivity.
     *
     * @param context The current [Context].
     * @param isUserUnderage True if the user is subject to COPPA, false otherwise.
     */
    override fun setIsUserUnderage(
        context: Context,
        isUserUnderage: Boolean,
    ) {
        PartnerLogController.log(
            if (isUserUnderage) {
                USER_IS_UNDERAGE
            } else {
                USER_IS_NOT_UNDERAGE
            },
        )

        updateConsentData { coppa = isUserUnderage }
    }

    /**
     * Update the privacy signals and pass all of them to BidMachine. BidMachine keeps only the
     * latest [ConsentData], so every call carries every signal.
     *
     * @param update Updates the privacy signals.
     */
    private fun updateConsentData(update: () -> Unit) {
        synchronized(consentLock) {
            update()
            BidMachine.setConsentData(
                ConsentData
                    .Builder()
                    .setGdprApplies(gdprApplies)
                    .setGdprConsent(gdprConsent)
                    .setCoppa(coppa)
                    .setGppString(gppString)
                    .build(),
            )
        }
    }

    /**
     * Build the BidMachine placement for a non-programmatic load, with the waterfall price as the price floor.
     *
     * @param request An [PartnerAdLoadRequest] instance containing relevant data for the current ad load call.
     */
    private fun buildPlacement(request: PartnerAdLoadRequest): Placement {
        val price =
            try {
                (request.partnerSettings["price"] as? String?)?.toDouble() ?: 0.0
            } catch (e: NumberFormatException) {
                0.0
            }
        return Placement(request.partnerPlacement, mapOf(PRICE_FLOOR_KEY to price))
    }

    /**
     * Create the callback for a BidMachine ad load.
     *
     * @param request An [PartnerAdLoadRequest] instance containing relevant data for the current ad load call.
     * @param continuation A [CancellableContinuation] to notify when the [Result] has succeeded or failed.
     * @param onLoaded Sets up the loaded ad before the load is reported.
     */
    private fun <T : Ad> createAdLoadCallback(
        request: PartnerAdLoadRequest,
        continuation: CancellableContinuation<Result<PartnerAd>>,
        onLoaded: (T) -> Unit,
    ) = object : AdLoadCallback<T> {
        override fun onAdLoaded(ad: T) {
            if (!continuation.isActive) {
                // The load already timed out or was canceled, so nothing will show or invalidate this ad.
                PartnerLogController.log(CUSTOM, "Ad loaded after its load ended. Destroying it.")
                ad.destroy()
                return
            }
            onLoaded(ad)
            PartnerLogController.log(LOAD_SUCCEEDED)
            continuation.resume(
                Result.success(
                    PartnerAd(
                        ad = ad,
                        details = emptyMap(),
                        request = request,
                    ),
                ),
            )
        }

        override fun onAdLoadFailed(bmError: BMError) {
            PartnerLogController.log(LOAD_FAILED, bmError.message)
            if (continuation.isActive) {
                continuation.resume(Result.failure(ChartboostMediationAdException(getChartboostMediationError(bmError))))
            }
        }
    }

    /**
     * Create the listener for a BidMachine banner ad.
     *
     * @param request An [PartnerAdLoadRequest] instance containing relevant data for the current ad load call.
     * @param partnerAdListener A [PartnerAdListener] to notify Chartboost Mediation of ad events.
     */
    private fun createBannerViewListener(
        request: PartnerAdLoadRequest,
        partnerAdListener: PartnerAdListener,
    ) = object : BannerListener {
        override fun onAdPresented(ad: BannerView) {
            PartnerLogController.log(CUSTOM, "Banner presented.")
        }

        override fun onAdImpression(ad: BannerView) {
            PartnerLogController.log(DID_TRACK_IMPRESSION)
            partnerAdListener.onPartnerAdImpression(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
        }

        override fun onAdShowFailed(
            ad: BannerView,
            bmError: BMError,
        ) {
            PartnerLogController.log(
                SHOW_FAILED,
                "Failed to show banner ${getChartboostMediationError(bmError)}",
            )
            ad.destroy()
        }

        override fun onAdClicked(ad: BannerView) {
            PartnerLogController.log(DID_CLICK)
            partnerAdListener.onPartnerAdClicked(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
        }

        override fun onAdExpired(ad: BannerView) {
            PartnerLogController.log(DID_EXPIRE)
            partnerAdListener.onPartnerAdExpired(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
        }
    }

    /**
     * Find the most appropriate BidMachine ad size for the given screen area based on height.
     *
     * @param size The [Size] to parse for conversion.
     *
     * @return The BidMachine ad size that best matches the given [Size].
     */
    private fun getBidMachineBannerAdSize(size: Size?) =
        size?.height?.let {
            when {
                it in 50 until 90 -> BannerAdSize.Banner
                it in 90 until 250 -> BannerAdSize.Leaderboard
                it >= 250 -> BannerAdSize.MediumRectangle
                else -> BannerAdSize.Banner
            }
        } ?: BannerAdSize.Banner

    /**
     * Create the listener for a BidMachine interstitial ad.
     *
     * @param request An [PartnerAdLoadRequest] instance containing data to load the ad with.
     * @param partnerAdListener A [PartnerAdListener] to notify Chartboost Mediation of ad events.
     */
    private fun createInterstitialAdListener(
        request: PartnerAdLoadRequest,
        partnerAdListener: PartnerAdListener,
    ) = object : InterstitialListener {
        override fun onAdPresented(ad: InterstitialAd) {
            PartnerLogController.log(CUSTOM, "Interstitial presented.")
        }

        override fun onAdImpression(ad: InterstitialAd) {
            PartnerLogController.log(DID_TRACK_IMPRESSION)
            partnerAdListener.onPartnerAdImpression(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
        }

        override fun onAdShowFailed(
            ad: InterstitialAd,
            bmError: BMError,
        ) {
            PartnerLogController.log(
                SHOW_FAILED,
                "Failed to show interstitial ${getChartboostMediationError(bmError)}",
            )
            (ad as Ad).destroy()
            bidMachineInterstitialAds.remove(request.identifier)
        }

        override fun onAdClicked(ad: InterstitialAd) {
            PartnerLogController.log(DID_CLICK)
            partnerAdListener.onPartnerAdClicked(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
        }

        override fun onAdExpired(ad: InterstitialAd) {
            PartnerLogController.log(DID_EXPIRE)
            partnerAdListener.onPartnerAdExpired(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
            bidMachineInterstitialAds.remove(request.identifier)
        }

        override fun onAdClosed(ad: InterstitialAd) {
            PartnerLogController.log(DID_DISMISS)
            partnerAdListener.onPartnerAdDismissed(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
                null,
            )
            (ad as Ad).destroy()
            bidMachineInterstitialAds.remove(request.identifier)
        }
    }

    /**
     * Create the listener for a BidMachine rewarded ad.
     *
     * @param request The [PartnerAdLoadRequest] containing relevant data for the current ad load call.
     * @param partnerAdListener A [PartnerAdListener] to notify Chartboost Mediation of ad events.
     */
    private fun createRewardedAdListener(
        request: PartnerAdLoadRequest,
        partnerAdListener: PartnerAdListener,
    ) = object : RewardedListener {
        override fun onAdPresented(ad: RewardedAd) {
            PartnerLogController.log(CUSTOM, "Rewarded ad presented.")
        }

        override fun onAdImpression(ad: RewardedAd) {
            PartnerLogController.log(DID_TRACK_IMPRESSION)
            partnerAdListener.onPartnerAdImpression(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
        }

        override fun onAdShowFailed(
            ad: RewardedAd,
            bmError: BMError,
        ) {
            PartnerLogController.log(
                SHOW_FAILED,
                "Failed to show rewarded ad ${getChartboostMediationError(bmError)}",
            )
            (ad as Ad).destroy()
            bidMachineRewardedAds.remove(request.identifier)
        }

        override fun onAdClicked(ad: RewardedAd) {
            PartnerLogController.log(DID_CLICK)
            partnerAdListener.onPartnerAdClicked(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
        }

        override fun onAdExpired(ad: RewardedAd) {
            PartnerLogController.log(DID_EXPIRE)
            partnerAdListener.onPartnerAdExpired(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
            bidMachineRewardedAds.remove(request.identifier)
        }

        override fun onAdClosed(ad: RewardedAd) {
            PartnerLogController.log(DID_DISMISS)
            partnerAdListener.onPartnerAdDismissed(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
                null,
            )
            (ad as Ad).destroy()
            bidMachineRewardedAds.remove(request.identifier)
        }

        override fun onAdRewarded(ad: RewardedAd) {
            PartnerLogController.log(DID_REWARD)
            partnerAdListener.onPartnerAdRewarded(
                PartnerAd(
                    ad = ad,
                    details = emptyMap(),
                    request = request,
                ),
            )
        }
    }

    /**
     * Attempt to show a BidMachine fullscreen ad.
     *
     * @param partnerAd The [PartnerAd] object containing the BidMachine ad to be shown.
     *
     * @return Result.success(PartnerAd) if the ad was successfully shown, Result.failure(Exception) otherwise.
     */
    private fun showFullscreenAd(partnerAd: PartnerAd): Result<PartnerAd> {
        fun canShowAd(
            canShow: () -> Boolean,
            show: () -> Unit,
        ): Result<PartnerAd> {
            return if (canShow()) {
                show()
                Result.success(partnerAd)
            } else {
                PartnerLogController.log(SHOW_FAILED)
                Result.failure(ChartboostMediationAdException(ChartboostMediationError.ShowError.AdNotReady))
            }
        }

        return when (val ad = partnerAd.ad) {
            null -> {
                PartnerLogController.log(SHOW_FAILED, "Ad is null.")
                Result.failure(ChartboostMediationAdException(ChartboostMediationError.ShowError.AdNotFound))
            }

            // BidMachine's fullscreen ads inherit canShow() and destroy() through an internal class,
            // which some Kotlin compilers can't resolve, so these calls go through the public Ad interface.
            is InterstitialAd -> canShowAd((ad as Ad)::canShow, ad::show)
            is RewardedAd -> canShowAd((ad as Ad)::canShow, ad::show)

            else -> {
                PartnerLogController.log(
                    SHOW_FAILED,
                    "Ad is not an instance of InterstitialAd or RewardedAd.",
                )
                Result.failure(ChartboostMediationAdException(ChartboostMediationError.ShowError.WrongResourceType))
            }
        }
    }

    /**
     * Attempt to destroy BidMachine ad.
     *
     * @param partnerAd The [PartnerAd] instance containing the ad to be destroyed.
     *
     * @return Result.success(PartnerAd) if the ad was successfully destroyed, Result.failure(Exception) otherwise.
     */
    private fun destroyBidMachineAd(partnerAd: PartnerAd): Result<PartnerAd> {
        return when (val ad = partnerAd.ad) {
            null -> {
                PartnerLogController.log(INVALIDATE_SUCCEEDED)
                Result.success(partnerAd)
            }
            is Ad -> {
                ad.destroy()
                PartnerLogController.log(INVALIDATE_SUCCEEDED)
                Result.success(partnerAd)
            }

            else -> {
                PartnerLogController.log(INVALIDATE_FAILED, "Ad is not an instance of BannerView, InterstitialAd, or RewardedAd.")
                Result.failure(ChartboostMediationAdException(ChartboostMediationError.InvalidateError.WrongResourceType))
            }
        }
    }

    /**
     * Convert a given BidMachine error into a [ChartboostMediationError].
     *
     * @param error The BidMachine error to convert.
     *
     * @return The corresponding [ChartboostMediationError].
     */
    private fun getChartboostMediationError(error: BMError?) =
        when (error?.code) {
            BMError.NO_CONNECTION -> ChartboostMediationError.OtherError.NoConnectivity
            BMError.HTTP_BAD_REQUEST -> ChartboostMediationError.LoadError.InvalidAdRequest
            BMError.HTTP_SERVER_ERROR -> ChartboostMediationError.OtherError.AdServerError
            BMError.WAS_USED_ALREADY -> ChartboostMediationError.ShowError.ShowInProgress
            BMError.WAS_EXPIRED, BMError.WAS_DESTROYED -> ChartboostMediationError.ShowError.AdExpired
            BMError.NO_CONTENT -> ChartboostMediationError.LoadError.NoFill
            BMError.TIMEOUT -> ChartboostMediationError.LoadError.AdRequestTimeout
            BMError.INTERNAL -> ChartboostMediationError.OtherError.InternalError
            BMError.NOT_INITIALIZED -> ChartboostMediationError.LoadError.PartnerNotInitialized

            else -> ChartboostMediationError.OtherError.PartnerError
        }
}
