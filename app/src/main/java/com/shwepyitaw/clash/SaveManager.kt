package com.shwepyitaw.clash

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class SavedData(
    val gold: Float,
    val rice: Float,
    val totalStars: Int,
    val deployedCount: Int,
    val campBest: IntArray,
    val claimedMissions: Set<String>,
    val buildings: List<Building>
)

object SaveManager {
    private const val PREF = "shwe_pyi_taw_save_v2"
    private const val KEY = "state_json"

    fun save(
        context: Context,
        gold: Float,
        rice: Float,
        totalStars: Int,
        deployedCount: Int,
        campBest: IntArray,
        claimedMissions: Set<String>,
        buildings: List<Building>
    ) {
        try {
            val obj = JSONObject()
            obj.put("gold", gold.toDouble())
            obj.put("rice", rice.toDouble())
            obj.put("totalStars", totalStars)
            obj.put("deployed", deployedCount)
            val bestArr = JSONArray()
            campBest.forEach { bestArr.put(it) }
            obj.put("campBest", bestArr)
            val mArr = JSONArray()
            claimedMissions.forEach { mArr.put(it) }
            obj.put("claimed", mArr)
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
            val raw = context.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, null)
                ?: return null
            val obj = JSONObject(raw)
            val bestArr = obj.optJSONArray("campBest")
            val campBest = IntArray(Camps.ALL.size) { i ->
                if (bestArr != null && i < bestArr.length()) bestArr.optInt(i, 0) else 0
            }
            val claimed = mutableSetOf<String>()
            val mArr = obj.optJSONArray("claimed")
            if (mArr != null) {
                for (i in 0 until mArr.length()) claimed.add(mArr.optString(i))
            }
            val buildings = mutableListOf<Building>()
            val bArr = obj.optJSONArray("buildings")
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
                            bo.optInt("gx", 0).coerceIn(0, 9),
                            bo.optInt("gy", 0).coerceIn(0, 9),
                            lv, maxHp, maxHp,
                            stored = bo.optDouble("st", 0.0).toFloat()
                        )
                    )
                }
            }
            if (buildings.isEmpty()) return null
            SavedData(
                gold = obj.optDouble("gold", 520.0).toFloat(),
                rice = obj.optDouble("rice", 460.0).toFloat(),
                totalStars = obj.optInt("totalStars", 0),
                deployedCount = obj.optInt("deployed", 0),
                campBest = campBest,
                claimedMissions = claimed,
                buildings = buildings
            )
        } catch (_: Exception) {
            null
        }
    }
}
