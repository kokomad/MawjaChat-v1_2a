package com.khader.mawjachat.ui

import android.content.Context
import android.os.Bundle
import android.util.TypedValue
import androidx.annotation.AttrRes
import androidx.appcompat.app.AppCompatActivity
import com.khader.mawjachat.R

object ThemeManager {
    const val KEY = "theme_index"   // 0 = cyan, 1 = red, 2 = crimson

    fun index(ctx: Context): Int =
        ctx.getSharedPreferences("MawjaPrefs", Context.MODE_PRIVATE).getInt(KEY, 0)

    fun setIndex(ctx: Context, i: Int) =
        ctx.getSharedPreferences("MawjaPrefs", Context.MODE_PRIVATE).edit().putInt(KEY, i).apply()

    fun themeRes(ctx: Context): Int = when (index(ctx)) {
        1 -> R.style.Theme_MawjaChat_Red
        2 -> R.style.Theme_MawjaChat_Crimson
        else -> R.style.Theme_MawjaChat
    }
}

fun Context.themeColor(@AttrRes attr: Int): Int {
    val tv = TypedValue()
    theme.resolveAttribute(attr, tv, true)
    return tv.data
}

open class BaseActivity : AppCompatActivity() {
    private var appliedTheme = -1

    override fun onCreate(savedInstanceState: Bundle?) {
        appliedTheme = ThemeManager.index(this)
        setTheme(ThemeManager.themeRes(this))
        super.onCreate(savedInstanceState)
    }

    override fun onResume() {
        super.onResume()
        if (appliedTheme != ThemeManager.index(this)) recreate()
    }
}
