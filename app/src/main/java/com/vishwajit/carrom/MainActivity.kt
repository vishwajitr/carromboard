package com.vishwajit.carrom

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.gms.ads.AdListener
import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.AdSize
import com.google.android.gms.ads.AdView
import com.google.android.gms.ads.FullScreenContentCallback
import com.google.android.gms.ads.LoadAdError
import com.google.android.gms.ads.MobileAds
import com.google.android.gms.ads.interstitial.InterstitialAd
import com.google.android.gms.ads.interstitial.InterstitialAdLoadCallback

class MainActivity : Activity() {
    private var vsAi = true
    private var inGame = false
    private var interstitial: InterstitialAd? = null
    private var banner: AdView? = null

    override fun onCreate(b: Bundle?) { super.onCreate(b); MobileAds.initialize(this); loadInterstitial(); menu() }

    override fun onDestroy() { banner?.destroy(); super.onDestroy() }

    private fun loadInterstitial() = InterstitialAd.load(this, BuildConfig.INTERSTITIAL_ID, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
        override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
        override fun onAdFailedToLoad(e: LoadAdError) { interstitial = null }
    })

    /** Show the between-games interstitial if one is ready, then continue. */
    private fun afterAd(next: () -> Unit) {
        val ad = interstitial
        if (ad == null) { next(); return }
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { loadInterstitial(); next() }
            override fun onAdFailedToShowFullScreenContent(e: com.google.android.gms.ads.AdError) { loadInterstitial(); next() }
        }
        ad.show(this)
    }

    @Deprecated("ok") override fun onBackPressed() { if (inGame) menu() else super.onBackPressed() }

    private fun menu() {
        inGame = false
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(80, 0, 80, 0); setBackgroundColor(0xFF1F1A16.toInt()) }
        col.addView(TextView(this).apply { text = "CARROM"; textSize = 44f; gravity = Gravity.CENTER; setTextColor(0xFFF4E9D0.toInt()); letterSpacing = 0.18f; setPadding(0, 0, 0, 48) })
        for ((label, ai) in listOf("Vs Computer" to true, "2 Players" to false))
            col.addView(Button(this).apply { text = label; setTextColor(if (ai) 0xFF0B1F1E.toInt() else 0xFFF4E9D0.toInt()); background = android.graphics.drawable.GradientDrawable().apply { cornerRadius = 36f; if (ai) setColor(0xFF1FA3A0.toInt()) else setStroke(4, 0xFFE9CE96.toInt()) }; setOnClickListener { vsAi = ai; play() } })
        setContentView(col)
    }

    private fun play(): Unit {
        inGame = true
        val game = CarromView(this, vsAi) { result ->
            AlertDialog.Builder(this).setTitle("Game over").setMessage(result).setCancelable(false)
                .setPositiveButton("Play again") { _, _ -> afterAd { play() } }
                .setNegativeButton("Menu") { _, _ -> afterAd { menu() } }.show()
        }
        banner?.destroy()
        banner = AdView(this).apply { setAdSize(AdSize.BANNER); adUnitId = BuildConfig.BANNER_ID; loadAd(AdRequest.Builder().build()) }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1F1A16.toInt())
            addView(game, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(banner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = 24 })
        })
    }
}
