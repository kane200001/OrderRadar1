package com.example.orderradar

import android.content.Context
import org.json.JSONArray

object RuleStore {
    private const val PREF = "order_radar"
    private const val KEY = "rules"
    fun all(context: Context): MutableList<Rule> {
        val raw = context.getSharedPreferences(PREF, 0).getString(KEY, "[]") ?: "[]"
        val arr = JSONArray(raw)
        return MutableList(arr.length()) { i -> Rule.fromJson(arr.getJSONObject(i)) }
    }
    fun save(context: Context, rules: List<Rule>) {
        val arr = JSONArray(); rules.forEach { arr.put(it.toJson()) }
        context.getSharedPreferences(PREF, 0).edit().putString(KEY, arr.toString()).apply()
    }
}
