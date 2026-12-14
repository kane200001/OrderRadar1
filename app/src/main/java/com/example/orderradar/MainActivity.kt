package com.example.orderradar

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private lateinit var list: LinearLayout
    private lateinit var status: TextView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 24, 24, 24) }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(TextView(this).apply { text = "訂單雷達"; textSize = 26f; setTextColor(0xff17211b); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) })
        header.addView(Button(this).apply { text = "+ 新增條件"; setOnClickListener { editRule(null) } })
        root.addView(header)
        status = TextView(this).apply { textSize = 13f; setPadding(0, 12, 0, 16) }
        root.addView(status)
        root.addView(Button(this).apply { text = "開啟 LINE 通知存取權"; setOnClickListener { startActivity(Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) } })
        root.addView(Button(this).apply { text = "檢查通知權限"; setOnClickListener { requestPostPermission() } })
        root.addView(TextView(this).apply { text = "我的過濾條件"; textSize = 18f; setPadding(0, 20, 0, 8) })
        val scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list); root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        refresh()
        requestPostPermission()
    }
    override fun onResume() { super.onResume(); refresh() }
    private fun requestPostPermission() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 77)
    }
    private fun refresh() {
        val enabled = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")?.contains(packageName) == true
        status.text = if (enabled) "● LINE 通知監聽權限已開啟" else "○ 尚未開啟通知監聽權限；請按上方按鈕授權"
        list.removeAllViews()
        val rules = RuleStore.all(this)
        if (rules.isEmpty()) list.addView(TextView(this).apply { text = "尚未建立條件，按右上角新增。"; setPadding(4, 16, 4, 16) })
        rules.forEach { r ->
            val card = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(16, 12, 16, 12); setBackgroundColor(0xfff1f5f2) }
            card.addView(TextView(this).apply { text = "${if (r.enabled) "●" else "○"} ${r.name}"; textSize = 17f })
            card.addView(TextView(this).apply { text = "出發：${r.origins}\n目的：${r.destinations}\n日期：${r.startDate} ～ ${r.endDate}\n每日時間：${r.startTime} ～ ${r.endTime}\n價格：${r.minPrice} ～ ${r.maxPrice} 元"; textSize = 13f; setPadding(0, 8, 0, 8) })
            val actions = LinearLayout(this)
            actions.addView(Button(this).apply { text = "編輯"; setOnClickListener { editRule(r) } })
            actions.addView(Button(this).apply { text = if (r.enabled) "暫停" else "啟用"; setOnClickListener { val a=RuleStore.all(this@MainActivity); val i=a.indexOfFirst{it.id==r.id}; if(i>=0){a[i]=a[i].copy(enabled=!r.enabled);RuleStore.save(this@MainActivity,a);refresh()} } })
            actions.addView(Button(this).apply { text = "刪除"; setOnClickListener { AlertDialog.Builder(this@MainActivity).setMessage("刪除「${r.name}」？").setNegativeButton("取消",null).setPositiveButton("刪除"){_,_->RuleStore.save(this@MainActivity,RuleStore.all(this@MainActivity).filterNot{it.id==r.id});refresh()}.show() } })
            card.addView(actions)
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 14 })
        }
    }
    private fun editRule(old: Rule?) {
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(24, 8, 24, 0) }
        fun field(hint: String, value: String = ""): EditText { val e=EditText(this); e.hint=hint; e.setSingleLine(true); e.setText(value); box.addView(e); return e }
        val name=field("條件名稱",old?.name ?: "新過濾條件")
        val origin=field("出發地關鍵字（逗號分隔，例如台中,西屯）",old?.origins ?: "")
        val dest=field("目的地關鍵字（逗號分隔，例如桃園機場,TPE）",old?.destinations ?: "")
        val sd=field("開始日期 yyyy-MM-dd",old?.startDate ?: SimpleDateFormat("yyyy-MM-dd",Locale.US).format(Date()))
        val ed=field("結束日期 yyyy-MM-dd",old?.endDate ?: "2099-12-31")
        val st=field("每日開始時間 HH:mm",old?.startTime ?: "00:00")
        val et=field("每日結束時間 HH:mm",old?.endTime ?: "23:59")
        val min=field("最低價格（元）",(old?.minPrice ?: 0).toString())
        val max=field("最高價格（元）",(old?.maxPrice ?: 99999999).toString())
        val scroll=ScrollView(this); scroll.addView(box)
        AlertDialog.Builder(this).setTitle(if(old==null) "新增過濾條件" else "編輯過濾條件").setView(scroll)
            .setNegativeButton("取消",null).setPositiveButton("儲存"){_,_->
                try {
                    require(name.text.isNotBlank() && origin.text.isNotBlank() && dest.text.isNotBlank())
                    require(sd.text.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && ed.text.matches(Regex("\\d{4}-\\d{2}-\\d{2}")) && sd.text.toString()<=ed.text.toString())
                    require(st.text.matches(Regex("\\d{2}:\\d{2}")) && et.text.matches(Regex("\\d{2}:\\d{2}")))
                    val lo=min.text.toString().toInt(); val hi=max.text.toString().toInt(); require(lo>=0 && hi>=lo)
                    val rules=RuleStore.all(this); val rule=Rule(old?.id ?: System.currentTimeMillis(),name.text.toString(),origin.text.toString(),dest.text.toString(),sd.text.toString(),ed.text.toString(),st.text.toString(),et.text.toString(),lo,hi,old?.enabled ?: true)
                    if(old==null) rules.add(rule) else { val i=rules.indexOfFirst{it.id==old.id}; if(i>=0)rules[i]=rule }
                    RuleStore.save(this,rules); refresh()
                } catch (_: Exception) { Toast.makeText(this,"資料格式不正確，請檢查日期、時間、價格及必要欄位",Toast.LENGTH_LONG).show() }
            }.show()
    }
}
