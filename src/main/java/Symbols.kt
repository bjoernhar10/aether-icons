package de.local.blackiconpack

import android.graphics.*

private fun ink() =
    Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = 4.5f
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }

fun Canvas.weatherSymbol(code: Int, day: Boolean) {
    val p = ink()
    fun sky(x: Float, y: Float, r: Float) {
        if (day) {
            drawCircle(x, y, r, p)
            repeat(8) {
                drawLine(x, y - r * 1.48f, x, y - r * 1.92f, p)
                rotate(45f, x, y)
            }
        } else {
            val moon =
                Path().apply {
                    moveTo(x, y - r)
                    cubicTo(x - r * .36f, y, x, y + r * .48f, x + r, y + r * .28f)
                    cubicTo(x + r * .6f, y + r * 1.45f, x - r, y + r * 1.22f, x - r, y)
                    cubicTo(x - r, y - r * .56f, x - r * .54f, y - r, x, y - r)
                    close()
                }
            drawPath(moon, p)
        }
    }
    if (code == 0) {
        sky(50f, 50f, if (day) 21f else 37f)
        return
    }
    val mixed = code == 1 || code == 2
    val cloud =
        Path().apply {
            moveTo(26f, 58f)
            cubicTo(4f, 58f, 3f, 26f, 25f, 25f)
            cubicTo(32f, -2f, 69f, -1f, 74f, 24f)
            cubicTo(95f, 25f, 96f, 58f, 74f, 58f)
            close()
        }
    save()
    if (mixed) {
        translate(0f, 31f)
        save()
        clipOutPath(cloud)
        sky(66f, 1f, if (day) 13f else 24f)
        restore()
    } else translate(0f, if (code == 3) 18f else 1f)
    drawPath(cloud, p)
    when (code) {
        45,
        48 -> {
            drawLine(22f, 71f, 78f, 71f, p)
            drawLine(32f, 84f, 68f, 84f, p)
        }
        in 51..57 -> for (x in listOf(34f, 51f, 68f)) drawLine(x, 71f, x - 2f, 76f, p)
        in 61..67,
        in 80..82 ->
            for (x in listOf(34f, 52f, 70f)) {
                val y = if (x == 52f) 76f else 69f
                drawLine(x, y, x - 6f, y + 14f, p)
            }
        in 71..77,
        85,
        86 ->
            for (x in listOf(29f, 50f, 71f)) {
                val y = if (x == 50f) 84f else 74f
                repeat(3) {
                    drawLine(x - 6f, y, x + 6f, y, p)
                    rotate(60f, x, y)
                }
                rotate(-180f, x, y)
            }
        in 95..99 ->
            drawPath(
                Path().apply {
                    moveTo(53f, 66f)
                    lineTo(41f, 80f)
                    lineTo(57f, 80f)
                    lineTo(46f, 94f)
                },
                p,
            )
    }
    restore()
}

fun Canvas.batterySymbol(level: Float, charging: Boolean = false) {
    val p = ink()
    if (charging) {
        save()
        translate(0f, 10f)
        scale(.8f, .8f)
        batterySymbol(level)
        restore()
        drawPath(
            Path().apply {
                moveTo(94f, 27f)
                lineTo(78f, 52f)
                lineTo(87f, 52f)
                lineTo(82f, 73f)
                lineTo(100f, 46f)
                lineTo(91f, 46f)
                close()
            },
            Paint(p).apply { style = Paint.Style.FILL },
        )
        return
    }
    drawRoundRect(6f, 27f, 85f, 73f, 9f, 9f, p)
    drawLine(94f, 44f, 94f, 56f, p)
    p.style = Paint.Style.FILL
    drawRoundRect(13f, 34f, 13f + 65f * level, 66f, 4f, 4f, p)
}
