package com.example.schoolwidget

import android.app.PendingIntent
import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Bundle
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

class ScheduleWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        ids: IntArray
    ) {
        scheduleMinuteRefresh(context)
        ids.forEach { updateOne(context, manager, it) }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        updateOne(context, manager, appWidgetId)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)

        when (intent.action) {
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_BOOT_COMPLETED,
            ACTION_WIDGET_TICK -> refresh(context)
        }
    }

    companion object {

        private const val ACTION_WIDGET_TICK = "com.example.schoolwidget.WIDGET_TICK"

        private val dateFormat =
            DateTimeFormatter.ofPattern("dd.MM.yyyy")

        private const val WIDGET_REFRESH_INTERVAL = 30_000L

        private fun scheduleMinuteRefresh(context: Context) {
            val alarm = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            val intent = Intent(context, ScheduleWidgetProvider::class.java).apply {
                action = ACTION_WIDGET_TICK
            }
            val pending = PendingIntent.getBroadcast(
                context, 731, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val triggerAt = SystemClock.elapsedRealtime() + WIDGET_REFRESH_INTERVAL

            // Exact alarms avoid the long batching window used by inexact alarms
            // while the device is awake. Android may still defer them in Doze.
            if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S ||
                alarm.canScheduleExactAlarms()
            ) {
                try {
                    alarm.setExact(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        triggerAt,
                        pending
                    )
                } catch (_: SecurityException) {
                    alarm.set(
                        AlarmManager.ELAPSED_REALTIME_WAKEUP,
                        triggerAt,
                        pending
                    )
                }
            } else {
                alarm.set(
                    AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    triggerAt,
                    pending
                )
            }
        }

        private data class LessonChoice(
            val day: DayOfWeek,
            val index: Int,
            val lesson: Lesson,
            val active: Boolean
        )

        fun refresh(context: Context) {
            scheduleMinuteRefresh(context)
            val manager = AppWidgetManager.getInstance(context)

            val ids = manager.getAppWidgetIds(
                ComponentName(
                    context,
                    ScheduleWidgetProvider::class.java
                )
            )

            ids.forEach { updateOne(context, manager, it) }
        }

        private fun findNextChoice(
            context: Context,
            today: LocalDate,
            now: LocalTime
        ): LessonChoice? {

            val week = ScheduleData.getWeek(context)
            val todaysLessons = week[today.dayOfWeek].orEmpty()

            todaysLessons.forEachIndexed { index, lesson ->

                if (lesson.subject.isBlank()) return@forEachIndexed

                if (!now.isBefore(lesson.startTime) &&
                    now.isBefore(lesson.endTime)
                ) {
                    return LessonChoice(
                        today.dayOfWeek,
                        index,
                        lesson,
                        true
                    )
                }

                if (now.isBefore(lesson.startTime)) {
                    return LessonChoice(
                        today.dayOfWeek,
                        index,
                        lesson,
                        false
                    )
                }
            }

            for (offset in 1..7) {
                val day = today.plusDays(offset.toLong()).dayOfWeek
                val lessons = week[day].orEmpty()

                val firstIndex = lessons.indexOfFirst {
                    it.subject.isNotBlank()
                }

                if (firstIndex >= 0) {
                    return LessonChoice(
                        day,
                        firstIndex,
                        lessons[firstIndex],
                        false
                    )
                }
            }

            return null
        }

        private fun shortRoom(room: String): String {
            return if (room.isBlank() || room == "—") "кб:—" else "кб:$room"
        }

        private fun updateOne(
            context: Context,
            manager: AppWidgetManager,
            id: Int
        ) {

            val options = manager.getAppWidgetOptions(id)
            val height = maxOf(
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            )
            val width = maxOf(
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0),
                options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0)
            )

            // 4×2 stays on the compact layout so the room chip is pinned.
            val compact = height < 230

            val layout = if (compact) {
                R.layout.widget_schedule_compact
            } else {
                R.layout.widget_schedule
            }

            val views = RemoteViews(context.packageName, layout)

            val today = LocalDate.now()
            val now = LocalTime.now()

            val week = ScheduleData.getWeek(context)
            val choice = findNextChoice(context, today, now)
            val restEnabled = context.getSharedPreferences("school_theme", Context.MODE_PRIVATE)
                .getBoolean("rest_mode_enabled", true)
            val restMode = restEnabled && (choice == null || choice.day != today.dayOfWeek)

            applyTheme(context, views, width, height, compact)
            views.setViewVisibility(R.id.widget_content, if (restMode) View.GONE else View.VISIBLE)
            views.setViewVisibility(R.id.rest_overlay, if (restMode) View.VISIBLE else View.GONE)

            views.setTextViewText(
                R.id.widget_date,
                today.format(dateFormat)
            )

            if (restMode) {
                views.setTextViewText(R.id.rest_message, "ОТДЫХ!!")
                val restEmojis = context.getSharedPreferences("school_theme", Context.MODE_PRIVATE)
                    .getString("rest_emojis", "😎 🎉 🥳 🤩 🍕 💤")
                    .orEmpty().trim().split(Regex("\\s+")).filter { it.isNotBlank() }
                val splitAt = (restEmojis.size + 1) / 2
                views.setTextViewText(R.id.rest_emojis_top, restEmojis.take(splitAt).joinToString(" "))
                views.setTextViewText(R.id.rest_emojis_bottom, restEmojis.drop(splitAt).joinToString(" "))
            } else if (choice == null) {

                views.setTextViewText(R.id.label_next, "РАСПИСАНИЕ")
                views.setTextViewText(R.id.next_subject, "Уроков нет")
                views.setTextViewText(R.id.room_chip, "кб:—")
                views.setTextViewText(R.id.next_time, "")
                views.setTextViewText(R.id.day_label, "Хорошего дня!")
                views.setTextViewText(R.id.upcoming_list, "Нет запланированных уроков")
                views.setTextViewText(R.id.homework, "📝 Домашние задания")

            } else {

                val lesson = choice.lesson

                val dayLabel =
                    if (choice.day == today.dayOfWeek) {
                        if (choice.active) {
                            "Сейчас идёт урок"
                        } else {
                            "Сегодня"
                        }
                    } else {
                        "В ${
                            ScheduleData.dayNames[choice.day]
                                ?: "следующий учебный день"
                        }"
                    }

                views.setTextViewText(
                    R.id.label_next,
                    if (choice.active) {
                        "СЕЙЧАС ИДЁТ УРОК"
                    } else {
                        "СЛЕДУЮЩИЙ УРОК"
                    }
                )

                views.setTextViewText(
                    R.id.next_subject,
                    "${lesson.emoji} ${lesson.subject}"
                )

                views.setTextViewText(
                    R.id.room_chip,
                    shortRoom(lesson.room)
                )

                views.setTextViewText(
                    R.id.next_time,
                    lesson.timeLabel
                )

                val countdownLabel = when {
                    choice.active -> {
                        val minutes = java.time.Duration.between(now, lesson.endTime)
                            .toMinutes().coerceAtLeast(0)
                        "До конца: $minutes мин"
                    }
                    choice.day == today.dayOfWeek -> {
                        val minutes = java.time.Duration.between(now, lesson.startTime)
                            .toMinutes().coerceAtLeast(0)
                        "Через $minutes мин"
                    }
                    else -> dayLabel
                }

                views.setTextViewText(
                    R.id.day_label,
                    countdownLabel
                )

                val dayLessons = week[choice.day].orEmpty()

                val upcoming = dayLessons
                    .drop(choice.index + 1)
                    .filter { it.subject.isNotBlank() }
                    .take(if (compact) 1 else 3)

                val upcomingText =
                    if (upcoming.isEmpty()) {
                        "Это последний урок"
                    } else {
                        upcoming.joinToString("\n\n") { item ->
                            "${item.emoji} ${item.subject}\n" +
                                "${item.startTime.format(Lesson.FMT)} · ${shortRoom(item.room)}"
                        }
                    }

                views.setTextViewText(
                    R.id.upcoming_list,
                    upcomingText
                )

                val prefs = context.getSharedPreferences(
                    "homework",
                    Context.MODE_PRIVATE
                )

                val hw = prefs.getString(
                    ScheduleData.homeworkKey(
                        choice.day,
                        choice.index
                    ),
                    ""
                ).orEmpty()

                views.setTextViewText(
                    R.id.homework,
                    if (hw.isBlank()) {
                        "📝 ДЗ: нажми, чтобы добавить"
                    } else {
                        "📝 ДЗ: $hw"
                    }
                )
            }

            val openIntent = Intent(
                context,
                MainActivity::class.java
            )

            val open = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or
                    PendingIntent.FLAG_IMMUTABLE
            )

            views.setOnClickPendingIntent(R.id.homework, open)
            views.setOnClickPendingIntent(R.id.next_subject, open)

            manager.updateAppWidget(id, views)
        }

        private fun luminance(color: Int): Int {
            return (Color.red(color) * 299 +
                Color.green(color) * 587 +
                Color.blue(color) * 114) / 1000
        }

        private fun contrast(color: Int): Int {
            return if (luminance(color) > 145) {
                Color.rgb(20, 25, 32)
            } else {
                Color.rgb(235, 239, 245)
            }
        }

        private fun mix(base: Int, toward: Int, amount: Float): Int {
            val t = amount.coerceIn(0f, 1f)
            fun channel(from: Int, to: Int) =
                (from + (to - from) * t).toInt().coerceIn(0, 255)

            return Color.rgb(
                channel(Color.red(base), Color.red(toward)),
                channel(Color.green(base), Color.green(toward)),
                channel(Color.blue(base), Color.blue(toward))
            )
        }

        private fun chipColor(panel: Int): Int {
            return if (luminance(panel) > 160) {
                mix(panel, Color.BLACK, 0.1f)
            } else {
                mix(panel, Color.WHITE, 0.2f)
            }
        }

        private fun roundedBitmap(
            color: Int,
            widthDp: Int,
            heightDp: Int,
            radiusDp: Float,
            density: Float
        ): Bitmap {
            val width = (widthDp * density).toInt().coerceIn(8, 1400)
            val height = (heightDp * density).toInt().coerceIn(8, 1400)
            val radius = radiusDp * density
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
            }
            canvas.drawRoundRect(
                RectF(0f, 0f, width.toFloat(), height.toFloat()),
                radius,
                radius,
                paint
            )
            return bitmap
        }

        private fun paintSurface(
            context: Context,
            views: RemoteViews,
            surfaceId: Int,
            imageId: Int,
            color: Int,
            widthDp: Int,
            heightDp: Int,
            radiusDp: Float
        ) {
            // RemoteViews must only invoke @RemotableViewMethod methods.
            // setBackgroundTintList is not a supported RemoteViews action on
            // many Android launchers (including some OEM launchers), and can
            // cause the whole widget to display "Unable to load widget".
            // Use a bitmap ImageView as the tinted surface instead.
            if (surfaceId == 0 || imageId == 0) return

            val density = context.resources.displayMetrics.density
            views.setImageViewBitmap(
                imageId,
                roundedBitmap(color, widthDp, heightDp, radiusDp, density)
            )
            views.setViewVisibility(imageId, View.VISIBLE)
            views.setInt(
                surfaceId,
                "setBackgroundResource",
                android.R.color.transparent
            )
        }

        private fun applyTheme(
            context: Context,
            views: RemoteViews,
            widthDp: Int,
            heightDp: Int,
            compact: Boolean
        ) {

            val prefs = context.getSharedPreferences(
                "school_theme",
                Context.MODE_PRIVATE
            )

            val background = prefs.getInt(
                "background",
                Color.rgb(23, 28, 37)
            )

            val cards = prefs.getInt(
                "cards",
                Color.rgb(37, 46, 59)
            )

            val accent = prefs.getInt(
                "accent",
                Color.rgb(174, 187, 208)
            )

            val brightness = prefs.getInt(
                "brightness",
                100
            ).coerceIn(35, 100)
            val opacity = prefs.getInt("widget_opacity", 100).coerceIn(20, 100)
            val contentOpacity = prefs.getInt("widget_content_opacity", 100).coerceIn(20, 100) / 100f
            val cornerRadius = prefs.getInt("corner_radius", 18).coerceIn(0, 30).toFloat()

            fun adjust(color: Int): Int {
                val factor = brightness / 100f

                return Color.rgb(
                    (Color.red(color) * factor).toInt(),
                    (Color.green(color) * factor).toInt(),
                    (Color.blue(color) * factor).toInt()
                )
            }

            fun applyOpacity(color: Int): Int =
                Color.argb(opacity * 255 / 100, Color.red(color), Color.green(color), Color.blue(color))

            val bgOpaque = adjust(background)
            val panelOpaque = adjust(cards)
            val bg = applyOpacity(bgOpaque)
            val panel = applyOpacity(panelOpaque)
            val accentColor = adjust(accent)
            val chip = applyOpacity(chipColor(panelOpaque))
            val ink = contrast(panelOpaque)
            val onBg = contrast(bgOpaque)

            val safeWidth = if (widthDp > 0) widthDp else 280
            val safeHeight = if (heightDp > 0) heightDp else 140
            val cardHeight = (safeHeight - 46).coerceAtLeast(48)
            val leftWidth = ((safeWidth - 16) * 0.54f).toInt().coerceAtLeast(80)
            val rightWidth = (safeWidth - 16 - leftWidth).coerceAtLeast(70)

            paintSurface(
                context, views, R.id.widget_root, R.id.bg_root,
                bg, safeWidth, safeHeight, cornerRadius
            )
            paintSurface(
                context, views, R.id.panel_next, R.id.bg_next,
                panel, leftWidth, cardHeight, cornerRadius
            )
            paintSurface(
                context, views, R.id.panel_upcoming, R.id.bg_upcoming,
                panel, rightWidth, cardHeight, cornerRadius
            )
            if (compact) {
                paintSurface(
                    context, views, R.id.widget_root, R.id.bg_root,
                    bg, safeWidth, safeHeight, cornerRadius
                )
                paintSurface(
                    context, views, R.id.panel_next, R.id.bg_next,
                    panel, leftWidth, cardHeight, cornerRadius
                )
                paintSurface(
                    context, views, R.id.panel_upcoming, R.id.bg_upcoming,
                    panel, rightWidth, cardHeight, cornerRadius
                )
                paintSurface(
                    context, views, R.id.homework_surface, R.id.bg_homework,
                    panel, safeWidth - 10, 32, cornerRadius
                )
                paintSurface(
                    context, views, R.id.room_chip_surface, R.id.bg_chip,
                    chip, 64, 26, minOf(30f, cornerRadius + 8f)
                )
            }

            views.setTextColor(R.id.widget_date, onBg)
            views.setTextColor(R.id.widget_title, onBg)
            views.setTextColor(R.id.label_next, accentColor)
            views.setTextColor(R.id.label_further, accentColor)
            views.setTextColor(R.id.next_subject, ink)
            views.setTextColor(R.id.next_time, ink)
            views.setTextColor(R.id.upcoming_list, ink)
            views.setTextColor(R.id.day_label, ink)
            views.setTextColor(R.id.homework, ink)
            views.setTextColor(R.id.room_chip, contrast(chip))

            // Separate opacity for widget text, labels, and emoji/icons.
            listOf(
                R.id.widget_title, R.id.widget_date,
                R.id.label_next, R.id.label_further,
                R.id.next_subject, R.id.next_time, R.id.room_chip,
                R.id.upcoming_list, R.id.day_label, R.id.homework,
                R.id.rest_message, R.id.rest_emojis_top, R.id.rest_emojis_bottom
            ).forEach { viewId ->
                views.setFloat(viewId, "setAlpha", contentOpacity)
            }
        }
    }
}
