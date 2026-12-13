package com.example.schoolwidget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class Lesson(
    val subject: String,
    val room: String,
    val start: String,
    val end: String,
    val emoji: String
) {
    val startTime: LocalTime
        get() = LocalTime.parse(start)

    val endTime: LocalTime
        get() = LocalTime.parse(end)

    val timeLabel: String
        get() = "${startTime.format(FMT)}–${endTime.format(FMT)}"

    companion object {
        val FMT: DateTimeFormatter =
            DateTimeFormatter.ofPattern("H:mm")
    }
}

object ScheduleData {

    // Время звонков. Пользователь не может его изменить.
    private val slots = listOf(
        "08:30" to "09:15",
        "09:20" to "10:05",
        "10:15" to "11:00",
        "11:10" to "11:55",
        "12:10" to "12:55",
        "13:05" to "13:50",
        "13:55" to "14:40"
    )

    val orderedDays = listOf(
        DayOfWeek.MONDAY,
        DayOfWeek.TUESDAY,
        DayOfWeek.WEDNESDAY,
        DayOfWeek.THURSDAY,
        DayOfWeek.FRIDAY
    )

    private const val PREFS_NAME = "user_schedule"
    private const val SCHEDULE_KEY = "week_json"

    private fun lessons(
        vararg values: Triple<String, String, String>
    ): List<Lesson> {
        return values.mapIndexed { index, value ->
            Lesson(
                subject = value.first,
                room = value.second,
                start = slots[index].first,
                end = slots[index].second,
                emoji = value.third
            )
        }
    }

    // Начальное расписание
    val week: Map<DayOfWeek, List<Lesson>> = mapOf(

        DayOfWeek.MONDAY to lessons(
            Triple("Разговоры о важном", "205", "💬"),
            Triple("Русский язык", "205", "✏️"),
            Triple("Русский язык", "205", "✏️"),
            Triple("Физика", "205", "🧲"),
            Triple("Физика", "205", "🧲"),
            Triple("Алгебра", "211", "➗")
        ),

        DayOfWeek.TUESDAY to lessons(
            Triple("Химия", "208", "🧪"),
            Triple("Химия", "208", "🧪"),
            Triple("Геометрия", "211", "📐"),
            Triple("Английский язык", "111", "🇬🇧"),
            Triple("Английский язык", "111", "🇬🇧"),
            Triple("История", "222", "📚"),
            Triple("История", "222", "📚")
        ),

        DayOfWeek.WEDNESDAY to lessons(
            Triple("Физика", "205", "🧲"),
            Triple("Труд (технология)", "218, 101", "🛠️"),
            Triple("Литература", "109", "📖"),
            Triple("Литература", "205", "📖"),
            Triple("Алгебра", "205", "➗"),
            Triple("Алгебра", "205", "➗"),
            Triple("Родной язык", "205", "🗣️")
        ),

        DayOfWeek.THURSDAY to lessons(
            Triple("Геометрия", "208", "📐"),
            Triple("Биология", "208", "🧬"),
            Triple("Биология", "208", "🧬"),
            Triple("ОБЗР", "109", "🛡️"),
            Triple("Русский язык", "109", "✏️"),
            Triple("География", "220", "🌍"),
            Triple("География", "220", "🌍")
        ),

        DayOfWeek.FRIDAY to lessons(
            Triple("Вероятность и статистика", "205", "📊"),
            Triple("Обществознание", "222", "👥"),
            Triple("Информатика", "211", "💻"),
            Triple("Английский язык", "111", "🇬🇧"),
            Triple("Русский язык", "208", "✏️"),
            Triple("Литература", "208", "📖"),
            Triple("Физическая культура", "—", "🏃")
        )
    )

    val dayNames = mapOf(
        DayOfWeek.MONDAY to "понедельник",
        DayOfWeek.TUESDAY to "вторник",
        DayOfWeek.WEDNESDAY to "среду",
        DayOfWeek.THURSDAY to "четверг",
        DayOfWeek.FRIDAY to "пятницу"
    )

    fun homeworkKey(
        day: DayOfWeek,
        lessonIndex: Int
    ): String = "${day.value}_$lessonIndex"

    // Пустой урок для свободной позиции
    fun emptyLesson(index: Int): Lesson {
        val slot = slots[index.coerceIn(0, 6)]

        return Lesson(
            subject = "",
            room = "—",
            start = slot.first,
            end = slot.second,
            emoji = "📚"
        )
    }

    // Количество уроков в конкретный день
    fun getLessonCount(
        context: Context,
        day: DayOfWeek
    ): Int {
        return getWeek(context)[day]?.size ?: 0
    }

    // Получение персонального расписания
    fun getWeek(
        context: Context
    ): Map<DayOfWeek, List<Lesson>> {

        val prefs = context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        )

        val saved = prefs.getString(SCHEDULE_KEY, null)
            ?: return week

        return try {
            val root = JSONObject(saved)
            val result = mutableMapOf<DayOfWeek, List<Lesson>>()

            orderedDays.forEach { day ->
                val array = root.optJSONArray(day.name)

                if (array == null) {
                    result[day] = week[day].orEmpty()
                } else {
                    val count = array.length().coerceIn(1, 7)

                    val dayLessons = (0 until count).map { index ->
                        val item = array.optJSONObject(index)
                        val slot = slots[index]

                        if (item == null) {
                            emptyLesson(index)
                        } else {
                            Lesson(
                                subject = item.optString("subject", ""),
                                room = item.optString("room", "—"),
                                start = slot.first,
                                end = slot.second,
                                emoji = item.optString("emoji", "📚")
                            )
                        }
                    }

                    result[day] = dayLessons
                }
            }

            result

        } catch (_: Exception) {
            week
        }
    }

    // Сохранение всей недели
    fun saveWeek(
        context: Context,
        newWeek: Map<DayOfWeek, List<Lesson>>
    ) {
        val root = JSONObject()

        orderedDays.forEach { day ->
            val source = newWeek[day] ?: week[day].orEmpty()
            val count = source.size.coerceIn(1, 7)

            val array = JSONArray()

            repeat(count) { index ->
                val lesson = source.getOrNull(index)
                    ?: emptyLesson(index)

                val item = JSONObject().apply {
                    put("subject", lesson.subject)
                    put("room", lesson.room)
                    put("emoji", lesson.emoji)
                }

                array.put(item)
            }

            root.put(day.name, array)
        }

        context.getSharedPreferences(
            PREFS_NAME,
            Context.MODE_PRIVATE
        ).edit()
            .putString(SCHEDULE_KEY, root.toString())
            .apply()
    }

    // Изменение одного урока
    fun saveLesson(
        context: Context,
        day: DayOfWeek,
        index: Int,
        subject: String,
        room: String,
        emoji: String
    ) {
        if (index !in 0..6) return

        val current = getWeek(context).toMutableMap()
        val dayLessons = current[day].orEmpty().toMutableList()

        while (dayLessons.size <= index) {
            dayLessons.add(emptyLesson(dayLessons.size))
        }

        val slot = slots[index]

        dayLessons[index] = Lesson(
            subject = subject.trim(),
            room = room.trim().ifBlank { "—" },
            start = slot.first,
            end = slot.second,
            emoji = emoji.ifBlank { "📚" }
        )

        current[day] = dayLessons
        saveWeek(context, current)
    }

    // Изменение количества уроков в день
    fun setLessonCount(
        context: Context,
        day: DayOfWeek,
        count: Int
    ) {
        val safeCount = count.coerceIn(1, 7)

        val current = getWeek(context).toMutableMap()
        val oldLessons = current[day].orEmpty()

        val newLessons = (0 until safeCount).map { index ->
            oldLessons.getOrNull(index) ?: emptyLesson(index)
        }

        current[day] = newLessons
        saveWeek(context, current)
    }

    // Сохранение одного дня целиком
    fun saveDay(
        context: Context,
        day: DayOfWeek,
        lessons: List<Lesson>
    ) {
        val current = getWeek(context).toMutableMap()

        current[day] = lessons.take(7).mapIndexed { index, lesson ->
            val slot = slots[index]

            lesson.copy(
                start = slot.first,
                end = slot.second
            )
        }

        if (current[day].isNullOrEmpty()) {
            current[day] = listOf(emptyLesson(0))
        }

        saveWeek(context, current)
    }
}
