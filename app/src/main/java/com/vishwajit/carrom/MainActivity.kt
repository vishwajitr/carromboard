package com.vishwajit.carrom

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.view.Gravity
import android.graphics.drawable.GradientDrawable
import android.view.View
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
    private val prefs by lazy { getSharedPreferences("carrom", MODE_PRIVATE) }
    private var level: Level
        get() = Level.values().getOrElse(prefs.getInt("level", Level.MEDIUM.ordinal)) { Level.MEDIUM }
        set(v) { prefs.edit().putInt("level", v.ordinal).apply() }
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
        val d = resources.displayMetrics.density
        for ((label, ai) in listOf("Vs Computer" to true, "2 Players" to false)) {
            col.addView(Button(this).apply { text = label; setTextColor(if (ai) 0xFF0B1F1E.toInt() else 0xFFF4E9D0.toInt()); background = GradientDrawable().apply { cornerRadius = 36f; if (ai) setColor(0xFF1FA3A0.toInt()) else setStroke(4, 0xFFE9CE96.toInt()) }; setOnClickListener { vsAi = ai; play() } },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (16 * d).toInt() })
            if (ai) {
                col.addView(TextView(this).apply { text = "Computer level"; textSize = 14f; gravity = Gravity.CENTER; setTextColor(0xFFCDBE9F.toInt()); setPadding(0, (14 * d).toInt(), 0, (6 * d).toInt()) })
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
                val chips = ArrayList<Button>()
                fun paint() = chips.forEachIndexed { i, b ->
                    val on = i == level.ordinal
                    b.setTextColor(if (on) 0xFF0B1F1E.toInt() else 0xFFF4E9D0.toInt())
                    b.background = GradientDrawable().apply { cornerRadius = 22 * d; if (on) setColor(0xFFE9CE96.toInt()) else setStroke((1.5f * d).toInt(), 0xFF6B5A44.toInt()) }
                }
                for (lv in Level.values()) {
                    val b = Button(this).apply { text = lv.label; isAllCaps = false; textSize = 15f; minHeight = 0; minimumHeight = 0; setOnClickListener { level = lv; paint() } }
                    chips.add(b)
                    row.addView(b, LinearLayout.LayoutParams(0, (44 * d).toInt(), 1f).apply { marginStart = (4 * d).toInt(); marginEnd = (4 * d).toInt() })
                }
                paint()
                col.addView(row, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = (20 * d).toInt() })
            }
        }
        setContentView(col)
    }

    private fun play(): Unit {
        inGame = true
        val game = CarromView(this, vsAi, level) { result ->
            AlertDialog.Builder(this).setTitle("Game over").setMessage(result).setCancelable(false)
                .setPositiveButton("Play again") { _, _ -> afterAd { play() } }
                .setNegativeButton("Menu") { _, _ -> afterAd { menu() } }.show()
        }
        banner?.destroy()
        banner = AdView(this).apply { setAdSize(AdSize.BANNER); adUnitId = BuildConfig.BANNER_ID; loadAd(AdRequest.Builder().build()) }
        val d = resources.displayMetrics.density
        fun pill(label: String, onClick: () -> Unit) = Button(this).apply {
            text = label; isAllCaps = false; textSize = 15f; minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
            setTextColor(0xFFF4E9D0.toInt()); setPadding((18 * d).toInt(), 0, (18 * d).toInt(), 0)
            background = GradientDrawable().apply { cornerRadius = 24 * d; setStroke((2 * d).toInt(), 0xFFE9CE96.toInt()) }
            setOnClickListener { onClick() }
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
            addView(pill("\u2039 Home") { menu() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (44 * d).toInt()))
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
            addView(pill("Restart") { play() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (44 * d).toInt()))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(0xFF1F1A16.toInt())
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(game, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(banner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = (8 * d).toInt() })
            @Suppress("DEPRECATION")
            setOnApplyWindowInsetsListener { v, ins -> v.setPadding(0, ins.systemWindowInsetTop, 0, ins.systemWindowInsetBottom); ins }
        }
        setContentView(root)
    }
}
