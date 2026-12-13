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
import com.google.android.gms.ads.rewarded.RewardedAd
import com.google.android.gms.ads.rewarded.RewardedAdLoadCallback

class MainActivity : Activity() {
    private var vsAi = true
    private var kind = CLASSIC
    private var chLevel = 1
    private val prefs get() = getSharedPreferences("carrom", 0)
    private var level = 1
    private var inGame = false
    private var interstitial: InterstitialAd? = null
    private var rewarded: RewardedAd? = null
    private var lastFullAd = System.currentTimeMillis()   // last full-screen ad closed; starts at launch = no interstitial in the first minute
    private var banner: AdView? = null

    override fun onCreate(b: Bundle?) { super.onCreate(b); level = prefs.getInt("level", 1); chLevel = prefs.getInt("challenge", 1); skin = prefs.getInt("skin", 0); Ui.t = THEMES[prefs.getInt("theme", 0).coerceIn(0, THEMES.size - 1)]; Sfx.on = prefs.getBoolean("sound", true); Sfx.init(this); warmUpPhysics(); MobileAds.initialize(this); loadInterstitial(); loadRewarded(); menu() }

    override fun onDestroy() { banner?.destroy(); super.onDestroy() }

    private fun loadInterstitial() = InterstitialAd.load(this, BuildConfig.INTERSTITIAL_ID, AdRequest.Builder().build(), object : InterstitialAdLoadCallback() {
        override fun onAdLoaded(ad: InterstitialAd) { interstitial = ad }
        override fun onAdFailedToLoad(e: LoadAdError) { interstitial = null }
    })

    private fun loadRewarded() {
        if (BuildConfig.REWARDED_ID.isEmpty()) return
        RewardedAd.load(this, BuildConfig.REWARDED_ID, AdRequest.Builder().build(), object : RewardedAdLoadCallback() {
            override fun onAdLoaded(ad: RewardedAd) { rewarded = ad }
            override fun onAdFailedToLoad(e: LoadAdError) { rewarded = null }
        })
    }

    /** Interstitial between screens (game end, Home, Restart), at most one full-screen ad per minute, then continue. */
    private fun afterAd(next: () -> Unit) {
        val ad = interstitial
        if (ad == null || System.currentTimeMillis() - lastFullAd < 60_000) { next(); return }
        interstitial = null
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { lastFullAd = System.currentTimeMillis(); loadInterstitial(); next() }
            override fun onAdFailedToShowFullScreenContent(e: com.google.android.gms.ads.AdError) { loadInterstitial(); next() }
        }
        ad.show(this)
    }

    /** Rewarded ad: [done] gets true only if the player watched to the end. */
    private fun showRewarded(done: (Boolean) -> Unit) {
        val ad = rewarded ?: return done(false)
        rewarded = null
        var earned = false
        ad.fullScreenContentCallback = object : FullScreenContentCallback() {
            override fun onAdDismissedFullScreenContent() { lastFullAd = System.currentTimeMillis(); loadRewarded(); done(earned) }
            override fun onAdFailedToShowFullScreenContent(e: com.google.android.gms.ads.AdError) { loadRewarded(); done(false) }
        }
        ad.show(this) { earned = true }
    }

    private var inSettings = false
    @Deprecated("ok") override fun onBackPressed() { if (inGame) afterAd { menu() } else if (inSettings) menu() else super.onBackPressed() }

    private fun button(label: String, fill: Boolean, onClick: () -> Unit) = Button(this).apply {
        text = label; setTextColor(if (fill) Ui.ON_ACC else Ui.TEXT)
        background = if (fill) accent(36f) else GradientDrawable().apply { cornerRadius = 36f; setColor(Ui.CARD); setStroke(3, Ui.LINE) }
        setOnClickListener { onClick() }
    }

    private fun accent(radius: Float) = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Ui.ACC1, Ui.ACC2)).apply { cornerRadius = radius }
    private fun screenBg() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Ui.BG_TOP, Ui.BG_BOT))

    private fun column(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER; setPadding(80, 0, 80, 0); background = screenBg() }

    private fun title(text: String, size: Float, space: Float = 0.18f) = TextView(this).apply { this.text = text; textSize = size; gravity = Gravity.CENTER; setTextColor(Ui.TEXT); letterSpacing = space }

    private fun menu() {
        inGame = false; inSettings = false
        val dn = resources.displayMetrics.density
        val gap = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (14 * dn).toInt() }
        val col = column()
        col.addView(title("CARROM", 44f).apply { setPadding(0, 0, 0, (40 * dn).toInt()) })
        col.addView(button("Vs Computer", true) { vsAi = true; kind = CLASSIC; play() }, gap)
        col.addView(button("2 Players", false) { vsAi = false; kind = CLASSIC; play() }, gap)
        col.addView(button("Time Trial \u00b7 best ${prefs.getInt("best", 0)}", false) { kind = TRIAL; play() }, gap)
        col.addView(button("Challenge \u00b7 level $chLevel/$CHALLENGE_LEVELS", false) { kind = CHALLENGE; play() }, gap)
        col.addView(button("Practice", false) { kind = PRACTICE; play() }, gap)
        col.addView(button("Settings", false) { settings() }, gap)
        setContentView(col)
    }

    private fun settings() {
        inGame = false; inSettings = true
        val dn = resources.displayMetrics.density
        val col = column()
        col.addView(title("SETTINGS", 28f, 0.15f).apply { setPadding(0, 0, 0, (32 * dn).toInt()) })
        col.addView(TextView(this).apply { text = "Computer difficulty"; textSize = 16f; gravity = Gravity.CENTER; setTextColor(Ui.MUTED); setPadding(0, 0, 0, (12 * dn).toInt()) })
        col.addView(LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            for ((i, name) in LEVELS.withIndex()) addView(Button(this@MainActivity).apply {
                text = name; isAllCaps = false; textSize = 14f; minHeight = 0; minimumHeight = 0
                setTextColor(if (i == this@MainActivity.level) Ui.ON_ACC else Ui.TEXT)
                background = if (i == this@MainActivity.level) accent(36f) else GradientDrawable().apply { cornerRadius = 36f; setStroke(3, Ui.LINE) }
                setOnClickListener { level = i; getSharedPreferences("carrom", 0).edit().putInt("level", i).apply(); settings() }
            }, LinearLayout.LayoutParams(0, (44 * dn).toInt(), 1f).apply { setMargins((4 * dn).toInt(), 0, (4 * dn).toInt(), 0) })
        }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        col.addView(TextView(this).apply {
            text = listOf("Easy: the computer misses often.", "Medium: a fair game.", "Hard: the computer aims carefully.")[level]
            textSize = 13f; gravity = Gravity.CENTER; setTextColor(Ui.MUTED); setPadding(0, (12 * dn).toInt(), 0, 0)
        })
        col.addView(TextView(this).apply { text = "Theme \u00b7 " + Ui.t.name; textSize = 16f; gravity = Gravity.CENTER; setTextColor(Ui.MUTED); setPadding(0, (24 * dn).toInt(), 0, (10 * dn).toInt()) })
        col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            for (th in THEMES) addView(View(this@MainActivity).apply {
                background = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(th.acc1, th.acc2, th.bgBot)).apply {
                    shape = GradientDrawable.OVAL; setStroke((if (th === Ui.t) 4 else 1) * dn.toInt(), if (th === Ui.t) Ui.TEXT else th.line)
                }
                contentDescription = th.name + " theme"
                setOnClickListener { Ui.t = th; prefs.edit().putInt("theme", THEMES.indexOf(th)).apply(); settings() }
            }, LinearLayout.LayoutParams((40 * dn).toInt(), (40 * dn).toInt()).apply { setMargins((6 * dn).toInt(), 0, (6 * dn).toInt(), 0) })
        })
        col.addView(TextView(this).apply { text = "Striker"; textSize = 16f; gravity = Gravity.CENTER; setTextColor(Ui.MUTED); setPadding(0, (24 * dn).toInt(), 0, (10 * dn).toInt()) })
        for (row in 0..1) col.addView(LinearLayout(this).apply {
            gravity = Gravity.CENTER
            for (i in row * 5 until row * 5 + 5) addView(View(this@MainActivity).apply {
                background = GradientDrawable().apply {
                    shape = GradientDrawable.OVAL; setColor(SKINS[i].first.toInt())
                    setStroke((if (i == skin) 4 else 2) * dn.toInt(), if (i == skin) Ui.TEXT else SKINS[i].second.toInt())
                }
                setOnClickListener { skin = i; prefs.edit().putInt("skin", i).apply(); settings() }
            }, LinearLayout.LayoutParams((44 * dn).toInt(), (44 * dn).toInt()).apply { setMargins((6 * dn).toInt(), (4 * dn).toInt(), (6 * dn).toInt(), (4 * dn).toInt()) })
        })
        col.addView(button("Sound: " + if (Sfx.on) "On" else "Off", false) { Sfx.on = !Sfx.on; prefs.edit().putBoolean("sound", Sfx.on).apply(); settings() },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (20 * dn).toInt() })
        col.addView(button("\u2039 Back", false) { menu() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = (20 * dn).toInt() })
        setContentView(android.widget.ScrollView(this).apply { isFillViewport = true; background = screenBg(); addView(col) })
    }

    private fun play(): Unit {
        inGame = true
        lateinit var game: CarromView
        game = CarromView(this, kind, vsAi, level, chLevel) { result, won, score ->
            var text = result
            if (kind == TRIAL && score > prefs.getInt("best", 0)) { prefs.edit().putInt("best", score).apply(); text += "\nNew best!" }
            else if (kind == TRIAL) text += "\nBest: ${prefs.getInt("best", 0)}"
            val next = kind == CHALLENGE && won
            if (next && chLevel < CHALLENGE_LEVELS) { chLevel++; prefs.edit().putInt("challenge", chLevel).apply() }
            fun showOver() {
                val dlg = AlertDialog.Builder(this).setTitle(if (kind == CHALLENGE) (if (won) "Level cleared" else "Level failed") else "Game over").setMessage(text).setCancelable(false)
                    .setPositiveButton(if (next) "Next level" else if (kind == CHALLENGE) "Retry" else "Play again") { _, _ -> afterAd { play() } }
                    .setNegativeButton("Menu") { _, _ -> afterAd { menu() } }
                if (game.extendable && rewarded != null)
                    dlg.setNeutralButton(if (kind == TRIAL) "\u25B6 Watch ad: +30 s" else if (game.whiteFail) "\u25B6 Watch ad: undo" else "\u25B6 Watch ad: +3 shots") { _, _ ->
                        showRewarded { earned -> if (earned) game.extend() else showOver() }
                    }
                dlg.show()
            }
            showOver()
        }
        banner?.destroy()
        banner = AdView(this).apply { setAdSize(AdSize.BANNER); adUnitId = BuildConfig.BANNER_ID; loadAd(AdRequest.Builder().build()) }
        val d = resources.displayMetrics.density
        fun pill(label: String, onClick: () -> Unit) = Button(this).apply {
            text = label; isAllCaps = false; textSize = 15f; minWidth = 0; minimumWidth = 0; minHeight = 0; minimumHeight = 0
            setTextColor(Ui.TEXT); setPadding((18 * d).toInt(), 0, (18 * d).toInt(), 0)
            background = GradientDrawable().apply { cornerRadius = 24 * d; setColor(Ui.CARD); setStroke((2 * d).toInt(), Ui.LINE) }
            setOnClickListener { onClick() }
        }
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            setPadding((16 * d).toInt(), (8 * d).toInt(), (16 * d).toInt(), (8 * d).toInt())
            addView(pill("\u2039 Home") { afterAd { menu() } }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (44 * d).toInt()))
            addView(View(this@MainActivity), LinearLayout.LayoutParams(0, 1, 1f))
            addView(pill("Restart") { afterAd { play() } }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (44 * d).toInt()))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = screenBg()
            addView(bar, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(game, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(banner, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, (50 * d).toInt()).apply {   // fixed 50dp (AdSize.BANNER): board doesn't jump when the ad loads
                gravity = Gravity.CENTER_HORIZONTAL; bottomMargin = (8 * d).toInt() })
            @Suppress("DEPRECATION")
            setOnApplyWindowInsetsListener { v, ins -> v.setPadding(0, ins.systemWindowInsetTop, 0, ins.systemWindowInsetBottom); ins }
        }
        setContentView(root)
    }
}
