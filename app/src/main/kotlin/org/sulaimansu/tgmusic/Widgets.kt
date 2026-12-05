package org.sulaimansu.tgmusic

import android.app.Activity
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RemoteViews
import android.widget.TextView
import android.widget.Toast
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject

/** A tab requested from outside the app (a launcher widget). MainScaffold consumes it. */
object Nav {
    val pendingTab = MutableStateFlow<Int?>(null)
    fun fromIntent(i: Intent?) {
        val t = i?.getIntExtra("tab", -1) ?: -1
        if (i?.hasExtra("tab") == true) WLog.i("widget: app opened with tab extra $t")
        if (t in 0..3) pendingTab.value = t
    }
}

private val WIDGET_TABS = listOf(
    Triple(0, "Home", R.drawable.wi_home),
    Triple(1, "Library", R.drawable.wi_library),
    Triple(2, "Sources", R.drawable.wi_people),
    Triple(3, "Settings", R.drawable.wi_settings),
)

private fun wprefs(c: Context) = c.getSharedPreferences("widgets", Context.MODE_PRIVATE)

/** 1x1 shortcut that opens one tab of the app. The tab is chosen when the widget is added. */
class ShortcutWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        WLog.init(context); WLog.i("widget: shortcut onUpdate ${ids.toList()}")
        ids.forEach { runCatching { mgr.updateAppWidget(it, build(context, it)) }.onFailure { e -> WLog.e("shortcut update failed", e) } }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        val e = wprefs(context).edit()
        ids.forEach { e.remove("tab$it") }
        e.apply()
    }

    companion object {
        fun build(c: Context, id: Int): RemoteViews {
            val tab = wprefs(c).getInt("tab$id", 0)
            val icon = WIDGET_TABS.firstOrNull { it.first == tab }?.third ?: R.drawable.wi_home
            val rv = RemoteViews(c.packageName, R.layout.widget_shortcut)
            rv.setImageViewResource(R.id.w_icon, icon)
            rv.setTextViewText(R.id.w_label, runCatching { tr(WIDGET_TABS.firstOrNull { it.first == tab }?.second ?: "Home") }.getOrDefault("Home"))
            val i = Intent(c, MainActivity::class.java).putExtra("tab", tab).setData(android.net.Uri.parse("rythmgram://tab/$tab")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            rv.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, id, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            return rv
        }
    }
}

/** Shown when a shortcut widget is added: pick the tab it opens. */
class ShortcutConfigActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WLog.init(applicationContext)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        WLog.i("widget: shortcut config opened for id $id")
        setResult(RESULT_CANCELED, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID) { finish(); return }
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(40, 30, 40, 30) }
        col.addView(TextView(this).apply { text = runCatching { tr("Open which tab?") }.getOrDefault("Open which tab?"); textSize = 18f; gravity = Gravity.CENTER; setPadding(0, 0, 0, 20) })
        WIDGET_TABS.forEach { (tab, label, _) ->
            col.addView(Button(this).apply {
                text = runCatching { tr(label) }.getOrDefault(label)
                setOnClickListener {
                    wprefs(this@ShortcutConfigActivity).edit().putInt("tab$id", tab).commit()
                    val mgr = AppWidgetManager.getInstance(this@ShortcutConfigActivity)
                    runCatching { mgr.updateAppWidget(id, ShortcutWidget.build(this@ShortcutConfigActivity, id)) }.onFailure { e -> WLog.e("shortcut config update failed", e) }
                    WLog.i("widget: shortcut $id set to tab $tab")
                    setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                    finish()
                }
            })
        }
        setContentView(col)
    }
}

/** 1x1 widget: each tap switches to the next saved Home theme (list order, wraps around). Home and the wallpaper follow. */
class ThemeWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        WLog.init(context); WLog.i("widget: theme onUpdate ${ids.toList()}")
        ids.forEach { runCatching { mgr.updateAppWidget(it, build(context, it)) }.onFailure { e -> WLog.e("theme update failed", e) } }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_NEXT) {
            runCatching {
                val list = HomeStore.themes.value.map { HT(JSONObject(it)) }
                if (list.isNotEmpty()) {
                    val cur = list.indexOfFirst { it.id == HomeStore.activeId.value }
                    val next = list[(cur + 1) % list.size]
                    HomeStore.setActive(next.id)
                    Toast.makeText(context, next.name, Toast.LENGTH_SHORT).show()
                }
            }
            val mgr = AppWidgetManager.getInstance(context)
            mgr.getAppWidgetIds(ComponentName(context, ThemeWidget::class.java)).forEach { mgr.updateAppWidget(it, build(context, it)) }
        } else super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_NEXT = "org.sulaimansu.tgmusic.NEXT_THEME"
        fun build(c: Context, id: Int): RemoteViews {
            val rv = RemoteViews(c.packageName, R.layout.widget_theme)
            rv.setTextViewText(R.id.w_name, runCatching { HomeStore.active().name }.getOrDefault(""))
            // an activity PendingIntent: launchers (MIUI included) always allow it, unlike a broadcast to a stopped app
            val i = Intent(c, ThemeSwitchActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
            rv.setOnClickPendingIntent(R.id.w_root, PendingIntent.getActivity(c, 0, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            return rv
        }

        /** Activates the next saved theme, tells the user, and refreshes every theme widget. */
        fun cycle(c: Context) {
            WLog.init(c)
            runCatching {
                val list = HomeStore.themes.value.map { HT(JSONObject(it)) }
                WLog.i("widget: theme tap, ${list.size} themes, active=${HomeStore.activeId.value}")
                if (list.isNotEmpty()) {
                    val cur = list.indexOfFirst { it.id == HomeStore.activeId.value }
                    val next = list[(cur + 1) % list.size]
                    HomeStore.setActive(next.id)
                    Toast.makeText(c, next.name, Toast.LENGTH_SHORT).show()
                    WLog.i("widget: theme now ${next.name}")
                }
            }.onFailure { e -> WLog.e("theme cycle failed", e) }
            val mgr = AppWidgetManager.getInstance(c)
            mgr.getAppWidgetIds(ComponentName(c, ThemeWidget::class.java)).forEach { runCatching { mgr.updateAppWidget(it, build(c, it)) } }
        }
    }
}

/** Invisible activity behind the theme widget tap: switches theme and closes at once. */
class ThemeSwitchActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ThemeWidget.cycle(applicationContext)
        finish()
    }
}

/** Runs when a theme widget is added: draws it straight away (no UI). */
class ThemeConfigActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WLog.init(applicationContext)
        val id = intent?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        WLog.i("widget: theme config for id $id")
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
            runCatching { AppWidgetManager.getInstance(this).updateAppWidget(id, ThemeWidget.build(this, id)) }.onFailure { e -> WLog.e("theme config update failed", e) }
            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        }
        finish()
    }
}
