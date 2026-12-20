package com.codewithrish.pdfreader.core.analytics

import android.content.Context
import android.os.Bundle
import com.appsflyer.AppsFlyerLib
import com.clevertap.android.sdk.CleverTapAPI
import com.clevertap.android.sdk.CleverTapInstanceConfig
import com.codewithrish.pdfreader.BuildConfig
import com.facebook.FacebookSdk
import com.facebook.appevents.AppEventsLogger
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.messaging.FirebaseMessaging
import com.mixpanel.android.mpmetrics.MixpanelAPI

internal object GrowthProviders {
    private val mutableSinks = mutableListOf<AnalyticsSink>()
    private var appsFlyer: AppsFlyerLib? = null
    val notificationsAvailable = true

    fun start(context: Context) {
        add("firebase") {
            val sdk = FirebaseAnalytics.getInstance(context)
            AnalyticsSink("firebase") { sdk.logEvent(it.type, it.bundle()) }
        }
        add("mixpanel") {
            val sdk = MixpanelAPI.getInstance(context, "0ebf21d279eebdf835888017822d3761", false)
            AnalyticsSink("mixpanel") { sdk.trackMap(it.type, it.params()) }
        }
        if (BuildConfig.META_APP_ID.isNotBlank() && BuildConfig.META_CLIENT_TOKEN.isNotBlank()) add("meta") {
            FacebookSdk.setApplicationId(BuildConfig.META_APP_ID)
            FacebookSdk.setClientToken(BuildConfig.META_CLIENT_TOKEN)
            FacebookSdk.sdkInitialize(context)
            val sdk = AppEventsLogger.newLogger(context)
            AnalyticsSink("meta") { sdk.logEvent(it.type, it.bundle()) }
        }
        if (BuildConfig.CLEVERTAP_ACCOUNT_ID.isNotBlank() && BuildConfig.CLEVERTAP_ACCOUNT_TOKEN.isNotBlank()) add("clevertap") {
            val config = CleverTapInstanceConfig.createInstance(
                context, BuildConfig.CLEVERTAP_ACCOUNT_ID, BuildConfig.CLEVERTAP_ACCOUNT_TOKEN,
                BuildConfig.CLEVERTAP_REGION.ifBlank { null },
            )
            config.enablePersonalization(false)
            config.setAnalyticsOnly(true)
            val sdk = checkNotNull(CleverTapAPI.instanceWithConfig(context, config))
            AnalyticsSink("clevertap") { sdk.pushEvent(it.type, it.params()) }
        }
        if (BuildConfig.APPSFLYER_DEV_KEY.isNotBlank()) add("appsflyer") {
            val sdk = AppsFlyerLib.getInstance()
            sdk.setDisableAdvertisingIdentifiers(true)
            sdk.addPushNotificationDeepLinkPath("af_push_link")
            sdk.init(BuildConfig.APPSFLYER_DEV_KEY, null, context)
            sdk.start(context)
            appsFlyer = sdk
            AnalyticsSink("appsflyer") { sdk.logEvent(context, it.type, it.params()) }
        }
        if (GrowthNotifications.canPost(context)) enablePush(context)
    }

    @Suppress("UNUSED_PARAMETER")
    fun sinks(context: Context): List<AnalyticsSink> = mutableSinks

    fun enablePush(context: Context) {
        if (!GrowthNotifications.canPost(context)) return
        try {
            GrowthNotifications.createChannel(context)
            FirebaseMessaging.getInstance().apply {
                isAutoInitEnabled = true
                token.addOnSuccessListener { registerToken(context, it) }
                    .addOnFailureListener { NonFatal.report("fcm_registration", it) }
            }
        } catch (error: Exception) {
            NonFatal.report("fcm_enable", error)
        }
    }

    fun registerToken(context: Context, token: String) {
        try {
            appsFlyer?.updateServerUninstallToken(context, token)
        } catch (error: Exception) {
            NonFatal.report("appsflyer_token_registration", error)
        }
    }

    private fun add(name: String, create: () -> AnalyticsSink) {
        try {
            mutableSinks += create()
        } catch (error: Exception) {
            NonFatal.report("analytics_${name}_init", error)
        }
    }
}

private fun AnalyticsEvent.bundle() = Bundle().apply {
    extras.forEach { (key, value) -> putString(key, value) }
}

private fun AnalyticsEvent.params(): Map<String, Any> = extras.associate { it.key to it.value }
