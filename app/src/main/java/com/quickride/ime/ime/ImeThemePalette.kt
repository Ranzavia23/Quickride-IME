package com.quickride.ime.ime

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.InsetDrawable
import android.graphics.drawable.RippleDrawable
import android.util.TypedValue
import com.quickride.ime.data.KeyboardThemeMode

data class ImeThemePalette(
    val rootBackground: Int,
    val dividerColor: Int,
    val keyFill: Int,
    val keyBorder: Int,
    val keyRipple: Int,
    val keyText: Int,
    val utilityNeutralFill: Int,
    val utilityNeutralBorder: Int,
    val utilityNeutralText: Int,
    val quickSwitchBorder: Int,
    val shiftOnceFill: Int,
    val shiftOnceBorder: Int,
    val shiftOnceText: Int,
    val deleteFill: Int,
    val deleteBorder: Int,
    val deleteText: Int,
    val sendFill: Int,
    val sendBorder: Int,
    val sendText: Int,
    val sendRipple: Int,
    val secondaryText: Int,
    val disabledFill: Int,
    val disabledBorder: Int,
    val disabledText: Int,
) {
    fun buildKeyBackground(
        context: Context,
        fillColor: Int,
        borderColor: Int,
        rippleColor: Int,
        cornerRadiusDp: Float = 10f,
        strokeWidthDp: Float = 1.5f,
    ): Drawable {
        val radiusPx = dpToPx(context, cornerRadiusDp)
        val strokePx = dpToPx(context, strokeWidthDp).toInt().coerceAtLeast(1)

        val content = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(fillColor)
            setStroke(strokePx, borderColor)
        }
        val mask = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = radiusPx
            setColor(Color.WHITE)
        }
        return RippleDrawable(ColorStateList.valueOf(rippleColor), content, mask)
    }

    fun buildInsetKeyBackground(
        context: Context,
        fillColor: Int,
        borderColor: Int,
        rippleColor: Int,
        cornerRadiusDp: Float = 7f,
        strokeWidthDp: Float = 1.25f,
        insetLeftDp: Float = 2f,
        insetTopDp: Float = 3f,
        insetRightDp: Float = 2f,
        insetBottomDp: Float = 3f,
    ): Drawable {
        val base = buildKeyBackground(
            context = context,
            fillColor = fillColor,
            borderColor = borderColor,
            rippleColor = rippleColor,
            cornerRadiusDp = cornerRadiusDp,
            strokeWidthDp = strokeWidthDp,
        )
        return InsetDrawable(
            base,
            dpToPxInt(context, insetLeftDp),
            dpToPxInt(context, insetTopDp),
            dpToPxInt(context, insetRightDp),
            dpToPxInt(context, insetBottomDp),
        )
    }

    fun dpToPxInt(context: Context, dp: Float): Int =
        dpToPx(context, dp).toInt()

    private fun dpToPx(context: Context, dp: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            dp,
            context.resources.displayMetrics,
        )

    companion object {
        val HighContrastDark = ImeThemePalette(
            rootBackground = Color.parseColor("#0A0B0D"),
            dividerColor = Color.parseColor("#3A404C"),
            keyFill = Color.parseColor("#1A1D22"),
            keyBorder = Color.parseColor("#6B7486"),
            keyRipple = Color.parseColor("#4DFFFFFF"),
            keyText = Color.parseColor("#FFFFFF"),
            utilityNeutralFill = Color.parseColor("#22262E"),
            utilityNeutralBorder = Color.parseColor("#6B7486"),
            utilityNeutralText = Color.parseColor("#F8FAFC"),
            quickSwitchBorder = Color.parseColor("#4ADE80"),
            shiftOnceFill = Color.parseColor("#25382C"),
            shiftOnceBorder = Color.parseColor("#4ADE80"),
            shiftOnceText = Color.parseColor("#FFFFFF"),
            deleteFill = Color.parseColor("#331A1D"),
            deleteBorder = Color.parseColor("#E06C75"),
            deleteText = Color.parseColor("#FFD6D9"),
            sendFill = Color.parseColor("#4ADE80"),
            sendBorder = Color.parseColor("#4ADE80"),
            sendText = Color.parseColor("#071F14"),
            sendRipple = Color.parseColor("#4D071F14"),
            secondaryText = Color.parseColor("#D1D5DB"),
            disabledFill = Color.parseColor("#121418"),
            disabledBorder = Color.parseColor("#3A404C"),
            disabledText = Color.parseColor("#8A92A1"),
        )

        val HighContrastLight = ImeThemePalette(
            rootBackground = Color.parseColor("#EAE8E1"),
            dividerColor = Color.parseColor("#6E6C66"),
            keyFill = Color.parseColor("#FFFFFF"),
            keyBorder = Color.parseColor("#1C1C1C"),
            keyRipple = Color.parseColor("#33000000"),
            keyText = Color.parseColor("#0B0C0E"),
            utilityNeutralFill = Color.parseColor("#FFFFFF"),
            utilityNeutralBorder = Color.parseColor("#1C1C1C"),
            utilityNeutralText = Color.parseColor("#0B0C0E"),
            quickSwitchBorder = Color.parseColor("#0B5D38"),
            shiftOnceFill = Color.parseColor("#E2F2E9"),
            shiftOnceBorder = Color.parseColor("#0B5D38"),
            shiftOnceText = Color.parseColor("#09472B"),
            deleteFill = Color.parseColor("#FFF1F1"),
            deleteBorder = Color.parseColor("#B42318"),
            deleteText = Color.parseColor("#8A150D"),
            sendFill = Color.parseColor("#0B5D38"),
            sendBorder = Color.parseColor("#0B5D38"),
            sendText = Color.parseColor("#FFFFFF"),
            sendRipple = Color.parseColor("#4DFFFFFF"),
            secondaryText = Color.parseColor("#1F201D"),
            disabledFill = Color.parseColor("#DFDDD5"),
            disabledBorder = Color.parseColor("#8D8A82"),
            disabledText = Color.parseColor("#57554F"),
        )

        fun forMode(mode: KeyboardThemeMode): ImeThemePalette = when (mode) {
            KeyboardThemeMode.HIGH_CONTRAST_DARK -> HighContrastDark
            KeyboardThemeMode.HIGH_CONTRAST_LIGHT -> HighContrastLight
        }
    }
}
