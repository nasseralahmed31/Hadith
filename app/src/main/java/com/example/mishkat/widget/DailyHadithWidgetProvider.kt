package com.example.mishkat.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.example.R
import com.example.mishkat.MainActivity
import com.example.mishkat.data.model.Hadith
import com.example.mishkat.data.repository.HadithRepository
import com.example.mishkat.data.search.SearchEngine
import com.example.mishkat.util.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DailyHadithWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        for (appWidgetId in appWidgetIds) {
            renderCachedWidget(context, appWidgetManager, appWidgetId)
        }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val (hadith, source) = SearchEngine(context).getDailyHadith()
                saveWidgetCache(context, hadith, source)
                updateAllWidgets(context)
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH_HADITH) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                    val prevUid = prefs.getString(KEY_UID, null)
                    val exclude = if (prevUid != null) setOf(prevUid) else emptySet()
                    val (hadith, source) = SearchEngine(context).getRandomHadith(
                        excludeUids = exclude,
                        repository = HadithRepository(context)
                    )
                    saveWidgetCache(context, hadith, source, isDaily = false)
                    updateAllWidgets(context)
                } catch (_: Exception) {
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    companion object {
        const val ACTION_REFRESH_HADITH = "com.example.mishkat.widget.ACTION_REFRESH_HADITH"
        private const val PREFS_NAME = "mishkat_widget_prefs"
        private const val KEY_UID = "hadith_uid"
        private const val KEY_TEXT = "hadith_text"
        private const val KEY_SOURCE = "hadith_source"
        private const val KEY_IS_DAILY = "is_daily"

        private const val DEFAULT_TEXT = "إِنَّمَا الأَعْمَالُ بِالنِّيَّاتِ، وَإِنَّمَا لِكُلِّ امْرِئٍ مَا نَوَى."
        private const val DEFAULT_SOURCE = "عمر بن الخطاب · صحيح البخاري"

        fun saveWidgetCache(
            context: Context,
            hadith: Hadith,
            collectionName: String,
            isDaily: Boolean = true
        ) {
            val matn = hadith.resolvedMatn ?: hadith.fullText
            val sourceLine = buildString {
                hadith.cleanNarrator?.let {
                    append(it)
                    append(" · ")
                }
                append(collectionName)
            }
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_UID, hadith.uniqueId)
                .putString(KEY_TEXT, matn)
                .putString(KEY_SOURCE, sourceLine)
                .putBoolean(KEY_IS_DAILY, isDaily)
                .apply()
        }

        fun syncDailyHadith(context: Context, hadith: Hadith, collectionName: String) {
            saveWidgetCache(context, hadith, collectionName, isDaily = true)
            updateAllWidgets(context)
        }

        fun updateAllWidgets(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, DailyHadithWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            for (id in ids) {
                renderCachedWidget(context, manager, id)
            }
        }

        private fun renderCachedWidget(
            context: Context,
            manager: AppWidgetManager,
            appWidgetId: Int
        ) {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val uid = prefs.getString(KEY_UID, null)
            val text = prefs.getString(KEY_TEXT, DEFAULT_TEXT) ?: DEFAULT_TEXT
            val source = prefs.getString(KEY_SOURCE, DEFAULT_SOURCE) ?: DEFAULT_SOURCE
            val isDaily = prefs.getBoolean(KEY_IS_DAILY, true)

            val views = RemoteViews(context.packageName, R.layout.widget_daily_hadith)
            views.setTextViewText(
                R.id.widget_title,
                if (isDaily) "حديث اليوم · مِشكاة" else "حديث للتأمل · مِشكاة"
            )
            views.setTextViewText(R.id.widget_hadith_text, text)
            views.setTextViewText(R.id.widget_source_text, source)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (!uid.isNullOrBlank()) {
                    putExtra(NotificationHelper.EXTRA_HADITH_ID, uid)
                }
            }
            val openPending = PendingIntent.getActivity(
                context,
                appWidgetId,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)

            val refreshIntent = Intent(context, DailyHadithWidgetProvider::class.java).apply {
                action = ACTION_REFRESH_HADITH
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                appWidgetId + 10_000,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh_btn, refreshPending)

            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
