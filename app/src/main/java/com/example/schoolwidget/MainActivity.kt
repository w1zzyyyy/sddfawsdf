package com.example.schoolwidget

import android.app.Activity
import android.app.AlertDialog
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.res.ColorStateList
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.EditText
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import java.time.DayOfWeek
import java.time.LocalDate

class MainActivity : Activity() {

    private var selectedTab = 0

    private val prefs by lazy {
        getSharedPreferences("school_theme", MODE_PRIVATE)
    }

    private var backgroundColor = Color.rgb(23, 28, 37)
    private var cardColor = Color.rgb(37, 46, 59)
    private var accentColor = Color.rgb(174, 187, 208)
    private var brightness = 100
    private var cornerRadius = 18

    private var widgetOpacity = 100
    private var widgetContentOpacity = 100
    private var animationSpeed = 1f
    private var dropAnimationEnabled = true
    private var restModeEnabled = true
    private var appTheme = "dark"
    private var appLanguage = "ru"

    private val mutedColor: Int
        get() = if (appTheme == "light") Color.rgb(105, 113, 125) else Color.rgb(181, 192, 208)

    private lateinit var root: LinearLayout
    private lateinit var page: LinearLayout
    private lateinit var navigation: LinearLayout
    private lateinit var scrollContainer: ScrollView
    private var savedScrollY = 0
    private var animateNextRender = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadTheme()
        render()
        requestExactAlarmAccessIfNeeded()
    }

    override fun onResume() {
        super.onResume()
        if (::root.isInitialized) {
            ScheduleWidgetProvider.refresh(this)
        }
    }

    private fun requestExactAlarmAccessIfNeeded() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        val alarm = getSystemService(ALARM_SERVICE) as android.app.AlarmManager
        if (alarm.canScheduleExactAlarms()) {
            Toast.makeText(
                this,
                if (appLanguage == "ru") "Точное обновление уже включено" else "Precise updates are already enabled",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val isRu = appLanguage == "ru"
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(22), dp(22), dp(22), dp(18))
            background = rounded(card(), 26)
        }

        val icon = TextView(this).apply {
            text = "◷"
            textSize = 30f
            gravity = Gravity.CENTER
            setTextColor(accent())
            background = rounded(
                if (appTheme == "light") Color.rgb(235, 239, 249)
                else Color.rgb(54, 49, 70),
                18
            )
        }
        content.addView(icon, LinearLayout.LayoutParams(dp(58), dp(58)))
        addSpace(content, 16)

        content.addView(
            text(
                if (isRu) "Точное обновление таймера" else "Precise timer updates",
                20f,
                contrastColor(card()),
                true
            )
        )
        addSpace(content, 9)
        content.addView(
            text(
                if (isRu) {
                    "Чтобы таймер виджета обновлялся каждые 30 секунд, разреши точные будильники для School Widget."
                } else {
                    "To refresh the widget timer every 30 seconds, allow exact alarms for School Widget."
                },
                14f,
                mutedColor
            )
        )
        addSpace(content, 20)

        val dialog = AlertDialog.Builder(this)
            .setView(content)
            .create()

        content.addView(
            makeButton(
                if (isRu) "Открыть настройки" else "Open settings",
                accent(),
                if (appTheme == "light") Color.WHITE else Color.rgb(25, 22, 32)
            ) {
                dialog.dismiss()
                try {
                    startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                            Uri.parse("package:$packageName")
                        )
                    )
                } catch (_: Exception) {
                    startActivity(
                        Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.parse("package:$packageName")
                        )
                    )
                }
            },
        )
        addSpace(content, 8)
        content.addView(
            makeButton(
                if (isRu) "Позже" else "Later",
                card(),
                contrastColor(card())
            ) {
                dialog.dismiss()
            }
        )

        dialog.show()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
    }

    private fun dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()

    private fun loadTheme() {
        appTheme = prefs.getString("app_theme", "dark") ?: "dark"
        appLanguage = prefs.getString("app_language", "ru") ?: "ru"
        backgroundColor = prefs.getInt(
            "background",
            Color.rgb(23, 28, 37)
        )

        cardColor = prefs.getInt(
            "cards",
            Color.rgb(37, 46, 59)
        )

        accentColor = prefs.getInt(
            "accent",
            Color.rgb(174, 187, 208)
        )

        brightness = prefs.getInt("brightness", 100)
        cornerRadius = prefs.getInt("corner_radius", 18).coerceIn(0, 30)
        widgetOpacity = prefs.getInt("widget_opacity", 100).coerceIn(20, 100)
        widgetContentOpacity = prefs.getInt("widget_content_opacity", 100).coerceIn(20, 100)
        animationSpeed = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)[prefs.getInt("animation_speed_index", 2).coerceIn(0, 6)]
        dropAnimationEnabled = prefs.getBoolean("drop_animation_enabled", true)
        restModeEnabled = prefs.getBoolean("rest_mode_enabled", true)
    }

    private fun saveTheme() {
        prefs.edit()
            .putInt("background", backgroundColor)
            .putInt("cards", cardColor)
            .putInt("accent", accentColor)
            .putInt("brightness", brightness)
            .putInt("corner_radius", cornerRadius)
            .putInt("widget_opacity", widgetOpacity)
            .putInt("widget_content_opacity", widgetContentOpacity)
            .apply()

        ScheduleWidgetProvider.refresh(this)
    }

    private fun adjustedColor(color: Int): Int {
        val factor = brightness.coerceIn(35, 100) / 100f

        return Color.rgb(
            (Color.red(color) * factor).toInt(),
            (Color.green(color) * factor).toInt(),
            (Color.blue(color) * factor).toInt()
        )
    }

    private fun contrastColor(color: Int): Int {
        val luminance =
            (Color.red(color) * 299 +
             Color.green(color) * 587 +
             Color.blue(color) * 114) / 1000

        return if (luminance > 145) {
            Color.rgb(20, 25, 32)
        } else {
            Color.rgb(235, 239, 245)
        }
    }

    private fun bg() = if (appTheme == "light") Color.rgb(248, 249, 252) else Color.rgb(16, 18, 24)
    private fun card() = if (appTheme == "light") Color.rgb(255, 255, 255) else Color.rgb(34, 37, 46)
    private fun accent() = if (appTheme == "light") Color.rgb(35, 40, 48) else Color.rgb(225, 230, 238)

    private fun tr(value: String): String {
        if (appLanguage != "en") return value
        val translations = mapOf(
            "Главная" to "Home", "Расписание" to "Schedule", "ДЗ" to "Homework",
            "Оформление" to "Appearance", "School Widget" to "School Widget",
            "Твоё расписание всегда под рукой." to "Your schedule is always at hand.",
            "СЕГОДНЯ" to "TODAY", "Уроков:" to "Lessons:",
            "＋ ДОБАВИТЬ ВИДЖЕТ НА ЭКРАН" to "＋ ADD WIDGET TO HOME SCREEN",
            "Продолжить →" to "Continue →",
            "Настрой расписание и оформление под себя." to "Customize your schedule and look.",
            "создано by danL1ch" to "created by danL1ch",
            "✈  Telegram-канал School Widget" to "✈  School Widget Telegram channel",
            "Открыть канал" to "Open channel",
            "ПО ВОПРОСАМ ОБРАЩАТЬСЯ В ТЕЛЕГРАММ" to "FOR QUESTIONS, CONTACT US ON TELEGRAM",
            "Моё расписание" to "My schedule",
            "Нажми на урок, чтобы изменить предмет или кабинет." to "Tap a lesson to edit its subject or room.",
            "Заполнить недельную таблицу" to "Fill in weekly schedule",
            "＋ Добавить виджет" to "＋ Add widget",
            "Домашние задания" to "Homework",
            "Нажми на урок, чтобы добавить задание или отметить его выполненным." to "Tap a lesson to add homework or mark it complete.",
            "Выполнено:" to "Completed:",
            "＋ Добавить домашнее задание" to "＋ Add homework",
            "Пока заданий нет. Добавь первое — оно появится здесь." to "No homework yet. Add the first task to see it here.",
            "Выбери готовую тему или настрой цвета самостоятельно." to "Choose a preset theme or customize the colors.",
            "ГОТОВЫЕ ТЕМЫ" to "PRESET THEMES",
            "РУЧНАЯ НАСТРОЙКА" to "CUSTOMIZE",
            "Яркость:" to "Brightness:",
            "Прозрачность виджета:" to "Widget background opacity:",
            "Прозрачность текста и иконок:" to "Text and icons opacity:",
            "Скругление углов:" to "Corner radius:",
            "Сбросить оформление" to "Reset appearance",
            "Фон" to "Background", "Карточки" to "Cards", "Акцент" to "Accent",
            "Оттенок" to "Hue", "Насыщенность" to "Saturation", "Светлота" to "Lightness"
        )
        return translations[value] ?: value
    }

    private fun text(
        value: String,
        size: Float,
        color: Int,
        bold: Boolean = false
    ): TextView {
        return TextView(this).apply {
            text = tr(value)
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }
    }

    private fun rounded(color: Int, radius: Int = 20): GradientDrawable {
        // Glass-эффект применяется только к интерфейсу приложения, не к RemoteViews виджета.
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.argb(238, Color.red(color), Color.green(color), Color.blue(color)),
                Color.argb(218, Color.red(color), Color.green(color), Color.blue(color))
            )
        ).apply {
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), Color.argb(52, 255, 255, 255))
        }
    }

    private fun opaqueGlass(color: Int, radius: Int): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                Color.rgb(
                    (Color.red(color) + 8).coerceAtMost(255),
                    (Color.green(color) + 8).coerceAtMost(255),
                    (Color.blue(color) + 8).coerceAtMost(255)
                ),
                color
            )
        ).apply {
            cornerRadius = dp(radius).toFloat()
            setStroke(dp(1), Color.argb(90, 255, 255, 255))
        }
    }

    private fun styleSeekBar(seekBar: SeekBar) {
        val tint = ColorStateList.valueOf(accent())
        seekBar.progressTintList = tint
        seekBar.thumbTintList = tint
        seekBar.progressBackgroundTintList = ColorStateList.valueOf(mutedColor)
    }

    private fun makeButton(
        title: String,
        color: Int = card(),
        textColor: Int = contrastColor(color),
        action: () -> Unit
    ): TextView {
        return text(title, 14f, textColor, true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(13), dp(13), dp(13), dp(13))
            background = rounded(color, 18)
            isClickable = true
            isFocusable = true
            setOnClickListener { action() }
        }
    }

    private fun addSpace(parent: LinearLayout, height: Int) {
        parent.addView(
            View(this),
            LinearLayout.LayoutParams(1, dp(height))
        )
    }

    private fun addCard(
        parent: LinearLayout,
        child: View,
        bottom: Int = 8
    ) {
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        lp.bottomMargin = dp(bottom)
        parent.addView(child, lp)
    }

    private fun showAppSettings() {
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(16))
            background = GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(
                    Color.argb(166, Color.red(card()), Color.green(card()), Color.blue(card())),
                    Color.argb(148, Color.red(card()), Color.green(card()), Color.blue(card()))
                )
            ).apply {
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), Color.argb(85, 255, 255, 255))
            }
        }
        content.addView(text(if (appLanguage == "ru") "Настройки" else "Settings", 22f, contrastColor(card()), true))
        addSpace(content, 14)
        content.addView(text(if (appLanguage == "ru") "Тема приложения" else "App theme", 14f, mutedColor, true))
        val themes = arrayOf(if (appLanguage == "ru") "Светлая" else "Light", if (appLanguage == "ru") "Тёмная" else "Dark")
        content.addView(makeButton("☀  ${themes[0]}", card(), contrastColor(card())) {
            appTheme = "light"
            prefs.edit().putString("app_theme", appTheme).apply()
            render()
        }.apply { setPadding(dp(12), dp(10), dp(12), dp(10)) })
        addSpace(content, 6)
        content.addView(makeButton("☾  ${themes[1]}", card(), contrastColor(card())) {
            appTheme = "dark"
            prefs.edit().putString("app_theme", appTheme).apply()
            render()
        }.apply { setPadding(dp(12), dp(10), dp(12), dp(10)) })
        addSpace(content, 14)
        content.addView(text(if (appLanguage == "ru") "Обновление таймера" else "Timer updates", 14f, mutedColor, true))
        addSpace(content, 6)
        content.addView(makeButton(
            if (appLanguage == "ru") "◷  Включить точное обновление" else "◷  Enable precise updates",
            card(), contrastColor(card())
        ) { requestExactAlarmAccessIfNeeded() })
        addSpace(content, 14)
        content.addView(text(if (appLanguage == "ru") "Режим отдыха виджета" else "Widget rest mode", 14f, mutedColor, true))
        val restToggle = CheckBox(this).apply {
            text = if (appLanguage == "ru") "Показывать «ОТДЫХ!!» после уроков" else "Show “REST!!” after lessons"
            setTextColor(contrastColor(card()))
            buttonTintList = ColorStateList.valueOf(accent())
            isChecked = restModeEnabled
            setOnCheckedChangeListener { _, checked ->
                restModeEnabled = checked
                prefs.edit().putBoolean("rest_mode_enabled", checked).apply()
                ScheduleWidgetProvider.refresh(this@MainActivity)
            }
        }
        content.addView(restToggle)
        addSpace(content, 6)
        content.addView(makeButton(
            if (appLanguage == "ru") "😀  Настроить смайлы отдыха" else "😀  Customize rest emojis",
            card(), contrastColor(card())
        ) {
            val emojiInput = EditText(this@MainActivity).apply {
                setText(prefs.getString("rest_emojis", "😎 🎉 🥳 🤩 🍕 💤"))
                hint = if (appLanguage == "ru") "Например: 😎 🎉 🥳 🤩 🍕 💤" else "For example: 😎 🎉 🥳 🤩 🍕 💤"
                textSize = 20f
                setTextColor(contrastColor(card()))
                setHintTextColor(mutedColor)
                setSingleLine(true)
            }
            AlertDialog.Builder(this@MainActivity)
                .setTitle(if (appLanguage == "ru") "Смайлы для режима отдыха" else "Rest mode emojis")
                .setMessage(if (appLanguage == "ru") "Введи любые смайлы через пробел." else "Enter any emojis separated by spaces.")
                .setView(emojiInput)
                .setNegativeButton(if (appLanguage == "ru") "Отмена" else "Cancel", null)
                .setPositiveButton(if (appLanguage == "ru") "Сохранить" else "Save") { _, _ ->
                    val chosen = emojiInput.text.toString().trim().ifBlank { "😎 🎉 🥳 🤩 🍕 💤" }
                    prefs.edit().putString("rest_emojis", chosen).apply()
                    ScheduleWidgetProvider.refresh(this@MainActivity)
                }
                .show()
        })
        addSpace(content, 12)
        content.addView(text(if (appLanguage == "ru") "Анимация падения страниц" else "Page drop animation", 14f, mutedColor, true))
        val animationToggle = CheckBox(this).apply {
            text = if (appLanguage == "ru") "Включить плавное падение" else "Enable page drop animation"
            setTextColor(contrastColor(card()))
            buttonTintList = ColorStateList.valueOf(accent())
            isChecked = dropAnimationEnabled
            setOnCheckedChangeListener { _, checked ->
                dropAnimationEnabled = checked
                prefs.edit().putBoolean("drop_animation_enabled", checked).apply()
            }
        }
        content.addView(animationToggle)
        addSpace(content, 8)
        content.addView(text(if (appLanguage == "ru") "Скорость анимации" else "Animation speed", 14f, mutedColor, true))
        val speedValues = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f)
        val speedLabel = text(
            if (appLanguage == "ru") "Скорость падения: ${animationSpeed}x" else "Drop speed: ${animationSpeed}x",
            13f, contrastColor(card())
        ).apply { setPadding(0, dp(5), 0, dp(4)) }
        content.addView(speedLabel)
        val speedBar = SeekBar(this).apply {
            styleSeekBar(this)
            max = speedValues.lastIndex
            progress = speedValues.indexOf(animationSpeed).coerceAtLeast(0)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    animationSpeed = speedValues[progress]
                    val speedText = if (animationSpeed % 1f == 0f) animationSpeed.toInt().toString() else animationSpeed.toString()
                    speedLabel.text = if (appLanguage == "ru") "Скорость падения: ${speedText}x" else "Drop speed: ${speedText}x"
                    prefs.edit().putInt("animation_speed_index", progress).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        }
        content.addView(speedBar)
        addSpace(content, 12)
        content.addView(text(if (appLanguage == "ru") "Язык приложения" else "App language", 14f, mutedColor, true))
        addSpace(content, 6)
        content.addView(makeButton("Русский", card(), contrastColor(card())) {
            appLanguage = "ru"
            prefs.edit().putString("app_language", appLanguage).apply()
            render()
        })
        addSpace(content, 6)
        content.addView(makeButton("English", card(), contrastColor(card())) {
            appLanguage = "en"
            prefs.edit().putString("app_language", appLanguage).apply()
            render()
        })
        addSpace(content, 10)
        content.addView(makeButton(if (appLanguage == "ru") "Закрыть" else "Close", accent(), contrastColor(accent())) { })
        val dialog = AlertDialog.Builder(this).setView(content).create()
        content.getChildAt(content.childCount - 1).setOnClickListener { dialog.dismiss() }
        dialog.show()
        dialog.window?.apply {
            setBackgroundDrawableResource(android.R.color.transparent)
            setDimAmount(0.32f)
            addFlags(android.view.WindowManager.LayoutParams.FLAG_DIM_BEHIND)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                addFlags(android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                setBackgroundBlurRadius(dp(72))
                attributes = attributes.apply {
                    blurBehindRadius = dp(88)
                }
            }
            setLayout(
                (resources.displayMetrics.widthPixels - dp(28)).coerceAtLeast(dp(280)),
                android.view.WindowManager.LayoutParams.WRAP_CONTENT
            )
        }
    }

    private fun render() {
        if (::scrollContainer.isInitialized) savedScrollY = scrollContainer.scrollY
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg())
        }

        page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(38), dp(17), dp(20))
        }

        scrollContainer = ScrollView(this).apply {
            isFillViewport = true
            addView(page)
        }

        root.addView(
            scrollContainer,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        navigation = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(5), dp(5), dp(5), dp(5))
            background = rounded(card(), 22)
        }

        root.addView(
            navigation,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(76)
            ).apply {
                leftMargin = dp(8)
                rightMargin = dp(8)
                bottomMargin = dp(12)
            }
        )

        setContentView(root)
        if (savedScrollY > 0) {
            page.viewTreeObserver.addOnGlobalLayoutListener(object : android.view.ViewTreeObserver.OnGlobalLayoutListener {
                override fun onGlobalLayout() {
                    if (page.viewTreeObserver.isAlive) {
                        page.viewTreeObserver.removeOnGlobalLayoutListener(this)
                    }
                    scrollContainer.scrollTo(0, savedScrollY)
                }
            })
        }

        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.END or Gravity.CENTER_VERTICAL
        }
        val settingsButton = text("⚙", 25f, contrastColor(bg()), true).apply {
            gravity = Gravity.CENTER
            setPadding(dp(13), dp(5), dp(5), dp(9))
            isClickable = true
            isFocusable = true
            setOnClickListener { showAppSettings() }
        }
        topBar.addView(settingsButton, LinearLayout.LayoutParams(dp(48), dp(48)))
        page.addView(topBar)

        window.statusBarColor = bg()
        window.navigationBarColor = bg()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            window.decorView.systemUiVisibility =
                if (appTheme == "light") View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
                else 0
        }

        when (selectedTab) {
            0 -> showHome()
            1 -> showSchedule()
            2 -> showHomework()
            3 -> showAppearance()
        }

        // Consistent glass creator credit at the bottom of every tab.
        addSpace(page, 18)
        val creatorFooter = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(card(), 18)
            if (selectedTab == 0 && dropAnimationEnabled) {
                alpha = 0f
                translationY = -dp(34).toFloat()
            }
        }
        creatorFooter.addView(
            text("создано by danL1ch", 12f, mutedColor, true).apply {
                gravity = Gravity.CENTER
            }
        )
        addCard(page, creatorFooter, 8)

        if (selectedTab == 0 && dropAnimationEnabled) {
            creatorFooter.post {
                creatorFooter.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setStartDelay((200L * (page.childCount - 1) / animationSpeed).toLong())
                    .setDuration((920L / animationSpeed).toLong().coerceAtLeast(180L))
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }

        if (animateNextRender && selectedTab != 0) animatePageContent()
        animateNextRender = false
        renderNavigation()
    }

    private fun animatePageContent() {
        if (!dropAnimationEnabled) return
        val durationScale = 1f / animationSpeed
        val baseDuration = (920L * durationScale).toLong().coerceAtLeast(180L)
        val baseDelay = (200L * durationScale).toLong()
        val children = (1 until page.childCount).map { page.getChildAt(it) }

        children.forEachIndexed { index, view ->
            if (dropAnimationEnabled) {
                view.alpha = 0f
                view.translationY = -dp(34).toFloat()
            }
            view.animate()
                .translationY(0f)
                .alpha(1f)
                .setStartDelay(baseDelay * index)
                .setDuration(baseDuration)
                .setInterpolator(DecelerateInterpolator())
                .start()
        }
    }

    private fun renderNavigation() {
        navigation.removeAllViews()

        val icons = listOf("⌂", "▦", "✓", "◉")
        val names = listOf("Главная", "Расписание", "ДЗ", "Оформление").map { tr(it) }

        names.forEachIndexed { index, name ->
            val selected = selectedTab == index

            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setPadding(dp(3), dp(3), dp(3), dp(3))
                setOnClickListener {
                    selectedTab = index
                    animateNextRender = true
                    render()
                }
            }

            item.addView(
                text(
                    icons[index],
                    29f,
                    contrastColor(card()),
                    true
                ).apply {
                    gravity = Gravity.CENTER
                }
            )

            item.addView(
                text(
                    name,
                    11f,
                    if (selected) contrastColor(card()) else mutedColor,
                    selected
                ).apply {
                    gravity = Gravity.CENTER
                    setPadding(0, dp(2), 0, 0)
                }
            )

            navigation.addView(
                item,
                LinearLayout.LayoutParams(
                    0,
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    1f
                )
            )
        }
    }

    // ГЛАВНАЯ

    private fun showHome() {
        val reveals = mutableListOf<View>()

        fun stage(view: View): View {
            if (dropAnimationEnabled) {
                view.alpha = 0f
                view.translationY = -dp(34).toFloat()
                reveals.add(view)
            } else {
                // Without animation every home element must be visible immediately.
                view.alpha = 1f
                view.translationY = 0f
            }
            return view
        }

        page.addView(
            stage(text("School Widget", 28f, contrastColor(bg()), true))
        )

        page.addView(
            stage(
                text(
                    "Твоё расписание всегда под рукой.",
                    14f,
                    mutedColor
                ).apply {
                    setPadding(0, dp(7), 0, dp(22))
                }
            )
        )

        val today = LocalDate.now()
        val lessons = ScheduleData.getWeek(this)[today.dayOfWeek].orEmpty()

        val todayCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = rounded(card(), 20)
            alpha = if (dropAnimationEnabled) 0f else 1f
        }

        todayCard.addView(stage(text("СЕГОДНЯ", 12f, mutedColor, true)))

        todayCard.addView(
            stage(
                text(
                    dayName(today.dayOfWeek),
                    21f,
                    contrastColor(card()),
                    true
                ).apply {
                    setPadding(0, dp(5), 0, dp(5))
                }
            )
        )

        todayCard.addView(
            stage(text("Уроков: ${lessons.size}", 14f, mutedColor))
        )

        addCard(page, todayCard, 18)

        val cardDelay = (2 * 200L / animationSpeed).toLong()
        if (dropAnimationEnabled) todayCard.post {
            todayCard.animate()
                .alpha(1f)
                .setStartDelay(cardDelay)
                .setDuration((520L / animationSpeed).toLong().coerceAtLeast(100L))
                .setInterpolator(DecelerateInterpolator())
                .start()
        }

        addCard(
            page,
            stage(
                makeButton(
                    "＋ ДОБАВИТЬ ВИДЖЕТ НА ЭКРАН",
                    card(),
                    contrastColor(card())
                ) {
                    addWidgetToHomeScreen()
                }
            ),
            12
        )

        addCard(
            page,
            stage(
                makeButton("Продолжить →") {
                    selectedTab = 1
                    animateNextRender = true
                    render()
                }
            ),
            12
        )

        addSpace(page, 2)

        val customizeCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(card(), 20)
        }
        customizeCard.addView(
            text(
                "Настрой расписание и оформление под себя.",
                14f,
                contrastColor(card()),
                true
            ).apply {
                gravity = Gravity.CENTER
                textAlignment = View.TEXT_ALIGNMENT_CENTER
            }
        )
        addCard(page, stage(customizeCard), 12)


        val telegramCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(16), dp(15), dp(16), dp(15))
            background = rounded(card(), 20)
        }
        telegramCard.addView(
            text("✈  Telegram-канал School Widget", 15f, contrastColor(card()), true).apply {
                gravity = Gravity.CENTER
                isClickable = true
                setOnClickListener { openTelegramChannel() }
            }
        )
        telegramCard.addView(
            text("Открыть канал", 13f, mutedColor, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(7), 0, dp(2))
                isClickable = true
                setOnClickListener { openTelegramChannel() }
            }
        )
        telegramCard.addView(
            text("ПО ВОПРОСАМ ОБРАЩАТЬСЯ В ТЕЛЕГРАММ", 11f, mutedColor, true).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(10), 0, dp(3))
            }
        )
        telegramCard.addView(
            text("@Scho0lWidget", 14f, mutedColor, true).apply {
                gravity = Gravity.CENTER
                isClickable = true
                isFocusable = true
                setOnClickListener { openSupportTelegram() }
            }
        )
        addCard(page, stage(telegramCard), 8)

        if (dropAnimationEnabled) page.post {
            reveals.forEachIndexed { index, view ->
                view.animate()
                    .translationY(0f)
                    .alpha(1f)
                    .setStartDelay((200L / animationSpeed * index).toLong())
                    .setDuration((920L / animationSpeed).toLong().coerceAtLeast(180L))
                    .setInterpolator(DecelerateInterpolator())
                    .start()
            }
        }
    }

    private fun openSupportTelegram() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/Scho0lWidget"))
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Не удалось открыть Telegram", Toast.LENGTH_SHORT).show()
        }
    }

    private fun openTelegramChannel() {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/schoolwidgets"))
        try {
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "Не удалось открыть Telegram", Toast.LENGTH_SHORT).show()
        }
    }

    // РАСПИСАНИЕ

    private fun showSchedule() {
        page.addView(
            text("Моё расписание", 25f, contrastColor(bg()), true)
        )

        page.addView(
            text(
                "Нажми на урок, чтобы изменить предмет или кабинет.",
                13f,
                mutedColor
            ).apply {
                setPadding(0, dp(6), 0, dp(15))
            }
        )

        addCard(
            page,
            makeButton("Заполнить недельную таблицу") {
                showWeekEditor()
            },
            16
        )

        val currentWeek = ScheduleData.getWeek(this)

        ScheduleData.orderedDays.forEach { day ->
            val lessons = currentWeek[day].orEmpty()

            page.addView(
                text(
                    dayName(day).uppercase(),
                    15f,
                    accent(),
                    true
                ).apply {
                    setPadding(0, dp(12), 0, dp(8))
                }
            )

            addCard(
                page,
                makeButton("Количество уроков: ${lessons.size} ✎") {
                    chooseLessonCount(day, lessons.size)
                },
                8
            )

            lessons.forEachIndexed { index, lesson ->
                val cardView = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(13), dp(11), dp(13), dp(11))
                    background = rounded(card())
                    isClickable = true
                    isFocusable = true
                    setOnClickListener {
                        editLesson(day, index, lesson)
                    }
                }

                val subject = if (lesson.subject.isBlank()) {
                    "Пустой урок"
                } else {
                    "${lesson.emoji} ${lesson.subject}"
                }

                cardView.addView(
                    text(
                        "${index + 1}. $subject",
                        15f,
                        contrastColor(card()),
                        true
                    )
                )

                cardView.addView(
                    text(
                        "${lesson.timeLabel} · Кабинет: ${lesson.room}",
                        12f,
                        mutedColor
                    ).apply {
                        setPadding(0, dp(5), 0, 0)
                    }
                )

                addCard(page, cardView, 7)
            }
        }

        addSpace(page, 15)

        addCard(
            page,
            makeButton("＋ Добавить виджет") {
                addWidgetToHomeScreen()
            }
        )
    }

    private fun showWeekEditor() {
        val days = ScheduleData.orderedDays
        var position = 0

        fun openDay() {
            if (position >= days.size) {
                ScheduleWidgetProvider.refresh(this)
                Toast.makeText(
                    this,
                    "Недельное расписание сохранено",
                    Toast.LENGTH_SHORT
                ).show()
                selectedTab = 1
                render()
                return
            }

            val day = days[position]
            val current = ScheduleData.getWeek(this)[day].orEmpty()

            val input = EditText(this).apply {
                hint = "Количество уроков (1–7)"
                inputType = android.text.InputType.TYPE_CLASS_NUMBER
                setText(current.size.toString())
            }

            AlertDialog.Builder(this)
                .setTitle(dayName(day))
                .setMessage("Сколько уроков будет в этот день?")
                .setView(input)
                .setPositiveButton("Далее") { _, _ ->
                    val count = input.text.toString()
                        .toIntOrNull()
                        ?.coerceIn(1, 7) ?: current.size.coerceAtLeast(1)

                    ScheduleData.setLessonCount(this, day, count)
                    position++
                    openDay()
                }
                .setNegativeButton("Пропустить") { _, _ ->
                    position++
                    openDay()
                }
                .setNeutralButton("Отмена", null)
                .show()
        }

        openDay()
    }

    private fun chooseLessonCount(day: DayOfWeek, current: Int) {
        val options = (1..7).map { "$it уроков" }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("Количество уроков · ${dayName(day)}")
            .setSingleChoiceItems(options, current - 1) { dialog, which ->
                ScheduleData.setLessonCount(this, day, which + 1)
                dialog.dismiss()
                ScheduleWidgetProvider.refresh(this)
                render()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun editLesson(
        day: DayOfWeek,
        index: Int,
        lesson: Lesson
    ) {
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(5), dp(20), 0)
        }

        val subjectInput = EditText(this).apply {
            hint = "Название предмета"
            setText(lesson.subject)
            setSingleLine()
        }

        val roomInput = EditText(this).apply {
            hint = "Кабинет"
            setText(if (lesson.room == "—") "" else lesson.room)
            setSingleLine()
        }

        val emojiInput = EditText(this).apply {
            hint = "Эмодзи (например 📚)"
            setText(lesson.emoji)
            setSingleLine()
        }

        layout.addView(subjectInput)
        layout.addView(roomInput)
        layout.addView(emojiInput)

        AlertDialog.Builder(this)
            .setTitle("${index + 1}-й урок · ${dayName(day)}")
            .setView(layout)
            .setPositiveButton("Сохранить") { _, _ ->
                ScheduleData.saveLesson(
                    this,
                    day,
                    index,
                    subjectInput.text.toString(),
                    roomInput.text.toString(),
                    emojiInput.text.toString()
                )

                ScheduleWidgetProvider.refresh(this)
                render()
            }
            .setNeutralButton("Очистить") { _, _ ->
                ScheduleData.saveLesson(
                    this,
                    day,
                    index,
                    "",
                    "",
                    "📚"
                )

                ScheduleWidgetProvider.refresh(this)
                render()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }


    // ДОМАШНИЕ ЗАДАНИЯ

    private fun showHomework() {
        page.addView(text("Домашние задания", 25f, contrastColor(bg()), true))
        page.addView(text(
            "Нажми на урок, чтобы добавить задание или отметить его выполненным.",
            13f, mutedColor
        ).apply { setPadding(0, dp(6), 0, dp(16)) })

        val homeworkPrefs = getSharedPreferences("homework", MODE_PRIVATE)
        var total = 0
        var completed = 0

        ScheduleData.orderedDays.forEach { day ->
            val lessons = ScheduleData.getWeek(this)[day].orEmpty()
            val entries = lessons.mapIndexedNotNull { index, lesson ->
                if (lesson.subject.isBlank()) null else {
                    val key = ScheduleData.homeworkKey(day, index)
                    val value = homeworkPrefs.getString(key, "").orEmpty()
                    if (value.isBlank()) null else Triple(index, lesson, value)
                }
            }
            if (entries.isNotEmpty()) {
                page.addView(text(dayName(day).uppercase(), 13f, accent(), true)
                    .apply { setPadding(0, dp(12), 0, dp(7)) })
                entries.forEach { (index, lesson, value) ->
                    val key = ScheduleData.homeworkKey(day, index)
                    val done = homeworkPrefs.getBoolean("done_$key", false)
                    total++
                    if (done) completed++
                    val row = LinearLayout(this).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(dp(12), dp(10), dp(8), dp(10))
                        background = rounded(card(), 16)
                    }
                    val details = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL
                        setPadding(0, 0, dp(8), 0)
                    }
                    details.addView(text("${lesson.emoji} ${lesson.subject}", 14f,
                        contrastColor(card()), true))
                    details.addView(text(value, 12f, mutedColor).apply {
                        setPadding(0, dp(3), 0, 0)
                    })
                    row.addView(details, LinearLayout.LayoutParams(0,
                        LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
                    val toggle = CheckBox(this).apply {
                        isChecked = done
                        setOnCheckedChangeListener { _, checked ->
                            homeworkPrefs.edit().putBoolean("done_$key", checked).apply()
                            ScheduleWidgetProvider.refresh(this@MainActivity)
                            render()
                        }
                    }
                    row.addView(toggle)
                    row.setOnClickListener { editHomework(day, index, lesson.subject, value) }
                    addCard(page, row, 7)
                }
            }
        }

        page.addView(text("Выполнено: $completed из $total", 13f, mutedColor)
            .apply { setPadding(0, dp(12), 0, dp(12)) })

        addCard(page, makeButton("＋ Добавить домашнее задание") {
            chooseHomeworkLesson()
        })
        if (total == 0) {
            addSpace(page, 8)
            page.addView(text("Пока заданий нет. Добавь первое — оно появится здесь.",
                14f, mutedColor))
        }
    }

    private fun chooseHomeworkLesson() {
        val options = mutableListOf<Pair<DayOfWeek, Int>>()
        val labels = mutableListOf<String>()
        ScheduleData.orderedDays.forEach { day ->
            ScheduleData.getWeek(this)[day].orEmpty().forEachIndexed { index, lesson ->
                if (lesson.subject.isNotBlank()) {
                    options.add(day to index)
                    labels.add("${dayName(day)} · ${lesson.subject}")
                }
            }
        }
        if (options.isEmpty()) {
            Toast.makeText(this, "Сначала заполни расписание", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this).setTitle("Выбери урок")
            .setItems(labels.toTypedArray()) { _, which ->
                val (day, index) = options[which]
                val lesson = ScheduleData.getWeek(this)[day].orEmpty()[index]
                val key = ScheduleData.homeworkKey(day, index)
                val old = getSharedPreferences("homework", MODE_PRIVATE)
                    .getString(key, "").orEmpty()
                editHomework(day, index, lesson.subject, old)
            }.setNegativeButton("Отмена", null).show()
    }

    private fun editHomework(day: DayOfWeek, index: Int, subject: String, current: String) {
        val field = EditText(this).apply {
            hint = "Что нужно сделать?"
            setText(current)
            minLines = 2
        }
        AlertDialog.Builder(this).setTitle("$subject · ${dayName(day)}")
            .setView(field)
            .setPositiveButton("Сохранить") { _, _ ->
                val key = ScheduleData.homeworkKey(day, index)
                val value = field.text.toString().trim()
                getSharedPreferences("homework", MODE_PRIVATE).edit()
                    .putString(key, value)
                    .putBoolean("done_$key", false)
                    .apply()
                ScheduleWidgetProvider.refresh(this)
                render()
            }
            .setNeutralButton("Удалить") { _, _ ->
                val key = ScheduleData.homeworkKey(day, index)
                getSharedPreferences("homework", MODE_PRIVATE).edit()
                    .remove(key).remove("done_$key").apply()
                ScheduleWidgetProvider.refresh(this)
                render()
            }
            .setNegativeButton("Отмена", null).show()
    }

    // ОФОРМЛЕНИЕ

    private fun showAppearance() {
        page.addView(
            text("Оформление", 25f, contrastColor(bg()), true)
        )

        page.addView(
            text(
                "Выбери готовую тему или настрой цвета самостоятельно.",
                13f,
                mutedColor
            ).apply {
                setPadding(0, dp(6), 0, dp(18))
            }
        )

        page.addView(text("ГОТОВЫЕ ТЕМЫ", 13f, accent(), true))
        addSpace(page, 9)

        val presets = listOf(
            Triple("Графит", Color.rgb(23, 28, 37), Color.rgb(37, 46, 59)),
            Triple("Чёрно-фиолетовая", Color.rgb(15, 10, 25), Color.rgb(39, 25, 59)),
            Triple("Лес", Color.rgb(35, 43, 31), Color.rgb(65, 77, 52)),
            Triple("Океан", Color.rgb(18, 35, 49), Color.rgb(34, 61, 78)),
            Triple("Светлая", Color.rgb(230, 234, 239), Color.rgb(250, 250, 250)),
            Triple("Бордовая", Color.rgb(48, 25, 34), Color.rgb(76, 43, 54)),
            Triple("Закат", Color.rgb(48, 25, 24), Color.rgb(91, 48, 39)),
            Triple("Мятная", Color.rgb(20, 42, 40), Color.rgb(39, 76, 69)),
            Triple("Розовая", Color.rgb(46, 25, 39), Color.rgb(82, 47, 68)),
            Triple("Песочная", Color.rgb(48, 40, 29), Color.rgb(83, 69, 49))
        )

        presets.forEach { preset ->
            addCard(
                page,
                makeButton(
                    preset.first,
                    preset.third,
                    contrastColor(preset.third)
                ) {
                    backgroundColor = preset.second
                    cardColor = preset.third
                    accentColor = when (preset.first) {
                        "Чёрно-фиолетовая" -> Color.rgb(190, 145, 255)
                        "Лес" -> Color.rgb(197, 212, 168)
                        "Океан" -> Color.rgb(142, 200, 230)
                        "Светлая" -> Color.rgb(75, 96, 130)
                        "Бордовая" -> Color.rgb(231, 179, 196)
                        "Закат" -> Color.rgb(255, 174, 125)
                        "Мятная" -> Color.rgb(142, 224, 196)
                        "Розовая" -> Color.rgb(245, 165, 205)
                        "Песочная" -> Color.rgb(226, 198, 145)
                        else -> Color.rgb(174, 187, 208)
                    }
                    brightness = 100
                    saveTheme()
                    render()
                }
            )
        }

        addSpace(page, 15)
        page.addView(text("РУЧНАЯ НАСТРОЙКА", 13f, accent(), true))
        addSpace(page, 8)

        addColorSlider("Фон", backgroundColor) {
            backgroundColor = it
            saveTheme()
            render()
        }

        addColorSlider("Карточки", cardColor) {
            cardColor = it
            saveTheme()
            render()
        }

        addColorSlider("Акцент", accentColor) {
            accentColor = it
            saveTheme()
            render()
        }

        val brightnessLabel = text(
            "Яркость: $brightness%",
            14f,
            contrastColor(bg()),
            true
        ).apply {
            setPadding(0, dp(14), 0, dp(5))
        }

        page.addView(brightnessLabel)

        val brightnessBar = SeekBar(this).apply {
            styleSeekBar(this)
            max = 65
            progress = brightness - 35

            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(
                        seekBar: SeekBar?,
                        progress: Int,
                        fromUser: Boolean
                    ) {
                        brightness = progress + 35
                        brightnessLabel.text = "Яркость: $brightness%"
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}

                    override fun onStopTrackingTouch(seekBar: SeekBar?) {
                        saveTheme()
                        render()
                    }
                }
            )
        }

        page.addView(brightnessBar)

        val opacityLabel = text(
            "Прозрачность виджета: $widgetOpacity%",
            14f, contrastColor(bg()), true
        ).apply { setPadding(0, dp(16), 0, dp(5)) }
        page.addView(opacityLabel)

        val opacityBar = SeekBar(this).apply {
            styleSeekBar(this)
            max = 80
            progress = widgetOpacity - 20
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    widgetOpacity = progress + 20
                    opacityLabel.text = "Прозрачность виджета: $widgetOpacity%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    saveTheme()
                    render()
                }
            })
        }
        page.addView(opacityBar)

        val contentOpacityLabel = text(
            "Прозрачность текста и иконок: $widgetContentOpacity%",
            14f, contrastColor(bg()), true
        ).apply { setPadding(0, dp(12), 0, dp(5)) }
        page.addView(contentOpacityLabel)

        val contentOpacityBar = SeekBar(this).apply {
            styleSeekBar(this)
            max = 80
            progress = widgetContentOpacity - 20
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    widgetContentOpacity = progress + 20
                    contentOpacityLabel.text = "Прозрачность текста и иконок: $widgetContentOpacity%"
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {
                    saveTheme()
                    render()
                }
            })
        }
        page.addView(contentOpacityBar)

        val radiusLabel = text(
            "Скругление углов: $cornerRadius",
            14f,
            contrastColor(bg()),
            true
        ).apply {
            setPadding(0, dp(16), 0, dp(5))
        }
        page.addView(radiusLabel)

        val radiusBar = SeekBar(this).apply {
            styleSeekBar(this)
            max = 30
            progress = cornerRadius
            setOnSeekBarChangeListener(
                object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(
                        seekBar: SeekBar?,
                        progress: Int,
                        fromUser: Boolean
                    ) {
                        if (!fromUser) return
                        cornerRadius = progress
                        radiusLabel.text = "Скругление углов: $cornerRadius"
                    }

                    override fun onStartTrackingTouch(seekBar: SeekBar?) {}

                    override fun onStopTrackingTouch(seekBar: SeekBar?) {
                        saveTheme()
                        render()
                    }
                }
            )
        }
        page.addView(radiusBar)

        addSpace(page, 10)

        addCard(
            page,
            makeButton("Сбросить оформление") {
                backgroundColor = Color.rgb(23, 28, 37)
                cardColor = Color.rgb(37, 46, 59)
                accentColor = Color.rgb(174, 187, 208)
                brightness = 100
                cornerRadius = 18
                widgetOpacity = 100
                saveTheme()
                render()
            }
        )
    }

    private fun addColorSlider(
        title: String,
        initialColor: Int,
        onChanged: (Int) -> Unit
    ) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }

        val hsv = FloatArray(3)
        Color.colorToHSV(initialColor, hsv)

        val titleView = text(
            "$title · #${Integer.toHexString(initialColor).uppercase()}",
            14f,
            contrastColor(bg()),
            true
        )

        container.addView(titleView)

        val labels = listOf("Оттенок", "Насыщенность", "Светлота")

        labels.forEachIndexed { index, label ->
            container.addView(
                text(label, 12f, mutedColor).apply {
                    setPadding(0, dp(5), 0, 0)
                }
            )

            val seek = SeekBar(this).apply {
                styleSeekBar(this)
                max = if (index == 0) 360 else 100
                progress = when (index) {
                    0 -> hsv[0].toInt()
                    1 -> (hsv[1] * 100).toInt()
                    else -> (hsv[2] * 100).toInt()
                }

                setOnSeekBarChangeListener(
                    object : SeekBar.OnSeekBarChangeListener {
                        override fun onProgressChanged(
                            seekBar: SeekBar?,
                            progress: Int,
                            fromUser: Boolean
                        ) {
                            if (!fromUser) return

                            hsv[index] = if (index == 0) {
                                progress.toFloat()
                            } else {
                                progress / 100f
                            }

                            val color = Color.HSVToColor(hsv)
                            titleView.text =
                                "$title · #${Integer.toHexString(color).uppercase()}"
                        }

                        override fun onStartTrackingTouch(seekBar: SeekBar?) {}

                        override fun onStopTrackingTouch(seekBar: SeekBar?) {
                            onChanged(Color.HSVToColor(hsv))
                        }
                    }
                )
            }

            container.addView(seek)
        }

        addCard(page, container, 5)
    }

    private fun addWidgetToHomeScreen() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            Toast.makeText(
                this,
                "Требуется Android 8.0 или новее",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val manager = AppWidgetManager.getInstance(this)

        if (!manager.isRequestPinAppWidgetSupported) {
            Toast.makeText(
                this,
                "Рабочий стол не поддерживает добавление виджета",
                Toast.LENGTH_LONG
            ).show()
            return
        }

        val provider = ComponentName(
            this,
            ScheduleWidgetProvider::class.java
        )

        val requested = manager.requestPinAppWidget(
            provider,
            null,
            null
        )

        Toast.makeText(
            this,
            if (requested) {
                "Подтверди добавление виджета на экране"
            } else {
                "Не удалось добавить виджет"
            },
            Toast.LENGTH_LONG
        ).show()
    }

    private fun dayName(day: DayOfWeek): String = when (day) {
        DayOfWeek.MONDAY -> "Понедельник"
        DayOfWeek.TUESDAY -> "Вторник"
        DayOfWeek.WEDNESDAY -> "Среда"
        DayOfWeek.THURSDAY -> "Четверг"
        DayOfWeek.FRIDAY -> "Пятница"
        else -> day.name
    }
}
