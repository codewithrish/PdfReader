package com.codewithrish.pdfreader

import android.app.Application
import com.codewithrish.pdfreader.core.analytics.GrowthProviders
import com.codewithrish.pdfreader.core.analytics.NonFatal
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber

@HiltAndroidApp
class MyApplication : Application() {
    override fun onCreate() {
        super.onCreate()

        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        } else {
            Timber.plant(NonFatal.releaseTree())
        }
        GrowthProviders.start(this)
        // Initialize PDFBox with the Android context
        PDFBoxResourceLoader.init(applicationContext)
    }
}
