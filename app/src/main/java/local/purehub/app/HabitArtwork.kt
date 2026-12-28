package local.purehub.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.core.graphics.PathParser
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withSave

// Reuse the exact Compose glyph in RemoteViews, notifications and exported PNGs.
internal fun Canvas.drawHabitMark(h:Habit, cx:Float, cy:Float, size:Float, color:Int) {
    val outline = PathParser.createPathFromPathData(h.mark.svg)
    val pen=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color=color
        style=Paint.Style.STROKE
        strokeWidth=1.7f
        strokeCap=Paint.Cap.ROUND
        strokeJoin=Paint.Join.ROUND
    }
    withSave {
        translate(cx-size/2, cy-size/2)
        scale(size/24f,size/24f)
        drawPath(outline,pen)
    }
}

internal fun Habit.artwork(light:Boolean, notification:Boolean=false):Bitmap {
    val bitmap=createBitmap(80,80)
    val canvas=Canvas(bitmap)
    if(notification) {
        canvas.drawCircle(40f,40f,40f,Paint(Paint.ANTI_ALIAS_FLAG).apply { color=0xff161a21.toInt() })
    }
    val tint=if(light) style.tone.light else style.tone.dark
    canvas.drawHabitMark(this,40f,40f,if(notification) 54f else 78f,tint.toInt())
    return bitmap
}
