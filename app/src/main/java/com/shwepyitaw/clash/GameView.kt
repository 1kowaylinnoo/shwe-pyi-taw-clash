package com.shwepyitaw.clash

import android.content.Context
import android.graphics.*
import android.graphics.drawable.Drawable
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.SurfaceHolder
import android.view.SurfaceView
import androidx.core.content.ContextCompat
import kotlin.math.*
import kotlin.random.Random

class GameView(
    context: Context,
    private val voice: BurmeseVoice
) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private val stateLock = Any()
    private val grid = 18
    private var running = false
    private var thread: Thread? = null

    // CoC Resources & Economy
    private var gold = 820f
    private var rice = 720f
    private var gems = 180
    private var totalStars = 0
    private var trophies = 120
    private var deployedCount = 0
    private var storySeen = false
    private var campBest = IntArray(Camps.ALL.size) { 0 }
    private val claimedMissions = mutableSetOf<String>()
    private var uid = 1

    // Modes: village | scout | battle | defend
    private var mode = "intro"
    private var introProgress = 0f
    private var introTipIdx = 0
    private var introReady = false
    private var introFade = 0f
    private val introTips = listOf(
        "ရွှေတွင်းနှင့် စပါးခင်းများကို ၄၅ စက္ကန့်တိုင်း စုဆောင်းနိုင်ပါသည်",
        "ဆေးဆရာသည် ဒဏ်ရာရ စစ်သည်များကို အလိုအလျောက် ပြန်ကုပေးသည်",
        "ဦးပေါ်ဦးအကြံ ခလုတ်ကို တိုက်ပွဲအလယ်မှာ နှိပ်ပြီး အားဖြည့်ပါ",
        "တပ်သား ၇ မျိုးလုံးကို တပ်စုထဲမှာ လေ့ကျင့်စုစည်းနိုင်ပါသည်",
        "100% Offline • မြန်မာစကားပြောနှင့် နောက်ခံတီးလုံး အပြည့်အစုံ"
    )
    private var optBgm = true
    private var optVoice = true
    private var optSfx = true
    private var optShake = true
    private var optFx = true
    private var resetConfirm = false
    private var modal: String? = null // null | shop | army | missions | chapters | story | result
    private var battleSpeed = 1
    private var zoom = 1.25f
    private var panX = 0f
    private var panY = 0f

    // Story Cutscene State
    private var activeStoryLines: List<StoryLine> = emptyList()
    private var activeStoryIdx = 0
    private var storyAfterAction: String = "close" // close | scout
    private var pendingScoutCampIdx = 0
    private var isProloguePlaying = false
    private var activeStoryClipRes: Int? = null

    // Live Narrator Subtitle Banner
    private var narratorSpeaker = ""
    private var narratorText = ""
    private var narratorTimer = 0f

    // Drag vs Tap detection
    private var touchDownX = 0f
    private var touchDownY = 0f
    private var lastDragX = 0f
    private var lastDragY = 0f
    private var isDragging = false

    private val scaleDetector = ScaleGestureDetector(
        context,
        object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(detector: ScaleGestureDetector): Boolean {
                val minZ = if (mode == "village") 1.25f else 1.02f
                zoom = (zoom * detector.scaleFactor).coerceIn(minZ, 2.85f)
                recalcCamera()
                return true
            }
        }
    )

    // Pre-battle Army Queue
    private val armyCounts = mutableMapOf(
        TroopType.SWORDSMAN to 10,
        TroopType.ARCHER to 8,
        TroopType.NGATETPYA to 6,
        TroopType.SPEARMAN to 5,
        TroopType.HEALER to 2,
        TroopType.FIRECART to 3,
        TroopType.ELEPHANT to 2
    )
    private val troopLevels = mutableMapOf<TroopType, Int>().apply {
        TroopType.values().forEach { put(it, 1) }
    }
    private val battleTroops = mutableMapOf<TroopType, Int>()

    private var placingType: BuildingType? = null
    private var movingBuildingId: Int? = null
    private var selectedBuildingId: Int? = null
    private var selectedTroop: TroopType = TroopType.SWORDSMAN

    private var currentCampIdx = 0
    private var battleTimer = 150f
    private var battlePct = 0
    private var battleStars = 0
    private var hallDestroyed = false
    private var rallyUsed = false
    private var lastResultTitle = ""
    private var lastResultGold = 0
    private var lastResultRice = 0
    private var lastResultTrophies = 0
    private var lastResultStory: StoryLine? = null

    private val villageBuildings = mutableListOf<Building>()
    private val battleBuildings = mutableListOf<Building>()
    private val units = mutableListOf<TroopUnit>()
    private val projectiles = mutableListOf<Projectile>()
    private val particles = mutableListOf<Particle>()
    private val shockwaves = mutableListOf<Shockwave>()
    private val slashes = mutableListOf<SlashEffect>()
    private val floatTexts = mutableListOf<FloatText>()

    private var shakeTime = 0f
    private var shakeMag = 0f
    private var toastText: String? = null
    private var toastTimer = 0f

    // CoC lush jungle perimeter trees & bushes
    private data class TreeProp(val gx: Float, val gy: Float, val scale: Float, val phase: Float, val shade: Int)
    private val forestRing: List<TreeProp> = buildList {
        val rng = Random(42)
        for (i in 0 until 44) {
            val side = i % 4
            val pos = -1.2f + (i / 4f) * 1.95f
            val jitter = (rng.nextFloat() - 0.5f) * 0.45f
            val (gx, gy) = when (side) {
                0 -> pos to (-1.35f + jitter)
                1 -> (grid + 1.15f + jitter) to pos
                2 -> pos to (grid + 1.25f + jitter)
                else -> (-1.35f + jitter) to pos
            }
            add(TreeProp(gx, gy, 0.9f + rng.nextFloat() * 0.45f, rng.nextFloat() * 6.28f, rng.nextInt(3)))
        }
    }

    private val lotuses = listOf(
        Lotus(-3.1f, 3.0f, 0.2f, true), Lotus(-3.0f, 8.2f, 1.3f, false),
        Lotus(-3.2f, 13.5f, 2.5f, true), Lotus(3.4f, -3.1f, 0.9f, true),
        Lotus(9.0f, -3.2f, 2.1f, false), Lotus(14.5f, -3.0f, 3.4f, true),
        Lotus(21.0f, 4.4f, 1.7f, true), Lotus(21.1f, 10.6f, 2.8f, false),
        Lotus(20.9f, 15.2f, 4.0f, true), Lotus(4.8f, 21.0f, 1.1f, true),
        Lotus(10.5f, 21.1f, 2.6f, true), Lotus(15.6f, 20.9f, 3.8f, false)
    )

    // Floating decorative clouds for atmospheric depth
    private var cloudOffset = 0f
    private var goldPop = 0f
    private var ricePop = 0f
    private var gemPop = 0f
    private data class FloatPopup(var gx: Float, var gy: Float, val text: String, val color: Int, var life: Float, val maxLife: Float)
    private val floatPopups = mutableListOf<FloatPopup>()
    private data class Villager(
        var gx: Float, var gy: Float,
        var tx: Float, var ty: Float,
        val speed: Float, val phase: Float,
        val robeColor: Int, var wait: Float = 0f
    )
    private val villagers = mutableListOf(
        Villager(6.5f, 8.5f, 11.5f, 8.5f, 0.72f, 0.0f, Color.rgb(198, 62, 48)),
        Villager(8.5f, 5.5f, 8.5f, 12.2f, 0.64f, 1.3f, Color.rgb(42, 128, 86)),
        Villager(10.8f, 8.2f, 6.2f, 8.6f, 0.68f, 2.5f, Color.rgb(218, 162, 34)),
        Villager(8.2f, 11.2f, 8.8f, 6.0f, 0.60f, 3.7f, Color.rgb(66, 98, 164)),
        Villager(5.2f, 9.2f, 10.2f, 9.4f, 0.58f, 4.9f, Color.rgb(156, 68, 126)),
        Villager(12.2f, 8.8f, 7.6f, 11.8f, 0.66f, 5.4f, Color.rgb(228, 118, 38)),
        Villager(7.4f, 7.8f, 9.8f, 9.2f, 0.62f, 6.1f, Color.rgb(218, 92, 24)),
        Villager(9.6f, 12.6f, 7.2f, 8.4f, 0.70f, 7.0f, Color.rgb(42, 162, 152))
    )
    private data class Butterfly(var gx: Float, var gy: Float, val phase: Float, val speed: Float, val rad: Float)
    private val butterflies = listOf(
        Butterfly(3.8f, 5.2f, 0.0f, 0.85f, 1.4f),
        Butterfly(13.6f, 4.8f, 1.4f, 0.92f, 1.2f),
        Butterfly(4.2f, 12.8f, 2.8f, 0.78f, 1.5f),
        Butterfly(13.8f, 13.4f, 4.1f, 0.88f, 1.3f),
        Butterfly(9.4f, 3.6f, 5.0f, 0.96f, 1.1f),
        Butterfly(6.4f, 14.2f, 5.9f, 0.82f, 1.2f)
    )
    private data class SkyBird(var x: Float, val yFrac: Float, val speed: Float, val phase: Float, val scale: Float)
    private val skyBirds = listOf(
        SkyBird(120f, 0.16f, 64f, 0.0f, 1.0f),
        SkyBird(420f, 0.22f, 52f, 1.8f, 0.82f),
        SkyBird(880f, 0.12f, 72f, 3.2f, 0.92f),
        SkyBird(1340f, 0.28f, 58f, 4.7f, 0.76f)
    )
    private data class DecoProp(val gx: Int, val gy: Int, val kind: Int, val phase: Float)
    private val meadowDeco: List<DecoProp> = buildList {
        val rng = Random(108)
        for (i in 0 until 42) {
            val gx = rng.nextInt(1, grid - 1)
            val gy = rng.nextInt(1, grid - 1)
            if (gx != 8 && gy != 8) {
                add(DecoProp(gx, gy, rng.nextInt(4), rng.nextFloat() * 6.28f))
            }
        }
    }

    private var viewW = 1920f
    private var viewH = 1080f
    private var tileW = 72f
    private var tileH = 36f
    private var originX = 960f
    private var originY = 180f
    private var animTime = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val waloneTypeface: Typeface by lazy {
        try {
            Typeface.createFromAsset(context.assets, "fonts/z06_walone_bold.ttf")
        } catch (_: Exception) {
            Typeface.DEFAULT_BOLD
        }
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val leftTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.LEFT
        typeface = Typeface.DEFAULT_BOLD
    }
    private val sprPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val hitFilter = PorterDuffColorFilter(Color.argb(145, 255, 245, 200), PorterDuff.Mode.SRC_ATOP)
    private val dstRect = RectF()
    private val tmpRect = Rect()

    // Vector SVG Drawable Icons (NO emojis!)
    private fun loadIcon(resId: Int): Drawable? = ContextCompat.getDrawable(context, resId)?.mutate()
    private val icGold by lazy { loadIcon(R.drawable.ic_ui_gold) }
    private val icRice by lazy { loadIcon(R.drawable.ic_ui_rice) }
    private val icGem by lazy { loadIcon(R.drawable.ic_ui_gem) }
    private val icTrophy by lazy { loadIcon(R.drawable.ic_ui_trophy) }
    private val icBuilder by lazy { loadIcon(R.drawable.ic_ui_builder) }
    private val icAttack by lazy { loadIcon(R.drawable.ic_ui_attack) }
    private val icArmy by lazy { loadIcon(R.drawable.ic_ui_army) }
    private val icCollect by lazy { loadIcon(R.drawable.ic_ui_collect) }
    private val icShield by lazy { loadIcon(R.drawable.ic_ui_shield) }
    private val icShop by lazy { loadIcon(R.drawable.ic_ui_shop) }
    private val icSoundOn by lazy { loadIcon(R.drawable.ic_ui_sound_on) }
    private val icSoundOff by lazy { loadIcon(R.drawable.ic_ui_sound_off) }
    private val icScroll by lazy { loadIcon(R.drawable.ic_ui_scroll) }
    private val icBook by lazy { loadIcon(R.drawable.ic_ui_book) }
    private val icStarOn by lazy { loadIcon(R.drawable.ic_ui_star_on) }
    private val icStarOff by lazy { loadIcon(R.drawable.ic_ui_star_off) }
    private val icHorn by lazy { loadIcon(R.drawable.ic_ui_horn) }
    private val icClock by lazy { loadIcon(R.drawable.ic_ui_clock) }
    private val icSettings by lazy { loadIcon(R.drawable.ic_ui_settings) }
    private val icLogoFg by lazy { loadIcon(R.drawable.ic_launcher_foreground) }
    private val icUpgrade by lazy { loadIcon(R.drawable.ic_ui_upgrade) }
    private val icEvoSilver by lazy { loadIcon(R.drawable.ic_evo_silver) }
    private val icEvoGold by lazy { loadIcon(R.drawable.ic_evo_gold) }
    private val icEvoEmerald by lazy { loadIcon(R.drawable.ic_evo_emerald) }
    private val icEvoImperial by lazy { loadIcon(R.drawable.ic_evo_imperial) }
    private val icEvoBanner by lazy { loadIcon(R.drawable.ic_evo_banner) }
    private val icEvoCrownLv5 by lazy { loadIcon(R.drawable.ic_evo_crown_lv5) }
    private val icEvoHalo by lazy { loadIcon(R.drawable.ic_evo_halo) }
    private val icEvoWings by lazy { loadIcon(R.drawable.ic_evo_wings) }
    private val icEvoShieldTier by lazy { loadIcon(R.drawable.ic_evo_shield_tier) }
    private val icEvoFlameOrb by lazy { loadIcon(R.drawable.ic_evo_flame_orb) }
    private val icEvoHelmetCrest by lazy { loadIcon(R.drawable.ic_evo_helmet_crest) }
    private val icCompass by lazy { loadIcon(R.drawable.ic_map_compass) }
    private val icBoat by lazy { loadIcon(R.drawable.ic_map_boat) }
    private val icMapWaterfall by lazy { loadIcon(R.drawable.ic_map_waterfall) }
    private val icMapLantern by lazy { loadIcon(R.drawable.ic_map_lantern) }
    private val icMapButterfly by lazy { loadIcon(R.drawable.ic_map_butterfly) }
    private val icMapTrader by lazy { loadIcon(R.drawable.ic_map_trader) }
    private val icMapStatue by lazy { loadIcon(R.drawable.ic_map_statue) }
    private val icMapShrine by lazy { loadIcon(R.drawable.ic_map_shrine) }
    private val icMapRockCluster by lazy { loadIcon(R.drawable.ic_map_rock_cluster) }
    private val icMapCenter by lazy { loadIcon(R.drawable.ic_map_center) }
    private val icMapBridge by lazy { loadIcon(R.drawable.ic_map_bridge) }
    private val icMapWell by lazy { loadIcon(R.drawable.ic_map_well) }
    private val icMapCampfire by lazy { loadIcon(R.drawable.ic_map_campfire) }
    private val icMapFlagpole by lazy { loadIcon(R.drawable.ic_map_flagpole) }
    private val icMapFountain by lazy { loadIcon(R.drawable.ic_map_fountain) }

    private fun totalArmyPower(): Int {
        var total = 0
        for (t in TroopType.values()) {
            val cnt = armyCounts[t] ?: 0
            val lv = troopLevels[t] ?: 1
            total += (cnt * (t.dmg + t.hp * 0.15f) * (1f + (lv - 1) * 0.22f)).toInt()
        }
        return total
    }

    // Pure color-tint armor/architecture evolution filters (Level 1 -> Level 5)
    private val lvTintFilters = arrayOf(
        null, // Lv 1: Natural Wood/Bamboo
        PorterDuffColorFilter(Color.argb(46, 170, 200, 232), PorterDuff.Mode.SRC_ATOP), // Lv 2: Steel/Silver
        PorterDuffColorFilter(Color.argb(54, 255, 198, 42), PorterDuff.Mode.SRC_ATOP),  // Lv 3: Gilded Gold
        PorterDuffColorFilter(Color.argb(52, 42, 212, 138), PorterDuff.Mode.SRC_ATOP),  // Lv 4: Royal Emerald
        PorterDuffColorFilter(Color.argb(60, 240, 68, 48), PorterDuff.Mode.SRC_ATOP)    // Lv 5: Imperial Crimson-Gold
    )
    private fun tintForLevel(lv: Int): PorterDuffColorFilter? = lvTintFilters[(lv - 1).coerceIn(0, 4)]

    private fun tierName(lv: Int): String = when {
        lv >= 5 -> "ဧကရာဇ်"
        lv == 4 -> "မြနန်း"
        lv == 3 -> "ရွှေစင်"
        lv == 2 -> "သံမဏိ"
        else -> "သစ်သား"
    }

    private fun evoIconForLevel(lv: Int): Drawable? = when {
        lv >= 5 -> icEvoImperial
        lv == 4 -> icEvoEmerald
        lv == 3 -> icEvoGold
        lv == 2 -> icEvoSilver
        else -> null
    }

    private fun tierColor(lv: Int): Int = when {
        lv >= 5 -> Color.rgb(255, 86, 72)
        lv == 4 -> Color.rgb(66, 232, 168)
        lv == 3 -> Color.rgb(255, 214, 66)
        lv == 2 -> Color.rgb(212, 224, 240)
        else -> Color.rgb(180, 140, 96)
    }

    private fun troopUpgradeCost(t: TroopType, lv: Int): Int = 180 + t.cost * 3 * lv

    private fun decodeHD(resId: Int): Bitmap {
        val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.ARGB_8888; inScaled = false }
        return BitmapFactory.decodeResource(resources, resId, opts)
    }

    private val sprTree by lazy { decodeHD(R.drawable.spr_tree) }
    private val sprRock by lazy { decodeHD(R.drawable.spr_rock) }
    private val charUpawu by lazy { decodeHD(R.drawable.char_upawu) }
    private val charNarrator by lazy { decodeHD(R.drawable.char_narrator) }

    private fun portraitForSpeaker(speaker: String): Bitmap = when {
        speaker.contains("ဦးပေါ်ဦး") -> charUpawu
        speaker.contains("ငတက်ပြား") -> troopSprites[TroopType.NGATETPYA] ?: charUpawu
        else -> charNarrator
    }

    private fun chapterClip(idx: Int): Int = when (idx) {
        0 -> R.raw.vo_ch1
        1 -> R.raw.vo_ch2
        2 -> R.raw.vo_ch3
        3 -> R.raw.vo_ch4
        4 -> R.raw.vo_ch5
        else -> R.raw.vo_ch6
    }

    private val buildingSprites: Map<BuildingType, Bitmap> by lazy {
        mapOf(
            BuildingType.HALL to decodeHD(R.drawable.spr_hall),
            BuildingType.GOLDMINE to decodeHD(R.drawable.spr_goldmine),
            BuildingType.RICEFIELD to decodeHD(R.drawable.spr_ricefield),
            BuildingType.CANNON to decodeHD(R.drawable.spr_cannon),
            BuildingType.TOWER to decodeHD(R.drawable.spr_tower),
            BuildingType.PAGODA to decodeHD(R.drawable.spr_pagoda),
            BuildingType.WALL to decodeHD(R.drawable.spr_wall)
        )
    }

    private val troopSprites: Map<TroopType, Bitmap> by lazy {
        mapOf(
            TroopType.SWORDSMAN to decodeHD(R.drawable.spr_swordsman),
            TroopType.ARCHER to decodeHD(R.drawable.spr_archer),
            TroopType.NGATETPYA to decodeHD(R.drawable.spr_ngatetpya),
            TroopType.SPEARMAN to decodeHD(R.drawable.spr_spearman),
            TroopType.HEALER to decodeHD(R.drawable.spr_healer),
            TroopType.FIRECART to decodeHD(R.drawable.spr_firecart),
            TroopType.ELEPHANT to decodeHD(R.drawable.spr_elephant)
        )
    }

    init {
        holder.addCallback(this)
        isFocusable = true
        textPaint.typeface = waloneTypeface
        leftTextPaint.typeface = waloneTypeface
        val saved = SaveManager.load(context)
        if (saved != null) {
            gold = saved.gold
            rice = saved.rice
            totalStars = saved.totalStars
            trophies = saved.trophies
            deployedCount = saved.deployedCount
            storySeen = saved.storySeen
            campBest = saved.campBest
            claimedMissions.addAll(saved.claimedMissions)
            saved.armyCounts.forEach { (k, v) -> armyCounts[k] = v }
            saved.troopLevels.forEach { (k, v) -> troopLevels[k] = v }
            villageBuildings.addAll(saved.buildings)
            uid = (villageBuildings.maxOfOrNull { it.id } ?: 0) + 10
        } else {
            initDefaultVillage()
        }
        val sp = context.getSharedPreferences("shwe_settings", Context.MODE_PRIVATE)
        optBgm = sp.getBoolean("bgm", true)
        optVoice = sp.getBoolean("voice", true)
        optSfx = sp.getBoolean("sfx", true)
        optShake = sp.getBoolean("shake", true)
        optFx = sp.getBoolean("fx", true)
        voice.setBgmEnabled(optBgm)
        voice.setVoiceEnabled(optVoice)
        SoundSynth.muted = !optSfx
    }

    private fun maxGoldStorage(): Float = 2000f + hallLevel() * 1400f
    private fun maxRiceStorage(): Float = 1800f + hallLevel() * 1200f

    private fun saveProgress() {
        SaveManager.save(
            context, gold, rice, totalStars, trophies, deployedCount,
            storySeen, campBest, claimedMissions, armyCounts, troopLevels, villageBuildings
        )
    }

    private fun saveSettings() {
        context.getSharedPreferences("shwe_settings", Context.MODE_PRIVATE).edit()
            .putBoolean("bgm", optBgm)
            .putBoolean("voice", optVoice)
            .putBoolean("sfx", optSfx)
            .putBoolean("shake", optShake)
            .putBoolean("fx", optFx)
            .apply()
    }

    private fun makeBuilding(type: BuildingType, gx: Int, gy: Int, level: Int = 1): Building {
        val maxHp = type.baseHp + (level - 1) * type.hpPerLv
        return Building(
            uid++, type, gx, gy, level, maxHp, maxHp,
            stored = 0f, prodTimer = if (type.category == "resource") 25f else 0f
        )
    }

    private fun initDefaultVillage() {
        villageBuildings.clear()
        villageBuildings.add(makeBuilding(BuildingType.HALL, 8, 8, 1))
        villageBuildings.add(makeBuilding(BuildingType.CANNON, 6, 9, 1))
        villageBuildings.add(makeBuilding(BuildingType.CANNON, 10, 9, 1))
        villageBuildings.add(makeBuilding(BuildingType.TOWER, 6, 7, 1))
        villageBuildings.add(makeBuilding(BuildingType.TOWER, 10, 7, 1))
        villageBuildings.add(makeBuilding(BuildingType.PAGODA, 8, 6, 1))
        villageBuildings.add(makeBuilding(BuildingType.GOLDMINE, 4, 8, 1))
        villageBuildings.add(makeBuilding(BuildingType.GOLDMINE, 12, 8, 1))
        villageBuildings.add(makeBuilding(BuildingType.RICEFIELD, 8, 3, 1))
        villageBuildings.add(makeBuilding(BuildingType.RICEFIELD, 8, 12, 1))
        val walls = listOf(
            6 to 5, 7 to 5, 9 to 5, 10 to 5,
            6 to 11, 7 to 11, 9 to 11, 10 to 11,
            5 to 6, 5 to 7, 5 to 9, 5 to 10,
            11 to 6, 11 to 7, 11 to 9, 11 to 10
        )
        walls.forEach { (wx, wy) ->
            if (villageBuildings.none { it.gx == wx && it.gy == wy }) {
                villageBuildings.add(makeBuilding(BuildingType.WALL, wx, wy, 1))
            }
        }
    }

    private fun drawIcon(c: Canvas, icon: Drawable?, cx: Float, cy: Float, size: Float) {
        if (icon == null) return
        val half = (size / 2f).toInt()
        tmpRect.set((cx - half).toInt(), (cy - half).toInt(), (cx + half).toInt(), (cy + half).toInt())
        icon.bounds = tmpRect
        icon.draw(c)
    }

    private fun drawIconAnimated(
        c: Canvas, icon: Drawable?, cx: Float, cy: Float, size: Float,
        scale: Float = 1f, rotDeg: Float = 0f
    ) {
        if (icon == null) return
        c.save()
        c.translate(cx, cy)
        if (rotDeg != 0f) c.rotate(rotDeg)
        if (scale != 1f) c.scale(scale, scale)
        val half = (size / 2f).toInt()
        tmpRect.set(-half, -half, half, half)
        icon.bounds = tmpRect
        icon.draw(c)
        c.restore()
    }

    private fun drawWallConnectors(c: Canvas) {
        val walls = activeBuildings().filter { it.type == BuildingType.WALL && it.hp > 0f }
        if (walls.isEmpty()) return
        val posSet = walls.map { it.gx to it.gy }.toSet()
        strokePaint.strokeCap = Paint.Cap.ROUND
        for (w in walls) {
            val (x1, y1) = gridToScreen(w.gx + 0.5f, w.gy + 0.5f)
            val adjList = listOf((w.gx + 1) to w.gy, w.gx to (w.gy + 1))
            for ((nx, ny) in adjList) {
                if ((nx to ny) in posSet) {
                    val (x2, y2) = gridToScreen(nx + 0.5f, ny + 0.5f)
                    val thick = max(10f, tileW * 0.22f)
                    // Shadow base
                    strokePaint.color = Color.argb(110, 12, 8, 4)
                    strokePaint.strokeWidth = thick + 5f
                    c.drawLine(x1, y1 + 5f, x2, y2 + 5f, strokePaint)
                    // CoC Level 1 -> 5 wall transformation (Bamboo -> Stone -> Gold -> Emerald -> Imperial Lava-Gold)
                    val wallBodyCol = when {
                        w.level >= 5 -> Color.rgb(148, 28, 24)
                        w.level == 4 -> Color.rgb(22, 118, 86)
                        w.level == 3 -> Color.rgb(186, 134, 48)
                        w.level == 2 -> Color.rgb(112, 122, 136)
                        else -> Color.rgb(142, 92, 42)
                    }
                    val wallTrimCol = when {
                        w.level >= 5 -> Color.rgb(255, 208, 66)
                        w.level == 4 -> Color.rgb(98, 248, 178)
                        w.level == 3 -> Color.rgb(248, 214, 108)
                        w.level == 2 -> Color.rgb(208, 220, 232)
                        else -> Color.rgb(206, 152, 82)
                    }
                    strokePaint.color = wallBodyCol
                    strokePaint.strokeWidth = thick + (w.level - 1) * 1.4f
                    c.drawLine(x1, y1 - 2f, x2, y2 - 2f, strokePaint)
                    strokePaint.color = wallTrimCol
                    strokePaint.strokeWidth = max(3f, thick * (0.28f + w.level * 0.04f))
                    c.drawLine(x1, y1 - thick * 0.22f, x2, y2 - thick * 0.22f, strokePaint)
                    if (w.level >= 5) {
                        strokePaint.color = Color.argb((160 + sin(animTime * 6f + w.id) * 70).toInt().coerceIn(80, 255), 255, 110, 32)
                        strokePaint.strokeWidth = max(2.5f, thick * 0.20f)
                        c.drawLine(x1, y1 + 2f, x2, y2 + 2f, strokePaint)
                    }
                }
            }
        }
    }

    private fun drawVillager(c: Canvas, v: Villager) {
        val (px, py) = gridToScreen(v.gx, v.gy)
        val step = if (v.wait > 0f) 0f else abs(sin(animTime * 8.5f + v.phase)) * 4.5f
        val sway = if (v.wait > 0f) 0f else sin(animTime * 4.2f + v.phase) * 1.4f
        val s = max(1f, tileW / 72f)
        // Shadow
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(85, 0, 0, 0)
        c.drawOval(px - 7f * s, py - 2f * s, px + 7f * s, py + 5f * s, paint)
        // Longyi robe body
        paint.color = v.robeColor
        c.drawRoundRect(px - 5.5f * s + sway, py - 15f * s - step, px + 5.5f * s + sway, py - 1f * s - step, 4f * s, 4f * s, paint)
        // Head
        paint.color = Color.rgb(232, 186, 146)
        c.drawCircle(px + sway, py - 19f * s - step, 4.4f * s, paint)
        // Traditional conical bamboo hat (khamauk)
        paint.color = Color.rgb(234, 198, 106)
        val hat = Path().apply {
            moveTo(px + sway, py - 27f * s - step)
            lineTo(px - 8.5f * s + sway, py - 20f * s - step)
            lineTo(px + 8.5f * s + sway, py - 20f * s - step)
            close()
        }
        c.drawPath(hat, paint)
        strokePaint.color = Color.rgb(122, 82, 24)
        strokePaint.strokeWidth = 1.4f
        c.drawPath(hat, strokePaint)
    }

    private fun drawStars(c: Canvas, count: Int, total: Int, cx: Float, cy: Float, size: Float, gap: Float) {
        val totalW = total * size + (total - 1) * gap
        val startX = cx - totalW / 2f + size / 2f
        for (i in 0 until total) {
            drawIcon(c, if (i < count) icStarOn else icStarOff, startX + i * (size + gap), cy, size)
        }
    }

    private fun enterVillageFromIntro() {
        if (mode != "intro") return
        introReady = true
        introFade = 1f
        mode = "village"
        voice.playBgm(R.raw.bgm_village)
        SoundSynth.gong()
        if (!storySeen) {
            openStoryCutscene(StoryData.PROLOGUE, afterAction = "close", isPrologue = true)
        } else {
            narrate("ဦးပေါ်ဦး", "ရွှေပြည်တော်မှ ကြိုဆိုပါတယ် အရှင်! ရွှေနန်းတော်ကို တည်ဆောက်ပြီး တပ်တော်ကို ပြင်ဆင်တော်မူပါ။", 5.2f, null)
        }
    }

    private fun narrate(speaker: String, text: String, duration: Float = 5.0f, clipResId: Int? = null) {
        narratorSpeaker = speaker
        narratorText = text
        narratorTimer = duration
        if (clipResId != null) {
            voice.playClip(clipResId)
        } else {
            voice.speakNarrator(text, true)
        }
    }

    private fun openStoryCutscene(lines: List<StoryLine>, afterAction: String = "close", campIdx: Int = 0, isPrologue: Boolean = false) {
        activeStoryLines = lines
        activeStoryIdx = 0
        storyAfterAction = afterAction
        pendingScoutCampIdx = campIdx
        isProloguePlaying = isPrologue
        activeStoryClipRes = if (isPrologue) R.raw.vo_prologue else chapterClip(campIdx)
        modal = "story"
        activeStoryClipRes?.let { voice.playClip(it) }
    }

    private fun showToast(msg: String) {
        toastText = msg
        toastTimer = 2.4f
    }

    private fun hallLevel(): Int = villageBuildings.find { it.type == BuildingType.HALL }?.level ?: 1

    private fun missionProgress(m: MissionDef): Int = when (m.id) {
        "m_hall2" -> hallLevel()
        "m_mines" -> villageBuildings.count { it.type == BuildingType.GOLDMINE }
        "m_star3", "m_star12" -> totalStars
        "m_deploy" -> deployedCount
        else -> 0
    }

    private fun enterScout(idx: Int, showIntroFirst: Boolean = false) {
        val normIdx = ((idx % Camps.ALL.size) + Camps.ALL.size) % Camps.ALL.size
        if (showIntroFirst) {
            val ch = StoryData.forCamp(normIdx)
            openStoryCutscene(ch.introLines, afterAction = "scout", campIdx = normIdx, isPrologue = false)
            return
        }
        currentCampIdx = normIdx
        val camp = Camps.ALL[currentCampIdx]
        val ch = StoryData.forCamp(currentCampIdx)
        mode = "scout"
        modal = null
        battleSpeed = 1
        battleTimer = 150f
        battlePct = 0
        battleStars = 0
        hallDestroyed = false
        rallyUsed = false
        selectedBuildingId = null
        placingType = null
        movingBuildingId = null
        panX = 0f; panY = 0f; zoom = 1.02f; recalcCamera()
        units.clear(); projectiles.clear(); shockwaves.clear(); slashes.clear()
        battleBuildings.clear()
        camp.layout.forEach {
            battleBuildings.add(makeBuilding(it.first, it.second.first.coerceIn(1, grid - 2), it.second.second.coerceIn(1, grid - 2), it.third))
        }
        battleTroops.clear()
        TroopType.values().forEach { t -> battleTroops[t] = armyCounts[t] ?: 0 }
        SoundSynth.gong()
        narrate(ch.introLines.last().speaker, ch.introLines.last().text, 5.5f, null)
    }

    private fun startDefenseTest() {
        mode = "defend"
        modal = null
        battleSpeed = 1
        battleTimer = 50f
        battlePct = 0
        battleStars = 0
        hallDestroyed = false
        rallyUsed = true
        selectedBuildingId = null
        panX = 0f; panY = 0f; zoom = 1.08f; recalcCamera()
        units.clear(); projectiles.clear(); shockwaves.clear(); slashes.clear()
        battleBuildings.clear()
        villageBuildings.forEach { battleBuildings.add(makeBuilding(it.type, it.gx, it.gy, it.level)) }
        val wave = listOf(
            TroopType.SWORDSMAN, TroopType.SWORDSMAN, TroopType.ARCHER, TroopType.NGATETPYA,
            TroopType.ELEPHANT, TroopType.FIRECART, TroopType.ARCHER, TroopType.SWORDSMAN, TroopType.NGATETPYA
        )
        wave.forEachIndexed { i, t ->
            val side = i % 4
            val (gx, gy) = when (side) {
                0 -> (2.0f + (i * 2.1f) % 14f) to 0.5f
                1 -> 17.5f to (2.0f + (i * 2.0f) % 14f)
                2 -> (2.0f + (i * 2.2f) % 14f) to 17.5f
                else -> 0.5f to (2.0f + (i * 1.9f) % 14f)
            }
            units.add(TroopUnit(uid++, t, gx, gy, t.hp * 0.85f, t.hp * 0.85f, timer = 0.4f))
        }
        voice.playBgm(R.raw.bgm_battle)
        SoundSynth.gong()
        narrate("ဦးပေါ်ဦး", "ရန်သူတပ်လှိုင်း ဝင်ရောက်လာပါပြီ အရှင်! ရွှေနန်းတော်ကို ကာကွယ်ကြ။", 5.2f, R.raw.vo_defend_alert)
    }

    private fun activeBuildings(): MutableList<Building> =
        if (mode == "scout" || mode == "battle" || mode == "defend") battleBuildings else villageBuildings

    override fun surfaceCreated(holder: SurfaceHolder) {
        running = true
        voice.playBgm(if (mode == "battle" || mode == "defend") R.raw.bgm_battle else R.raw.bgm_village)
        thread = Thread(this)
        thread?.start()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        viewW = width.toFloat()
        viewH = height.toFloat()
        recalcCamera()
    }

    private fun recalcCamera() {
        val usableW = viewW * 0.92f
        val usableH = (viewH - 120f) * 0.94f
        val baseTW = min(usableW / grid, (usableH / grid) * 2f).coerceAtLeast(36f)
        val minZ = if (mode == "village") 1.25f else 1.02f
        if (zoom < minZ) zoom = minZ
        if (zoom > 2.85f) zoom = 2.85f
        tileW = baseTW * zoom
        tileH = tileW / 2f
        val maxPanX = max(viewW * 0.14f, (zoom - minZ) * viewW * 0.62f + viewW * 0.18f)
        val maxPanY = max(viewH * 0.14f, (zoom - minZ) * viewH * 0.58f + viewH * 0.18f)
        panX = panX.coerceIn(-maxPanX, maxPanX)
        panY = panY.coerceIn(-maxPanY, maxPanY)
        originX = viewW / 2f + panX
        originY = (viewH - grid * tileH) / 2f + panY
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        running = false
        voice.stopBgm()
        try { thread?.join(500) } catch (_: InterruptedException) {}
    }

    override fun run() {
        var lastNs = System.nanoTime()
        while (running) {
            val nowNs = System.nanoTime()
            val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNs = nowNs
            try {
                synchronized(stateLock) { update(dt) }
                val c = holder.lockCanvas()
                if (c != null) {
                    try {
                        synchronized(stateLock) { drawGame(c) }
                    } finally {
                        holder.unlockCanvasAndPost(c)
                    }
                }
            } catch (_: Exception) {
            }
        }
    }

    private fun gridToScreen(gx: Float, gy: Float): Pair<Float, Float> =
        Pair(originX + (gx - gy) * (tileW / 2f), originY + (gx + gy) * (tileH / 2f))

    private fun screenToGrid(sx: Float, sy: Float): Pair<Float, Float> {
        val dx = sx - originX
        val dy = sy - originY
        val gx = (dx / (tileW / 2f) + dy / (tileH / 2f)) / 2f
        val gy = (dy / (tileH / 2f) - dx / (tileW / 2f)) / 2f
        return Pair(gx, gy)
    }

    private fun burst(gx: Float, gy: Float, color: Int, count: Int = 8, isSmoke: Boolean = false) {
        if (!optFx) return
        repeat(count) {
            val a = Random.nextFloat() * 6.283f
            val sp = (0.4f + Random.nextFloat()) * (if (isSmoke) 0.9f else 1.5f)
            particles.add(
                Particle(
                    gx, gy, 10f, cos(a) * sp, sin(a) * sp,
                    if (isSmoke) 1.0f else 1.4f + Random.nextFloat() * 1.8f,
                    if (isSmoke) 10f + Random.nextFloat() * 8f else 4f + Random.nextFloat() * 4f,
                    color, isSmoke, if (isSmoke) 0.85f else 0.55f, if (isSmoke) 0.85f else 0.55f
                )
            )
        }
    }

    private fun update(rawDt: Float) {
        animTime += rawDt
        cloudOffset = (cloudOffset + rawDt * 18f) % (viewW + 500f)
        for (bird in skyBirds) {
            bird.x += bird.speed * rawDt
            if (bird.x > viewW + 120f) bird.x = -120f
        }
        if (toastTimer > 0f) toastTimer -= rawDt
        if (narratorTimer > 0f) narratorTimer -= rawDt
        if (shakeTime > 0f) shakeTime = max(0f, shakeTime - rawDt)
        if (goldPop > 0f) goldPop = max(0f, goldPop - rawDt * 2.8f)
        if (ricePop > 0f) ricePop = max(0f, ricePop - rawDt * 2.8f)
        if (gemPop > 0f) gemPop = max(0f, gemPop - rawDt * 2.8f)
        val popIter = floatPopups.iterator()
        while (popIter.hasNext()) {
            val fp = popIter.next()
            fp.life -= rawDt
            fp.gy -= rawDt * 0.45f
            if (fp.life <= 0f) popIter.remove()
        }

        val dt = if (mode == "battle" || mode == "defend") rawDt * battleSpeed else rawDt

        if (introFade > 0f) introFade = max(0f, introFade - rawDt * 1.9f)
        if (mode == "intro") {
            introProgress = min(1f, introProgress + rawDt * 0.46f)
            introTipIdx = ((animTime * 0.45f).toInt()) % introTips.size
            if (introProgress >= 1f) {
                enterVillageFromIntro()
            }
            return
        }
        if (mode == "village") {
            for (b in villageBuildings) {
                if (b.type.category == "resource") {
                    if (b.prodTimer > 0f) {
                        b.prodTimer = max(0f, b.prodTimer - rawDt)
                        val maxStore = 140f + b.level * 90f
                        val ratio = ((45f - b.prodTimer) / 45f).coerceIn(0f, 1f)
                        b.stored = maxStore * ratio
                    }
                }
            }
            for (v in villagers) {
                if (v.wait > 0f) {
                    v.wait -= rawDt
                } else {
                    val dx = v.tx - v.gx
                    val dy = v.ty - v.gy
                    val d = hypot(dx, dy)
                    if (d < 0.18f) {
                        v.wait = 1.2f + Random.nextFloat() * 2.0f
                        val targetB = villageBuildings.filter { it.type != BuildingType.WALL }.randomOrNull()
                        if (targetB != null) {
                            v.tx = (targetB.gx + 0.2f + Random.nextFloat() * 0.8f).coerceIn(2.2f, grid - 2.2f)
                            v.ty = (targetB.gy + 0.9f + Random.nextFloat() * 0.4f).coerceIn(2.2f, grid - 2.2f)
                        } else {
                            v.tx = 5f + Random.nextFloat() * 7f
                            v.ty = 5f + Random.nextFloat() * 7f
                        }
                    } else {
                        v.gx += (dx / d) * v.speed * rawDt
                        v.gy += (dy / d) * v.speed * rawDt
                    }
                }
            }
        } else if ((mode == "battle" || mode == "defend") && modal == null) {
            battleTimer -= dt
            val alive = battleBuildings.filter { it.hp > 0f }

            for (b in alive) {
                if (b.type == BuildingType.PAGODA) {
                    b.healCd -= dt
                    if (b.healCd <= 0f) {
                        b.healCd = 2.6f
                        for (ob in alive) {
                            if (ob.id != b.id && ob.hp < ob.maxHp && hypot((ob.gx - b.gx).toFloat(), (ob.gy - b.gy).toFloat()) <= 3.5f) {
                                ob.hp = min(ob.maxHp, ob.hp + 18f + b.level * 8f)
                                burst(ob.gx + 0.5f, ob.gy + 0.5f, Color.rgb(255, 232, 120), 3)
                                slashes.add(SlashEffect("pagoda_heal", b.gx + 0.5f, b.gy + 0.5f, ob.gx + 0.5f, ob.gy + 0.5f, Color.rgb(255, 228, 96), 0f, 0.35f))
                            }
                        }
                    }
                }
            }

            // Units AI
            val itU = units.iterator()
            while (itU.hasNext()) {
                val u = itU.next()
                if (u.hp <= 0f) { itU.remove(); continue }
                val speedMul = if (u.buffTimer > 0f) 1.35f else 1f
                u.phase += dt * (if (u.moving) 11.2f else 5.2f) * speedMul
                if (u.buffTimer > 0f) u.buffTimer -= dt
                if (u.hitFlash > 0f) u.hitFlash = max(0f, u.hitFlash - dt * 4.2f)
                if (u.swing > 0f) u.swing = max(0f, u.swing - dt * 4.0f)
                if (u.timer > 0f) u.timer -= dt
                u.lungeX *= max(0f, 1f - dt * 9.5f)
                u.lungeY *= max(0f, 1f - dt * 9.5f)
                u.moving = false

                if (u.type == TroopType.HEALER) {
                    val injured = units.filter { it.id != u.id && it.hp > 0f && it.hp < it.maxHp }
                        .minByOrNull { it.hp / it.maxHp }
                    if (injured != null) {
                        val dx = injured.gx - u.gx; val dy = injured.gy - u.gy
                        val dist = hypot(dx, dy).coerceAtLeast(0.01f)
                        u.facing = if (dx - dy >= 0f) 1f else -1f
                        u.targetGx = injured.gx; u.targetGy = injured.gy
                        if (dist > u.type.range) {
                            u.moving = true
                            u.gx += (dx / dist) * u.type.speed * speedMul * dt
                            u.gy += (dy / dist) * u.type.speed * speedMul * dt
                        } else if (u.timer <= 0f) {
                            u.timer = u.type.attackCd; u.swing = 1f
                            u.lungeX = (dx / dist) * 0.12f; u.lungeY = (dy / dist) * 0.12f
                            injured.hp = min(injured.maxHp, injured.hp + u.type.dmg * 1.65f)
                            slashes.add(SlashEffect("heal", u.gx, u.gy, injured.gx, injured.gy, Color.rgb(92, 255, 168), 0f, 0.34f))
                            burst(injured.gx, injured.gy, Color.rgb(112, 255, 168), 7)
                        }
                        continue
                    }
                }
                var candidates = alive
                if (u.type.pref == "resource") {
                    val r = alive.filter { it.type.category == "resource" || it.type == BuildingType.HALL }
                    if (r.isNotEmpty()) candidates = r
                } else if (u.type.pref == "defense") {
                    val d = alive.filter { it.type.category == "defense" }
                    if (d.isNotEmpty()) candidates = d
                } else {
                    val nw = alive.filter { it.type != BuildingType.WALL }
                    if (nw.isNotEmpty()) candidates = nw
                }
                val target = candidates.minByOrNull { hypot(it.gx + 0.5f - u.gx, it.gy + 0.5f - u.gy) } ?: continue
                val tx = target.gx + 0.5f
                val ty = target.gy + 0.5f
                val dx = tx - u.gx
                val dy = ty - u.gy
                val dist = hypot(dx, dy).coerceAtLeast(0.01f)
                val nx = dx / dist
                val ny = dy / dist
                u.facing = if (dx - dy >= 0f) 1f else -1f
                u.targetGx = tx; u.targetGy = ty

                if (dist > u.type.range) {
                    u.moving = true
                    val spd = u.type.speed * if (u.buffTimer > 0f) 1.4f else 1f
                    u.gx += nx * spd * dt
                    u.gy += ny * spd * dt
                    if (u.type == TroopType.ELEPHANT && Random.nextFloat() < dt * 4.5f) {
                        burst(u.gx, u.gy, Color.rgb(176, 152, 112), 1, true)
                    } else if (u.type == TroopType.FIRECART && Random.nextFloat() < dt * 5.0f) {
                        burst(u.gx, u.gy, Color.rgb(210, 195, 175), 1, true)
                    }
                } else if (u.timer <= 0f) {
                    u.timer = u.type.attackCd / if (u.buffTimer > 0f) 1.3f else 1f
                    u.swing = 1f
                    val dmg = u.type.dmg * (1f + (u.level - 1) * 0.20f) * (if (target.type.category == "resource") u.type.resMult else 1f)
                    when (u.type) {
                        TroopType.ARCHER -> {
                            u.lungeX = -nx * 0.14f; u.lungeY = -ny * 0.14f
                            SoundSynth.arrow()
                            projectiles.add(Projectile("arrow", u.gx, u.gy, tx, ty, 0f, 0.22f, dmg, true, target.id))
                        }
                        TroopType.FIRECART -> {
                            u.lungeX = -nx * 0.22f; u.lungeY = -ny * 0.22f
                            SoundSynth.rocket()
                            burst(u.gx, u.gy, Color.rgb(255, 150, 40), 4)
                            burst(u.gx, u.gy, Color.GRAY, 3, true)
                            projectiles.add(Projectile("rocket", u.gx, u.gy, tx, ty, 0f, 0.34f, dmg, true, target.id, u.type.splash))
                        }
                        TroopType.ELEPHANT -> {
                            u.lungeX = nx * 0.34f; u.lungeY = ny * 0.34f
                            damageBuilding(target, dmg, true)
                            SoundSynth.elephant()
                            shakeTime = 0.15f; shakeMag = 9.5f
                            shockwaves.add(Shockwave(tx, ty, Color.rgb(232, 192, 120), 0f, 1.45f))
                            slashes.add(SlashEffect("stomp", u.gx, u.gy, tx, ty, Color.rgb(255, 224, 130), 0f, 0.28f))
                        }
                        TroopType.SPEARMAN -> {
                            u.lungeX = nx * 0.38f; u.lungeY = ny * 0.38f
                            damageBuilding(target, dmg, false)
                            SoundSynth.sword()
                            slashes.add(SlashEffect("spear", u.gx, u.gy, tx, ty, Color.rgb(235, 248, 255), 0f, 0.20f))
                        }
                        TroopType.NGATETPYA -> {
                            u.lungeX = nx * 0.32f; u.lungeY = ny * 0.32f
                            damageBuilding(target, dmg, false)
                            SoundSynth.sword()
                            val col = if (target.type.category == "resource") Color.rgb(255, 224, 66) else Color.rgb(255, 168, 92)
                            slashes.add(SlashEffect("dagger", u.gx, u.gy, tx, ty, col, 0f, 0.22f))
                        }
                        else -> {
                            u.lungeX = nx * 0.28f; u.lungeY = ny * 0.28f
                            damageBuilding(target, dmg, false)
                            SoundSynth.sword()
                            slashes.add(SlashEffect("sword", u.gx, u.gy, tx, ty, Color.rgb(255, 232, 136), 0f, 0.22f))
                        }
                    }
                }
            }

            // Defenses AI
            for (b in alive) {
                if (b.type.category != "defense") continue
                b.cooldown -= dt
                if (b.recoil > 0f) b.recoil -= dt * 5f
                if (b.cooldown <= 0f) {
                    val target = units.filter { it.hp > 0f }
                        .minByOrNull { hypot(it.gx - (b.gx + 0.5f), it.gy - (b.gy + 0.5f)) }
                    if (target != null && hypot(target.gx - (b.gx + 0.5f), target.gy - (b.gy + 0.5f)) <= b.type.range) {
                        b.cooldown = b.type.fireRate
                        b.recoil = 1f
                        b.angle = atan2(target.gy - (b.gy + 0.5f), target.gx - (b.gx + 0.5f))
                        if (b.type == BuildingType.CANNON) {
                            SoundSynth.cannon()
                            burst(b.gx + 0.5f, b.gy + 0.5f, Color.DKGRAY, 5, true)
                        } else SoundSynth.arrow()
                        projectiles.add(
                            Projectile(
                                if (b.type == BuildingType.CANNON) "cannon" else "orb",
                                b.gx + 0.5f, b.gy + 0.5f, target.gx, target.gy,
                                0f, 0.28f, b.type.dmg + (b.level - 1) * b.type.dmgPerLv, false, target.id
                            )
                        )
                    }
                }
            }

            // Projectiles
            val itP = projectiles.iterator()
            while (itP.hasNext()) {
                val pr = itP.next()
                pr.t += dt / pr.dur
                if (pr.t >= 1f) {
                    if (pr.fromUnit) {
                        val tb = battleBuildings.find { it.id == pr.targetId && it.hp > 0f }
                        if (tb != null) {
                            damageBuilding(tb, pr.dmg, pr.kind == "rocket")
                            if (pr.kind == "rocket") {
                                shockwaves.add(Shockwave(tb.gx + 0.5f, tb.gy + 0.5f, Color.rgb(255, 145, 45), 0f, 1.45f))
                                burst(tb.gx + 0.5f, tb.gy + 0.5f, Color.rgb(255, 110, 30), 12)
                                battleBuildings.filter {
                                    it.hp > 0f && it.id != tb.id && hypot((it.gx - tb.gx).toFloat(), (it.gy - tb.gy).toFloat()) <= pr.splash
                                }.forEach { damageBuilding(it, pr.dmg * 0.45f, false) }
                            }
                        }
                    } else {
                        val tu = units.find { it.id == pr.targetId && it.hp > 0f }
                        if (tu != null) {
                            tu.hp -= pr.dmg; tu.hitFlash = 1f
                            if (pr.kind == "cannon") {
                                shockwaves.add(Shockwave(tu.gx, tu.gy, Color.rgb(255, 140, 45), 0f, 0.9f))
                                burst(tu.gx, tu.gy, Color.DKGRAY, 4, true)
                                shakeTime = 0.08f; shakeMag = 6f
                            } else burst(tu.gx, tu.gy, Color.rgb(255, 224, 96), 5)
                        }
                    }
                    itP.remove()
                }
            }

            val nonWall = battleBuildings.filter { it.type != BuildingType.WALL }
            val destroyed = nonWall.count { it.hp <= 0f }
            battlePct = ((destroyed.toFloat() / nonWall.size.coerceAtLeast(1)) * 100f).toInt().coerceIn(0, 100)
            battleStars = (if (battlePct >= 50) 1 else 0) + (if (hallDestroyed) 1 else 0) + (if (battlePct >= 100) 1 else 0)

            val troopsLeftInDeck = battleTroops.values.sum()
            if (battlePct >= 100 || battleTimer <= 0f || (mode == "defend" && units.isEmpty()) || (mode == "battle" && units.isEmpty() && troopsLeftInDeck == 0)) {
                finishBattle()
            }
        }

        // Visual FX
        val sIt = shockwaves.iterator()
        while (sIt.hasNext()) { val sw = sIt.next(); sw.t += rawDt * 2.4f; if (sw.t >= 1f) sIt.remove() }
        val slIt = slashes.iterator()
        while (slIt.hasNext()) { val sl = slIt.next(); sl.t += rawDt / sl.dur; if (sl.t >= 1f) slIt.remove() }
        val pIt = particles.iterator()
        while (pIt.hasNext()) {
            val pt = pIt.next(); pt.life -= rawDt
            if (pt.life <= 0f) { pIt.remove(); continue }
            pt.gx += pt.vx * rawDt; pt.gy += pt.vy * rawDt; pt.z += pt.vz * 18f * rawDt
            if (pt.isSmoke) pt.r += rawDt * 12f else pt.vz -= 6f * rawDt
        }
        val fIt = floatTexts.iterator()
        while (fIt.hasNext()) { val ft = fIt.next(); ft.life -= rawDt * 0.85f; if (ft.life <= 0f) fIt.remove() }
    }

    private fun damageBuilding(b: Building, dmg: Float, heavy: Boolean) {
        if (b.hp <= 0f) return
        b.hp -= dmg
        b.hitFlash = 1f
        burst(b.gx + 0.5f, b.gy + 0.5f, Color.rgb(245, 184, 46), if (heavy) 8 else 4)
        if (b.hp <= 0f) {
            b.hp = 0f
            burst(b.gx + 0.5f, b.gy + 0.5f, Color.rgb(255, 215, 75), 18)
            burst(b.gx + 0.5f, b.gy + 0.5f, Color.DKGRAY, 8, true)
            if (b.type == BuildingType.HALL) {
                hallDestroyed = true
                SoundSynth.gong()
                shakeTime = 0.3f; shakeMag = 14f
                shockwaves.add(Shockwave(b.gx + 0.5f, b.gy + 0.5f, Color.rgb(255, 215, 75), 0f, 3.2f))
                floatTexts.add(FloatText(b.gx + 0.5f, b.gy + 0.5f, "နန်းတော်ကျပြီ!", Color.YELLOW))
                narrate("ရာဇဝင်ပြောသူ", "ရန်သူ့ရွှေနန်းတော် ပြိုလဲကျသွားပါပြီ!", 4.0f, R.raw.vo_hall_down)
            }
        }
    }

    private fun finishBattle() {
        if (mode == "defend") {
            val defended = !hallDestroyed && battlePct < 50
            lastResultTitle = if (defended) "ကာကွယ်နိုင်ပါပြီ!" else "ခံတပ်အားဖြည့်ပါ"
            lastResultGold = if (defended) 190 else 60
            lastResultRice = if (defended) 140 else 45
            lastResultTrophies = if (defended) 14 else -6
            gold = min(maxGoldStorage(), gold + lastResultGold)
            rice = min(maxRiceStorage(), rice + lastResultRice)
            trophies = (trophies + lastResultTrophies).coerceAtLeast(0)
            battleStars = if (defended) 3 else 1
            lastResultStory = if (defended)
                StoryLine("ဦးပေါ်ဦး", "🛡", "မိမိကျေးရွာခံတပ်ကြီး ကြံ့ခိုင်လှပါတယ်။ ရန်သူတွေ ပြန်ဆုတ်သွားပါပြီ။")
            else
                StoryLine("ဦးပေါ်ဦး", "⚠", "တံတိုင်းနဲ့ အမြောက်စင်တွေကို ထပ်မံအားဖြည့်ကြပါစို့ အရှင်။")
            voice.playClip(if (defended) R.raw.vo_victory else R.raw.vo_defeat)
        } else {
            val camp = Camps.ALL[currentCampIdx]
            val ch = StoryData.forCamp(currentCampIdx)
            lastResultGold = (camp.goldLoot * (battlePct / 100f)).toInt()
            lastResultRice = (camp.riceLoot * (battlePct / 100f)).toInt()
            lastResultTrophies = if (battleStars >= 1) battleStars * 12 else -8
            gold = min(maxGoldStorage(), gold + lastResultGold)
            rice = min(maxRiceStorage(), rice + lastResultRice)
            trophies = (trophies + lastResultTrophies).coerceAtLeast(0)
            val prev = campBest[currentCampIdx]
            if (battleStars > prev) {
                totalStars += (battleStars - prev)
                campBest[currentCampIdx] = battleStars
            }
            lastResultTitle = if (battleStars >= 1) "အောင်ပွဲခံပါပြီ!" else "ထပ်မံကြိုးစားပါ"
            lastResultStory = if (battleStars >= 1) ch.victoryLine else ch.defeatLine
            voice.playClip(if (battleStars >= 1) R.raw.vo_victory else R.raw.vo_defeat)
        }
        saveProgress()
        SoundSynth.gong()
        modal = "result"
    }

    private fun drawWrappedText(
        c: Canvas, text: String, x: Float, startY: Float,
        maxWidth: Float, lineHeight: Float, paintObj: Paint, maxLines: Int = 5
    ): Float {
        val words = text.split(" ")
        var line = ""
        var y = startY
        var drawn = 0
        for (word in words) {
            val test = if (line.isEmpty()) word else "$line $word"
            if (paintObj.measureText(test) <= maxWidth) {
                line = test
            } else {
                if (line.isNotEmpty()) {
                    c.drawText(line, x, y, paintObj)
                    y += lineHeight
                    drawn++
                    if (drawn >= maxLines) return y
                }
                if (paintObj.measureText(word) <= maxWidth) {
                    line = word
                } else {
                    var chunk = ""
                    for (ch in word) {
                        val t2 = chunk + ch
                        if (paintObj.measureText(t2) > maxWidth && chunk.isNotEmpty()) {
                            c.drawText(chunk, x, y, paintObj)
                            y += lineHeight
                            drawn++
                            if (drawn >= maxLines) return y
                            chunk = ch.toString()
                        } else {
                            chunk = t2
                        }
                    }
                    line = chunk
                }
            }
        }
        if (line.isNotEmpty() && drawn < maxLines) {
            c.drawText(line, x, y, paintObj)
            y += lineHeight
        }
        return y
    }

    private fun drawDiamond(c: Canvas, cx: Float, cy: Float, w: Float, h: Float, fill: Int, stroke: Int? = null, sw: Float = 2f) {
        val path = Path().apply {
            moveTo(cx, cy - h / 2f); lineTo(cx + w / 2f, cy)
            lineTo(cx, cy + h / 2f); lineTo(cx - w / 2f, cy); close()
        }
        paint.style = Paint.Style.FILL; paint.color = fill; c.drawPath(path, paint)
        if (stroke != null) { strokePaint.strokeWidth = sw; strokePaint.color = stroke; c.drawPath(path, strokePaint) }
    }

    private fun drawTree(c: Canvas, t: TreeProp) {
        val (px, py) = gridToScreen(t.gx, t.gy)
        val isRock = (t.shade == 2 && (t.gx.toInt() + t.gy.toInt()) % 3 == 0)
        val sway = if (isRock) 0f else sin(animTime * 1.15f + t.phase) * 2.5f
        val size = tileW * (if (isRock) 1.15f else 1.65f) * t.scale
        // Soft directional ground shadow
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(72, 6, 22, 8)
        c.drawOval(px - size * 0.44f, py - size * 0.10f, px + size * 0.48f, py + size * 0.20f, paint)
        val bmp = if (isRock) sprRock else sprTree
        c.save()
        c.translate(px + sway, py)
        if (t.shade == 1) c.scale(-1f, 1f)
        dstRect.set(-size / 2f, -size * 0.88f, size / 2f, size * 0.12f)
        sprPaint.colorFilter = null
        c.drawBitmap(bmp, null, dstRect, sprPaint)
        c.restore()
    }

    private fun drawLotus(c: Canvas, l: Lotus) {
        val (px, py) = gridToScreen(l.gx, l.gy)
        val bob = sin(animTime * 1.5f + l.phase) * 3f
        val r = max(8f, tileW * 0.16f)
        paint.color = Color.rgb(45, 130, 75)
        c.drawOval(px - r * 1.3f, py - r * 0.6f + bob, px + r * 1.3f, py + r * 0.6f + bob, paint)
        if (l.bloom) {
            paint.color = Color.rgb(255, 158, 194); c.drawCircle(px, py - 3f + bob, r * 0.46f, paint)
            paint.color = Color.rgb(255, 230, 128); c.drawCircle(px, py - 3f + bob, r * 0.18f, paint)
        }
    }

    private fun drawBuilding(c: Canvas, b: Building) {
        val (px, py) = gridToScreen(b.gx + 0.5f, b.gy + 0.5f)
        if (b.hp <= 0f) {
            drawDiamond(c, px, py, tileW * 0.86f, tileH * 0.86f, Color.argb(190, 56, 38, 22))
            paint.color = Color.rgb(92, 70, 50)
            c.drawCircle(px - tileW * 0.14f, py - 2f, tileW * 0.08f, paint)
            c.drawCircle(px + tileW * 0.16f, py + 4f, tileW * 0.06f, paint)
            return
        }
        val selected = mode == "village" && b.id == selectedBuildingId
        if (selected) {
            if (b.type.category == "defense") {
                strokePaint.color = Color.argb(195, 255, 224, 96); strokePaint.strokeWidth = 3.5f
                paint.color = Color.argb(28, 255, 224, 96)
                val rx = b.type.range * tileW * 0.72f; val ry = b.type.range * tileH * 0.72f
                c.drawOval(px - rx, py - ry, px + rx, py + ry, paint)
                c.drawOval(px - rx, py - ry, px + rx, py + ry, strokePaint)
            }
            drawDiamond(c, px, py, tileW * 1.12f, tileH * 1.12f, Color.argb(72, 255, 224, 90), Color.rgb(255, 224, 90), 4f)
        }
        paint.color = Color.argb(95, 6, 18, 8)
        c.drawOval(px - tileW * 0.48f, py - tileH * 0.32f, px + tileW * 0.58f, py + tileH * 0.62f, paint)
        paint.color = Color.argb(55, 0, 0, 0)
        c.drawOval(px - tileW * 0.38f, py - tileH * 0.22f, px + tileW * 0.42f, py + tileH * 0.46f, paint)

        if (b.type == BuildingType.PAGODA) {
            paint.color = Color.argb((46 + sin(animTime * 2.8f + b.id) * 22).toInt(), 255, 224, 96)
            c.drawCircle(px, py - tileW * 0.62f, tileW * 0.55f, paint)
        }
        val bmp = buildingSprites[b.type]
        if (bmp != null) {
            val scaleMult = when (b.type) {
                BuildingType.HALL -> 1.56f; BuildingType.PAGODA -> 1.42f; BuildingType.TOWER -> 1.28f
                BuildingType.CANNON -> 1.25f; BuildingType.GOLDMINE -> 1.24f; BuildingType.RICEFIELD -> 1.26f
                BuildingType.WALL -> 1.06f
            }
            val lvGrowth = 1f + (b.level - 1) * 0.055f
            if (b.level >= 2 && b.type != BuildingType.WALL) {
                val aCol = tierColor(b.level)
                val pulse = 1f + sin(animTime * 2.8f + b.id) * 0.06f
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(if (b.level >= 4) 68 else 42, Color.red(aCol), Color.green(aCol), Color.blue(aCol))
                c.drawOval(px - tileW * 0.50f * pulse, py - tileH * 0.34f * pulse, px + tileW * 0.50f * pulse, py + tileH * 0.48f * pulse, paint)
                if (b.level >= 4) {
                    strokePaint.color = Color.argb(190, Color.red(aCol), Color.green(aCol), Color.blue(aCol))
                    strokePaint.strokeWidth = if (b.level >= 5) 4f else 2.8f
                    c.drawOval(px - tileW * 0.54f * pulse, py - tileH * 0.38f * pulse, px + tileW * 0.54f * pulse, py + tileH * 0.52f * pulse, strokePaint)
                }
            }
            // Architectural plinth base upgrades with level (Stone -> Gold -> Emerald -> Imperial)
            if (b.level >= 2 && b.type != BuildingType.WALL) {
                val tc = tierColor(b.level)
                val pw = tileW * (0.94f + b.level * 0.04f)
                val ph = tileH * (0.94f + b.level * 0.04f)
                drawDiamond(c, px, py + 4f, pw, ph, Color.argb(140, 32, 24, 18), tc, 2.5f + b.level * 0.6f)
            }
            // Spinning sacred golden halo behind Lv.4-5 Halls & Pagodas
            if (b.level >= 4 && (b.type == BuildingType.HALL || b.type == BuildingType.PAGODA)) {
                drawIconAnimated(c, icEvoHalo, px, py - tileW * 0.66f, tileW * (1.28f + b.level * 0.12f), 1f + sin(animTime * 2.6f) * 0.04f, animTime * 16f)
            }
            val w = tileW * scaleMult * lvGrowth * (1f + b.recoil * 0.08f)
            val h = w * (bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f))
            val footY = py + tileH * (if (b.type == BuildingType.WALL) 0.52f else 0.58f)
            dstRect.set(px - w / 2f, footY - h, px + w / 2f, footY)
            sprPaint.colorFilter = if (b.hitFlash > 0.1f) hitFilter else tintForLevel(b.level)
            c.drawBitmap(bmp, null, dstRect, sprPaint)
            sprPaint.colorFilter = null

            // Defense turret flame orbs (Lv.4-5 Cannons & Towers)
            if (b.level >= 4 && (b.type == BuildingType.CANNON || b.type == BuildingType.TOWER)) {
                val orbS = 22f + (b.level - 3) * 6f
                drawIconAnimated(c, icEvoFlameOrb, px + tileW * 0.24f, py - tileW * 0.56f + sin(animTime * 5f + b.id) * 3f, orbS, 1f + sin(animTime * 7f) * 0.1f, 0f)
                if (b.level >= 5) {
                    drawIconAnimated(c, icEvoFlameOrb, px - tileW * 0.24f, py - tileW * 0.52f + cos(animTime * 5f + b.id) * 3f, orbS * 0.85f, 1f, 0f)
                }
            }
            // Twin golden corner pillars on Lv.3+ resource & defense structures
            if (b.level >= 3 && b.type != BuildingType.WALL && b.type != BuildingType.RICEFIELD) {
                val colTop = tierColor(b.level)
                paint.style = Paint.Style.FILL
                paint.color = colTop
                val pOffX = tileW * 0.36f
                val pH = 14f + b.level * 3f
                c.drawRoundRect(px - pOffX - 4f, py - pH, px - pOffX + 4f, py + 4f, 3f, 3f, paint)
                c.drawRoundRect(px + pOffX - 4f, py - pH, px + pOffX + 4f, py + 4f, 3f, 3f, paint)
                c.drawCircle(px - pOffX, py - pH - 2f, 5f, paint)
                c.drawCircle(px + pOffX, py - pH - 2f, 5f, paint)
            }
        }
        if (b.level >= 2 && b.type != BuildingType.WALL) {
            val evoIc = evoIconForLevel(b.level)
            val bx = px + tileW * 0.38f; val by = py - tileW * (0.58f + (b.level - 1) * 0.04f)
            if (b.level >= 3) {
                val sway = sin(animTime * 4.2f + b.id) * 4f
                drawIcon(c, icEvoBanner, px - tileW * 0.34f + sway, py - tileW * 0.72f, 28f + b.level * 2.5f)
            }
            if (b.level >= 5) {
                drawIconAnimated(c, icEvoCrownLv5, px, py - tileW * 1.15f + sin(animTime * 3.0f + b.id) * 3.5f, 40f, 1f + sin(animTime * 4f) * 0.06f, 0f)
                // Orbiting imperial golden sparkles
                val ox = cos(animTime * 2.8f + b.id) * tileW * 0.48f
                val oy = sin(animTime * 2.8f + b.id) * tileH * 0.32f
                paint.style = Paint.Style.FILL; paint.color = Color.rgb(255, 240, 140)
                c.drawCircle(px + ox, py - tileW * 0.72f + oy, 4.2f, paint)
                c.drawCircle(px - ox, py - tileW * 0.62f - oy, 3.6f, paint)
            }
            if (evoIc != null) {
                drawIcon(c, evoIc, bx, by, 30f + b.level * 2f)
            }
            textPaint.color = Color.WHITE; textPaint.textSize = 14f
            c.drawText("${b.level}", bx, by + 5f, textPaint)
        }
        // Timed production ring OR ready collect bubble using 3D SVG Vector icons
        if (mode == "village" && b.type.category == "resource") {
            if (b.prodTimer <= 0f) {
                val by = py - tileW * 0.92f + sin(animTime * 3.5f + b.id) * 6f
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(255, 248, 226); c.drawCircle(px, by, 22f, paint)
                strokePaint.color = if (b.type == BuildingType.GOLDMINE) Color.rgb(216, 144, 8) else Color.rgb(58, 140, 34)
                strokePaint.strokeWidth = 3.5f; c.drawCircle(px, by, 22f, strokePaint)
                drawIcon(c, if (b.type == BuildingType.GOLDMINE) icGold else icRice, px, by, 31f)
            } else {
                val by = py - tileW * 0.88f
                val fillRatio = ((45f - b.prodTimer) / 45f).coerceIn(0f, 1f)
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(215, 28, 18, 10)
                c.drawRoundRect(px - 38f, by - 15f, px + 38f, by + 15f, 15f, 15f, paint)
                val barCol = if (b.type == BuildingType.GOLDMINE) Color.rgb(255, 212, 66) else Color.rgb(118, 224, 72)
                paint.color = barCol
                c.drawRoundRect(px - 32f, by + 9f, px - 32f + 64f * fillRatio, by + 12.5f, 2f, 2f, paint)
                drawIcon(c, icClock, px - 20f, by - 1f, 19f)
                textPaint.color = Color.rgb(255, 238, 156); textPaint.textSize = 15f
                c.drawText("${b.prodTimer.toInt()}s", px + 10f, by + 4f, textPaint)
            }
        }
        if (b.hp < b.maxHp) {
            val bw = max(32f, tileW * 0.72f); val bx = px - bw / 2f; val by = py - tileW * 1.02f
            paint.color = Color.argb(195, 0, 0, 0); c.drawRect(bx - 2f, by - 2f, bx + bw + 2f, by + 10f, paint)
            val ratio = (b.hp / b.maxHp).coerceIn(0f, 1f)
            paint.color = if (ratio > 0.5f) Color.rgb(88, 215, 88) else if (ratio > 0.25f) Color.rgb(245, 184, 46) else Color.rgb(224, 60, 40)
            c.drawRect(bx, by, bx + bw * ratio, by + 8f, paint)
        }
    }

    private fun drawUnit(c: Canvas, u: TroopUnit) {
        val (px, py) = gridToScreen(u.gx + u.lungeX, u.gy + u.lungeY)
        val (sxBase, syBase) = gridToScreen(u.gx, u.gy)
        val marchAmp = when (u.type) {
            TroopType.ELEPHANT -> if (u.moving) 6.5f else 2.2f
            TroopType.HEALER -> 9.5f
            TroopType.FIRECART -> if (u.moving) 3.2f else 1.0f
            TroopType.NGATETPYA -> if (u.moving) 11.0f else 3.0f
            else -> if (u.moving) 9.5f else 2.8f
        }
        val bob = when (u.type) {
            TroopType.HEALER -> 7f + sin(u.phase * 0.65f) * 5.5f
            TroopType.ELEPHANT -> abs(sin(u.phase)) * marchAmp + u.swing * 8f
            else -> abs(sin(u.phase)) * marchAmp
        }
        val size = tileW * (1f + (u.level - 1) * 0.06f) * when (u.type) { TroopType.ELEPHANT -> 1.30f; TroopType.FIRECART -> 1.02f; else -> 0.84f }
        // Ground contact shadow stays anchored to actual position while unit hops/lunges
        paint.style = Paint.Style.FILL
        paint.color = Color.argb(if (u.type == TroopType.HEALER) 56 else 92, 0, 0, 0)
        val shScale = (1f - bob * 0.015f).coerceIn(0.65f, 1.05f)
        c.drawOval(sxBase - size * 0.38f * shScale, syBase - size * 0.12f, sxBase + size * 0.38f * shScale, syBase + size * 0.17f, paint)
        // Healer emerald lotus aura ring
        if (u.type == TroopType.HEALER) {
            val auraR = size * (0.42f + sin(animTime * 4f + u.id) * 0.05f)
            paint.color = Color.argb(46, 90, 255, 168)
            c.drawOval(sxBase - auraR, syBase - auraR * 0.42f, sxBase + auraR, syBase + auraR * 0.42f, paint)
            strokePaint.color = Color.argb(175, 120, 255, 185); strokePaint.strokeWidth = 2.5f
            c.drawOval(sxBase - auraR, syBase - auraR * 0.42f, sxBase + auraR, syBase + auraR * 0.42f, strokePaint)
        }
        if (u.level >= 2) {
            val tc = tierColor(u.level)
            strokePaint.color = Color.argb(185, Color.red(tc), Color.green(tc), Color.blue(tc))
            strokePaint.strokeWidth = if (u.level >= 4) 3.8f else 2.5f
            c.drawOval(sxBase - size * 0.44f, syBase - size * 0.15f, sxBase + size * 0.44f, syBase + size * 0.19f, strokePaint)
        }
        if (u.buffTimer > 0f) {
            strokePaint.color = Color.rgb(255, 224, 90); strokePaint.strokeWidth = 4f
            c.drawOval(px - size * 0.50f, py - size * 0.18f, px + size * 0.50f, py + size * 0.22f, strokePaint)
        }
        val bmp = troopSprites[u.type]
        if (bmp != null) {
            val strideSq = if (u.moving) sin(u.phase * 2f) * (if (u.type == TroopType.ELEPHANT) 0.05f else 0.09f) else sin(u.phase) * 0.025f
            val attackSq = u.swing * when (u.type) {
                TroopType.ELEPHANT -> 0.14f
                TroopType.SPEARMAN, TroopType.NGATETPYA -> -0.08f
                else -> 0.10f
            }
            val squash = (1f + strideSq + attackSq).coerceIn(0.80f, 1.24f)
            val stretch = 1f / squash
            val swingTilt = when (u.type) {
                TroopType.SWORDSMAN -> u.swing * 22f * u.facing
                TroopType.SPEARMAN -> u.swing * 14f * u.facing
                TroopType.NGATETPYA -> u.swing * 26f * u.facing
                TroopType.ELEPHANT -> -sin(u.swing * PI.toFloat()) * 14f * u.facing
                TroopType.ARCHER -> -u.swing * 9f * u.facing
                TroopType.FIRECART -> -u.swing * 11f * u.facing
                TroopType.HEALER -> sin(u.swing * PI.toFloat()) * 7f
            }
            val walkTilt = if (u.moving) sin(u.phase) * (if (u.type == TroopType.ELEPHANT) 3.5f else 7.5f) * u.facing else sin(u.phase) * 1.6f
            c.save()
            c.translate(px, py - bob)
            c.rotate(walkTilt + swingTilt)
            c.scale(stretch * (if (u.facing < 0f) -1f else 1f), squash)
            val h = size * (bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f))

            // Behind-character evolution layers (wings, halo, fluttering warrior cape)
            if (u.level >= 4 && u.type == TroopType.HEALER) {
                drawIconAnimated(c, icEvoHalo, 0f, -h * 0.62f, size * 1.24f, 1f, animTime * 28f)
            }
            if (u.level >= 4 && (u.type == TroopType.NGATETPYA || u.type == TroopType.HEALER || u.type == TroopType.ELEPHANT)) {
                val flap = sin(animTime * 6.5f + u.phase) * 0.08f
                drawIconAnimated(c, icEvoWings, 0f, -h * 0.56f, size * 1.18f, 1f + flap, 0f)
            }
            if (u.level >= 3 && u.type != TroopType.FIRECART) {
                val capeFlap = sin(animTime * 8f + u.phase) * 6f
                paint.style = Paint.Style.FILL
                paint.color = when {
                    u.level >= 5 -> Color.argb(235, 212, 34, 34)
                    u.level == 4 -> Color.argb(225, 26, 168, 112)
                    else -> Color.argb(225, 218, 154, 24)
                }
                val cape = Path().apply {
                    moveTo(-size * 0.14f, -h * 0.64f)
                    lineTo(-size * 0.44f - capeFlap, -h * 0.16f)
                    lineTo(-size * 0.12f - capeFlap * 0.6f, -h * 0.08f)
                    lineTo(size * 0.06f, -h * 0.56f)
                    close()
                }
                c.drawPath(cape, paint)
            }

            // Main character sprite tinted by evolution armor tier
            dstRect.set(-size / 2f, -h + size * 0.12f, size / 2f, size * 0.12f)
            sprPaint.colorFilter = if (u.hitFlash > 0.1f) hitFilter else tintForLevel(u.level)
            c.drawBitmap(bmp, null, dstRect, sprPaint)
            sprPaint.colorFilter = null

            // Front-attached character evolution gear (helmet crest, shield crest, fire orb, royal crown)
            if (u.level >= 2 && u.type != TroopType.FIRECART && u.type != TroopType.ELEPHANT) {
                drawIcon(c, icEvoHelmetCrest, 0f, -h * 0.86f, size * 0.42f)
            }
            if (u.level >= 3 && (u.type == TroopType.SWORDSMAN || u.type == TroopType.SPEARMAN || u.type == TroopType.ELEPHANT)) {
                drawIcon(c, icEvoShieldTier, size * 0.24f, -h * 0.40f, size * 0.36f)
            }
            if (u.level >= 4 && u.type == TroopType.FIRECART) {
                drawIconAnimated(c, icEvoFlameOrb, size * 0.18f, -h * 0.64f, size * 0.42f, 1f + sin(animTime * 8f) * 0.12f, 0f)
            }
            if (u.level >= 5) {
                drawIcon(c, icEvoCrownLv5, 0f, -h * 1.02f, size * 0.46f)
            }
            c.restore()
        }
        if (u.level >= 5) {
            val ox = cos(animTime * 4.5f + u.id) * size * 0.48f
            val oy = sin(animTime * 4.5f + u.id) * size * 0.22f
            paint.style = Paint.Style.FILL; paint.color = Color.rgb(255, 236, 120)
            c.drawCircle(px + ox, py - bob - size * 0.55f + oy, 3.6f, paint)
        }
        if (u.level >= 2) {
            drawIcon(c, evoIconForLevel(u.level), px + size * 0.36f, py - bob - size * 1.02f, 20f + u.level * 1.6f)
        }
        if (u.hp < u.maxHp) {
            val bw = max(32f, size * 0.72f); val bx = px - bw / 2f; val by = py - bob - size * 0.96f
            paint.color = Color.argb(190, 0, 0, 0); c.drawRect(bx, by, bx + bw, by + 6f, paint)
            val ratio = (u.hp / u.maxHp).coerceIn(0f, 1f)
            paint.color = if (mode == "defend") Color.rgb(255, 85, 68) else Color.rgb(98, 224, 86)
            c.drawRect(bx, by, bx + bw * ratio, by + 6f, paint)
        }
    }

    private fun drawResourceBar(
        c: Canvas, rightX: Float, y: Float, w: Float, h: Float, ratio: Float,
        fillColor: Int, hiColor: Int, icon: Drawable?, valueText: String,
        iconScale: Float = 1f
    ) {
        val leftX = rightX - w
        // Drop shadow
        paint.style = Paint.Style.FILL; paint.color = Color.argb(110, 0, 0, 0)
        c.drawRoundRect(leftX, y + 3f, rightX, y + h + 3f, h / 2f, h / 2f, paint)
        // Dark metallic trough
        paint.color = Color.argb(230, 26, 18, 12)
        c.drawRoundRect(leftX, y, rightX, y + h, h / 2f, h / 2f, paint)
        // Glossy resource fill
        val fillW = (w - 8f) * ratio.coerceIn(0f, 1f)
        if (fillW > 2f) {
            paint.color = fillColor
            c.drawRoundRect(leftX + 4f, y + 4f, leftX + 4f + fillW, y + h - 4f, h / 2f, h / 2f, paint)
            paint.color = hiColor
            c.drawRoundRect(leftX + 6f, y + 6f, leftX + 2f + fillW, y + h * 0.48f, h / 4f, h / 4f, paint)
        }
        strokePaint.color = Color.rgb(235, 192, 68); strokePaint.strokeWidth = 2.5f
        c.drawRoundRect(leftX, y, rightX, y + h, h / 2f, h / 2f, strokePaint)
        textPaint.color = Color.WHITE; textPaint.textSize = 22f
        c.drawText(valueText, leftX + w * 0.42f, y + h * 0.68f, textPaint)
        // Crisp animated 3D vector icon protruding on the right edge like real CoC!
        drawIconAnimated(c, icon, rightX - 6f, y + h / 2f, h * 1.18f, iconScale, 0f)
    }

    private fun drawIconButton(
        c: Canvas, x: Float, y: Float, w: Float, h: Float, bgDark: Int, bgTop: Int,
        icon: Drawable?, label: String? = null,
        iconScale: Float = 1f, iconRotDeg: Float = 0f, badgeCount: Int = 0
    ) {
        // 3D beveled button shadow
        paint.style = Paint.Style.FILL; paint.color = Color.argb(120, 0, 0, 0)
        c.drawRoundRect(x, y + 5f, x + w, y + h + 5f, 18f, 18f, paint)
        paint.color = bgDark
        c.drawRoundRect(x, y, x + w, y + h, 18f, 18f, paint)
        paint.color = bgTop
        c.drawRoundRect(x + 3f, y + 3f, x + w - 3f, y + h * 0.62f, 15f, 15f, paint)
        strokePaint.strokeWidth = 3f; strokePaint.color = Color.rgb(255, 224, 120)
        c.drawRoundRect(x, y, x + w, y + h, 18f, 18f, strokePaint)
        if (label == null) {
            drawIconAnimated(c, icon, x + w / 2f, y + h / 2f, min(w, h) * 0.66f, iconScale, iconRotDeg)
        } else {
            val iconSize = min(w * 0.56f, h * 0.48f)
            drawIconAnimated(c, icon, x + w / 2f, y + h * 0.36f, iconSize, iconScale, iconRotDeg)
            textPaint.color = Color.WHITE; textPaint.textSize = if (w < 110f) 18f else 21f
            c.drawText(label, x + w / 2f, y + h - 14f, textPaint)
        }
        if (badgeCount > 0) {
            val bx = x + w - 8f; val by = y + 8f
            val bp = 1f + sin(animTime * 6.5f) * 0.1f
            paint.style = Paint.Style.FILL; paint.color = Color.rgb(220, 38, 38)
            c.drawCircle(bx, by, 14f * bp, paint)
            strokePaint.color = Color.WHITE; strokePaint.strokeWidth = 2.2f
            c.drawCircle(bx, by, 14f * bp, strokePaint)
            textPaint.color = Color.WHITE; textPaint.textSize = 16f
            c.drawText("$badgeCount", bx, by + 5.5f, textPaint)
        }
    }

    private fun drawTextButton(c: Canvas, x: Float, y: Float, w: Float, h: Float, bg: Int, label: String, icon: Drawable? = null) {
        paint.style = Paint.Style.FILL; paint.color = Color.argb(110, 0, 0, 0)
        c.drawRoundRect(x, y + 4f, x + w, y + h + 4f, 18f, 18f, paint)
        paint.color = bg
        c.drawRoundRect(x, y, x + w, y + h, 18f, 18f, paint)
        strokePaint.strokeWidth = 2.8f; strokePaint.color = Color.rgb(255, 224, 120)
        c.drawRoundRect(x, y, x + w, y + h, 18f, 18f, strokePaint)
        if (icon != null) {
            drawIcon(c, icon, x + 36f, y + h / 2f, min(h * 0.62f, 40f))
            textPaint.color = Color.WHITE; textPaint.textSize = 21f
            c.drawText(label, x + w / 2f + 16f, y + h / 2f + 8f, textPaint)
        } else {
            textPaint.color = Color.WHITE
            val lines = label.split("\n")
            textPaint.textSize = if (w < 120f) 18f else 21f
            if (lines.size == 1) c.drawText(label, x + w / 2f, y + h / 2f + 7f, textPaint)
            else {
                c.drawText(lines[0], x + w / 2f, y + h / 2f - 4f, textPaint)
                c.drawText(lines[1], x + w / 2f, y + h / 2f + 22f, textPaint)
            }
        }
    }

    private fun drawGame(c: Canvas) {
        c.save()
        if (optShake && shakeTime > 0f) c.translate((Random.nextFloat() - 0.5f) * shakeMag * 2f, (Random.nextFloat() - 0.5f) * shakeMag * 2f)

        if (mode == "intro") {
            val bg = RadialGradient(
                viewW / 2f, viewH * 0.42f, max(viewW, viewH) * 0.72f,
                intArrayOf(Color.rgb(30, 96, 82), Color.rgb(12, 52, 50), Color.rgb(6, 22, 32)),
                floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP
            )
            paint.style = Paint.Style.FILL; paint.shader = bg
            c.drawRect(0f, 0f, viewW, viewH, paint); paint.shader = null
            // Rotating subtle golden sunburst rays
            c.save(); c.translate(viewW / 2f, viewH * 0.36f); c.rotate(animTime * 8f)
            paint.color = Color.argb(26, 255, 214, 72)
            for (k in 0 until 12) {
                val p = Path().apply { moveTo(0f, 0f); lineTo(-42f, -max(viewW, viewH)); lineTo(42f, -max(viewW, viewH)); close() }
                c.drawPath(p, paint)
                c.rotate(30f)
            }
            c.restore()
            // Animated pure SVG vector crest
            val logoS = min(viewH * 0.46f, 290f)
            val bob = sin(animTime * 2.2f) * 6f
            paint.color = Color.argb(72, 255, 210, 64)
            c.drawCircle(viewW / 2f, viewH * 0.34f + bob, logoS * 0.50f, paint)
            drawIcon(c, icLogoFg, viewW / 2f, viewH * 0.34f + bob, logoS)
            // Game Title
            textPaint.textSize = min(viewH * 0.088f, 64f)
            textPaint.color = Color.rgb(42, 18, 4)
            c.drawText("Shwe Pyi Taw Clash", viewW / 2f + 4f, viewH * 0.65f + 4f, textPaint)
            textPaint.color = Color.rgb(255, 224, 96)
            c.drawText("Shwe Pyi Taw Clash", viewW / 2f, viewH * 0.65f, textPaint)
            textPaint.textSize = 24f; textPaint.color = Color.rgb(220, 248, 232)
            c.drawText("Offline Myanmar Strategy • ရွှေပြည်တော် ရာဇဝင်", viewW / 2f, viewH * 0.71f, textPaint)
            // Authentic CoC golden auto-loading bar (enters village immediately at 100%)
            val bw = min(viewW * 0.62f, 680f); val bh = 38f
            val bx = (viewW - bw) / 2f; val by = viewH * 0.79f
            paint.color = Color.argb(235, 22, 14, 8)
            c.drawRoundRect(bx, by, bx + bw, by + bh, 19f, 19f, paint)
            val fw = (bw - 8f) * introProgress.coerceIn(0f, 1f)
            if (fw > 4f) {
                paint.color = Color.rgb(232, 168, 18)
                c.drawRoundRect(bx + 4f, by + 4f, bx + 4f + fw, by + bh - 4f, 15f, 15f, paint)
                paint.color = Color.rgb(255, 232, 118)
                c.drawRoundRect(bx + 6f, by + 6f, bx + 2f + fw, by + bh * 0.48f, 10f, 10f, paint)
            }
            strokePaint.color = Color.rgb(255, 212, 86); strokePaint.strokeWidth = 3f
            c.drawRoundRect(bx, by, bx + bw, by + bh, 19f, 19f, strokePaint)
            textPaint.textSize = 20f; textPaint.color = Color.WHITE
            val pctText = if (introProgress >= 0.99f) "ရွှေပြည်တော်သို့ ဝင်ရောက်နေပါသည်..." else "Loading... ${(introProgress * 100).toInt()}%"
            c.drawText(pctText, viewW / 2f, by + 26f, textPaint)
            textPaint.textSize = 20f; textPaint.color = Color.rgb(255, 240, 192)
            c.drawText(introTips[introTipIdx], viewW / 2f, viewH * 0.91f, textPaint)
            c.restore()
            return
        }
        // === Authentic CoC Sunlit Meadow & Moat Backdrop ===
        val bgGrad = RadialGradient(
            viewW / 2f, viewH / 2f, max(viewW, viewH) * 0.7f,
            intArrayOf(Color.rgb(92, 168, 68), Color.rgb(46, 122, 56), Color.rgb(26, 86, 72)),
            floatArrayOf(0f, 0.58f, 1f), Shader.TileMode.CLAMP
        )
        paint.shader = bgGrad; c.drawRect(0f, 0f, viewW, viewH, paint); paint.shader = null

        // === Rich CoC Coastal Island, Animated River Moat & Stepped Cliff ===
        val moatPad = 3.0f
        val wave = sin(animTime * 2.2f) * 5f
        val mt = gridToScreen(-moatPad, -moatPad); val mr = gridToScreen(grid + moatPad, -moatPad)
        val mb = gridToScreen(grid + moatPad, grid + moatPad); val ml = gridToScreen(-moatPad, grid + moatPad)
        strokePaint.color = Color.argb(155, 36, 162, 194); strokePaint.strokeWidth = tileW * 1.45f
        c.drawPath(Path().apply { moveTo(mt.first, mt.second); lineTo(mr.first, mr.second); lineTo(mb.first, mb.second); lineTo(ml.first, ml.second); close() }, strokePaint)
        // Outer deep sea shimmer ring
        strokePaint.color = Color.argb(72, 16, 118, 156); strokePaint.strokeWidth = tileW * 2.4f
        val dPad = moatPad + 1.2f
        val dt0 = gridToScreen(-dPad, -dPad); val dr0 = gridToScreen(grid + dPad, -dPad)
        val db0 = gridToScreen(grid + dPad, grid + dPad); val dl0 = gridToScreen(-dPad, grid + dPad)
        c.drawPath(Path().apply { moveTo(dt0.first, dt0.second); lineTo(dr0.first, dr0.second); lineTo(db0.first, db0.second); lineTo(dl0.first, dl0.second); close() }, strokePaint)

        // Double animated white shoreline foam ripples
        strokePaint.color = Color.argb(115, 224, 252, 255); strokePaint.strokeWidth = 6f + wave * 0.45f
        val fPad = 1.55f + sin(animTime * 1.8f) * 0.08f
        val ft = gridToScreen(-fPad, -fPad); val fr = gridToScreen(grid + fPad, -fPad)
        val fb = gridToScreen(grid + fPad, grid + fPad); val fl = gridToScreen(-fPad, grid + fPad)
        c.drawPath(Path().apply { moveTo(ft.first, ft.second); lineTo(fr.first, fr.second); lineTo(fb.first, fb.second); lineTo(fl.first, fl.second); close() }, strokePaint)
        strokePaint.color = Color.argb(65, 232, 254, 255); strokePaint.strokeWidth = 3.5f
        val fPad2 = 2.05f + cos(animTime * 1.5f) * 0.12f
        val ft2 = gridToScreen(-fPad2, -fPad2); val fr2 = gridToScreen(grid + fPad2, -fPad2)
        val fb2 = gridToScreen(grid + fPad2, grid + fPad2); val fl2 = gridToScreen(-fPad2, grid + fPad2)
        c.drawPath(Path().apply { moveTo(ft2.first, ft2.second); lineTo(fr2.first, fr2.second); lineTo(fb2.first, fb2.second); lineTo(fl2.first, fl2.second); close() }, strokePaint)

        // Warm golden sandy beach shelf under grass plateau
        val sandPad = 1.05f
        val st = gridToScreen(-sandPad, -sandPad); val sr = gridToScreen(grid + sandPad, -sandPad)
        val sb = gridToScreen(grid + sandPad, grid + sandPad); val sl = gridToScreen(-sandPad, grid + sandPad)
        paint.style = Paint.Style.FILL; paint.color = Color.rgb(218, 188, 126)
        c.drawPath(Path().apply { moveTo(st.first, st.second); lineTo(sr.first, sr.second); lineTo(sb.first, sb.second); lineTo(sl.first, sl.second); close() }, paint)

        // Layered rocky earth cliff embankment depth with carved rock strata
        val cliffH = tileW * 0.56f
        paint.color = Color.rgb(122, 82, 46)
        c.drawPath(Path().apply { moveTo(sl.first, sl.second); lineTo(sb.first, sb.second); lineTo(sb.first, sb.second + cliffH); lineTo(sl.first, sl.second + cliffH); close() }, paint)
        paint.color = Color.rgb(86, 54, 28)
        c.drawPath(Path().apply { moveTo(sr.first, sr.second); lineTo(sb.first, sb.second); lineTo(sb.first, sb.second + cliffH); lineTo(sr.first, sr.second + cliffH); close() }, paint)
        // Strata bands along cliff face
        strokePaint.color = Color.argb(95, 168, 122, 74); strokePaint.strokeWidth = 3f
        c.drawLine(sl.first, sl.second + cliffH * 0.36f, sb.first, sb.second + cliffH * 0.36f, strokePaint)
        c.drawLine(sl.first, sl.second + cliffH * 0.68f, sb.first, sb.second + cliffH * 0.68f, strokePaint)
        strokePaint.color = Color.argb(85, 58, 36, 18)
        c.drawLine(sr.first, sr.second + cliffH * 0.36f, sb.first, sb.second + cliffH * 0.36f, strokePaint)
        c.drawLine(sr.first, sr.second + cliffH * 0.68f, sb.first, sb.second + cliffH * 0.68f, strokePaint)
        // Dark green grass overhang lip
        strokePaint.color = Color.rgb(66, 134, 46); strokePaint.strokeWidth = 8f
        c.drawLine(sl.first, sl.second, sb.first, sb.second, strokePaint)
        c.drawLine(sr.first, sr.second, sb.first, sb.second, strokePaint)

        // Cascading mountain cliff waterfall plunging into the moat + animated mist
        val (wfX, wfY) = gridToScreen(11.5f, grid + 1.02f)
        drawIconAnimated(c, icMapWaterfall, wfX, wfY + cliffH * 0.56f, tileW * 0.92f, 1f, 0f)
        val mistR = 14f + sin(animTime * 4.5f) * 4f
        paint.style = Paint.Style.FILL; paint.color = Color.argb(110, 232, 252, 255)
        c.drawOval(wfX - mistR * 1.6f, wfY + cliffH * 0.88f, wfX + mistR * 1.6f, wfY + cliffH * 1.24f, paint)

        // CoC wooden harbor pier, Trader tent pavilion & animated Myanmar royal boat with water wake
        val (dockX, dockY) = gridToScreen(4.5f, grid + 1.45f)
        val (trX, trY) = gridToScreen(3.3f, grid + 0.52f)
        drawIcon(c, icMapTrader, trX, trY - 12f, tileW * 0.96f)
        // Pier pilings & planks
        paint.color = Color.rgb(92, 52, 22)
        c.drawRect(dockX - 28f, dockY + 8f, dockX - 20f, dockY + 28f, paint)
        c.drawRect(dockX + 20f, dockY + 8f, dockX + 28f, dockY + 28f, paint)
        paint.color = Color.rgb(122, 74, 34)
        c.drawRoundRect(dockX - 34f, dockY - 16f, dockX + 34f, dockY + 18f, 6f, 6f, paint)
        strokePaint.color = Color.rgb(66, 36, 14); strokePaint.strokeWidth = 2.5f
        c.drawLine(dockX - 30f, dockY - 6f, dockX + 30f, dockY - 6f, strokePaint)
        c.drawLine(dockX - 30f, dockY + 4f, dockX + 30f, dockY + 4f, strokePaint)
        c.drawLine(dockX - 30f, dockY + 12f, dockX + 30f, dockY + 12f, strokePaint)
        val wakeR = tileW * (0.48f + sin(animTime * 2.6f) * 0.08f)
        strokePaint.color = Color.argb(95, 224, 252, 255); strokePaint.strokeWidth = 2.8f
        c.drawOval(dockX - 38f - wakeR, dockY + 34f - wakeR * 0.35f, dockX - 38f + wakeR, dockY + 34f + wakeR * 0.35f, strokePaint)
        drawIconAnimated(c, icBoat, dockX - 38f, dockY + 24f + sin(animTime * 2.1f) * 4.5f, tileW * 1.18f, 1f, sin(animTime * 1.6f) * 4f)

        lotuses.filter { it.gx + it.gy < grid }.forEach { drawLotus(c, it) }

        // Authentic CoC lush checkerboard meadow with cobblestone royal crossroads & central plaza
        for (gy in 0 until grid) {
            for (gx in 0 until grid) {
                val (px, py) = gridToScreen(gx + 0.5f, gy + 0.5f)
                val even = (gx + gy) % 2 == 0
                val isEdge = gx == 0 || gy == 0 || gx == grid - 1 || gy == grid - 1
                val isPlaza = gx in 7..9 && gy in 7..9
                val isPath = (gx == 8 || gy == 8) && gx in 1..16 && gy in 1..16
                val fill = when {
                    isPlaza -> if (even) Color.rgb(222, 198, 144) else Color.rgb(206, 180, 126)
                    isEdge -> if (even) Color.rgb(74, 148, 52) else Color.rgb(66, 136, 46)
                    isPath -> if (even) Color.rgb(212, 184, 128) else Color.rgb(198, 168, 110)
                    else -> if (even) Color.rgb(118, 194, 72) else Color.rgb(104, 178, 62)
                }
                val showGrid = placingType != null || movingBuildingId != null
                val stroke = if (showGrid) Color.argb(65, 255, 255, 255) else null
                drawDiamond(c, px, py, tileW + 1f, tileH + 1f, fill, stroke, 1.2f)
            }
        }
        // Decorative grass tufts, stepping pebbles & sunlit wildflowers on empty meadow tiles
        val occupied = activeBuildings().map { it.gx to it.gy }.toSet()
        meadowDeco.forEach { d ->
            if ((d.gx to d.gy) !in occupied) {
                val (dx, dy) = gridToScreen(d.gx + 0.5f, d.gy + 0.5f)
                when (d.kind) {
                    0 -> { // Wildflower cluster
                        paint.color = Color.rgb(255, 232, 92); c.drawCircle(dx - 5f, dy, 3.2f, paint)
                        paint.color = Color.rgb(255, 168, 200); c.drawCircle(dx + 5f, dy - 2f, 2.8f, paint)
                        paint.color = Color.WHITE; c.drawCircle(dx, dy + 4f, 2.4f, paint)
                    }
                    1 -> { // Grass tuft blades
                        strokePaint.color = Color.rgb(66, 138, 42); strokePaint.strokeWidth = 2.2f
                        c.drawLine(dx, dy + 4f, dx - 5f, dy - 4f, strokePaint)
                        c.drawLine(dx, dy + 4f, dx + 5f, dy - 5f, strokePaint)
                    }
                    2 -> { // Stepping stones
                        paint.color = Color.argb(130, 180, 172, 152)
                        c.drawOval(dx - 8f, dy - 3f, dx + 8f, dy + 4f, paint)
                    }
                    else -> { // Soft clover
                        paint.color = Color.rgb(86, 162, 52)
                        c.drawCircle(dx - 3f, dy, 3.5f, paint)
                        c.drawCircle(dx + 3f, dy, 3.5f, paint)
                    }
                }
            }
        }
        // Royal central plaza Chinthe guardian statues & glowing golden Myanmar lanterns
        val lanternSpots = listOf(7.1f to 7.1f, 9.9f to 7.1f, 7.1f to 9.9f, 9.9f to 9.9f)
        lanternSpots.forEachIndexed { idx, (lx, ly) ->
            val (lpx, lpy) = gridToScreen(lx, ly)
            val lGlow = 1f + sin(animTime * 5.2f + idx * 1.3f) * 0.14f
            paint.style = Paint.Style.FILL; paint.color = Color.argb(62, 255, 214, 72)
            c.drawCircle(lpx, lpy - 18f, 22f * lGlow, paint)
            drawIcon(c, icMapLantern, lpx, lpy - 14f, tileW * 0.56f)
        }
        val (st1x, st1y) = gridToScreen(6.5f, 9.5f)
        val (st2x, st2y) = gridToScreen(10.5f, 9.5f)
        drawIcon(c, icMapStatue, st1x, st1y - 10f, tileW * 0.62f)
        drawIcon(c, icMapStatue, st2x, st2y - 10f, tileW * 0.62f)

        // Northern guardian spirit shrine & outer corner sea rock formations
        val (shX, shY) = gridToScreen(8.5f, -0.45f)
        paint.style = Paint.Style.FILL; paint.color = Color.argb(56, 255, 224, 96)
        c.drawCircle(shX, shY - 16f, 26f + sin(animTime * 3.2f) * 4f, paint)
        drawIcon(c, icMapShrine, shX, shY - 12f, tileW * 0.72f)
        val (brX, brY) = gridToScreen(4.1f, grid + 0.78f)
        drawIcon(c, icMapBridge, brX, brY - 6f, tileW * 0.96f)
        val (wlX, wlY) = gridToScreen(6.5f, 6.5f)
        paint.style = Paint.Style.FILL; paint.color = Color.argb(46, 86, 212, 248)
        c.drawCircle(wlX, wlY - 6f, 20f + sin(animTime * 3.8f) * 3f, paint)
        drawIcon(c, icMapWell, wlX, wlY - 10f, tileW * 0.68f)
        // Crackling Army Campfire with rising embers
        val (cfX, cfY) = gridToScreen(10.5f, 6.5f)
        val cfPulse = 1f + sin(animTime * 8.5f) * 0.16f
        paint.style = Paint.Style.FILL; paint.color = Color.argb(68, 255, 138, 34)
        c.drawCircle(cfX, cfY - 8f, 22f * cfPulse, paint)
        drawIconAnimated(c, icMapCampfire, cfX, cfY - 6f, tileW * 0.56f, 1f + sin(animTime * 6f) * 0.04f, 0f)
        // Royal Myanmar Flagpole waving gently beside the Town Hall plaza
        val (fpX, fpY) = gridToScreen(7.4f, 10.6f)
        drawIconAnimated(c, icMapFlagpole, fpX, fpY - 18f, tileW * 0.78f, 1f, sin(animTime * 3.4f) * 2.5f)
        // Golden Royal Lotus Fountain with splashing mist halo
        val (fnX, fnY) = gridToScreen(9.6f, 10.6f)
        paint.style = Paint.Style.FILL; paint.color = Color.argb(54, 124, 224, 248)
        c.drawCircle(fnX, fnY - 10f, 22f + sin(animTime * 4.4f) * 3f, paint)
        drawIconAnimated(c, icMapFountain, fnX, fnY - 10f, tileW * 0.72f, 1f + sin(animTime * 5f) * 0.03f, 0f)
        // Ambient coastal moat water fish ripples around the pier
        val (fr1x, fr1y) = gridToScreen(6.8f, grid + 1.55f)
        val ripT = (animTime * 0.7f) % 1f
        strokePaint.color = Color.argb(((1f - ripT) * 110).toInt(), 218, 250, 255); strokePaint.strokeWidth = 2.2f
        val rW = 8f + ripT * 28f
        c.drawOval(fr1x - rW, fr1y - rW * 0.36f, fr1x + rW, fr1y + rW * 0.36f, strokePaint)
        val rockSpots = listOf(-1.6f to 2.2f, grid + 1.55f to 3.4f, 1.8f to grid + 1.65f, grid + 1.4f to grid + 1.25f)
        rockSpots.forEach { (rx, ry) ->
            val (rpx, rpy) = gridToScreen(rx, ry)
            drawIcon(c, icMapRockCluster, rpx, rpy, tileW * 0.88f)
        }

        // Warm glowing fortress corner torches
        val torchSpots = listOf(2.5f to 2.5f, 15.5f to 2.5f, 2.5f to 15.5f, 15.5f to 15.5f)
        torchSpots.forEachIndexed { idx, (tx, ty) ->
            val (px, py) = gridToScreen(tx, ty)
            val flick = 1f + sin(animTime * 8f + idx * 1.7f) * 0.18f
            paint.color = Color.rgb(78, 44, 22); c.drawRect(px - 3f, py - 18f, px + 3f, py + 2f, paint)
            paint.color = Color.argb(85, 255, 168, 42); c.drawCircle(px, py - 20f, 18f * flick, paint)
            paint.color = Color.rgb(255, 214, 72); c.drawCircle(px, py - 20f, 6.5f * flick, paint)
        }

        // Red no-deploy perimeter ring in scout/battle mode
        if (mode == "scout" || mode == "battle") {
            val t = gridToScreen(3f, 3f); val r = gridToScreen(15f, 3f)
            val b = gridToScreen(15f, 15f); val l = gridToScreen(3f, 15f)
            strokePaint.color = Color.argb(210, 255, 102, 72); strokePaint.strokeWidth = 3.5f
            c.drawPath(Path().apply { moveTo(t.first, t.second); lineTo(r.first, r.second); lineTo(b.first, b.second); lineTo(l.first, l.second); close() }, strokePaint)
        }

        shockwaves.forEach { sw ->
            val (px, py) = gridToScreen(sw.gx, sw.gy)
            val rad = sw.t * sw.maxR * tileW * 0.65f
            strokePaint.color = sw.color; strokePaint.alpha = ((1f - sw.t) * 255).toInt()
            strokePaint.strokeWidth = 5f
            c.drawOval(px - rad, py - rad * 0.5f, px + rad, py + rad * 0.5f, strokePaint)
            strokePaint.alpha = 255
        }

        forestRing.filter { it.gx + it.gy < grid }.forEach { drawTree(c, it) }
        drawWallConnectors(c)
        activeBuildings().sortedBy { it.gx + it.gy }.forEach { b ->
            drawBuilding(c, b)
            if (b.hp <= 0f && (mode == "battle" || mode == "defend")) {
                val (rx, ry) = gridToScreen(b.gx + 0.5f, b.gy + 0.5f)
                val rise = (animTime * 22f + b.id * 9f) % 34f
                paint.style = Paint.Style.FILL; paint.color = Color.argb(((1f - rise / 34f) * 95).toInt(), 88, 82, 78)
                c.drawCircle(rx + sin(animTime * 2.5f + b.id) * 6f, ry - rise, 7f + rise * 0.18f, paint)
            } else if (mode == "village" && b.type == BuildingType.GOLDMINE && b.prodTimer > 0f) {
                val (gx0, gy0) = gridToScreen(b.gx + 0.5f, b.gy + 0.3f)
                val lift = (animTime * 18f + b.id * 11f) % 28f
                paint.style = Paint.Style.FILL; paint.color = Color.argb(((1f - lift / 28f) * 165).toInt(), 255, 224, 88)
                c.drawCircle(gx0 + sin(animTime * 3.5f + b.id) * 8f, gy0 - tileW * 0.3f - lift, 3.2f, paint)
            }
        }
        if (mode == "village") villagers.forEach { drawVillager(c, it) }
        units.forEach { drawUnit(c, it) }
        forestRing.filter { it.gx + it.gy >= grid }.forEach { drawTree(c, it) }
        lotuses.filter { it.gx + it.gy >= grid }.forEach { drawLotus(c, it) }

        // Fluttering golden meadow butterflies with animated wing-flap scaling
        butterflies.forEach { bf ->
            val bgx = bf.gx + cos(animTime * bf.speed + bf.phase) * bf.rad
            val bgy = bf.gy + sin(animTime * bf.speed * 1.4f + bf.phase) * (bf.rad * 0.7f)
            val (bx, by) = gridToScreen(bgx, bgy)
            val flapX = 0.45f + abs(sin(animTime * 11f + bf.phase)) * 0.65f
            val lift = 20f + sin(animTime * 4.2f + bf.phase) * 8f
            c.save()
            c.translate(bx, by - lift)
            c.scale(flapX, 1f)
            drawIcon(c, icMapButterfly, 0f, 0f, 22f)
            c.restore()
        }

        // Drifting golden pollen / firefly motes
        paint.style = Paint.Style.FILL
        for (i in 0 until 14) {
            val fx = ((i * 197 + animTime * (12f + i * 2f)) % (viewW - 40f)) + 20f
            val fy = viewH * (0.24f + ((i * 73) % 58) / 100f) + sin(animTime * 2.2f + i) * 14f
            val fa = (75 + sin(animTime * 3.8f + i * 1.7f) * 65).toInt().coerceIn(20, 160)
            paint.color = Color.argb(fa, 255, 236, 128)
            c.drawCircle(fx, fy, 2.8f + (i % 3) * 0.8f, paint)
        }

        // Soaring white coastal birds across sky
        strokePaint.strokeCap = Paint.Cap.ROUND
        skyBirds.forEach { bird ->
            val by = viewH * bird.yFrac + sin(animTime * 2.1f + bird.phase) * 12f
            val wing = sin(animTime * 7.5f + bird.phase) * 7f * bird.scale
            val bs = 14f * bird.scale
            strokePaint.color = Color.argb(215, 255, 252, 236); strokePaint.strokeWidth = 3f
            c.drawLine(bird.x - bs, by - wing, bird.x, by, strokePaint)
            c.drawLine(bird.x, by, bird.x + bs, by - wing, strokePaint)
        }

        // Soft drifting cloud shadow & diagonal warm sunbeams across meadow
        paint.style = Paint.Style.FILL; paint.color = Color.argb(20, 255, 255, 240)
        c.drawOval(cloudOffset - 220f, viewH * 0.14f, cloudOffset + 120f, viewH * 0.28f, paint)
        c.drawOval(cloudOffset - 560f, viewH * 0.56f, cloudOffset - 180f, viewH * 0.72f, paint)
        paint.color = Color.argb(14, 255, 242, 168)
        val beamShift = (animTime * 14f) % viewW
        c.drawPath(Path().apply {
            moveTo(beamShift - 140f, 0f); lineTo(beamShift + 80f, 0f)
            lineTo(beamShift + 380f, viewH); lineTo(beamShift + 120f, viewH); close()
        }, paint)

        projectiles.forEach { pr ->
            val (sx, sy) = gridToScreen(pr.sx, pr.sy); val (tx, ty) = gridToScreen(pr.tx, pr.ty)
            val arcH = if (pr.kind == "rocket") 68f else 48f
            val x = sx + (tx - sx) * pr.t
            val y = sy + (ty - sy) * pr.t - sin(pr.t * PI.toFloat()) * arcH
            val pt = (pr.t - 0.06f).coerceAtLeast(0f)
            val pxPrev = sx + (tx - sx) * pt
            val pyPrev = sy + (ty - sy) * pt - sin(pt * PI.toFloat()) * arcH
            val ang = Math.toDegrees(atan2((y - pyPrev).toDouble(), (x - pxPrev).toDouble())).toFloat()
            when (pr.kind) {
                "arrow" -> {
                    c.save(); c.translate(x, y); c.rotate(ang)
                    strokePaint.color = Color.rgb(255, 240, 185); strokePaint.strokeWidth = 3.5f
                    strokePaint.strokeCap = Paint.Cap.ROUND
                    c.drawLine(-16f, 0f, 10f, 0f, strokePaint)
                    paint.style = Paint.Style.FILL; paint.color = Color.rgb(255, 215, 72)
                    c.drawCircle(10f, 0f, 3.8f, paint)
                    c.restore()
                }
                "rocket" -> {
                    // Glowing fire trail
                    strokePaint.color = Color.argb(175, 255, 128, 30); strokePaint.strokeWidth = 7f
                    c.drawLine(pxPrev, pyPrev, x, y, strokePaint)
                    c.save(); c.translate(x, y); c.rotate(ang)
                    paint.style = Paint.Style.FILL; paint.color = Color.rgb(255, 92, 24)
                    c.drawOval(-14f, -6f, 12f, 6f, paint)
                    paint.color = Color.rgb(255, 232, 110)
                    c.drawCircle(-10f, 0f, 5.5f, paint)
                    c.restore()
                }
                "cannon" -> {
                    paint.style = Paint.Style.FILL; paint.color = Color.argb(110, 40, 40, 40)
                    c.drawCircle(pxPrev, pyPrev, 7f, paint)
                    paint.color = Color.rgb(34, 34, 38); c.drawCircle(x, y, 9.5f, paint)
                    strokePaint.color = Color.rgb(255, 178, 72); strokePaint.strokeWidth = 2.2f
                    c.drawCircle(x, y, 9.5f, strokePaint)
                }
                else -> {
                    paint.style = Paint.Style.FILL; paint.color = Color.argb(95, 255, 224, 96)
                    c.drawCircle(x, y, 14f, paint)
                    paint.color = Color.rgb(255, 244, 158); c.drawCircle(x, y, 7.5f, paint)
                }
            }
        }
        slashes.forEach { sl ->
            val (sx, sy) = gridToScreen(sl.sx, sl.sy)
            val (tx, ty) = gridToScreen(sl.tx, sl.ty)
            val alpha = ((1f - sl.t) * 255).toInt().coerceIn(0, 255)
            val ang = Math.toDegrees(atan2((ty - sy).toDouble(), (tx - sx).toDouble())).toFloat()
            when (sl.kind) {
                "sword" -> {
                    c.save(); c.translate(tx, ty - tileW * 0.25f); c.rotate(ang)
                    strokePaint.color = sl.color; strokePaint.alpha = alpha
                    strokePaint.strokeWidth = 8f * (1f - sl.t * 0.5f)
                    strokePaint.strokeCap = Paint.Cap.ROUND
                    val arcR = tileW * 0.42f
                    val sweep = 115f
                    dstRect.set(-arcR, -arcR, arcR, arcR)
                    c.drawArc(dstRect, -sweep / 2f - 20f + sl.t * 35f, sweep, false, strokePaint)
                    strokePaint.alpha = 255
                    c.restore()
                }
                "spear" -> {
                    strokePaint.color = sl.color; strokePaint.alpha = alpha
                    strokePaint.strokeWidth = 7f * (1f - sl.t * 0.4f)
                    strokePaint.strokeCap = Paint.Cap.ROUND
                    c.drawLine(sx, sy - tileW * 0.26f, tx, ty - tileW * 0.26f, strokePaint)
                    strokePaint.alpha = 255
                }
                "dagger" -> {
                    c.save(); c.translate(tx, ty - tileW * 0.22f)
                    strokePaint.color = sl.color; strokePaint.alpha = alpha
                    strokePaint.strokeWidth = 6f
                    val d = tileW * (0.18f + sl.t * 0.18f)
                    c.drawLine(-d, -d, d, d, strokePaint)
                    c.drawLine(-d, d, d, -d, strokePaint)
                    strokePaint.alpha = 255
                    c.restore()
                }
                "heal", "pagoda_heal" -> {
                    strokePaint.color = sl.color; strokePaint.alpha = (alpha * 0.85f).toInt()
                    strokePaint.strokeWidth = 9f * (1f - sl.t * 0.5f)
                    strokePaint.strokeCap = Paint.Cap.ROUND
                    c.drawLine(sx, sy - tileW * 0.30f, tx, ty - tileW * 0.26f, strokePaint)
                    val rr = tileW * (0.28f + sl.t * 0.38f)
                    strokePaint.strokeWidth = 4f
                    c.drawOval(tx - rr, ty - rr * 0.48f, tx + rr, ty + rr * 0.48f, strokePaint)
                    strokePaint.alpha = 255
                }
                else -> {
                    strokePaint.color = sl.color; strokePaint.alpha = alpha
                    strokePaint.strokeWidth = 6f
                    val rr = tileW * (0.24f + sl.t * 0.56f)
                    c.drawOval(tx - rr, ty - rr * 0.5f, tx + rr, ty + rr * 0.5f, strokePaint)
                    strokePaint.alpha = 255
                }
            }
        }
        particles.forEach { pt ->
            val (px, py) = gridToScreen(pt.gx, pt.gy)
            paint.color = pt.color
            paint.alpha = ((pt.life / pt.maxLife) * (if (pt.isSmoke) 120 else 255)).toInt().coerceIn(0, 255)
            c.drawCircle(px, py - pt.z, pt.r, paint)
        }
        paint.alpha = 255
        floatPopups.forEach { fp ->
            val (px, py) = gridToScreen(fp.gx, fp.gy)
            val a = ((fp.life / fp.maxLife) * 255).toInt().coerceIn(0, 255)
            textPaint.textSize = 24f
            textPaint.color = Color.argb(a, 20, 12, 6)
            c.drawText(fp.text, px + 2f, py - 24f + 2f, textPaint)
            textPaint.color = Color.argb(a, Color.red(fp.color), Color.green(fp.color), Color.blue(fp.color))
            c.drawText(fp.text, px, py - 24f, textPaint)
        }

        // === Authentic Landscape CoC Top HUD ===
        if (mode == "village") {
            // Left: Trophy badge + Builder badge + compact SVG square buttons
            drawTextButton(c, 22f, 18f, 166f, 48f, Color.argb(228, 48, 30, 14), "$trophies", icTrophy)
            drawTextButton(c, 200f, 18f, 174f, 48f, Color.argb(228, 36, 58, 76), "2/2 • Lv.${hallLevel()}", icBuilder)
            drawIconButton(c, 22f, 76f, 58f, 54f, Color.rgb(66, 38, 18), Color.rgb(104, 62, 30), if (SoundSynth.muted) icSoundOff else icSoundOn)
            drawIconButton(c, 90f, 76f, 58f, 54f, Color.rgb(86, 48, 18), Color.rgb(138, 82, 34), icScroll)
            drawTextButton(c, 158f, 76f, 134f, 54f, Color.rgb(122, 42, 22), "ဇာတ်", icBook)
            drawIconButton(c, 302f, 76f, 58f, 54f, Color.rgb(54, 58, 72), Color.rgb(92, 102, 128), icSettings, null, 1f, animTime * 18f)
            drawIconButton(c, 370f, 76f, 58f, 54f, Color.rgb(28, 78, 86), Color.rgb(52, 128, 138), icMapCenter, null, 1f, 0f)

            // Right: Glossy CoC Gold / Rice / Gem progress bars with animated vector icon pops
            val barW = min(290f, viewW * 0.24f)
            val gScale = 1f + sin(animTime * 2.4f) * 0.04f + goldPop * 0.35f
            val rScale = 1f + sin(animTime * 2.4f + 1.2f) * 0.04f + ricePop * 0.35f
            val gemScale = 1f + sin(animTime * 2.8f + 2.1f) * 0.05f + gemPop * 0.35f
            drawResourceBar(c, viewW - 26f, 18f, barW, 42f, gold / maxGoldStorage(), Color.rgb(232, 168, 18), Color.rgb(255, 218, 72), icGold, "${gold.toInt()}", gScale)
            drawResourceBar(c, viewW - 26f, 68f, barW, 42f, rice / maxRiceStorage(), Color.rgb(86, 178, 38), Color.rgb(144, 228, 84), icRice, "${rice.toInt()}", rScale)
            drawResourceBar(c, viewW - 26f, 118f, barW * 0.72f, 36f, 1f, Color.rgb(34, 152, 98), Color.rgb(82, 218, 152), icGem, "$gems", gemScale)
        } else {
            val camp = Camps.ALL[currentCampIdx]
            val ch = StoryData.forCamp(currentCampIdx)
            val hudW = min(720f, viewW * 0.54f)
            val hx = (viewW - hudW) / 2f
            paint.color = Color.argb(230, 56, 24, 14)
            c.drawRoundRect(hx, 14f, hx + hudW, 88f, 24f, 24f, paint)
            strokePaint.color = Color.rgb(245, 184, 46); strokePaint.strokeWidth = 3f
            c.drawRoundRect(hx, 14f, hx + hudW, 88f, 24f, 24f, strokePaint)
            val urgent = (mode == "battle" || mode == "defend") && battleTimer < 20f
            textPaint.color = if (urgent && ((animTime * 5f).toInt() % 2 == 0)) Color.rgb(255, 96, 72) else Color.rgb(255, 234, 145)
            textPaint.textSize = if (urgent) 25f else 23f
            val title = if (mode == "scout") "အခန်း ${ch.chapterNo}: ${camp.name} • Gold ${camp.goldLoot} / Rice ${camp.riceLoot}"
                else "${if (mode == "defend") "ကာကွယ်" else camp.name} • ${battlePct}% • တပ် ${units.size} • ${battleTimer.toInt()}s • ${battleSpeed}x"
            c.drawText(title, viewW / 2f, 46f, textPaint)
            drawStars(c, battleStars, 3, viewW / 2f, 69f, 26f, 8f)
        }

        // Toast
        if (toastTimer > 0f && toastText != null) {
            val tw = min(560f, viewW * 0.45f)
            paint.color = Color.argb(232, 34, 18, 8)
            c.drawRoundRect((viewW - tw) / 2f, 100f, (viewW + tw) / 2f, 146f, 23f, 23f, paint)
            textPaint.color = Color.WHITE; textPaint.textSize = 21f
            c.drawText(toastText!!, viewW / 2f, 130f, textPaint)
        }

        // Live Burmese Narrator Subtitle Bar (landscape bottom-center above dock)
        val by = viewH - 118f
        if (modal == null && narratorTimer > 0f && narratorText.isNotEmpty()) {
            val nw = min(780f, viewW * 0.56f)
            val nx = (viewW - nw) / 2f
            val ny = if (mode == "village") viewH - 104f else by - 94f
            paint.color = Color.argb(228, 30, 14, 8)
            c.drawRoundRect(nx, ny, nx + nw, ny + 82f, 20f, 20f, paint)
            strokePaint.color = Color.rgb(245, 198, 72); strokePaint.strokeWidth = 2.5f
            c.drawRoundRect(nx, ny, nx + nw, ny + 82f, 20f, 20f, strokePaint)
            val pBmp = portraitForSpeaker(narratorSpeaker)
            val pBob = sin(animTime * 4.5f) * 3.5f
            paint.style = Paint.Style.FILL; paint.color = Color.rgb(122, 48, 22)
            c.drawCircle(nx + 46f, ny + 41f, 34f, paint)
            strokePaint.color = Color.rgb(255, 212, 86); strokePaint.strokeWidth = 3f
            c.drawCircle(nx + 46f, ny + 41f, 34f, strokePaint)
            dstRect.set(nx + 16f, ny + 8f + pBob, nx + 76f, ny + 68f + pBob)
            c.drawBitmap(pBmp, null, dstRect, sprPaint)
            leftTextPaint.color = Color.rgb(255, 224, 118); leftTextPaint.textSize = 19f
            c.drawText(narratorSpeaker, nx + 94f, ny + 30f, leftTextPaint)
            leftTextPaint.color = Color.WHITE; leftTextPaint.textSize = 18f
            drawWrappedText(c, narratorText, nx + 94f, ny + 58f, nw - 114f, 24f, leftTextPaint, 1)
        }

        // === Authentic Landscape CoC Bottom Dock ===
        if (mode == "village") {
            val atkPulse = 1f + sin(animTime * 3.8f) * 0.08f
            val readyCount = villageBuildings.count { it.type.category == "resource" && it.prodTimer <= 0f }
            val colBounce = if (readyCount > 0) 1f + abs(sin(animTime * 4.5f)) * 0.14f else 1f
            drawIconButton(c, 22f, viewH - 122f, 126f, 102f, Color.rgb(156, 26, 20), Color.rgb(218, 48, 36), icAttack, "တိုက်ခိုက်", atkPulse)
            drawIconButton(c, 160f, viewH - 106f, 112f, 86f, Color.rgb(32, 92, 124), Color.rgb(52, 138, 178), icArmy, "တပ်စု (${armyCounts.values.sum()})")

            drawIconButton(c, viewW - 388f, viewH - 106f, 106f, 86f, Color.rgb(28, 104, 58), Color.rgb(48, 156, 86), icCollect, "စုဆောင်း", colBounce, 0f, readyCount)
            drawIconButton(c, viewW - 270f, viewH - 106f, 106f, 86f, Color.rgb(66, 48, 112), Color.rgb(104, 76, 164), icShield, "ကာကွယ်")
            drawIconButton(c, viewW - 150f, viewH - 122f, 126f, 102f, Color.rgb(178, 112, 12), Color.rgb(240, 172, 28), icShop, "ဆိုင်")

            if (selectedBuildingId != null) {
                val sb = villageBuildings.find { it.id == selectedBuildingId }
                if (sb != null) {
                    val sy = viewH - 86f
                    val bw = 540f; val sx = (viewW - bw) / 2f
                    paint.style = Paint.Style.FILL; paint.color = Color.argb(228, 30, 18, 10)
                    c.drawRoundRect(sx + 60f, sy - 44f, sx + bw - 60f, sy - 8f, 18f, 18f, paint)
                    strokePaint.color = tierColor(sb.level); strokePaint.strokeWidth = 2.4f
                    c.drawRoundRect(sx + 60f, sy - 44f, sx + bw - 60f, sy - 8f, 18f, 18f, strokePaint)
                    textPaint.color = tierColor(sb.level); textPaint.textSize = 18f
                    c.drawText("${sb.type.displayName} • Lv.${sb.level} ${tierName(sb.level)} • HP ${sb.maxHp.toInt()}", sx + bw / 2f, sy - 20f, textPaint)
                    drawTextButton(c, sx, sy, 236f, 68f, Color.rgb(212, 142, 20), "အဆင့်မြှင့် (${sb.type.upgBase * sb.level})", icGold)
                    drawTextButton(c, sx + 248f, sy, 140f, 68f, Color.rgb(58, 92, 136), "ရွှေ့မည်")
                    if (sb.type != BuildingType.HALL) {
                        drawTextButton(c, sx + 400f, sy, 132f, 68f, Color.rgb(98, 52, 46), "ဖျက်မည်")
                    }
                }
            }
        } else if (mode == "scout" || mode == "battle") {
            if (mode == "scout") {
                drawTextButton(c, 22f, viewH - 210f, 168f, 66f, Color.rgb(96, 48, 28), "← ပြန်မည်")
                drawTextButton(c, viewW - 212f, viewH - 210f, 190f, 66f, Color.rgb(218, 148, 22), "နောက်စခန်း →")
            }
            val types = TroopType.values()
            val slotCount = types.size + 1
            val trayW = min(viewW - 40f, 940f)
            val tx0 = (viewW - trayW) / 2f
            val bw = trayW / slotCount
            types.forEachIndexed { i, t ->
                val bx = tx0 + i * bw + 4f; val cardW = bw - 8f
                val leftCount = battleTroops[t] ?: 0
                val isSel = selectedTroop == t && leftCount > 0
                val bg = if (leftCount <= 0) Color.rgb(68, 68, 68) else if (isSel) Color.rgb(235, 178, 38) else Color.rgb(72, 42, 22)
                paint.style = Paint.Style.FILL; paint.color = bg
                c.drawRoundRect(bx, by, bx + cardW, by + 100f, 18f, 18f, paint)
                strokePaint.strokeWidth = if (isSel) 5f else 2.5f
                strokePaint.color = if (isSel) Color.rgb(255, 245, 170) else Color.rgb(212, 162, 62)
                c.drawRoundRect(bx, by, bx + cardW, by + 100f, 18f, 18f, strokePaint)
                val tbmp = troopSprites[t]
                if (tbmp != null) {
                    val iconS = min(cardW - 16f, 58f)
                    dstRect.set(bx + (cardW - iconS) / 2f, by + 6f, bx + (cardW + iconS) / 2f, by + 6f + iconS)
                    c.drawBitmap(tbmp, null, dstRect, sprPaint)
                }
                textPaint.color = Color.WHITE; textPaint.textSize = 18f
                c.drawText("x$leftCount", bx + cardW - 22f, by + 22f, textPaint)
                textPaint.textSize = 16f
                c.drawText(t.displayName, bx + cardW / 2f, by + 84f, textPaint)
            }
            val rBg = if (rallyUsed) Color.DKGRAY else Color.rgb(218, 148, 22)
            drawIconButton(c, tx0 + types.size * bw + 4f, by, bw - 8f, 100f, Color.rgb(156, 98, 12), rBg, icHorn, "ဦးပေါ်ဦး")
        }

        textPaint.textSize = 30f
        if (optFx) floatTexts.forEach { ft ->
            val (px, py) = gridToScreen(ft.gx, ft.gy)
            textPaint.color = ft.color
            c.drawText(ft.text, px, py - (1f - ft.life) * 70f, textPaint)
        }

        if (modal != null) drawModal(c)
        c.restore()
    }

    private fun drawModal(c: Canvas) {
        paint.color = Color.argb(192, 10, 5, 2); c.drawRect(0f, 0f, viewW, viewH, paint)
        val left = viewW * 0.08f; val right = viewW * 0.92f
        val top = viewH * 0.08f; val bottom = viewH * 0.92f
        val mw = right - left
        paint.color = Color.rgb(252, 242, 218); c.drawRoundRect(left, top, right, bottom, 32f, 32f, paint)
        strokePaint.color = Color.rgb(166, 108, 4); strokePaint.strokeWidth = 6f; c.drawRoundRect(left, top, right, bottom, 32f, 32f, strokePaint)
        textPaint.color = Color.rgb(122, 28, 22); textPaint.textSize = 32f

        when (modal) {
            "story" -> {
                val line = activeStoryLines.getOrNull(activeStoryIdx) ?: return
                drawIcon(c, icBook, viewW / 2f - 180f, top + 46f, 40f)
                c.drawText("ရွှေပြည်တော် ရာဇဝင်", viewW / 2f + 16f, top + 56f, textPaint)
                paint.color = Color.rgb(92, 32, 18)
                c.drawRoundRect(left + 60f, top + 84f, right - 60f, top + 144f, 20f, 20f, paint)
                textPaint.color = Color.rgb(255, 228, 120); textPaint.textSize = 26f
                c.drawText(line.speaker, viewW / 2f, top + 122f, textPaint)

                paint.color = Color.rgb(244, 228, 192)
                c.drawRoundRect(left + 44f, top + 160f, right - 44f, bottom - 112f, 22f, 22f, paint)
                strokePaint.color = Color.rgb(192, 140, 56); strokePaint.strokeWidth = 3f
                c.drawRoundRect(left + 44f, top + 160f, right - 44f, bottom - 112f, 22f, 22f, strokePaint)

                // Animated floating 3D portrait frame
                val pBmp = portraitForSpeaker(line.speaker)
                val pBob = sin(animTime * 3.0f) * 6f
                val pSize = min((bottom - top) * 0.42f, 220f)
                val pCx = left + 68f + pSize / 2f
                val pCy = (top + 160f + bottom - 112f) / 2f
                paint.color = Color.argb(60, 142, 86, 18)
                c.drawCircle(pCx, pCy + pBob, pSize * 0.50f, paint)
                strokePaint.color = Color.rgb(218, 158, 32); strokePaint.strokeWidth = 4f
                c.drawCircle(pCx, pCy + pBob, pSize * 0.50f, strokePaint)
                dstRect.set(pCx - pSize / 2f, pCy - pSize / 2f + pBob, pCx + pSize / 2f, pCy + pSize / 2f + pBob)
                c.drawBitmap(pBmp, null, dstRect, sprPaint)

                leftTextPaint.color = Color.rgb(52, 28, 12); leftTextPaint.textSize = 25f
                drawWrappedText(c, line.text, left + 92f + pSize, top + 216f, mw - pSize - 160f, 38f, leftTextPaint, 5)

                val btnY = bottom - 92f
                drawTextButton(c, left + 44f, btnY, mw * 0.28f, 68f, Color.rgb(42, 108, 142), "ပြန်နားထောင်", icSoundOn)
                drawTextButton(c, left + 60f + mw * 0.28f, btnY, mw * 0.2f, 68f, Color.rgb(104, 62, 36), "ကျော်မည်")
                val nextLabel = if (activeStoryIdx < activeStoryLines.size - 1) "နောက်တစ်ကြောင်း →"
                    else if (storyAfterAction == "scout") "တိုက်ပွဲစစ်ဆေးမည်"
                    else "ရွှေပြည်တော်သို့ ဝင်မည်"
                drawTextButton(c, right - 44f - mw * 0.36f, btnY, mw * 0.36f, 68f, Color.rgb(192, 42, 28), nextLabel)
                return
            }
            "chapters" -> {
                c.drawText("ရွှေပြည်တော် စစ်ဆင်ရေး မြေပုံ", viewW / 2f, top + 44f, textPaint)
                // Illustrated emerald map canvas with winding Irrawaddy river
                val mx0 = left + 28f; val my0 = top + 64f; val mx1 = right - 28f; val my1 = bottom - 92f
                paint.style = Paint.Style.FILL; paint.color = Color.rgb(92, 158, 72)
                c.drawRoundRect(mx0, my0, mx1, my1, 24f, 24f, paint)
                strokePaint.color = Color.rgb(122, 74, 24); strokePaint.strokeWidth = 4f
                c.drawRoundRect(mx0, my0, mx1, my1, 24f, 24f, strokePaint)
                // Distant misty Himalayan/Shan mountain peaks along the top
                val peaks = listOf(0.08f, 0.22f, 0.36f, 0.50f, 0.66f, 0.80f, 0.92f)
                peaks.forEachIndexed { pi, fx ->
                    val pkx = mx0 + (mx1 - mx0) * fx
                    val pky = my0 + 18f + (pi % 2) * 14f
                    val pw = 64f + (pi % 3) * 14f; val ph = 52f + (pi % 2) * 18f
                    paint.style = Paint.Style.FILL; paint.color = Color.rgb(66, 118, 72)
                    c.drawPath(Path().apply { moveTo(pkx, pky); lineTo(pkx - pw / 2f, pky + ph); lineTo(pkx + pw / 2f, pky + ph); close() }, paint)
                    paint.color = Color.argb(140, 232, 244, 236)
                    c.drawPath(Path().apply { moveTo(pkx, pky); lineTo(pkx - pw * 0.16f, pky + ph * 0.32f); lineTo(pkx + pw * 0.16f, pky + ph * 0.32f); close() }, paint)
                }
                // Winding Irrawaddy river
                val river = Path().apply {
                    moveTo(mx0 + (mx1 - mx0) * 0.18f, my0)
                    cubicTo(mx0 + (mx1 - mx0) * 0.34f, my0 + (my1 - my0) * 0.32f,
                            mx0 + (mx1 - mx0) * 0.62f, my0 + (my1 - my0) * 0.56f,
                            mx0 + (mx1 - mx0) * 0.78f, my1)
                }
                strokePaint.color = Color.argb(185, 58, 168, 212); strokePaint.strokeWidth = 44f
                strokePaint.strokeCap = Paint.Cap.ROUND
                c.drawPath(river, strokePaint)
                strokePaint.color = Color.argb(100, 210, 248, 255); strokePaint.strokeWidth = 10f
                c.drawPath(river, strokePaint)

                // 6 Map Fortress Coordinates (normalized 0..1 inside map box)
                val mapCoords = listOf(
                    0.14f to 0.70f, 0.30f to 0.34f, 0.46f to 0.66f,
                    0.60f to 0.30f, 0.74f to 0.64f, 0.88f to 0.36f
                )
                // Golden dashed marching route trail
                val route = Path()
                mapCoords.forEachIndexed { idx, (fx, fy) ->
                    val px = mx0 + (mx1 - mx0) * fx; val py = my0 + (my1 - my0) * fy
                    if (idx == 0) route.moveTo(px, py) else route.lineTo(px, py)
                }
                strokePaint.color = Color.rgb(255, 224, 112); strokePaint.strokeWidth = 5f
                strokePaint.pathEffect = DashPathEffect(floatArrayOf(18f, 12f), -animTime * 28f)
                c.drawPath(route, strokePaint)
                strokePaint.pathEffect = null

                // Draw 6 interactive glowing 3D fortress nodes
                StoryData.CHAPTERS.forEachIndexed { i, ch ->
                    val (fx, fy) = mapCoords[i]
                    val px = mx0 + (mx1 - mx0) * fx; val py = my0 + (my1 - my0) * fy
                    val st = campBest.getOrElse(i) { 0 }
                    val pulse = sin(animTime * 3.5f + i) * 4f
                    paint.style = Paint.Style.FILL
                    paint.color = if (st >= 3) Color.argb(230, 42, 148, 72) else Color.argb(235, 168, 42, 28)
                    c.drawCircle(px, py, 44f + pulse * 0.4f, paint)
                    strokePaint.color = Color.rgb(255, 224, 112); strokePaint.strokeWidth = 4f
                    c.drawCircle(px, py, 44f + pulse * 0.4f, strokePaint)
                    val nodeBmp = if (i >= 3) buildingSprites[BuildingType.PAGODA] else buildingSprites[BuildingType.HALL]
                    if (nodeBmp != null) {
                        dstRect.set(px - 34f, py - 38f, px + 34f, py + 30f)
                        c.drawBitmap(nodeBmp, null, dstRect, sprPaint)
                    }
                    // Name plaque + stars below node
                    paint.color = Color.argb(225, 38, 18, 10)
                    c.drawRoundRect(px - 74f, py + 38f, px + 74f, py + 84f, 12f, 12f, paint)
                    textPaint.color = Color.rgb(255, 234, 148); textPaint.textSize = 16f
                    c.drawText("${ch.chapterNo}. ${ch.title}", px, py + 58f, textPaint)
                    drawStars(c, st, 3, px, py + 74f, 16f, 3f)
                    val campDef = Camps.ALL.getOrNull(i)
                    if (campDef != null) {
                        textPaint.color = Color.rgb(255, 224, 118); textPaint.textSize = 13f
                        c.drawText("G:${campDef.goldLoot} • R:${campDef.riceLoot}", px, py - 48f, textPaint)
                    }
                }
                // Pure SVG Golden Compass Rose in top-right corner of map
                drawIconAnimated(c, icCompass, mx1 - 44f, my0 + 44f, 64f, 1f + sin(animTime * 2.0f) * 0.03f, sin(animTime * 1.4f) * 9f)
                drawTextButton(c, mx0, top + 6f, 200f, 44f, Color.rgb(112, 46, 24), "အဖွင့်ဇာတ်", icSoundOn)
            }
            "shop" -> {
                c.drawText("ဆောက်လုပ်ရေးဆိုင်", viewW / 2f, top + 48f, textPaint)
                val items = listOf(BuildingType.GOLDMINE, BuildingType.RICEFIELD, BuildingType.CANNON, BuildingType.TOWER, BuildingType.PAGODA, BuildingType.WALL)
                val colW = (mw - 116f) / 3f
                items.forEachIndexed { i, t ->
                    val col = i % 3; val row = i / 3
                    val bx = left + 36f + col * (colW + 22f)
                    val by = top + 82f + row * 184f
                    val curCnt = villageBuildings.count { it.type == t }
                    paint.style = Paint.Style.FILL; paint.color = Color.rgb(94, 52, 28)
                    c.drawRoundRect(bx, by, bx + colW, by + 162f, 20f, 20f, paint)
                    strokePaint.color = Color.rgb(245, 198, 72); strokePaint.strokeWidth = 3f
                    c.drawRoundRect(bx, by, bx + colW, by + 162f, 20f, 20f, strokePaint)
                    buildingSprites[t]?.let { dstRect.set(bx + colW / 2f - 46f, by + 8f, bx + colW / 2f + 46f, by + 100f); c.drawBitmap(it, null, dstRect, sprPaint) }
                    textPaint.color = Color.WHITE; textPaint.textSize = 20f
                    c.drawText("${t.displayName} ($curCnt/${t.maxCount})", bx + colW / 2f, by + 124f, textPaint)
                    drawIcon(c, icGold, bx + colW / 2f - 36f, by + 144f, 22f)
                    textPaint.color = Color.rgb(255, 224, 118); textPaint.textSize = 20f
                    c.drawText("${t.cost}", bx + colW / 2f + 12f, by + 150f, textPaint)
                }
            }
            "army" -> {
                c.drawText("စစ်တပ်စခန်း • စစ်အင်အား ${totalArmyPower()}", viewW / 2f, top + 48f, textPaint)
                val types = TroopType.values()
                val colW = (mw - 104f) / types.size
                types.forEachIndexed { i, t ->
                    val bx = left + 28f + i * (colW + 8f)
                    val by = top + 84f
                    val cnt = armyCounts[t] ?: 0
                    val lv = troopLevels[t] ?: 1
                    val upCost = troopUpgradeCost(t, lv)
                    paint.style = Paint.Style.FILL; paint.color = Color.rgb(34, 68, 92)
                    c.drawRoundRect(bx, by, bx + colW, by + 262f, 22f, 22f, paint)
                    strokePaint.color = tierColor(lv); strokePaint.strokeWidth = if (lv >= 3) 4f else 2.8f
                    c.drawRoundRect(bx, by, bx + colW, by + 262f, 22f, 22f, strokePaint)
                    val evoIc = evoIconForLevel(lv)
                    if (evoIc != null) drawIcon(c, evoIc, bx + colW - 22f, by + 24f, 30f)
                    textPaint.color = tierColor(lv); textPaint.textSize = 16f
                    c.drawText("Lv.$lv ${tierName(lv)}", bx + colW * 0.44f, by + 28f, textPaint)
                    val cxCard = bx + colW / 2f
                    val spS = min(colW - 20f, 100f)
                    val cyCard = by + 36f + spS / 2f
                    if (lv >= 4) {
                        drawIconAnimated(c, icEvoHalo, cxCard, cyCard, spS * 1.12f, 1f, animTime * 18f)
                        drawIcon(c, icEvoWings, cxCard, cyCard + 4f, spS * 1.06f)
                    }
                    troopSprites[t]?.let {
                        dstRect.set(cxCard - spS / 2f, by + 36f, cxCard + spS / 2f, by + 36f + spS)
                        sprPaint.colorFilter = tintForLevel(lv)
                        c.drawBitmap(it, null, dstRect, sprPaint)
                        sprPaint.colorFilter = null
                    }
                    if (lv >= 2 && t != TroopType.FIRECART && t != TroopType.ELEPHANT) {
                        drawIcon(c, icEvoHelmetCrest, cxCard, by + 40f, 28f)
                    }
                    if (lv >= 3 && (t == TroopType.SWORDSMAN || t == TroopType.SPEARMAN || t == TroopType.ELEPHANT)) {
                        drawIcon(c, icEvoShieldTier, cxCard + 28f, cyCard + 12f, 28f)
                    }
                    if (lv >= 5) {
                        drawIcon(c, icEvoCrownLv5, cxCard, by + 32f, 34f)
                    }
                    textPaint.color = Color.WHITE; textPaint.textSize = 18f
                    c.drawText(t.displayName, cxCard, by + 162f, textPaint)
                    textPaint.color = Color.rgb(255, 228, 120); textPaint.textSize = 22f
                    c.drawText("x$cnt", bx + colW / 2f, by + 194f, textPaint)
                    drawIcon(c, icRice, bx + colW / 2f - 30f, by + 228f, 22f)
                    textPaint.color = Color.WHITE; textPaint.textSize = 18f
                    c.drawText("+1 (${t.cost})", bx + colW / 2f + 16f, by + 234f, textPaint)
                    // Upgrade Troop Level Button below card
                    val uBg = if (lv >= 5) Color.DKGRAY else Color.rgb(186, 118, 12)
                    val uLabel = if (lv >= 5) "MAX" else "↑ $upCost"
                    drawTextButton(c, bx, by + 274f, colW, 64f, uBg, uLabel, if (lv >= 5) null else icUpgrade)
                }
            }
            "missions" -> {
                c.drawText("ကျေးရွာတာဝန်များ", viewW / 2f, top + 48f, textPaint)
                val colW = (mw - 104f) / 2f
                Missions.ALL.forEachIndexed { i, m ->
                    val col = i % 2; val row = i / 2
                    val bx = left + 40f + col * (colW + 24f)
                    val by = top + 84f + row * 112f
                    val cur = missionProgress(m); val claimed = claimedMissions.contains(m.id)
                    val ready = !claimed && cur >= m.goal
                    val bg = if (claimed) Color.GRAY else if (ready) Color.rgb(38, 138, 72) else Color.rgb(94, 62, 34)
                    drawTextButton(c, bx, by, colW, 96f, bg, "${m.title}\n$cur/${m.goal} • Gold ${m.goldReward} / Rice ${m.riceReward}")
                }
            }
            "settings" -> {
                drawIcon(c, icSettings, viewW / 2f - 120f, top + 46f, 38f)
                c.drawText("ဆက်တင်များ", viewW / 2f + 10f, top + 56f, textPaint)
                val rows = listOf(
                    Triple("နောက်ခံတီးလုံး (BGM)", optBgm, Color.rgb(38, 128, 86)),
                    Triple("မြန်မာစကားပြော (Voice)", optVoice, Color.rgb(38, 112, 148)),
                    Triple("တိုက်ပွဲအသံ (SFX)", optSfx, Color.rgb(176, 112, 22)),
                    Triple("မျက်နှာပြင်တုန်ခါမှု (Shake)", optShake, Color.rgb(122, 62, 148)),
                    Triple("Effect / မီးပွား (FX)", optFx, Color.rgb(156, 72, 34))
                )
                val colW = (mw - 108f) / 2f
                rows.forEachIndexed { i, (label, isOn, onCol) ->
                    val col = i % 2; val row = i / 2
                    val bx = left + 40f + col * (colW + 28f)
                    val by = top + 92f + row * 94f
                    val bg = if (isOn) onCol else Color.rgb(88, 76, 68)
                    val status = if (isOn) "ဖွင့်" else "ပိတ်"
                    drawTextButton(c, bx, by, colW, 78f, bg, "$label : $status")
                }
                // Replay Intro Story & 2-tap Reset buttons
                drawTextButton(c, left + 40f, top + 382f, colW, 76f, Color.rgb(122, 42, 22), "အဖွင့်ဇာတ်လမ်း ပြန်ကြည့်", icBook)
                val resetLabel = if (resetConfirm) "သေချာပြီလား? ထပ်နှိပ်ပါ!" else "ရွာအသစ်ပြန်စမည် (Reset)"
                drawTextButton(c, left + 40f + colW + 28f, top + 382f, colW, 76f, if (resetConfirm) Color.rgb(212, 36, 28) else Color.rgb(92, 42, 42), resetLabel)
            }
            "result" -> {
                if (battleStars >= 1) {
                    drawIconAnimated(c, icEvoHalo, viewW / 2f, top + 124f, 180f, 1f + sin(animTime * 4f) * 0.06f, animTime * 24f)
                    paint.style = Paint.Style.FILL
                    for (ci in 0 until 16) {
                        val cx0 = left + 40f + ((ci * 137) % max(120, (mw - 80f).toInt())).toFloat()
                        val cy0 = top + 30f + ((animTime * (42f + (ci % 4) * 18f) + ci * 53f) % (bottom - top - 160f))
                        paint.color = when (ci % 3) {
                            0 -> Color.rgb(255, 214, 66)
                            1 -> Color.rgb(255, 96, 72)
                            else -> Color.rgb(88, 224, 152)
                        }
                        c.drawCircle(cx0, cy0, 4.5f, paint)
                    }
                }
                c.drawText(lastResultTitle, viewW / 2f, top + 64f, textPaint)
                drawStars(c, battleStars, 3, viewW / 2f, top + 124f, 52f, 16f)
                textPaint.textSize = 26f; textPaint.color = Color.rgb(66, 36, 18)
                c.drawText("ဖျက်ဆီးမှု $battlePct%", viewW / 2f, top + 188f, textPaint)
                drawIcon(c, icGold, viewW / 2f - 170f, top + 228f, 32f)
                c.drawText("+$lastResultGold", viewW / 2f - 110f, top + 236f, textPaint)
                drawIcon(c, icRice, viewW / 2f - 10f, top + 228f, 32f)
                c.drawText("+$lastResultRice", viewW / 2f + 50f, top + 236f, textPaint)
                drawIcon(c, icTrophy, viewW / 2f + 135f, top + 228f, 32f)
                val tSign = if (lastResultTrophies >= 0) "+$lastResultTrophies" else "$lastResultTrophies"
                c.drawText(tSign, viewW / 2f + 185f, top + 236f, textPaint)

                lastResultStory?.let { st ->
                    paint.color = Color.rgb(242, 224, 186)
                    c.drawRoundRect(left + 60f, top + 266f, right - 60f, bottom - 116f, 20f, 20f, paint)
                    leftTextPaint.color = Color.rgb(122, 36, 18); leftTextPaint.textSize = 21f
                    c.drawText(st.speaker, left + 86f, top + 300f, leftTextPaint)
                    leftTextPaint.color = Color.rgb(52, 28, 12); leftTextPaint.textSize = 22f
                    drawWrappedText(c, st.text, left + 86f, top + 334f, mw - 172f, 32f, leftTextPaint, 3)
                }
                drawTextButton(c, viewW / 2f - 190f, bottom - 92f, 380f, 68f, Color.rgb(218, 152, 24), "ကျေးရွာသို့ ပြန်မည်")
                return
            }
        }
        drawTextButton(c, viewW / 2f - 140f, bottom - 76f, 280f, 58f, Color.rgb(122, 28, 22), "ပိတ်မည်")
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        scaleDetector.onTouchEvent(event)
        if (scaleDetector.isInProgress) return true

        val x = event.x; val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchDownX = x; touchDownY = y; lastDragX = x; lastDragY = y; isDragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (modal == null && hypot(x - touchDownX, y - touchDownY) > 18f) {
                    isDragging = true
                    panX = (panX + (x - lastDragX)).coerceIn(-viewW * 0.72f, viewW * 0.72f)
                    panY = (panY + (y - lastDragY)).coerceIn(-viewH * 0.72f, viewH * 0.72f)
                    recalcCamera()
                }
                lastDragX = x; lastDragY = y
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (isDragging) return true
                return handleTap(x, y)
            }
        }
        return true
    }

    private fun finishStoryCutscene() {
        storySeen = true
        saveProgress()
        voice.stop()
        if (storyAfterAction == "scout") {
            enterScout(pendingScoutCampIdx, showIntroFirst = false)
        } else {
            modal = null
        }
    }

    private fun handleTap(x: Float, y: Float): Boolean =
        synchronized(stateLock) { handleTapLocked(x, y) }

    private fun handleTapLocked(x: Float, y: Float): Boolean {
        if (mode == "intro") {
            enterVillageFromIntro()
            return true
        }
        if (modal != null) {
            val left = viewW * 0.08f; val right = viewW * 0.92f
            val top = viewH * 0.08f; val bottom = viewH * 0.92f
            val mw = right - left
            if (modal == "story") {
                val btnY = bottom - 92f
                if (y in (btnY - 8f)..(btnY + 76f)) {
                    when {
                        x < left + 52f + mw * 0.28f -> {
                            activeStoryClipRes?.let { voice.playClip(it) }
                        }
                        x < right - 52f - mw * 0.36f -> finishStoryCutscene()
                        else -> {
                            if (activeStoryIdx < activeStoryLines.size - 1) {
                                activeStoryIdx++
                                if (!isProloguePlaying) voice.speakNarrator(activeStoryLines[activeStoryIdx].text, true)
                            } else {
                                finishStoryCutscene()
                            }
                        }
                    }
                    SoundSynth.tap(); return true
                }
                return true
            }
            if (modal == "result" && y in (bottom - 102f)..(bottom - 10f)) {
                mode = "village"; modal = null; units.clear(); projectiles.clear(); slashes.clear(); panX = 0f; panY = 0f; zoom = 1.25f; recalcCamera()
                voice.playBgm(R.raw.bgm_village)
                SoundSynth.tap(); return true
            }
            if (y in (bottom - 86f)..(bottom - 8f)) { modal = null; SoundSynth.tap(); return true }
            when (modal) {
                "chapters" -> {
                    val mx0 = left + 28f; val my0 = top + 64f; val mx1 = right - 28f; val my1 = bottom - 92f
                    if (x in mx0..(mx0 + 210f) && y in top..(top + 56f)) {
                        openStoryCutscene(StoryData.PROLOGUE, afterAction = "close", isPrologue = true)
                        SoundSynth.tap(); return true
                    }
                    val mapCoords = listOf(
                        0.14f to 0.70f, 0.30f to 0.34f, 0.46f to 0.66f,
                        0.60f to 0.30f, 0.74f to 0.64f, 0.88f to 0.36f
                    )
                    mapCoords.forEachIndexed { i, (fx, fy) ->
                        val px = mx0 + (mx1 - mx0) * fx; val py = my0 + (my1 - my0) * fy
                        if (hypot(x - px, y - py) <= 68f) {
                            enterScout(i, showIntroFirst = true)
                            SoundSynth.tap(); return true
                        }
                    }
                }
                "shop" -> {
                    val items = listOf(BuildingType.GOLDMINE, BuildingType.RICEFIELD, BuildingType.CANNON, BuildingType.TOWER, BuildingType.PAGODA, BuildingType.WALL)
                    val colW = (mw - 116f) / 3f
                    items.forEachIndexed { i, t ->
                        val col = i % 3; val row = i / 3
                        val bx = left + 36f + col * (colW + 22f)
                        val by = top + 82f + row * 184f
                        if (x in bx..(bx + colW) && y in by..(by + 162f)) {
                            if (gold >= t.cost && villageBuildings.count { it.type == t } < t.maxCount) {
                                placingType = t; modal = null; showToast("${t.displayName} ချမည့်နေရာကို တို့ပါ")
                            } else showToast("ရွှေမလုံလောက်ပါ / အများဆုံးရောက်ပြီ")
                            SoundSynth.tap(); return true
                        }
                    }
                }
                "army" -> {
                    val types = TroopType.values()
                    val colW = (mw - 104f) / types.size
                    types.forEachIndexed { i, t ->
                        val bx = left + 28f + i * (colW + 8f)
                        val by = top + 96f
                        val byCard = top + 84f
                        if (x in bx..(bx + colW) && y in byCard..(byCard + 262f)) {
                            if (rice >= t.cost) {
                                rice -= t.cost
                                armyCounts[t] = (armyCounts[t] ?: 0) + 1
                                SoundSynth.tap(); saveProgress()
                            } else showToast("စပါး မလုံလောက်ပါ")
                            return true
                        }
                        if (x in bx..(bx + colW) && y in (byCard + 274f)..(byCard + 338f)) {
                            val lv = troopLevels[t] ?: 1
                            val upCost = troopUpgradeCost(t, lv)
                            if (lv >= 5) {
                                showToast("${t.displayName} အမြင့်ဆုံး Lv.5 ရောက်ပြီ")
                            } else if (gold >= upCost) {
                                gold -= upCost
                                troopLevels[t] = lv + 1
                                SoundSynth.build(); saveProgress()
                                showToast("${t.displayName} Lv.${lv + 1} သို့ မြှင့်တင်ပြီး!")
                                narrate("ဦးပေါ်ဦး", "${t.displayName} အဆင့် ${lv + 1} (${tierName(lv + 1)}) သို့ မြင့်တက်ပြီး စစ်အင်အား ပိုမိုတောင့်တင်းလာပါပြီ!", 4.2f, null)
                            } else {
                                showToast("ရွှေ $upCost လိုအပ်ပါသည်")
                            }
                            return true
                        }
                    }
                }
                "settings" -> {
                    val colW = (mw - 108f) / 2f
                    for (i in 0 until 5) {
                        val col = i % 2; val row = i / 2
                        val bx = left + 40f + col * (colW + 28f)
                        val by = top + 92f + row * 94f
                        if (x in bx..(bx + colW) && y in by..(by + 78f)) {
                            when (i) {
                                0 -> { optBgm = !optBgm; voice.setBgmEnabled(optBgm) }
                                1 -> { optVoice = !optVoice; voice.setVoiceEnabled(optVoice) }
                                2 -> { optSfx = !optSfx; SoundSynth.muted = !optSfx }
                                3 -> { optShake = !optShake }
                                4 -> { optFx = !optFx }
                            }
                            saveSettings(); SoundSynth.tap(); return true
                        }
                    }
                    if (x in (left + 40f)..(left + 40f + colW) && y in (top + 382f)..(top + 458f)) {
                        openStoryCutscene(StoryData.PROLOGUE, afterAction = "close", isPrologue = true)
                        SoundSynth.tap(); return true
                    }
                    if (x in (left + 40f + colW + 28f)..(left + 40f + colW * 2f + 28f) && y in (top + 382f)..(top + 458f)) {
                        if (!resetConfirm) {
                            resetConfirm = true
                            showToast("သေချာရင် ထပ်တစ်ခါ နှိပ်ပါ")
                        } else {
                            resetConfirm = false
                            gold = 820f; rice = 720f; totalStars = 0; trophies = 120; deployedCount = 0
                            campBest = IntArray(Camps.ALL.size) { 0 }; claimedMissions.clear()
                            armyCounts[TroopType.SWORDSMAN] = 10; armyCounts[TroopType.ARCHER] = 8
                            armyCounts[TroopType.NGATETPYA] = 6; armyCounts[TroopType.SPEARMAN] = 5
                            armyCounts[TroopType.HEALER] = 2; armyCounts[TroopType.FIRECART] = 3; armyCounts[TroopType.ELEPHANT] = 2
                            TroopType.values().forEach { troopLevels[it] = 1 }
                            initDefaultVillage(); saveProgress(); modal = null
                            showToast("ရွာအသစ် ပြန်လည်စတင်ပြီးပါပြီ")
                        }
                        SoundSynth.tap(); return true
                    }
                }
                "missions" -> {
                    val colW = (mw - 104f) / 2f
                    Missions.ALL.forEachIndexed { i, m ->
                        val col = i % 2; val row = i / 2
                        val bx = left + 40f + col * (colW + 24f)
                        val by = top + 84f + row * 112f
                        if (x in bx..(bx + colW) && y in by..(by + 96f)) {
                            if (!claimedMissions.contains(m.id) && missionProgress(m) >= m.goal) {
                                claimedMissions.add(m.id)
                                gold = min(maxGoldStorage(), gold + m.goldReward)
                                rice = min(maxRiceStorage(), rice + m.riceReward)
                                saveProgress(); SoundSynth.coin()
                                narrate("ဦးပေါ်ဦး", "တာဝန်ပြီးမြောက်ပါပြီ! ဆုကြေးများ ရရှိပါပြီ။", 4.0f, R.raw.vo_victory)
                            }
                            return true
                        }
                    }
                }
            }
            return true
        }

        // Top buttons
        if (mode == "village") {
            if (x in 22f..80f && y in 76f..130f) {
                SoundSynth.muted = !SoundSynth.muted
                voice.setMuted(SoundSynth.muted)
                showToast(if (SoundSynth.muted) "အသံပိတ်လိုက်သည်" else "အသံဖွင့်လိုက်သည်"); return true
            }
            if (x in 90f..148f && y in 76f..130f) { modal = "missions"; SoundSynth.tap(); return true }
            if (x in 158f..292f && y in 76f..130f) { modal = "chapters"; SoundSynth.tap(); return true }
            if (x in 302f..360f && y in 76f..130f) { resetConfirm = false; modal = "settings"; SoundSynth.tap(); return true }
            if (x in 370f..428f && y in 76f..130f) { panX = 0f; panY = 0f; zoom = 1.25f; recalcCamera(); SoundSynth.tap(); showToast("မြေပုံ ဗဟိုသို့ ပြန်ချိန်ပြီး"); return true }
        } else if (y <= 92f) {
            battleSpeed = if (battleSpeed == 1) 2 else 1
            SoundSynth.tap(); return true
        }

        // Scout controls
        if (mode == "scout" && y in (viewH - 216f)..(viewH - 140f)) {
            if (x in 22f..190f) { mode = "village"; units.clear(); panX = 0f; panY = 0f; zoom = 1.25f; recalcCamera(); SoundSynth.tap(); return true }
            if (x in (viewW - 212f)..(viewW - 22f)) { enterScout(currentCampIdx + 1, showIntroFirst = true); return true }
        }

        // Bottom dock buttons (village)
        if (mode == "village" && y >= viewH - 130f) {
            if (selectedBuildingId != null) {
                val sb = villageBuildings.find { it.id == selectedBuildingId }
                val sx = (viewW - 540f) / 2f
                if (sb != null && y >= viewH - 88f && x in sx..(sx + 532f)) {
                    when {
                        x < sx + 242f -> {
                            val cost = sb.type.upgBase * sb.level
                            if (gold >= cost && sb.level < 5) {
                                gold -= cost; sb.level++
                                sb.maxHp = sb.type.baseHp + (sb.level - 1) * sb.type.hpPerLv; sb.hp = sb.maxHp
                                saveProgress(); SoundSynth.build(); burst(sb.gx + 0.5f, sb.gy + 0.5f, tierColor(sb.level), 18)
                                shockwaves.add(Shockwave(sb.gx + 0.5f, sb.gy + 0.5f, tierColor(sb.level), 0f, 2.2f))
                                floatPopups.add(FloatPopup(sb.gx + 0.5f, sb.gy + 0.1f, "Lv.${sb.level} ${tierName(sb.level)}", tierColor(sb.level), 1.6f, 1.6f))
                                showToast("${sb.type.displayName} Lv.${sb.level}")
                                narrate("ဦးပေါ်ဦး", "${sb.type.displayName} အဆင့် ${sb.level} (${tierName(sb.level)}) သို့ မြှင့်တင်ပြီးပါပြီ! ရွှေပြည်တော် ပိုမိုခိုင်ခံ့လာပါပြီ။", 4.5f, null)
                            } else showToast("ရွှေမလုံလောက်ပါ / အမြင့်ဆုံးအဆင့်")
                        }
                        x < sx + 394f -> { movingBuildingId = sb.id; showToast("ရွှေ့မည့်နေရာကို တို့ပါ") }
                        sb.type != BuildingType.HALL -> {
                            gold = min(maxGoldStorage(), gold + sb.type.cost * 0.5f * sb.level)
                            villageBuildings.remove(sb); selectedBuildingId = null; saveProgress(); SoundSynth.coin()
                        }
                    }
                    return true
                }
            }
            when {
                x < 152f -> { modal = "chapters"; SoundSynth.tap() }
                x < 276f -> { modal = "army"; SoundSynth.tap() }
                x > viewW - 154f -> { modal = "shop"; SoundSynth.tap() }
                x > viewW - 274f -> startDefenseTest()
                x > viewW - 392f -> {
                    var sum = 0f
                    var minWait = 999f
                    for (b in villageBuildings) {
                        if (b.type.category == "resource") {
                            if (b.prodTimer <= 0f) {
                                val gained = b.stored.toInt()
                                if (b.type == BuildingType.GOLDMINE) {
                                    gold = min(maxGoldStorage(), gold + b.stored)
                                    goldPop = 1f
                                    floatPopups.add(FloatPopup(b.gx + 0.5f, b.gy + 0.2f, "+$gained", Color.rgb(255, 224, 72), 1.4f, 1.4f))
                                }
                                if (b.type == BuildingType.RICEFIELD) {
                                    rice = min(maxRiceStorage(), rice + b.stored)
                                    ricePop = 1f
                                    floatPopups.add(FloatPopup(b.gx + 0.5f, b.gy + 0.2f, "+$gained", Color.rgb(138, 240, 88), 1.4f, 1.4f))
                                }
                                sum += b.stored; b.stored = 0f; b.prodTimer = 45f
                            } else {
                                minWait = min(minWait, b.prodTimer)
                            }
                        }
                    }
                    if (sum > 0f) {
                        saveProgress(); SoundSynth.coin()
                        showToast("+${sum.toInt()} စုဆောင်းပြီး (နောက်တစ်ကြိမ် 45s စောင့်ပါ)")
                        narrate("ရာဇဝင်ပြောသူ", "ရွှေနဲ့ ဆန်ရိက္ခာ ${sum.toInt()} စုဆောင်းသိမ်းဆည်းပြီးပါပြီ အရှင်!", 3.6f, null)
                    } else if (minWait < 900f) {
                        showToast("အသင့်မဖြစ်သေးပါ • နောက် ${minWait.toInt()}s စောင့်ပါ")
                    }
                }
            }
            return true
        }

        // Battle troop tray
        if ((mode == "scout" || mode == "battle") && y >= viewH - 124f) {
            val types = TroopType.values(); val slotCount = types.size + 1
            val trayW = min(viewW - 40f, 940f); val tx0 = (viewW - trayW) / 2f
            if (x in tx0..(tx0 + trayW)) {
                val idx = ((x - tx0) / (trayW / slotCount)).toInt().coerceIn(0, slotCount - 1)
                if (idx < types.size) { selectedTroop = types[idx]; SoundSynth.tap() }
                else if (mode == "battle" && !rallyUsed && units.isNotEmpty()) {
                    rallyUsed = true; SoundSynth.gong()
                    narrate("ဦးပေါ်ဦး", "ဦးပေါ်ဦးအကြံ! ရဲဘော်တို့ အားအင်ပြည့်ဝစွာ ဆက်လက်ချီတက်ကြ။", 4.5f, R.raw.vo_rally)
                    units.forEach { it.hp = min(it.maxHp, it.hp + it.maxHp * 0.5f); it.buffTimer = 6.5f; burst(it.gx, it.gy, Color.YELLOW, 8) }
                }
            }
            return true
        }

        // World grid tap
        val (gx, gy) = screenToGrid(x, y)
        val tx = floor(gx).toInt(); val ty = floor(gy).toInt()
        if (mode == "village") {
            if (placingType != null && tx in 0 until grid && ty in 0 until grid) {
                if (villageBuildings.none { it.gx == tx && it.gy == ty }) {
                    val t = placingType!!; gold -= t.cost
                    villageBuildings.add(makeBuilding(t, tx, ty, 1))
                    placingType = null; saveProgress(); SoundSynth.build(); burst(tx + 0.5f, ty + 0.5f, Color.YELLOW, 12)
                    shockwaves.add(Shockwave(tx + 0.5f, ty + 0.5f, Color.rgb(255, 224, 90), 0f, 1.85f))
                    floatPopups.add(FloatPopup(tx + 0.5f, ty + 0.2f, "+${t.displayName}", Color.rgb(255, 232, 118), 1.5f, 1.5f))
                    showToast("${t.displayName} ဆောက်လုပ်ပြီး")
                    narrate("ဦးပေါ်ဦး", "${t.displayName} အသစ်ကို အောင်မြင်စွာ တည်ဆောက်ပြီးပါပြီ အရှင်!", 3.8f, null)
                }
                return true
            }
            if (movingBuildingId != null && tx in 0 until grid && ty in 0 until grid) {
                if (villageBuildings.none { it.gx == tx && it.gy == ty }) {
                    villageBuildings.find { it.id == movingBuildingId }?.let { it.gx = tx; it.gy = ty }
                    movingBuildingId = null; saveProgress(); SoundSynth.build()
                }
                return true
            }
            val tappedB = villageBuildings.find { it.gx == tx && it.gy == ty }
            if (tappedB != null && tappedB.type.category == "resource" && tappedB.prodTimer <= 0f) {
                val gained = tappedB.stored.toInt()
                if (tappedB.type == BuildingType.GOLDMINE) {
                    gold = min(maxGoldStorage(), gold + tappedB.stored)
                    goldPop = 1f
                    floatPopups.add(FloatPopup(tappedB.gx + 0.5f, tappedB.gy + 0.2f, "+$gained", Color.rgb(255, 224, 72), 1.4f, 1.4f))
                    burst(tappedB.gx + 0.5f, tappedB.gy + 0.5f, Color.rgb(255, 218, 66), 10)
                } else {
                    rice = min(maxRiceStorage(), rice + tappedB.stored)
                    ricePop = 1f
                    floatPopups.add(FloatPopup(tappedB.gx + 0.5f, tappedB.gy + 0.2f, "+$gained", Color.rgb(138, 240, 88), 1.4f, 1.4f))
                    burst(tappedB.gx + 0.5f, tappedB.gy + 0.5f, Color.rgb(132, 232, 86), 10)
                }
                tappedB.stored = 0f; tappedB.prodTimer = 45f
                saveProgress(); SoundSynth.coin()
                showToast("${tappedB.type.displayName} +$gained စုဆောင်းပြီး!")
                selectedBuildingId = tappedB.id
                return true
            }
            selectedBuildingId = tappedB?.id
            SoundSynth.tap()
        } else if (mode == "scout" || mode == "battle") {
            if (tx in 3..14 && ty in 3..14) { showToast("အပြင်ဘက်ဇုန်တွင်သာ တပ်ချနိုင်သည်"); return true }
            val avail = battleTroops[selectedTroop] ?: 0
            if (avail > 0) {
                if (mode == "scout") {
                    mode = "battle"
                    voice.playBgm(R.raw.bgm_battle)
                    narrate("ရာဇဝင်ပြောသူ", "တိုက်ပွဲစတင်ပါပြီ! ရွှေပြည်တော် ရဲဘော်တို့ ချီတက်ကြ။", 4.0f, R.raw.vo_battle_start)
                }
                battleTroops[selectedTroop] = avail - 1
                deployedCount++
                val tLv = troopLevels[selectedTroop] ?: 1
                val lvHp = selectedTroop.hp * (1f + (tLv - 1) * 0.22f)
                units.add(TroopUnit(uid++, selectedTroop, gx.coerceIn(0f, grid.toFloat()), gy.coerceIn(0f, grid.toFloat()), hp = lvHp, maxHp = lvHp, level = tLv))
                burst(gx, gy, tierColor(tLv), 7)
                shockwaves.add(Shockwave(gx.coerceIn(0f, grid.toFloat()), gy.coerceIn(0f, grid.toFloat()), tierColor(tLv), 0f, 1.05f))
                when (selectedTroop) {
                    TroopType.ELEPHANT -> { SoundSynth.elephant(); narrate("ဦးပေါ်ဦး", "မဟာဆင်တပ်ကြီး ချီတက်ပြီ!", 3.2f, R.raw.vo_elephant) }
                    TroopType.NGATETPYA -> { SoundSynth.tap(); narrate("ငတက်ပြား", "ငတက်ပြား ရတနာသွားသိမ်းတော့မယ်!", 3.0f, R.raw.vo_ngatetpya) }
                    TroopType.FIRECART -> { SoundSynth.rocket(); voice.speak("မီးရထားကြီး စတင်ပစ်လွှတ်ပြီ!", true) }
                    TroopType.SWORDSMAN -> { SoundSynth.tap(); voice.speak("ဓားသမားများ ရှေ့တန်းမှ ချီတက်ကြ!", false) }
                    TroopType.ARCHER -> { SoundSynth.tap(); voice.speak("လေးသမားများ ပစ်ခတ်ကြ!", false) }
                    TroopType.SPEARMAN -> { SoundSynth.tap(); voice.speak("လှံသမားများ စစ်တန်းညီညာ ချီတက်ကြ!", false) }
                    TroopType.HEALER -> { SoundSynth.tap(); voice.speak("နတ်သမီး သမားတော် ရဲဘော်တို့ကို ကုသပေးနေပါပြီ။", true) }
                }
            } else {
                showToast("ဤတပ်သား ကုန်သွားပါပြီ")
            }
        }
        return true
    }
}
