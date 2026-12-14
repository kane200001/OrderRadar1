package com.example.orderradar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import java.security.MessageDigest
import java.time.LocalDate

class LineNotificationListener : NotificationListenerService() {
    override fun onNotificationPosted(sbn: StatusBarNotification) {
        // LINE package name can differ by regional/store build. Match LINE by known package IDs.
        if (sbn.packageName !in setOf("com.linecorp.LG", "jp.naver.line.android")) return
        val e = sbn.notification.extras
        val title = e.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val big = e.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString().orEmpty()
        val text = e.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        val lines = e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.joinToString("\n") { it.toString() }.orEmpty()
        val body = listOf(big, lines, text).filter { it.isNotBlank() }.distinct().joinToString("\n")
        if (body.isBlank()) return

        val orders = OrderParser.splitAndParse(body)
        if (orders.isEmpty()) return
        val rules = RuleStore.all(this).filter { it.enabled }
        val matched = mutableListOf<Pair<ParsedOrder, List<Rule>>>()
        for (order in orders) {
            val matchingRules = rules.filter { matches(it, order) }
            if (matchingRules.isNotEmpty()) matched.add(order to matchingRules)
        }
        if (matched.isEmpty()) return

        // Deduplicate per order block, not per entire LINE message. Different orders in one batch remain visible.
        val prefs = getSharedPreferences("dedupe", Context.MODE_PRIVATE)
        val fresh = matched.filter { (order, _) ->
            val key = sha256((title + "|" + order.code.orEmpty() + "|" + order.raw).replace(Regex("\\s+"), " ").trim())
            if (prefs.getString(key, null) != null) false else {
                prefs.edit().putString(key, System.currentTimeMillis().toString()).apply(); true
            }
        }
        if (fresh.isEmpty()) return
        val allKeys = prefs.all.keys.toList()
        if (allKeys.size > 600) prefs.edit().apply { allKeys.take(allKeys.size - 450).forEach { remove(it) } }.apply()
        fresh.forEachIndexed { index, (order, matchedRules) ->
            val heading = order.code?.let { "訂單 $it" } ?: "符合條件的訂單"
            val detail = buildString {
                append("來源群組：").append(title).append("\n")
                append("符合條件：").append(matchedRules.joinToString("、") { it.name }).append("\n")
                append("日期：").append(order.date ?: "未辨識").append("  時間：").append(order.time ?: "未辨識").append("\n")
                append("方向：").append(when(order.direction) { Direction.PICKUP -> "接機"; Direction.DROPOFF -> "送機"; else -> "未辨識" }).append("\n")
                append("價格：").append(order.price?.let { "$it 元" } ?: "未提供").append("\n\n")
                append(order.raw)
            }
            push("$heading（${index + 1}/${fresh.size}）", detail, matchedRules.joinToString("、") { it.name })
        }
    }

    private fun matches(rule: Rule, order: ParsedOrder): Boolean {
        // Price is mandatory when a price range is configured; missing price never passes.
        val price = order.price ?: return false
        if (price !in rule.minPrice..rule.maxPrice) return false
        val date = order.date ?: return false
        if (date < rule.startDate || date > rule.endDate) return false
        val time = order.time ?: return false
        if (time < rule.startTime || time > rule.endTime) return false
        fun terms(v: String) = v.split(',', '，', ';', '；', '|').map { it.trim() }.filter { it.isNotEmpty() }
        val origins = terms(rule.origins)
        val destinations = terms(rule.destinations)
        if (origins.isEmpty() || destinations.isEmpty()) return false
        // For airport transfers, direction implies the airport endpoint; the address is the other endpoint.
        val originMatch = origins.any { order.originText.contains(it, ignoreCase = true) }
        val destinationMatch = destinations.any { order.destinationText.contains(it, ignoreCase = true) }
        return originMatch && destinationMatch
    }

    private fun push(title: String, body: String, ruleNames: String) {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) manager.createNotificationChannel(NotificationChannel("matched_orders", "符合條件的訂單", NotificationManager.IMPORTANCE_HIGH))
        val n = NotificationCompat.Builder(this, "matched_orders")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("訂單符合：$ruleNames")
            .setContentText(body.take(180))
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build()
        manager.notify((System.currentTimeMillis() % Int.MAX_VALUE).toInt(), n)
    }

    private fun sha256(s: String): String = MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}
