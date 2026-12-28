package com.shwepyitaw.clash

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SavedData(
    val gold: Float,
    val rice: Float,
    val totalStars: Int,
    val trophies: Int,
    val deployedCount: Int,
    val storySeen: Boolean,
    val campBest: IntArray,
    val claimedMissions: Set<String>,
    val armyCounts: Map<TroopType, Int>,
    val troopLevels: Map<TroopType, Int>,
    val buildings: List<Building>
)

object SaveManager {
    private const val PREF = "shwe_pyi_taw_save_v5"
    private const val LEGACY_PREF = "shwe_pyi_taw_save_v2"
    private const val KEY = "state_json"

    fun save(
        context: Context,
        gold: Float,
        rice: Float,
        totalStars: Int,
        trophies: Int,
        deployedCount: Int,
        storySeen: Boolean,
        campBest: IntArray,
        claimedMissions: Set<String>,
        armyCounts: Map<TroopType, Int>,
        troopLevels: Map<TroopType, Int>,
        buildings: List<Building>
    ) {
        try {
            val obj = JSONObject()
            obj.put("gold", gold.toDouble())
            obj.put("rice", rice.toDouble())
            obj.put("totalStars", totalStars)
            obj.put("trophies", trophies)
            obj.put("deployed", deployedCount)
            obj.put("storySeen", storySeen)
            val bestArr = JSONArray()
            campBest.forEach { bestArr.put(it) }
            obj.put("campBest", bestArr)
            val mArr = JSONArray()
            claimedMissions.forEach { mArr.put(it) }
            obj.put("claimed", mArr)
            val aObj = JSONObject()
            armyCounts.forEach { (k, v) -> aObj.put(k.name, v) }
            obj.put("army", aObj)
            val lObj = JSONObject()
            troopLevels.forEach { (k, v) -> lObj.put(k.name, v) }
            obj.put("troopLevels", lObj)
            val bArr = JSONArray()
            buildings.forEach { b ->
                val bo = JSONObject()
                bo.put("type", b.type.name)
                bo.put("gx", b.gx)
                bo.put("gy", b.gy)
                bo.put("lv", b.level)
                bo.put("st", b.stored.toDouble())
                bArr.put(bo)
            }
            obj.put("buildings", bArr)
            context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
                .edit().putString(KEY, obj.toString()).apply()
        } catch (_: Exception) {
        }
    }

    fun load(context: Context): SavedData? {
        return try {
            val v5Prefs = context.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            val raw = v5Prefs.getString(KEY, null)
            val isLegacy = raw == null
            val jsonStr = raw ?: context.getSharedPreferences(LEGACY_PREF, Context.MODE_PRIVATE)
                .getString(KEY, null) ?: return null
            val obj = JSONObject(jsonStr)
            val bestArr = obj.optJSONArray("campBest")
            val campBest = IntArray(Camps.ALL.size) { i ->
                if (bestArr != null && i < bestArr.length()) bestArr.optInt(i, 0) else 0
            }
            val claimed = mutableSetOf<String>()
            val mArr = obj.optJSONArray("claimed")
            if (mArr != null) {
                for (i in 0 until mArr.length()) claimed.add(mArr.optString(i))
            }
            val defaultArmy = mapOf(
                TroopType.SWORDSMAN to 10,
                TroopType.ARCHER to 8,
                TroopType.NGATETPYA to 6,
                TroopType.SPEARMAN to 5,
                TroopType.HEALER to 2,
                TroopType.FIRECART to 3,
                TroopType.ELEPHANT to 2
            )
            val armyCounts = mutableMapOf<TroopType, Int>()
            val aObj = obj.optJSONObject("army")
            TroopType.values().forEach { t ->
                armyCounts[t] = aObj?.optInt(t.name, defaultArmy[t] ?: 2) ?: (defaultArmy[t] ?: 2)
            }
            val troopLevels = mutableMapOf<TroopType, Int>()
            val lObj = obj.optJSONObject("troopLevels")
            TroopType.values().forEach { t ->
                troopLevels[t] = (lObj?.optInt(t.name, 1) ?: 1).coerceIn(1, 5)
            }
            val buildings = mutableListOf<Building>()
            val bArr = obj.optJSONArray("buildings")
            val shift = if (isLegacy) 3 else 0
            if (bArr != null) {
                for (i in 0 until bArr.length()) {
                    val bo = bArr.getJSONObject(i)
                    val type = runCatching { BuildingType.valueOf(bo.getString("type")) }
                        .getOrDefault(BuildingType.WALL)
                    val lv = bo.optInt("lv", 1).coerceIn(1, 5)
                    val maxHp = type.baseHp + (lv - 1) * type.hpPerLv
                    buildings.add(
                        Building(
                            i + 1, type,
                            (bo.optInt("gx", 0) + shift).coerceIn(0, 17),
                            (bo.optInt("gy", 0) + shift).coerceIn(0, 17),
                            lv, maxHp, maxHp,
                            stored = bo.optDouble("st", 0.0).toFloat()
                        )
                    )
                }
            }
            if (buildings.isEmpty()) return null
            val stars = obj.optInt("totalStars", 0)
            SavedData(
                gold = obj.optDouble("gold", 780.0).toFloat(),
                rice = obj.optDouble("rice", 680.0).toFloat(),
                totalStars = stars,
                trophies = obj.optInt("trophies", 120 + stars * 18),
                deployedCount = obj.optInt("deployed", 0),
                storySeen = obj.optBoolean("storySeen", false),
                campBest = campBest,
                claimedMissions = claimed,
                armyCounts = armyCounts,
                troopLevels = troopLevels,
                buildings = buildings
            )
        } catch (_: Exception) {
            null
        }
    }
}
