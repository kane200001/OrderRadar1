package com.example.orderradar

import org.json.JSONObject

data class Rule(
    val id: Long,
    val name: String,
    val origins: String,
    val destinations: String,
    val startDate: String,
    val endDate: String,
    val startTime: String,
    val endTime: String,
    val minPrice: Int,
    val maxPrice: Int,
    val enabled: Boolean = true
) {
    fun toJson() = JSONObject().apply {
        put("id", id); put("name", name); put("origins", origins); put("destinations", destinations)
        put("startDate", startDate); put("endDate", endDate); put("startTime", startTime); put("endTime", endTime)
        put("minPrice", minPrice); put("maxPrice", maxPrice); put("enabled", enabled)
    }
    companion object {
        fun fromJson(o: JSONObject) = Rule(
            o.optLong("id"), o.optString("name"), o.optString("origins"), o.optString("destinations"),
            o.optString("startDate"), o.optString("endDate"), o.optString("startTime", "00:00"), o.optString("endTime", "23:59"),
            o.optInt("minPrice"), o.optInt("maxPrice", Int.MAX_VALUE), o.optBoolean("enabled", true)
        )
    }
}
