package com.avatar1dev.remember

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.appcompat.content.res.AppCompatResources
import androidx.core.graphics.drawable.DrawableCompat

// Caller avatars. The style follows the voice gender. The color follows the reminder.
object Avatars {
    private val maleColors = listOf("#4F46E5", "#0284C7", "#0D9488", "#EA580C", "#475569")
    private val femaleColors = listOf("#DB2777", "#9333EA", "#E11D48", "#C026D3", "#0891B2")

    fun colorFor(female: Boolean, seed: Int): Int {
        val palette = if (female) femaleColors else maleColors
        return Color.parseColor(palette[Math.floorMod(seed, palette.size)])
    }

    fun iconFor(female: Boolean): Int =
        if (female) R.drawable.ic_avatar_female else R.drawable.ic_avatar_male

    // Same reminder and same voice always gives the same avatar.
    fun seedFor(title: String, id: Long): Int = (title + id).hashCode()

    // Round bitmap for the call notification.
    fun bitmap(context: Context, female: Boolean, seed: Int, size: Int = 144): Bitmap {
        val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = colorFor(female, seed)
        canvas.drawCircle(size / 2f, size / 2f, size / 2f, paint)
        val d = AppCompatResources.getDrawable(context, iconFor(female)) ?: return out
        DrawableCompat.setTint(d.mutate(), Color.WHITE)
        val pad = (size * 0.22f).toInt()
        d.setBounds(pad, pad, size - pad, size - pad)
        d.draw(canvas)
        return out
    }
}
