package com.pocketledger

import android.content.Context
import java.time.Year

internal const val DEFAULT_MONTHLY_CENTS = 300_000L
internal const val DEFAULT_SAVINGS_GOAL_CENTS = 1_000_000L

class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    var language: String
        get() = sp.getString("language", "zh-CN")!!
        set(v) = sp.edit().putString("language", v).apply()

    var theme: Int
        get() = sp.getInt("theme", android.content.res.Configuration.UI_MODE_NIGHT_UNDEFINED)
        set(v) = sp.edit().putInt("theme", v).apply()

    var defaultMonthlyCents: Long
        get() = sp.getLong("default_monthly_cents", DEFAULT_MONTHLY_CENTS)
        set(v) = sp.edit().putLong("default_monthly_cents", v).apply()

    var savingsGoalYear: Int
        get() = sp.getInt("savings_goal_year", Year.now().value)
        set(v) = sp.edit().putInt("savings_goal_year", v).apply()

    var savingsGoalCents: Long
        get() = sp.getLong("savings_goal_cents", DEFAULT_SAVINGS_GOAL_CENTS)
        set(v) = sp.edit().putLong("savings_goal_cents", v).apply()

    var setupDone: Boolean
        get() = sp.getBoolean("setup_done", false)
        set(v) = sp.edit().putBoolean("setup_done", v).apply()
}
