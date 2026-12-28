package com.shwepyitaw.clash

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.*
import kotlin.random.Random

class GameView(
    context: Context,
    private val voice: BurmeseVoice
) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private val grid = 12
    private var running = false
    private var thread: Thread? = null

    // CoC Resources & Economy
    private var gold = 650f
    private var rice = 580f
    private var gems = 120
    private var totalStars = 0
    private var trophies = 120
    private var deployedCount = 0
    private var campBest = IntArray(Camps.ALL.size) { 0 }
    private val claimedMissions = mutableSetOf<String>()
    private var uid = 1

    // Modes: village | scout | battle | defend
    private var mode = "village"
    private var modal: String? = null // null | shop | camps | army | missions | result
    private var battleSpeed = 1
    private var zoom = 1.0f
    private var panX = 0f
    private var panY = 0f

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
                zoom = (zoom * detector.scaleFactor).coerceIn(0.68f, 1.85f)
                recalcCamera()
                return true
            }
        }
    )

    // Pre-battle Army Queue (real CoC style troop counts)
    private val armyCounts = mutableMapOf(
        TroopType.SWORDSMAN to 8,
        TroopType.ARCHER to 6,
        TroopType.NGATETPYA to 4,
        TroopType.FIRECART to 2,
        TroopType.ELEPHANT to 2
    )
    private val battleTroops = mutableMapOf<TroopType, Int>()

    private var placingType: BuildingType? = null
    private var movingBuildingId: Int? = null
    private var selectedBuildingId: Int? = null
    private var selectedTroop: TroopType = TroopType.SWORDSMAN

    private var currentCampIdx = 0
    private var battleTimer = 120f
    private var battlePct = 0
    private var battleStars = 0
    private var hallDestroyed = false
    private var rallyUsed = false
    private var lastResultTitle = ""
    private var lastResultGold = 0
    private var lastResultRice = 0
    private var lastResultTrophies = 0

    private val villageBuildings = mutableListOf<Building>()
    private val battleBuildings = mutableListOf<Building>()
    private val units = mutableListOf<TroopUnit>()
    private val projectiles = mutableListOf<Projectile>()
    private val particles = mutableListOf<Particle>()
    private val shockwaves = mutableListOf<Shockwave>()
    private val floatTexts = mutableListOf<FloatText>()

    private var shakeTime = 0f
    private var shakeMag = 0f
    private var toastText: String? = null
    private var toastTimer = 0f

    private val palms = listOf(
        Palm(-1.3f, 0.8f, 1.05f, 0.2f), Palm(-1.4f, 5.2f, 1.2f, 1.4f),
        Palm(-1.1f, 9.8f, 0.98f, 2.3f), Palm(1.2f, -1.3f, 1.08f, 0.9f),
        Palm(6.0f, -1.4f, 0.95f, 3.1f), Palm(10.8f, -1.2f, 1.12f, 4.2f),
        Palm(13.1f, 2.2f, 1.02f, 1.9f), Palm(13.2f, 7.6f, 1.2f, 2.8f),
        Palm(12.8f, 11.4f, 0.96f, 5.0f), Palm(3.0f, 13.1f, 1.08f, 0.5f),
        Palm(8.4f, 13.2f, 1.04f, 3.6f)
    )

    private val lotuses = listOf(
        Lotus(-1.9f, 3.0f, 0.1f, true), Lotus(-1.7f, 7.8f, 1.7f, false),
        Lotus(3.6f, -1.9f, 2.4f, true), Lotus(8.8f, -1.8f, 3.9f, true),
        Lotus(13.8f, 4.8f, 0.8f, true), Lotus(13.5f, 9.6f, 4.4f, false),
        Lotus(1.2f, 13.6f, 2.9f, true), Lotus(6.4f, 13.7f, 5.2f, true)
    )

    private var viewW = 1080f
    private var viewH = 1920f
    private var tileW = 86f
    private var tileH = 43f
    private var originX = 540f
    private var originY = 420f
    private var animTime = 0f

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.DEFAULT_BOLD
    }
    private val sprPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val hitFilter = PorterDuffColorFilter(Color.argb(145, 255, 245, 200), PorterDuff.Mode.SRC_ATOP)
    private val dstRect = RectF()

    private val buildingSprites: Map<BuildingType, Bitmap> by lazy {
        mapOf(
            BuildingType.HALL to BitmapFactory.decodeResource(resources, R.drawable.spr_hall),
            BuildingType.GOLDMINE to BitmapFactory.decodeResource(resources, R.drawable.spr_goldmine),
            BuildingType.RICEFIELD to BitmapFactory.decodeResource(resources, R.drawable.spr_ricefield),
            BuildingType.CANNON to BitmapFactory.decodeResource(resources, R.drawable.spr_cannon),
            BuildingType.TOWER to BitmapFactory.decodeResource(resources, R.drawable.spr_tower),
            BuildingType.PAGODA to BitmapFactory.decodeResource(resources, R.drawable.spr_pagoda),
            BuildingType.WALL to BitmapFactory.decodeResource(resources, R.drawable.spr_wall)
        )
    }

    private val troopSprites: Map<TroopType, Bitmap> by lazy {
        mapOf(
            TroopType.SWORDSMAN to BitmapFactory.decodeResource(resources, R.drawable.spr_swordsman),
            TroopType.ARCHER to BitmapFactory.decodeResource(resources, R.drawable.spr_archer),
            TroopType.NGATETPYA to BitmapFactory.decodeResource(resources, R.drawable.spr_ngatetpya),
            TroopType.FIRECART to BitmapFactory.decodeResource(resources, R.drawable.spr_firecart),
            TroopType.ELEPHANT to BitmapFactory.decodeResource(resources, R.drawable.spr_elephant)
        )
    }

    init {
        holder.addCallback(this)
        isFocusable = true
        val saved = SaveManager.load(context)
        if (saved != null) {
            gold = saved.gold
            rice = saved.rice
            totalStars = saved.totalStars
            deployedCount = saved.deployedCount
            campBest = saved.campBest
            claimedMissions.addAll(saved.claimedMissions)
            villageBuildings.addAll(saved.buildings)
            uid = (villageBuildings.maxOfOrNull { it.id } ?: 0) + 10
        } else {
            initDefaultVillage()
        }
        trophies = 120 + totalStars * 18
    }

    private fun maxGoldStorage(): Float = 1500f + hallLevel() * 1200f
    private fun maxRiceStorage(): Float = 1400f + hallLevel() * 1000f

    private fun saveProgress() {
        SaveManager.save(context, gold, rice, totalStars, deployedCount, campBest, claimedMissions, villageBuildings)
    }

    private fun makeBuilding(type: BuildingType, gx: Int, gy: Int, level: Int = 1): Building {
        val maxHp = type.baseHp + (level - 1) * type.hpPerLv
        return Building(
            uid++, type, gx, gy, level, maxHp, maxHp,
            stored = if (type.category == "resource") 60f else 0f
        )
    }

    private fun initDefaultVillage() {
        villageBuildings.clear()
        // Authentic CoC central fortress layout on 12x12 grid
        villageBuildings.add(makeBuilding(BuildingType.HALL, 5, 5, 1))
        villageBuildings.add(makeBuilding(BuildingType.CANNON, 4, 6, 1))
        villageBuildings.add(makeBuilding(BuildingType.TOWER, 6, 4, 1))
        villageBuildings.add(makeBuilding(BuildingType.PAGODA, 6, 6, 1))
        villageBuildings.add(makeBuilding(BuildingType.GOLDMINE, 2, 5, 1))
        villageBuildings.add(makeBuilding(BuildingType.GOLDMINE, 8, 5, 1))
        villageBuildings.add(makeBuilding(BuildingType.RICEFIELD, 5, 2, 1))
        villageBuildings.add(makeBuilding(BuildingType.RICEFIELD, 5, 8, 1))
        // Fortress wall ring
        val walls = listOf(4 to 4, 5 to 4, 6 to 4, 7 to 4, 4 to 7, 5 to 7, 6 to 7, 7 to 7, 4 to 5, 7 to 5, 7 to 6)
        walls.forEach { (wx, wy) ->
            if (villageBuildings.none { it.gx == wx && it.gy == wy }) {
                villageBuildings.add(makeBuilding(BuildingType.WALL, wx, wy, 1))
            }
        }
    }

    private fun showToast(msg: String) {
        toastText = msg
        toastTimer = 2.4f
    }

    private fun hallLevel(): Int = villageBuildings.find { it.type == BuildingType.HALL }?.level ?: 1

    private fun missionProgress(m: MissionDef): Int = when (m.id) {
        "m_hall2" -> hallLevel()
        "m_mines" -> villageBuildings.count { it.type == BuildingType.GOLDMINE }
        "m_star3", "m_star9" -> totalStars
        "m_deploy" -> deployedCount
        else -> 0
    }

    private fun enterScout(idx: Int) {
        currentCampIdx = ((idx % Camps.ALL.size) + Camps.ALL.size) % Camps.ALL.size
        val camp = Camps.ALL[currentCampIdx]
        mode = "scout"
        modal = null
        battleSpeed = 1
        battleTimer = 120f
        battlePct = 0
        battleStars = 0
        hallDestroyed = false
        rallyUsed = false
        selectedBuildingId = null
        placingType = null
        movingBuildingId = null
        panX = 0f; panY = 0f; zoom = 0.96f; recalcCamera()
        units.clear(); projectiles.clear(); shockwaves.clear()
        battleBuildings.clear()
        // Offset preset camps by (+1,+1) so they sit centered inside 12x12 grid
        camp.layout.forEach {
            battleBuildings.add(makeBuilding(it.first, (it.second.first + 1).coerceIn(1, grid - 2), (it.second.second + 1).coerceIn(1, grid - 2), it.third))
        }
        // Snapshot trained army counts into battle deck
        battleTroops.clear()
        TroopType.values().forEach { t ->
            battleTroops[t] = armyCounts[t] ?: 0
        }
        SoundSynth.gong()
        voice.speak("${camp.name} ကို စစ်ဆေးနေသည်၊ တိုက်ခိုက်ရန် အသင့်ဖြစ်ပြီ", true)
        showToast("တပ်ချလိုက်တာနဲ့ တိုက်ပွဲစတင်ပါမည်")
    }

    private fun startDefenseTest() {
        mode = "defend"
        modal = null
        battleSpeed = 1
        battleTimer = 45f
        battlePct = 0
        battleStars = 0
        hallDestroyed = false
        rallyUsed = true
        selectedBuildingId = null
        panX = 0f; panY = 0f; zoom = 0.96f; recalcCamera()
        units.clear(); projectiles.clear(); shockwaves.clear()
        battleBuildings.clear()
        villageBuildings.forEach { battleBuildings.add(makeBuilding(it.type, it.gx, it.gy, it.level)) }
        val wave = listOf(
            TroopType.SWORDSMAN, TroopType.SWORDSMAN, TroopType.ARCHER,
            TroopType.NGATETPYA, TroopType.ELEPHANT, TroopType.FIRECART, TroopType.ARCHER, TroopType.SWORDSMAN
        )
        wave.forEachIndexed { i, t ->
            val side = i % 4
            val (gx, gy) = when (side) {
                0 -> (1.5f + (i * 1.9f) % 9f) to 0.3f
                1 -> 11.7f to (1.5f + (i * 1.7f) % 9f)
                2 -> (1.5f + (i * 1.8f) % 9f) to 11.7f
                else -> 0.3f to (1.5f + (i * 1.6f) % 9f)
            }
            units.add(TroopUnit(uid++, t, gx, gy, t.hp * 0.85f, t.hp * 0.85f, timer = 0.4f))
        }
        SoundSynth.gong()
        voice.speak("ရန်သူတပ်လှိုင်း ဝင်ရောက်လာပြီ! ကာကွယ်ကြ", true)
        showToast("ကျေးရွာကာကွယ်ရေး စမ်းသပ်နေသည်")
    }

    private fun activeBuildings(): MutableList<Building> =
        if (mode == "scout" || mode == "battle" || mode == "defend") battleBuildings else villageBuildings

    override fun surfaceCreated(holder: SurfaceHolder) {
        running = true
        thread = Thread(this)
        thread?.start()
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        viewW = width.toFloat()
        viewH = height.toFloat()
        recalcCamera()
    }

    private fun recalcCamera() {
        val usableW = viewW * 0.96f
        val usableH = (viewH - 340f) * 0.84f
        val baseTW = min(usableW / grid, (usableH / grid) * 2f).coerceAtLeast(44f)
        tileW = baseTW * zoom
        tileH = tileW / 2f
        originX = viewW / 2f + panX
        originY = (viewH - grid * tileH) / 2f - 28f + panY
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        running = false
        try { thread?.join(500) } catch (_: InterruptedException) {}
    }

    override fun run() {
        var lastNs = System.nanoTime()
        while (running) {
            val nowNs = System.nanoTime()
            val dt = ((nowNs - lastNs) / 1_000_000_000f).coerceIn(0.001f, 0.05f)
            lastNs = nowNs
            update(dt)
            val c = holder.lockCanvas()
            if (c != null) {
                try { drawGame(c) } finally { holder.unlockCanvasAndPost(c) }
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
        if (toastTimer > 0f) toastTimer -= rawDt
        if (shakeTime > 0f) shakeTime = max(0f, shakeTime - rawDt)

        val dt = if (mode == "battle" || mode == "defend") rawDt * battleSpeed else rawDt

        if (mode == "village") {
            for (b in villageBuildings) {
                if (b.type.category == "resource") {
                    b.stored = min(220f + b.level * 120f, b.stored + (8f + b.level * 3.5f) * rawDt)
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
                            if (ob.id != b.id && ob.hp < ob.maxHp && hypot((ob.gx - b.gx).toFloat(), (ob.gy - b.gy).toFloat()) <= 2.9f) {
                                ob.hp = min(ob.maxHp, ob.hp + 18f + b.level * 8f)
                                burst(ob.gx + 0.5f, ob.gy + 0.5f, Color.rgb(255, 232, 120), 3)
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
                u.phase += dt * if (u.buffTimer > 0f) 11.5f else 7.5f
                if (u.buffTimer > 0f) u.buffTimer -= dt
                if (u.hitFlash > 0f) u.hitFlash -= dt * 4f
                if (u.swing > 0f) u.swing -= dt * 4.5f
                if (u.timer > 0f) u.timer -= dt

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
                val dx = target.gx + 0.5f - u.gx
                val dy = target.gy + 0.5f - u.gy
                val dist = hypot(dx, dy).coerceAtLeast(0.01f)
                u.facing = if (dx - dy >= 0f) 1f else -1f

                if (dist > u.type.range) {
                    val spd = u.type.speed * if (u.buffTimer > 0f) 1.4f else 1f
                    u.gx += (dx / dist) * spd * dt
                    u.gy += (dy / dist) * spd * dt
                } else if (u.timer <= 0f) {
                    u.timer = u.type.attackCd / if (u.buffTimer > 0f) 1.3f else 1f
                    u.swing = 1f
                    val dmg = u.type.dmg * if (target.type.category == "resource") u.type.resMult else 1f
                    when (u.type) {
                        TroopType.ARCHER -> {
                            SoundSynth.arrow()
                            projectiles.add(Projectile("arrow", u.gx, u.gy, target.gx + 0.5f, target.gy + 0.5f, 0f, 0.2f, dmg, true, target.id))
                        }
                        TroopType.FIRECART -> {
                            SoundSynth.rocket()
                            burst(u.gx, u.gy, Color.GRAY, 4, true)
                            projectiles.add(Projectile("rocket", u.gx, u.gy, target.gx + 0.5f, target.gy + 0.5f, 0f, 0.32f, dmg, true, target.id, u.type.splash))
                        }
                        else -> {
                            damageBuilding(target, dmg, u.type == TroopType.ELEPHANT)
                            if (u.type == TroopType.ELEPHANT) {
                                SoundSynth.elephant()
                                shakeTime = 0.14f; shakeMag = 9f
                                shockwaves.add(Shockwave(target.gx + 0.5f, target.gy + 0.5f, Color.rgb(220, 185, 130), 0f, 1.3f))
                            } else {
                                SoundSynth.sword()
                            }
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
                                shockwaves.add(Shockwave(tb.gx + 0.5f, tb.gy + 0.5f, Color.rgb(255, 145, 45), 0f, 1.35f))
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
                shockwaves.add(Shockwave(b.gx + 0.5f, b.gy + 0.5f, Color.rgb(255, 215, 75), 0f, 3.0f))
                floatTexts.add(FloatText(b.gx + 0.5f, b.gy + 0.5f, "နန်းတော်ကျပြီ! ⭐", Color.YELLOW))
                voice.speak("ရွှေနန်းတော် ကျပြီ!", true)
            }
        }
    }

    private fun finishBattle() {
        if (mode == "defend") {
            val defended = !hallDestroyed && battlePct < 50
            lastResultTitle = if (defended) "🛡 ကာကွယ်နိုင်ပါပြီ!" else "⚠ ခံတပ်အားဖြည့်ပါ"
            lastResultGold = if (defended) 160 else 50
            lastResultRice = if (defended) 120 else 40
            lastResultTrophies = if (defended) 12 else -6
            gold = min(maxGoldStorage(), gold + lastResultGold)
            rice = min(maxRiceStorage(), rice + lastResultRice)
            trophies = (trophies + lastResultTrophies).coerceAtLeast(0)
            battleStars = if (defended) 3 else 1
            voice.speak(if (defended) "ကျေးရွာကို အောင်မြင်စွာ ကာကွယ်နိုင်ပါပြီ" else "ခံတပ်ကို ပြန်လည်အားဖြည့်ပါ", true)
        } else {
            val camp = Camps.ALL[currentCampIdx]
            lastResultGold = (camp.goldLoot * (battlePct / 100f)).toInt()
            lastResultRice = (camp.riceLoot * (battlePct / 100f)).toInt()
            lastResultTrophies = if (battleStars >= 1) battleStars * 10 else -8
            gold = min(maxGoldStorage(), gold + lastResultGold)
            rice = min(maxRiceStorage(), rice + lastResultRice)
            trophies = (trophies + lastResultTrophies).coerceAtLeast(0)
            val prev = campBest[currentCampIdx]
            if (battleStars > prev) {
                totalStars += (battleStars - prev)
                campBest[currentCampIdx] = battleStars
            }
            lastResultTitle = if (battleStars >= 1) "🎉 အောင်ပွဲ!" else "💪 ထပ်ကြိုးစားပါ"
            voice.speak(if (battleStars >= 1) "အောင်မြင်ပါပြီ! ရွှေနဲ့စပါးများ ရရှိပါပြီ" else "နောက်တစ်ကြိမ် ထပ်မံကြိုးစားကြစို့", true)
        }
        saveProgress()
        SoundSynth.gong()
        modal = "result"
    }

    private fun drawDiamond(c: Canvas, cx: Float, cy: Float, w: Float, h: Float, fill: Int, stroke: Int? = null, sw: Float = 2f) {
        val path = Path().apply {
            moveTo(cx, cy - h / 2f); lineTo(cx + w / 2f, cy)
            lineTo(cx, cy + h / 2f); lineTo(cx - w / 2f, cy); close()
        }
        paint.style = Paint.Style.FILL; paint.color = fill; c.drawPath(path, paint)
        if (stroke != null) { strokePaint.strokeWidth = sw; strokePaint.color = stroke; c.drawPath(path, strokePaint) }
    }

    private fun drawPalm(c: Canvas, p: Palm) {
        val (px, py) = gridToScreen(p.gx, p.gy)
        val sway = sin(animTime * 1.4f + p.phase) * 7f
        val h = tileW * 0.92f * p.scale
        strokePaint.color = Color.rgb(104, 68, 38)
        strokePaint.strokeWidth = max(6f, tileW * 0.085f * p.scale)
        c.drawPath(Path().apply { moveTo(px, py); quadTo(px + sway * 0.4f, py - h * 0.55f, px + sway, py - h) }, strokePaint)
        val tx = px + sway; val ty = py - h
        for (i in 0 until 7) {
            val a = (i / 7f) * 6.283f + sin(animTime + p.phase) * 0.06f
            val fx = tx + cos(a) * tileW * 0.36f * p.scale
            val fy = ty + sin(a) * tileW * 0.2f * p.scale + 5f
            strokePaint.color = if (i % 2 == 0) Color.rgb(42, 122, 58) else Color.rgb(70, 162, 82)
            strokePaint.strokeWidth = max(5f, tileW * 0.07f * p.scale)
            c.drawPath(Path().apply { moveTo(tx, ty); quadTo((tx + fx) / 2f, (ty + fy) / 2f - 10f, fx, fy) }, strokePaint)
        }
    }

    private fun drawLotus(c: Canvas, l: Lotus) {
        val (px, py) = gridToScreen(l.gx, l.gy)
        val bob = sin(animTime * 1.5f + l.phase) * 3f
        val r = max(10f, tileW * 0.14f)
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
        paint.color = Color.argb(80, 10, 22, 12)
        c.drawOval(px - tileW * 0.48f, py - tileH * 0.36f, px + tileW * 0.48f, py + tileH * 0.56f, paint)

        if (b.type == BuildingType.PAGODA) {
            paint.color = Color.argb((46 + sin(animTime * 2.8f + b.id) * 22).toInt(), 255, 224, 96)
            c.drawCircle(px, py - tileW * 0.62f, tileW * 0.55f, paint)
        }
        val bmp = buildingSprites[b.type]
        if (bmp != null) {
            val scaleMult = when (b.type) {
                BuildingType.HALL -> 1.5f; BuildingType.PAGODA -> 1.38f; BuildingType.TOWER -> 1.24f
                BuildingType.CANNON -> 1.22f; BuildingType.GOLDMINE -> 1.2f; BuildingType.RICEFIELD -> 1.24f
                BuildingType.WALL -> 1.04f
            }
            val w = tileW * scaleMult * (1f + b.recoil * 0.08f)
            val h = w * (bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f))
            val footY = py + tileH * (if (b.type == BuildingType.WALL) 0.52f else 0.58f)
            dstRect.set(px - w / 2f, footY - h, px + w / 2f, footY)
            sprPaint.colorFilter = if (b.hitFlash > 0.1f) hitFilter else null
            c.drawBitmap(bmp, null, dstRect, sprPaint)
            sprPaint.colorFilter = null
        }
        if (mode == "village" && b.level > 1 && b.type != BuildingType.WALL) {
            val bx = px + tileW * 0.34f; val by = py - tileW * 0.58f
            paint.color = Color.rgb(61, 28, 12); c.drawCircle(bx, by, 17f, paint)
            strokePaint.color = Color.rgb(245, 184, 46); strokePaint.strokeWidth = 3f; c.drawCircle(bx, by, 17f, strokePaint)
            textPaint.color = Color.rgb(255, 243, 196); textPaint.textSize = 20f
            c.drawText("${b.level}", bx, by + 7f, textPaint)
        }
        if (mode == "village" && b.type.category == "resource" && b.stored >= 20f) {
            val by = py - tileW * 0.92f + sin(animTime * 3.5f + b.id) * 7f
            paint.color = Color.rgb(255, 246, 224); c.drawCircle(px, by, 24f, paint)
            strokePaint.color = if (b.type == BuildingType.GOLDMINE) Color.rgb(216, 144, 8) else Color.rgb(58, 140, 34)
            strokePaint.strokeWidth = 3.5f; c.drawCircle(px, by, 24f, strokePaint)
            textPaint.textSize = 25f; textPaint.color = Color.BLACK
            c.drawText(if (b.type == BuildingType.GOLDMINE) "🪙" else "🌾", px, by + 9f, textPaint)
        }
        if (b.hp < b.maxHp) {
            val bw = tileW * 0.72f; val bx = px - bw / 2f; val by = py - tileW * 1.02f
            paint.color = Color.argb(195, 0, 0, 0); c.drawRect(bx - 2f, by - 2f, bx + bw + 2f, by + 11f, paint)
            val ratio = (b.hp / b.maxHp).coerceIn(0f, 1f)
            paint.color = if (ratio > 0.5f) Color.rgb(88, 215, 88) else if (ratio > 0.25f) Color.rgb(245, 184, 46) else Color.rgb(224, 60, 40)
            c.drawRect(bx, by, bx + bw * ratio, by + 9f, paint)
        }
    }

    private fun drawUnit(c: Canvas, u: TroopUnit) {
        val (px, py) = gridToScreen(u.gx, u.gy)
        val bob = abs(sin(u.phase)) * (if (u.type == TroopType.ELEPHANT) 5f else 8f)
        val size = tileW * when (u.type) { TroopType.ELEPHANT -> 1.2f; TroopType.FIRECART -> 0.94f; else -> 0.74f }
        paint.color = Color.argb(85, 0, 0, 0)
        c.drawOval(px - size * 0.36f, py - size * 0.12f, px + size * 0.36f, py + size * 0.16f, paint)
        if (u.buffTimer > 0f) {
            strokePaint.color = Color.rgb(255, 224, 90); strokePaint.strokeWidth = 4f
            c.drawOval(px - size * 0.48f, py - size * 0.18f, px + size * 0.48f, py + size * 0.22f, strokePaint)
        }
        val bmp = troopSprites[u.type]
        if (bmp != null) {
            c.save()
            c.translate(px + u.swing * 6f * u.facing, py - bob)
            if (u.facing < 0f) c.scale(-1f, 1f)
            val h = size * (bmp.height.toFloat() / bmp.width.toFloat().coerceAtLeast(1f))
            dstRect.set(-size / 2f, -h + size * 0.12f, size / 2f, size * 0.12f)
            sprPaint.colorFilter = if (u.hitFlash > 0.1f) hitFilter else null
            c.drawBitmap(bmp, null, dstRect, sprPaint)
            sprPaint.colorFilter = null
            c.restore()
        }
        if (u.hp < u.maxHp) {
            val bw = max(36f, size * 0.7f); val bx = px - bw / 2f; val by = py - size * 0.95f
            paint.color = Color.argb(190, 0, 0, 0); c.drawRect(bx, by, bx + bw, by + 7f, paint)
            val ratio = (u.hp / u.maxHp).coerceIn(0f, 1f)
            paint.color = if (mode == "defend") Color.rgb(255, 85, 68) else Color.rgb(98, 224, 86)
            c.drawRect(bx, by, bx + bw * ratio, by + 7f, paint)
        }
    }

    private fun drawResourceBar(c: Canvas, rightX: Float, y: Float, w: Float, h: Float, ratio: Float, fillColor: Int, icon: String, valueText: String) {
        val leftX = rightX - w
        paint.style = Paint.Style.FILL; paint.color = Color.argb(215, 22, 16, 12)
        c.drawRoundRect(leftX, y, rightX, y + h, h / 2f, h / 2f, paint)
        val fillW = (w - 8f) * ratio.coerceIn(0f, 1f)
        if (fillW > 2f) {
            paint.color = fillColor
            c.drawRoundRect(leftX + 4f, y + 4f, leftX + 4f + fillW, y + h - 4f, h / 2f, h / 2f, paint)
        }
        strokePaint.color = Color.rgb(245, 200, 72); strokePaint.strokeWidth = 2.5f
        c.drawRoundRect(leftX, y, rightX, y + h, h / 2f, h / 2f, strokePaint)
        textPaint.color = Color.WHITE; textPaint.textSize = 23f
        c.drawText(valueText, leftX + w * 0.44f, y + h * 0.68f, textPaint)
        textPaint.textSize = 28f
        c.drawText(icon, rightX - 24f, y + h * 0.72f, textPaint)
    }

    private fun drawGame(c: Canvas) {
        c.save()
        if (shakeTime > 0f) c.translate((Random.nextFloat() - 0.5f) * shakeMag * 2f, (Random.nextFloat() - 0.5f) * shakeMag * 2f)
        // Lush emerald river/forest backdrop
        c.drawColor(Color.rgb(28, 92, 54))

        // Earth cliff embankment
        val left = gridToScreen(0f, grid.toFloat())
        val right = gridToScreen(grid.toFloat(), 0f)
        val bottom = gridToScreen(grid.toFloat(), grid.toFloat())
        val cliffH = tileW * 0.5f
        paint.color = Color.rgb(104, 68, 36)
        c.drawPath(Path().apply { moveTo(left.first, left.second); lineTo(bottom.first, bottom.second); lineTo(bottom.first, bottom.second + cliffH); lineTo(left.first, left.second + cliffH); close() }, paint)
        paint.color = Color.rgb(74, 46, 24)
        c.drawPath(Path().apply { moveTo(right.first, right.second); lineTo(bottom.first, bottom.second); lineTo(bottom.first, bottom.second + cliffH); lineTo(right.first, right.second + cliffH); close() }, paint)

        lotuses.filter { it.gx + it.gy < grid }.forEach { drawLotus(c, it) }

        for (gy in 0 until grid) {
            for (gx in 0 until grid) {
                val (px, py) = gridToScreen(gx + 0.5f, gy + 0.5f)
                val even = (gx + gy) % 2 == 0
                val isPath = (gx == 5 || gy == 5) && gx in 2..9 && gy in 2..9
                val fill = if (isPath) (if (even) Color.rgb(204, 172, 114) else Color.rgb(190, 156, 98))
                    else (if (even) Color.rgb(104, 176, 74) else Color.rgb(92, 162, 64))
                drawDiamond(c, px, py, tileW, tileH, fill, Color.argb(18, 255, 255, 255), 1.5f)
            }
        }

        if (mode == "scout" || mode == "battle") {
            val t = gridToScreen(2f, 2f); val r = gridToScreen(10f, 2f)
            val b = gridToScreen(10f, 10f); val l = gridToScreen(2f, 10f)
            strokePaint.color = Color.argb(200, 255, 105, 75); strokePaint.strokeWidth = 3.5f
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

        palms.filter { it.gx + it.gy < grid }.forEach { drawPalm(c, it) }
        activeBuildings().sortedBy { it.gx + it.gy }.forEach { drawBuilding(c, it) }
        units.forEach { drawUnit(c, it) }
        palms.filter { it.gx + it.gy >= grid }.forEach { drawPalm(c, it) }
        lotuses.filter { it.gx + it.gy >= grid }.forEach { drawLotus(c, it) }

        projectiles.forEach { pr ->
            val (sx, sy) = gridToScreen(pr.sx, pr.sy); val (tx, ty) = gridToScreen(pr.tx, pr.ty)
            val x = sx + (tx - sx) * pr.t; val y = sy + (ty - sy) * pr.t - sin(pr.t * PI.toFloat()) * 48f
            paint.color = when (pr.kind) { "cannon" -> Color.DKGRAY; "rocket" -> Color.rgb(255, 110, 30); else -> Color.YELLOW }
            c.drawCircle(x, y, 8.5f, paint)
        }
        particles.forEach { pt ->
            val (px, py) = gridToScreen(pt.gx, pt.gy)
            paint.color = pt.color
            paint.alpha = ((pt.life / pt.maxLife) * (if (pt.isSmoke) 120 else 255)).toInt().coerceIn(0, 255)
            c.drawCircle(px, py - pt.z, pt.r, paint)
        }
        paint.alpha = 255

        // === Authentic CoC Top HUD ===
        if (mode == "village") {
            // Left: Trophy + Builder + Mute badges
            drawButton(c, 18f, 26f, 178f, 52f, Color.argb(225, 48, 30, 14), "🏆 $trophies")
            drawButton(c, 18f, 88f, 178f, 50f, Color.argb(225, 42, 62, 78), "👷 2/2 • Lv.${hallLevel()}")
            drawButton(c, 208f, 26f, 64f, 52f, Color.argb(225, 68, 38, 18), if (SoundSynth.muted) "🔇" else "🔊")
            drawButton(c, 208f, 88f, 64f, 50f, Color.argb(225, 86, 48, 18), "📜")

            // Right: Glossy Gold / Rice / Gems bars
            val barW = min(310f, viewW * 0.42f)
            drawResourceBar(c, viewW - 18f, 24f, barW, 44f, gold / maxGoldStorage(), Color.rgb(238, 178, 24), "🪙", "${gold.toInt()}")
            drawResourceBar(c, viewW - 18f, 76f, barW, 44f, rice / maxRiceStorage(), Color.rgb(104, 198, 52), "🌾", "${rice.toInt()}")
            drawResourceBar(c, viewW - 18f, 128f, barW * 0.72f, 38f, 1f, Color.rgb(52, 168, 118), "💎", "$gems")
        } else {
            val camp = Camps.ALL[currentCampIdx]
            paint.color = Color.argb(225, 58, 24, 14)
            c.drawRoundRect(16f, 24f, viewW - 16f, 112f, 28f, 28f, paint)
            strokePaint.color = Color.rgb(245, 184, 46); strokePaint.strokeWidth = 3f
            c.drawRoundRect(16f, 24f, viewW - 16f, 112f, 28f, 28f, strokePaint)
            textPaint.color = Color.rgb(255, 234, 145); textPaint.textSize = 30f
            val title = if (mode == "scout") "🔍 ${camp.name} • 🪙${camp.goldLoot} 🌾${camp.riceLoot}"
                else "${if (mode == "defend") "🛡 ကာကွယ်" else camp.name} • ${battlePct}% • ${battleTimer.toInt()}s • ${battleSpeed}x"
            c.drawText(title, viewW / 2f, 68f, textPaint)
            textPaint.textSize = 26f
            c.drawText("⭐".repeat(battleStars) + "☆".repeat(3 - battleStars), viewW / 2f, 102f, textPaint)
        }

        // Toast
        if (toastTimer > 0f && toastText != null) {
            paint.color = Color.argb(232, 34, 18, 8)
            c.drawRoundRect(viewW * 0.1f, 186f, viewW * 0.9f, 246f, 30f, 30f, paint)
            textPaint.color = Color.WHITE; textPaint.textSize = 25f
            c.drawText(toastText!!, viewW / 2f, 224f, textPaint)
        }

        // === Authentic CoC Bottom Dock ===
        val by = viewH - 148f
        if (mode == "village") {
            // Left: Red glossy Attack! + Army Train
            drawButton(c, 18f, by - 4f, 188f, 122f, Color.rgb(186, 36, 26), "⚔\nတိုက်ခိုက်!")
            drawButton(c, 218f, by + 18f, 144f, 96f, Color.rgb(42, 118, 152), "🏕 တပ်စု\n(${armyCounts.values.sum()})")
            // Right: Collect + Defend + Shop
            drawButton(c, viewW - 350f, by + 18f, 118f, 96f, Color.rgb(38, 134, 78), "💰\nစု")
            drawButton(c, viewW - 222f, by + 18f, 102f, 96f, Color.rgb(92, 66, 138), "🛡\nစမ်း")
            drawButton(c, viewW - 110f, by - 4f, 94f, 122f, Color.rgb(218, 152, 24), "🏗\nဆိုင်")

            if (selectedBuildingId != null) {
                val sb = villageBuildings.find { it.id == selectedBuildingId }
                if (sb != null) {
                    val sy = by - 102f
                    drawButton(c, 20f, sy, viewW * 0.44f, 82f, Color.rgb(218, 152, 24), "⬆ အဆင့်မြှင့် (${sb.type.upgBase * sb.level})")
                    drawButton(c, viewW * 0.47f, sy, viewW * 0.24f, 82f, Color.rgb(66, 98, 140), "⇄ ရွှေ့")
                    if (sb.type != BuildingType.HALL) {
                        drawButton(c, viewW * 0.73f, sy, viewW * 0.24f, 82f, Color.rgb(92, 92, 92), "🗑 ဖျက်")
                    }
                }
            }
        } else if (mode == "scout" || mode == "battle") {
            if (mode == "scout") {
                drawButton(c, 18f, by - 96f, 180f, 80f, Color.rgb(92, 48, 30), "← ပြန်မည်")
                drawButton(c, viewW - 216f, by - 96f, 198f, 80f, Color.rgb(218, 148, 22), "နောက်စခန်း →")
            }
            val types = TroopType.values()
            val slotCount = types.size + 1
            val bw = (viewW - 24f) / slotCount
            types.forEachIndexed { i, t ->
                val bx = 12f + i * bw + 2f; val cardW = bw - 4f
                val leftCount = battleTroops[t] ?: 0
                val isSel = selectedTroop == t && leftCount > 0
                val bg = if (leftCount <= 0) Color.rgb(68, 68, 68) else if (isSel) Color.rgb(235, 178, 38) else Color.rgb(72, 42, 22)
                paint.style = Paint.Style.FILL; paint.color = bg
                c.drawRoundRect(bx, by, bx + cardW, by + 116f, 20f, 20f, paint)
                strokePaint.strokeWidth = if (isSel) 5f else 2.5f
                strokePaint.color = if (isSel) Color.rgb(255, 245, 170) else Color.rgb(212, 162, 62)
                c.drawRoundRect(bx, by, bx + cardW, by + 116f, 20f, 20f, strokePaint)
                val tbmp = troopSprites[t]
                if (tbmp != null) {
                    val iconS = min(cardW - 14f, 60f)
                    dstRect.set(bx + (cardW - iconS) / 2f, by + 6f, bx + (cardW + iconS) / 2f, by + 6f + iconS)
                    c.drawBitmap(tbmp, null, dstRect, sprPaint)
                }
                // CoC count badge
                textPaint.color = Color.WHITE; textPaint.textSize = 20f
                c.drawText("x$leftCount", bx + cardW - 24f, by + 24f, textPaint)
                textPaint.color = Color.WHITE; textPaint.textSize = 18f
                c.drawText(t.displayName, bx + cardW / 2f, by + 94f, textPaint)
            }
            val rBg = if (rallyUsed) Color.DKGRAY else Color.rgb(218, 148, 22)
            drawButton(c, 12f + types.size * bw + 2f, by, bw - 4f, 116f, rBg, "📯 အကြံ\nဦးပေါ်ဦး")
        }

        // Float Texts
        textPaint.textSize = 34f
        floatTexts.forEach { ft ->
            val (px, py) = gridToScreen(ft.gx, ft.gy)
            textPaint.color = ft.color
            c.drawText(ft.text, px, py - (1f - ft.life) * 70f, textPaint)
        }

        if (modal != null) drawModal(c)
        c.restore()
    }

    private fun drawModal(c: Canvas) {
        paint.color = Color.argb(185, 12, 6, 3); c.drawRect(0f, 0f, viewW, viewH, paint)
        val left = viewW * 0.07f; val right = viewW * 0.93f
        val top = viewH * 0.14f; val bottom = viewH * 0.84f
        paint.color = Color.rgb(252, 242, 218); c.drawRoundRect(left, top, right, bottom, 36f, 36f, paint)
        strokePaint.color = Color.rgb(166, 108, 4); strokePaint.strokeWidth = 6f; c.drawRoundRect(left, top, right, bottom, 36f, 36f, strokePaint)
        textPaint.color = Color.rgb(122, 28, 22); textPaint.textSize = 38f

        when (modal) {
            "shop" -> {
                c.drawText("🏗 ဆောက်လုပ်ရေးဆိုင်", viewW / 2f, top + 68f, textPaint)
                val items = listOf(BuildingType.GOLDMINE, BuildingType.RICEFIELD, BuildingType.CANNON, BuildingType.TOWER, BuildingType.PAGODA, BuildingType.WALL)
                items.forEachIndexed { i, t ->
                    val y = top + 112f + i * 114f
                    val bx = left + 26f; val cardW = right - left - 52f
                    drawButton(c, bx, y, cardW, 96f, Color.rgb(94, 52, 28), "      ${t.displayName}  •  🪙 ${t.cost}")
                    buildingSprites[t]?.let { dstRect.set(bx + 16f, y + 10f, bx + 92f, y + 86f); c.drawBitmap(it, null, dstRect, sprPaint) }
                }
            }
            "army" -> {
                c.drawText("🏕 စစ်တပ်စခန်း (လေ့ကျင့်)", viewW / 2f, top + 68f, textPaint)
                TroopType.values().forEachIndexed { i, t ->
                    val y = top + 118f + i * 124f
                    val bx = left + 26f; val cardW = right - left - 52f
                    val cnt = armyCounts[t] ?: 0
                    drawButton(c, bx, y, cardW, 104f, Color.rgb(48, 86, 108), "      ${t.displayName} (x$cnt)  •  +1 🌾${t.cost}")
                    troopSprites[t]?.let { dstRect.set(bx + 16f, y + 14f, bx + 92f, y + 90f); c.drawBitmap(it, null, dstRect, sprPaint) }
                }
            }
            "missions" -> {
                c.drawText("📜 ကျေးရွာတာဝန်များ", viewW / 2f, top + 68f, textPaint)
                Missions.ALL.forEachIndexed { i, m ->
                    val y = top + 118f + i * 124f
                    val cur = missionProgress(m); val claimed = claimedMissions.contains(m.id)
                    val ready = !claimed && cur >= m.goal
                    val bg = if (claimed) Color.GRAY else if (ready) Color.rgb(38, 138, 72) else Color.rgb(94, 62, 34)
                    drawButton(c, left + 26f, y, right - left - 52f, 104f, bg, "${m.title}\n${cur}/${m.goal} • ဆု 🪙${m.goldReward} 🌾${m.riceReward}")
                }
            }
            "result" -> {
                c.drawText(lastResultTitle, viewW / 2f, top + 125f, textPaint)
                textPaint.textSize = 64f
                c.drawText("⭐".repeat(battleStars) + "☆".repeat(3 - battleStars), viewW / 2f, top + 235f, textPaint)
                textPaint.textSize = 36f; textPaint.color = Color.rgb(66, 36, 18)
                c.drawText("ဖျက်ဆီးမှု $battlePct%", viewW / 2f, top + 315f, textPaint)
                c.drawText("🪙 +$lastResultGold    🌾 +$lastResultRice", viewW / 2f, top + 390f, textPaint)
                val tSign = if (lastResultTrophies >= 0) "+$lastResultTrophies" else "$lastResultTrophies"
                c.drawText("🏆 $tSign", viewW / 2f, top + 455f, textPaint)
                drawButton(c, left + 40f, bottom - 150f, right - left - 80f, 104f, Color.rgb(218, 152, 24), "🏰 ကျေးရွာသို့ ပြန်မည်")
                return
            }
        }
        drawButton(c, left + 80f, bottom - 108f, right - left - 160f, 80f, Color.rgb(122, 28, 22), "ပိတ်မည်")
    }

    private fun drawButton(c: Canvas, x: Float, y: Float, w: Float, h: Float, bg: Int, label: String) {
        paint.style = Paint.Style.FILL; paint.color = bg
        c.drawRoundRect(x, y, x + w, y + h, 22f, 22f, paint)
        strokePaint.strokeWidth = 3f; strokePaint.color = Color.rgb(255, 224, 120)
        c.drawRoundRect(x, y, x + w, y + h, 22f, 22f, strokePaint)
        textPaint.color = Color.WHITE
        val lines = label.split("\n")
        textPaint.textSize = if (w < 115f) 21f else 25f
        if (lines.size == 1) c.drawText(label, x + w / 2f, y + h / 2f + 9f, textPaint)
        else {
            c.drawText(lines[0], x + w / 2f, y + h / 2f - 6f, textPaint)
            c.drawText(lines[1], x + w / 2f, y + h / 2f + 26f, textPaint)
        }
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
                    panX = (panX + (x - lastDragX)).coerceIn(-viewW * 0.5f, viewW * 0.5f)
                    panY = (panY + (y - lastDragY)).coerceIn(-viewH * 0.45f, viewH * 0.45f)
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

    private fun handleTap(x: Float, y: Float): Boolean {
        if (modal != null) {
            val left = viewW * 0.07f; val right = viewW * 0.93f
            val top = viewH * 0.14f; val bottom = viewH * 0.84f
            if (modal == "result" && y in (bottom - 160f)..(bottom - 30f)) {
                mode = "village"; modal = null; units.clear(); projectiles.clear(); panX = 0f; panY = 0f; zoom = 1f; recalcCamera()
                SoundSynth.tap(); return true
            }
            if (y in (bottom - 118f)..(bottom - 20f)) { modal = null; SoundSynth.tap(); return true }
            when (modal) {
                "shop" -> {
                    val items = listOf(BuildingType.GOLDMINE, BuildingType.RICEFIELD, BuildingType.CANNON, BuildingType.TOWER, BuildingType.PAGODA, BuildingType.WALL)
                    items.forEachIndexed { i, t ->
                        val iy = top + 112f + i * 114f
                        if (y in iy..(iy + 96f)) {
                            if (gold >= t.cost && villageBuildings.count { it.type == t } < t.maxCount) {
                                placingType = t; modal = null; showToast("${t.displayName} ချမည့်နေရာကို တို့ပါ")
                            } else showToast("ရွှေမလုံလောက်ပါ / အများဆုံးရောက်ပြီ")
                            SoundSynth.tap(); return true
                        }
                    }
                }
                "army" -> {
                    TroopType.values().forEachIndexed { i, t ->
                        val iy = top + 118f + i * 124f
                        if (y in iy..(iy + 104f)) {
                            if (rice >= t.cost) {
                                rice -= t.cost
                                armyCounts[t] = (armyCounts[t] ?: 0) + 1
                                SoundSynth.tap(); saveProgress()
                            } else showToast("စပါး မလုံလောက်ပါ")
                            return true
                        }
                    }
                }
                "missions" -> {
                    Missions.ALL.forEachIndexed { i, m ->
                        val iy = top + 118f + i * 124f
                        if (y in iy..(iy + 104f)) {
                            if (!claimedMissions.contains(m.id) && missionProgress(m) >= m.goal) {
                                claimedMissions.add(m.id)
                                gold = min(maxGoldStorage(), gold + m.goldReward)
                                rice = min(maxRiceStorage(), rice + m.riceReward)
                                saveProgress(); SoundSynth.coin(); voice.speak("ဆုကြေးများ ရရှိပါပြီ", true)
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
            if (x in 208f..272f && y in 26f..78f) {
                SoundSynth.muted = !SoundSynth.muted
                showToast(if (SoundSynth.muted) "အသံပိတ်လိုက်သည်" else "အသံဖွင့်လိုက်သည်"); return true
            }
            if (x in 208f..272f && y in 88f..138f) { modal = "missions"; SoundSynth.tap(); return true }
        } else if (y <= 114f) {
            battleSpeed = if (battleSpeed == 1) 2 else 1
            SoundSynth.tap(); return true
        }

        val by = viewH - 148f

        // Scout phase controls
        if (mode == "scout" && y in (by - 96f)..(by - 16f)) {
            if (x in 18f..198f) { mode = "village"; units.clear(); panX = 0f; panY = 0f; zoom = 1f; recalcCamera(); SoundSynth.tap(); return true }
            if (x in (viewW - 216f)..(viewW - 18f)) { enterScout(currentCampIdx + 1); return true }
        }

        // Selected building bar
        if (mode == "village" && selectedBuildingId != null && y in (by - 102f)..(by - 14f)) {
            val sb = villageBuildings.find { it.id == selectedBuildingId } ?: return true
            when {
                x < viewW * 0.45f -> {
                    val cost = sb.type.upgBase * sb.level
                    if (gold >= cost && sb.level < 5) {
                        gold -= cost; sb.level++
                        sb.maxHp = sb.type.baseHp + (sb.level - 1) * sb.type.hpPerLv; sb.hp = sb.maxHp
                        saveProgress(); SoundSynth.build(); burst(sb.gx + 0.5f, sb.gy + 0.5f, Color.YELLOW, 14)
                        voice.speak("${sb.type.displayName} အဆင့်မြှင့်ပြီးပါပြီ", true)
                    } else showToast("ရွှေမလုံလောက်ပါ / အမြင့်ဆုံးအဆင့်")
                }
                x < viewW * 0.72f -> { movingBuildingId = sb.id; showToast("ရွှေ့မည့်နေရာကို တို့ပါ") }
                sb.type != BuildingType.HALL -> {
                    gold = min(maxGoldStorage(), gold + sb.type.cost * 0.5f * sb.level)
                    villageBuildings.remove(sb); selectedBuildingId = null; saveProgress(); SoundSynth.coin()
                }
            }
            return true
        }

        // Bottom dock buttons
        if (y >= by - 6f) {
            if (mode == "village") {
                when {
                    x < 208f -> enterScout(totalStars % Camps.ALL.size)
                    x < 364f -> { modal = "army"; SoundSynth.tap() }
                    x > viewW - 114f -> { modal = "shop"; SoundSynth.tap() }
                    x > viewW - 226f -> startDefenseTest()
                    x > viewW - 354f -> {
                        var sum = 0f
                        for (b in villageBuildings) {
                            if (b.type == BuildingType.GOLDMINE) { gold = min(maxGoldStorage(), gold + b.stored); sum += b.stored; b.stored = 0f }
                            if (b.type == BuildingType.RICEFIELD) { rice = min(maxRiceStorage(), rice + b.stored); sum += b.stored; b.stored = 0f }
                        }
                        if (sum > 0f) { saveProgress(); SoundSynth.coin(); voice.speak("သယံဇာတများ စုဆောင်းပြီးပါပြီ", true); showToast("+${sum.toInt()} စုဆောင်းပြီး") }
                    }
                }
            } else if (mode == "scout" || mode == "battle") {
                val types = TroopType.values(); val slotCount = types.size + 1
                val idx = ((x - 12f) / ((viewW - 24f) / slotCount)).toInt().coerceIn(0, slotCount - 1)
                if (idx < types.size) { selectedTroop = types[idx]; SoundSynth.tap() }
                else if (mode == "battle" && !rallyUsed && units.isNotEmpty()) {
                    rallyUsed = true; SoundSynth.gong()
                    voice.speak("ဦးပေါ်ဦးအကြံ! တပ်သားများ အားအင်ပြည့်စေ", true)
                    units.forEach { it.hp = min(it.maxHp, it.hp + it.maxHp * 0.5f); it.buffTimer = 6.5f; burst(it.gx, it.gy, Color.YELLOW, 8) }
                    showToast("📯 ဦးပေါ်ဦးအကြံ သုံးပြီး!")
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
                    placingType = null; saveProgress(); SoundSynth.build(); burst(tx + 0.5f, ty + 0.5f, Color.YELLOW, 10)
                    voice.speak("${t.displayName} ဆောက်လုပ်ပြီးပါပြီ", true)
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
            selectedBuildingId = villageBuildings.find { it.gx == tx && it.gy == ty }?.id
            SoundSynth.tap()
        } else if (mode == "scout" || mode == "battle") {
            if (tx in 2..9 && ty in 2..9) { showToast("အပြင်ဘက်ဇုန်တွင်သာ တပ်ချနိုင်သည်"); return true }
            val avail = battleTroops[selectedTroop] ?: 0
            if (avail > 0) {
                if (mode == "scout") {
                    mode = "battle"
                    voice.speak("တိုက်ကြဟေ့! ရဲဘော်တို့ ချီတက်ကြ", true)
                }
                battleTroops[selectedTroop] = avail - 1
                deployedCount++
                units.add(TroopUnit(uid++, selectedTroop, gx.coerceIn(0f, grid.toFloat()), gy.coerceIn(0f, grid.toFloat())))
                burst(gx, gy, Color.YELLOW, 6)
                when (selectedTroop) {
                    TroopType.ELEPHANT -> { SoundSynth.elephant(); voice.speak("ဆင်တပ်ကြီး ချီတက်ပြီ", true) }
                    TroopType.NGATETPYA -> { SoundSynth.tap(); voice.speak("ငတက်ပြား လုယက်တော့မယ်", true) }
                    TroopType.FIRECART -> SoundSynth.rocket()
                    else -> SoundSynth.tap()
                }
            } else {
                showToast("ဤတပ်သား ကုန်သွားပါပြီ")
            }
        }
        return true
    }
}
