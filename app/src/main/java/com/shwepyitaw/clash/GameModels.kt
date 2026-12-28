package com.shwepyitaw.clash

enum class BuildingType(
    val displayName: String,
    val desc: String,
    val cost: Int,
    val maxCount: Int,
    val baseHp: Float,
    val hpPerLv: Float,
    val upgBase: Int,
    val category: String,
    val range: Float = 0f,
    val dmg: Float = 0f,
    val dmgPerLv: Float = 0f,
    val fireRate: Float = 1.5f,
    val heightFactor: Float = 0.8f
) {
    HALL("ရွှေနန်းတော်", "ကျေးရွာ၏ အချက်အချာ", 0, 1, 760f, 300f, 260, "core", heightFactor = 1.7f),
    GOLDMINE("ရွှေတွင်း", "ရွှေထုတ်လုပ်ပေးသည်", 120, 6, 300f, 95f, 140, "resource", heightFactor = 0.78f),
    RICEFIELD("စပါးခင်း", "စပါးထုတ်လုပ်ပေးသည်", 100, 6, 260f, 85f, 120, "resource", heightFactor = 0.34f),
    CANNON("အမြောက်စင်", "ဧရိယာအလိုက် ပစ်ခတ်", 200, 5, 380f, 115f, 180, "defense", 3.6f, 28f, 11f, 1.5f, 0.9f),
    TOWER("လေးသည်မျှော်စင်", "အဝေးမှ မြန်မြန်ပစ်", 180, 5, 320f, 100f, 165, "defense", 4.6f, 17f, 7f, 0.85f, 1.3f),
    PAGODA("ရွှေစေတီ", "ရောင်ခြည်ပစ် + ကုသ", 260, 3, 480f, 150f, 220, "defense", 3.8f, 24f, 9f, 1.3f, 1.52f),
    WALL("ဝါးတံတိုင်း", "ချိတ်ဆက်ခံတပ်တံတိုင်း", 30, 60, 260f, 120f, 55, "wall", heightFactor = 0.45f)
}

enum class TroopType(
    val displayName: String,
    val cost: Int,
    val hp: Float,
    val dmg: Float,
    val speed: Float,
    val range: Float,
    val attackCd: Float,
    val pref: String,
    val resMult: Float = 1f,
    val splash: Float = 0f
) {
    SWORDSMAN("ဓားကိုင်", 25, 155f, 25f, 1.75f, 0.56f, 0.80f, "any"),
    ARCHER("လေးသည်", 35, 88f, 23f, 1.85f, 3.45f, 0.90f, "any"),
    NGATETPYA("ငတက်ပြား", 45, 105f, 28f, 2.65f, 0.52f, 0.60f, "resource", resMult = 2.3f),
    SPEARMAN("လှံကိုင်", 40, 240f, 30f, 1.55f, 0.92f, 0.92f, "any"),
    HEALER("ဆေးဆရာ", 60, 175f, 22f, 1.50f, 2.85f, 1.35f, "ally"),
    FIRECART("မီးဒုံးလှည်း", 65, 125f, 40f, 1.32f, 3.65f, 1.80f, "any", splash = 1.05f),
    ELEPHANT("ဆင်တပ်", 90, 560f, 52f, 1.16f, 0.75f, 1.28f, "defense", splash = 1.05f)
}

data class Building(
    val id: Int,
    val type: BuildingType,
    var gx: Int,
    var gy: Int,
    var level: Int = 1,
    var hp: Float = type.baseHp,
    var maxHp: Float = type.baseHp,
    var stored: Float = 0f,
    var cooldown: Float = 0f,
    var hitFlash: Float = 0f,
    var recoil: Float = 0f,
    var angle: Float = 0.65f,
    var healCd: Float = 1.6f,
    var prodTimer: Float = 45f
)

data class TroopUnit(
    val id: Int,
    val type: TroopType,
    var gx: Float,
    var gy: Float,
    var hp: Float = type.hp,
    var maxHp: Float = type.hp,
    var timer: Float = 0f,
    var phase: Float = 0f,
    var buffTimer: Float = 0f,
    var hitFlash: Float = 0f,
    var swing: Float = 0f,
    var facing: Float = 1f,
    var moving: Boolean = false,
    var lungeX: Float = 0f,
    var lungeY: Float = 0f,
    var targetGx: Float = -1f,
    var targetGy: Float = -1f,
    var level: Int = 1
)

data class SlashEffect(
    val kind: String,
    val sx: Float,
    val sy: Float,
    val tx: Float,
    val ty: Float,
    val color: Int,
    var t: Float = 0f,
    val dur: Float = 0.24f
)

data class Projectile(
    val kind: String,
    val sx: Float,
    val sy: Float,
    val tx: Float,
    val ty: Float,
    var t: Float = 0f,
    val dur: Float = 0.25f,
    val dmg: Float = 20f,
    val fromUnit: Boolean = true,
    val targetId: Int = -1,
    val splash: Float = 0f
)

data class Particle(
    var gx: Float,
    var gy: Float,
    var z: Float,
    var vx: Float,
    var vy: Float,
    var vz: Float,
    var r: Float,
    val color: Int,
    val isSmoke: Boolean,
    var life: Float,
    val maxLife: Float
)

data class Shockwave(
    val gx: Float,
    val gy: Float,
    val color: Int,
    var t: Float = 0f,
    val maxR: Float = 1.6f
)

data class FloatText(
    val gx: Float,
    val gy: Float,
    val text: String,
    val color: Int,
    var life: Float = 1f
)

data class Palm(val gx: Float, val gy: Float, val scale: Float, val phase: Float)
data class Lotus(val gx: Float, val gy: Float, val phase: Float, val bloom: Boolean)

data class CampBlueprint(
    val id: Int,
    val name: String,
    val difficulty: String,
    val goldLoot: Int,
    val riceLoot: Int,
    val layout: List<Triple<BuildingType, Pair<Int, Int>, Int>>
)

data class MissionDef(
    val id: String,
    val title: String,
    val goal: Int,
    val goldReward: Int,
    val riceReward: Int
)

object Camps {
    // All camp coordinates are designed for the expanded 18x18 battlefield (centered around 8..9)
    val ALL = listOf(
        CampBlueprint(
            0, "ပုဂံနယ်စခန်း", "လွယ်ကူ", 380, 320,
            listOf(
                Triple(BuildingType.HALL, 8 to 8, 1),
                Triple(BuildingType.GOLDMINE, 5 to 8, 1),
                Triple(BuildingType.RICEFIELD, 11 to 8, 1),
                Triple(BuildingType.GOLDMINE, 8 to 5, 1),
                Triple(BuildingType.RICEFIELD, 8 to 11, 1),
                Triple(BuildingType.CANNON, 8 to 10, 1),
                Triple(BuildingType.WALL, 7 to 10, 1),
                Triple(BuildingType.WALL, 9 to 10, 1),
                Triple(BuildingType.WALL, 7 to 9, 1),
                Triple(BuildingType.WALL, 9 to 9, 1),
                Triple(BuildingType.WALL, 7 to 7, 1),
                Triple(BuildingType.WALL, 9 to 7, 1)
            )
        ),
        CampBlueprint(
            1, "ပင်းယတောင်တန်း", "ပုံမှန်", 520, 420,
            listOf(
                Triple(BuildingType.HALL, 8 to 8, 2),
                Triple(BuildingType.GOLDMINE, 5 to 7, 1),
                Triple(BuildingType.RICEFIELD, 11 to 7, 1),
                Triple(BuildingType.RICEFIELD, 8 to 5, 2),
                Triple(BuildingType.GOLDMINE, 11 to 10, 1),
                Triple(BuildingType.CANNON, 7 to 10, 1),
                Triple(BuildingType.TOWER, 9 to 10, 1),
                Triple(BuildingType.WALL, 6 to 11, 1),
                Triple(BuildingType.WALL, 7 to 11, 1),
                Triple(BuildingType.WALL, 8 to 11, 1),
                Triple(BuildingType.WALL, 9 to 11, 1),
                Triple(BuildingType.WALL, 10 to 11, 1),
                Triple(BuildingType.WALL, 6 to 6, 1),
                Triple(BuildingType.WALL, 10 to 6, 1)
            )
        ),
        CampBlueprint(
            2, "အင်းဝခံတပ်", "အလယ်အလတ်", 720, 560,
            listOf(
                Triple(BuildingType.HALL, 8 to 8, 2),
                Triple(BuildingType.GOLDMINE, 5 to 6, 2),
                Triple(BuildingType.GOLDMINE, 12 to 10, 2),
                Triple(BuildingType.RICEFIELD, 12 to 6, 2),
                Triple(BuildingType.RICEFIELD, 5 to 11, 1),
                Triple(BuildingType.CANNON, 7 to 8, 2),
                Triple(BuildingType.CANNON, 10 to 8, 1),
                Triple(BuildingType.TOWER, 8 to 5, 2),
                Triple(BuildingType.TOWER, 8 to 11, 1),
                Triple(BuildingType.WALL, 6 to 6, 2),
                Triple(BuildingType.WALL, 7 to 6, 2),
                Triple(BuildingType.WALL, 8 to 6, 2),
                Triple(BuildingType.WALL, 9 to 6, 2),
                Triple(BuildingType.WALL, 10 to 6, 2),
                Triple(BuildingType.WALL, 6 to 10, 2),
                Triple(BuildingType.WALL, 7 to 10, 2),
                Triple(BuildingType.WALL, 9 to 10, 2),
                Triple(BuildingType.WALL, 10 to 10, 2)
            )
        ),
        CampBlueprint(
            3, "တောင်ငူမြို့ရိုး", "ခက်ခဲ", 960, 740,
            listOf(
                Triple(BuildingType.HALL, 8 to 8, 3),
                Triple(BuildingType.PAGODA, 8 to 5, 2),
                Triple(BuildingType.CANNON, 5 to 8, 2),
                Triple(BuildingType.CANNON, 11 to 8, 2),
                Triple(BuildingType.TOWER, 8 to 11, 2),
                Triple(BuildingType.TOWER, 6 to 6, 2),
                Triple(BuildingType.GOLDMINE, 4 to 4, 2),
                Triple(BuildingType.RICEFIELD, 12 to 4, 2),
                Triple(BuildingType.GOLDMINE, 12 to 12, 2),
                Triple(BuildingType.RICEFIELD, 4 to 12, 2),
                Triple(BuildingType.WALL, 7 to 7, 2),
                Triple(BuildingType.WALL, 8 to 7, 2),
                Triple(BuildingType.WALL, 9 to 7, 2),
                Triple(BuildingType.WALL, 7 to 9, 2),
                Triple(BuildingType.WALL, 8 to 9, 2),
                Triple(BuildingType.WALL, 9 to 9, 2),
                Triple(BuildingType.WALL, 7 to 8, 2),
                Triple(BuildingType.WALL, 9 to 8, 2),
                Triple(BuildingType.WALL, 6 to 10, 2),
                Triple(BuildingType.WALL, 10 to 10, 2)
            )
        ),
        CampBlueprint(
            4, "ဟံသာဝတီမြို့တော်", "အလွန်ခက်", 1320, 980,
            listOf(
                Triple(BuildingType.HALL, 8 to 8, 4),
                Triple(BuildingType.PAGODA, 8 to 5, 3),
                Triple(BuildingType.PAGODA, 8 to 11, 2),
                Triple(BuildingType.CANNON, 5 to 8, 3),
                Triple(BuildingType.CANNON, 11 to 8, 3),
                Triple(BuildingType.TOWER, 6 to 11, 2),
                Triple(BuildingType.TOWER, 10 to 11, 2),
                Triple(BuildingType.TOWER, 6 to 5, 2),
                Triple(BuildingType.GOLDMINE, 4 to 5, 3),
                Triple(BuildingType.GOLDMINE, 12 to 11, 3),
                Triple(BuildingType.RICEFIELD, 12 to 5, 3),
                Triple(BuildingType.RICEFIELD, 4 to 11, 3),
                Triple(BuildingType.WALL, 6 to 7, 3),
                Triple(BuildingType.WALL, 7 to 7, 3),
                Triple(BuildingType.WALL, 9 to 7, 3),
                Triple(BuildingType.WALL, 10 to 7, 3),
                Triple(BuildingType.WALL, 6 to 9, 3),
                Triple(BuildingType.WALL, 7 to 9, 3),
                Triple(BuildingType.WALL, 9 to 9, 3),
                Triple(BuildingType.WALL, 10 to 9, 3),
                Triple(BuildingType.WALL, 8 to 10, 3)
            )
        ),
        CampBlueprint(
            5, "ရွှေဘိုနန်းမြို့တော်", "ဧကရာဇ်", 1850, 1400,
            listOf(
                Triple(BuildingType.HALL, 8 to 8, 5),
                Triple(BuildingType.PAGODA, 8 to 5, 3),
                Triple(BuildingType.PAGODA, 5 to 8, 3),
                Triple(BuildingType.PAGODA, 11 to 8, 3),
                Triple(BuildingType.CANNON, 6 to 6, 3),
                Triple(BuildingType.CANNON, 10 to 6, 3),
                Triple(BuildingType.CANNON, 6 to 10, 3),
                Triple(BuildingType.CANNON, 10 to 10, 3),
                Triple(BuildingType.TOWER, 8 to 11, 3),
                Triple(BuildingType.TOWER, 8 to 3, 2),
                Triple(BuildingType.GOLDMINE, 4 to 4, 3),
                Triple(BuildingType.GOLDMINE, 12 to 4, 3),
                Triple(BuildingType.RICEFIELD, 4 to 12, 3),
                Triple(BuildingType.RICEFIELD, 12 to 12, 3),
                Triple(BuildingType.WALL, 7 to 6, 3),
                Triple(BuildingType.WALL, 8 to 6, 3),
                Triple(BuildingType.WALL, 9 to 6, 3),
                Triple(BuildingType.WALL, 7 to 10, 3),
                Triple(BuildingType.WALL, 8 to 10, 3),
                Triple(BuildingType.WALL, 9 to 10, 3),
                Triple(BuildingType.WALL, 6 to 7, 3),
                Triple(BuildingType.WALL, 6 to 9, 3),
                Triple(BuildingType.WALL, 10 to 7, 3),
                Triple(BuildingType.WALL, 10 to 9, 3)
            )
        )
    )
}

object Missions {
    val ALL = listOf(
        MissionDef("m_hall2", "ရွှေနန်းတော် Lv.2 မြှင့်ပါ", 2, 260, 200),
        MissionDef("m_mines", "ရွှေတွင်း ၃ ခုဆောက်ပါ", 3, 240, 180),
        MissionDef("m_star3", "စုစုပေါင်း ကြယ် ၃ ပွင့်ရယူပါ", 3, 300, 240),
        MissionDef("m_deploy", "တပ်သား ၂၅ ဦး ချထားပါ", 25, 280, 220),
        MissionDef("m_star12", "စုစုပေါင်း ကြယ် ၁၂ ပွင့်ရယူပါ", 12, 620, 480)
    )
}
