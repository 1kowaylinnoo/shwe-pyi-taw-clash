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
    HALL("ရွှေနန်းတော်", "ကျေးရွာ၏ အချက်အချာ", 0, 1, 720f, 280f, 260, "core", heightFactor = 1.7f),
    GOLDMINE("ရွှေတွင်း", "ရွှေထုတ်လုပ်ပေးသည်", 120, 4, 280f, 95f, 140, "resource", heightFactor = 0.78f),
    RICEFIELD("စပါးခင်း", "စပါးထုတ်လုပ်ပေးသည်", 100, 4, 240f, 85f, 120, "resource", heightFactor = 0.34f),
    CANNON("အမြောက်စင်", "ဧရိယာအလိုက် ပစ်ခတ်", 200, 4, 360f, 115f, 180, "defense", 3.2f, 28f, 11f, 1.5f, 0.9f),
    TOWER("လေးသည်မျှော်စင်", "အဝေးမှ မြန်မြန်ပစ်", 180, 4, 300f, 100f, 165, "defense", 4.2f, 17f, 7f, 0.85f, 1.3f),
    PAGODA("ရွှေစေတီ", "ရောင်ခြည်ပစ် + ကုသ", 260, 2, 460f, 150f, 220, "defense", 3.3f, 24f, 9f, 1.3f, 1.52f),
    WALL("ဝါးတံတိုင်း", "ချိတ်ဆက်ခံတပ်တံတိုင်း", 35, 24, 240f, 120f, 55, "wall", heightFactor = 0.45f)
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
    SWORDSMAN("ဓားကိုင်", 25, 145f, 24f, 1.58f, 0.56f, 0.82f, "any"),
    ARCHER("လေးသည်", 35, 82f, 22f, 1.68f, 3.15f, 0.92f, "any"),
    NGATETPYA("ငတက်ပြား", 45, 98f, 27f, 2.45f, 0.52f, 0.62f, "resource", resMult = 2.25f),
    FIRECART("မီးဒုံးလှည်း", 65, 118f, 38f, 1.18f, 3.35f, 1.85f, "any", splash = 0.95f),
    ELEPHANT("ဆင်တပ်", 90, 520f, 48f, 1.02f, 0.72f, 1.32f, "defense", splash = 0.95f)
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
    var healCd: Float = 1.6f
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
    var facing: Float = 1f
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
    val ALL = listOf(
        CampBlueprint(
            0, "ပုဂံနယ်စခန်း", "လွယ်ကူ", 340, 280,
            listOf(
                Triple(BuildingType.HALL, 4 to 4, 1),
                Triple(BuildingType.GOLDMINE, 2 to 4, 1),
                Triple(BuildingType.RICEFIELD, 6 to 4, 1),
                Triple(BuildingType.GOLDMINE, 4 to 2, 1),
                Triple(BuildingType.CANNON, 4 to 6, 1),
                Triple(BuildingType.WALL, 3 to 6, 1),
                Triple(BuildingType.WALL, 5 to 6, 1),
                Triple(BuildingType.WALL, 3 to 5, 1),
                Triple(BuildingType.WALL, 5 to 5, 1)
            )
        ),
        CampBlueprint(
            1, "ပင်းယတောင်တန်း", "ပုံမှန်", 460, 360,
            listOf(
                Triple(BuildingType.HALL, 4 to 4, 2),
                Triple(BuildingType.GOLDMINE, 2 to 3, 1),
                Triple(BuildingType.RICEFIELD, 6 to 3, 1),
                Triple(BuildingType.RICEFIELD, 4 to 2, 2),
                Triple(BuildingType.CANNON, 3 to 5, 1),
                Triple(BuildingType.TOWER, 5 to 5, 1),
                Triple(BuildingType.WALL, 2 to 6, 1),
                Triple(BuildingType.WALL, 3 to 6, 1),
                Triple(BuildingType.WALL, 4 to 6, 1),
                Triple(BuildingType.WALL, 5 to 6, 1),
                Triple(BuildingType.WALL, 6 to 6, 1)
            )
        ),
        CampBlueprint(
            2, "အင်းဝခံတပ်", "အလယ်အလတ်", 640, 480,
            listOf(
                Triple(BuildingType.HALL, 4 to 4, 2),
                Triple(BuildingType.GOLDMINE, 2 to 3, 2),
                Triple(BuildingType.GOLDMINE, 6 to 5, 2),
                Triple(BuildingType.RICEFIELD, 6 to 2, 2),
                Triple(BuildingType.RICEFIELD, 2 to 6, 1),
                Triple(BuildingType.CANNON, 3 to 4, 2),
                Triple(BuildingType.CANNON, 5 to 4, 1),
                Triple(BuildingType.TOWER, 4 to 2, 2),
                Triple(BuildingType.WALL, 3 to 6, 2),
                Triple(BuildingType.WALL, 4 to 6, 2),
                Triple(BuildingType.WALL, 5 to 6, 2),
                Triple(BuildingType.WALL, 3 to 3, 1),
                Triple(BuildingType.WALL, 4 to 3, 1),
                Triple(BuildingType.WALL, 5 to 3, 1)
            )
        ),
        CampBlueprint(
            3, "တောင်ငူမြို့ရိုး", "ခက်ခဲ", 860, 640,
            listOf(
                Triple(BuildingType.HALL, 4 to 4, 3),
                Triple(BuildingType.PAGODA, 4 to 2, 2),
                Triple(BuildingType.CANNON, 2 to 4, 2),
                Triple(BuildingType.CANNON, 6 to 4, 2),
                Triple(BuildingType.TOWER, 4 to 6, 2),
                Triple(BuildingType.GOLDMINE, 2 to 2, 2),
                Triple(BuildingType.RICEFIELD, 6 to 2, 2),
                Triple(BuildingType.GOLDMINE, 6 to 6, 2),
                Triple(BuildingType.RICEFIELD, 2 to 6, 2),
                Triple(BuildingType.WALL, 3 to 3, 2),
                Triple(BuildingType.WALL, 4 to 3, 2),
                Triple(BuildingType.WALL, 5 to 3, 2),
                Triple(BuildingType.WALL, 3 to 5, 2),
                Triple(BuildingType.WALL, 4 to 5, 2),
                Triple(BuildingType.WALL, 5 to 5, 2),
                Triple(BuildingType.WALL, 3 to 4, 2),
                Triple(BuildingType.WALL, 5 to 4, 2)
            )
        ),
        CampBlueprint(
            4, "ဟံသာဝတီမြို့တော်", "အခက်ဆုံး", 1250, 900,
            listOf(
                Triple(BuildingType.HALL, 4 to 4, 4),
                Triple(BuildingType.PAGODA, 4 to 2, 3),
                Triple(BuildingType.PAGODA, 4 to 6, 2),
                Triple(BuildingType.CANNON, 2 to 4, 3),
                Triple(BuildingType.CANNON, 6 to 4, 3),
                Triple(BuildingType.TOWER, 3 to 6, 2),
                Triple(BuildingType.TOWER, 5 to 6, 2),
                Triple(BuildingType.TOWER, 3 to 2, 2),
                Triple(BuildingType.GOLDMINE, 2 to 2, 3),
                Triple(BuildingType.GOLDMINE, 6 to 6, 3),
                Triple(BuildingType.RICEFIELD, 6 to 2, 3),
                Triple(BuildingType.RICEFIELD, 2 to 6, 3),
                Triple(BuildingType.WALL, 3 to 3, 3),
                Triple(BuildingType.WALL, 5 to 3, 3),
                Triple(BuildingType.WALL, 3 to 5, 3),
                Triple(BuildingType.WALL, 5 to 5, 3),
                Triple(BuildingType.WALL, 4 to 5, 3),
                Triple(BuildingType.WALL, 2 to 3, 3),
                Triple(BuildingType.WALL, 6 to 3, 3)
            )
        )
    )
}

object Missions {
    val ALL = listOf(
        MissionDef("m_hall2", "ရွှေနန်းတော် Lv.2 မြှင့်ပါ", 2, 220, 160),
        MissionDef("m_mines", "ရွှေတွင်း ၂ ခုဆောက်ပါ", 2, 180, 140),
        MissionDef("m_star3", "စုစုပေါင်း ကြယ် ၃ ပွင့်ရယူပါ", 3, 260, 220),
        MissionDef("m_deploy", "တပ်သား ၂၀ ဦး ချထားပါ", 20, 240, 200),
        MissionDef("m_star9", "စုစုပေါင်း ကြယ် ၉ ပွင့်ရယူပါ", 9, 480, 380)
    )
}
