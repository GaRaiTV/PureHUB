package local.purehub.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.text.LineBreaker
import android.os.Build
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.SpannableString
import android.text.Spanned
import android.text.style.RelativeSizeSpan
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.createBitmap
import androidx.core.graphics.withTranslation
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val rowIds = intArrayOf(R.id.row1,R.id.row2,R.id.row3,R.id.row4,R.id.row5)
private val names = intArrayOf(R.id.name1,R.id.name2,R.id.name3,R.id.name4,R.id.name5)
private val icons = intArrayOf(R.id.habit_icon1,R.id.habit_icon2,R.id.habit_icon3,R.id.habit_icon4,R.id.habit_icon5)
private val counts = intArrayOf(R.id.days1,R.id.days2,R.id.days3,R.id.days4,R.id.days5)
private val dates = intArrayOf(R.id.date1,R.id.date2,R.id.date3)

private fun WidgetFormat.layout(single: Boolean) = when (this) {
    WidgetFormat.Wide -> if(single) R.layout.one_wide else R.layout.wide
    WidgetFormat.Square -> if(single) R.layout.one_square else R.layout.square
    WidgetFormat.Tiny -> R.layout.widget_tiny
    WidgetFormat.Pair -> R.layout.widget_pair
    WidgetFormat.Strip -> R.layout.widget_strip
    WidgetFormat.Large -> R.layout.widget_large
    WidgetFormat.Ring -> R.layout.widget_ring
    WidgetFormat.Timer -> R.layout.widget_timer
}

private fun RemoteViews.write(id: Int, value: String, look: WidgetLook, number: Boolean = false) {
    val text = if (!number || look.number==100) value else SpannableString(value).apply {
        setSpan(RelativeSizeSpan(look.number/100f),0,length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    setTextViewText(id,text)
    setTextColor(id,look.text.argb.toInt())
}

// Keep the text and circle in a single square. Launchers can resize 2×2 cells into
// tall rectangles. The ImageView scales the entire drawing without deforming it.
internal fun ringLabels(habit: Habit, reading: Reading, look: WidgetLook, fontScale: Float): List<StaticLayout> {
    fun label(text: String, width: Int, height: Int, ideal: Float, lines: Int=1, bold: Boolean=false): StaticLayout {
        val paint=TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface=if(bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            color=look.text.argb.toInt()
            textLocale=appLocale
            textSize=ideal*fontScale.coerceIn(.7f,1.5f)
        }
        while(true) {
            val layout=StaticLayout.Builder.obtain(text,0,text.length,paint,width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false)
                .apply {
                    if (Build.VERSION.SDK_INT>=29) setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
                }.build()
            if ((layout.lineCount<=lines && layout.height<=height &&
                    (0 until layout.lineCount).all { layout.getLineWidth(it)<=width+1f }) || paint.textSize<=5f)
                return layout
            paint.textSize-=1f
        }
    }
    return listOf(
        label(habit.label,153,41,28f,2),
        label(reading.count.toString(),225,96,72f*look.number/100f,bold=true),
        label(habit.scale.unit(reading.count),173,38,30f)
    )
}

private fun Context.ringImage(habit: Habit, reading: Reading, look: WidgetLook): Bitmap {
    val bitmap=createBitmap(320,320)
    val canvas=Canvas(bitmap)
    val light=look.text==WidgetInk.Graphite
    val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply {
        strokeWidth=284f*habit.style.weight.ratio
        strokeCap=Paint.Cap.ROUND
        style=Paint.Style.STROKE
        color=if (light) 0x33000000 else 0x44ffffff
    }
    canvas.drawCircle(160f,160f,139f,paint)
    paint.color=(if(light) habit.style.tone.light else habit.style.tone.dark).toInt()
    if (reading.fraction>0f) canvas.drawArc(21f,21f,299f,299f,-90f,reading.fraction*360f,false,paint)
    val centers=intArrayOf(91,163,234)
    ringLabels(habit,reading,look,resources.configuration.fontScale).forEachIndexed { i,label ->
        if (i==0) {
            val width=(0 until label.lineCount).maxOf { label.getLineWidth(it) }
            canvas.drawHabitMark(habit,156f-width/2f,centers[0].toFloat(),25f,paint.color)
        }
        val center=if(i==0) 176.5f else 160f
        canvas.withTranslation(center-label.width/2f,centers[i]-label.height/2f) {
            label.draw(this)
        }
    }
    return bitmap
}

private fun RemoteViews.timerContent(timer: Countdown?, now: Instant, look: WidgetLook) {
    val title=timer?.title ?: loc("Таймер","Timer","Zamanlayıcı")
    val percent=timer?.let { "${(it.fraction(now)*100).toInt()}%" } ?: "—"
    val description=when {
        timer==null -> loc("Нажми, чтобы создать таймер","Tap to create a timer","Zamanlayıcı oluşturmak için dokun")
        timer.end<=now.epochSecond -> loc("Завершён","Finished","Tamamlandı")
        else -> {
            val left=if(timer.begin>now.epochSecond) timer.begin-now.epochSecond else timer.remaining(now)
            val time=when {
                left>=DAY -> loc("${left/DAY} д. ${left%DAY/3600} ч.","${left/DAY} d ${left%DAY/3600} h","${left/DAY} gün ${left%DAY/3600} sa")
                left>=3600 -> loc("${left/3600} ч. ${left%3600/60} мин.","${left/3600} h ${left%3600/60} min","${left/3600} sa ${left%3600/60} dk")
                else -> loc("${(left+59)/60} мин.","${(left+59)/60} min","${(left+59)/60} dk")
            }
            "${timer.status(now)} · $time"
        }
    }
    val date=timer?.let {
        loc("Финиш ","Finish ","Bitiş ")+Instant.ofEpochSecond(it.end).atZone(ZoneId.of(it.zone))
            .format(DateTimeFormatter.ofPattern("d MMMM yyyy · HH:mm",appLocale))
    }.orEmpty()
    write(R.id.name1,title,look)
    write(R.id.days1,percent,look,true)
    write(R.id.detail,description,look)
    write(R.id.date1,date,look)
    setContentDescription(R.id.row1,"$title, $percent, $description, $date")
}

fun Context.widgetViews(prefs: Prefs, id: Int, wide: Boolean, now: Instant, preview: Bitmap? = null) =
    widgetViews(prefs,id,if(wide) WidgetFormat.Wide else WidgetFormat.Square,now,preview)

fun Context.widgetViews(prefs: Prefs, id: Int, format: WidgetFormat, now: Instant,
                        preview: Bitmap? = null): RemoteViews {
    val rows=prefs.rows(id).take(format.slots)
    val timer=format==WidgetFormat.Timer
    if (rows.isEmpty() && !timer) {
        val configure=Intent(this,MainActivity::class.java).setAction(CONFIGURE)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
        return RemoteViews(packageName,R.layout.empty_widget).apply {
            setOnClickPendingIntent(R.id.pick,PendingIntent.getActivity(this@widgetViews,id,configure,FLAGS))
        }
    }
    val look=(prefs.looks[id] ?: WidgetLook()).copy(format=format)
    val single=rows.size==1
    return RemoteViews(packageName,format.layout(single)).apply {
        setImageViewBitmap(R.id.frost,preview ?: WidgetGlass.render(look,format.wide))
        if (timer) {
            timerContent(prefs.countdown,now,look)
            if (preview==null) setOnClickPendingIntent(R.id.row1,openPage(TIMER_ID))
            return@apply
        }
        if (format==WidgetFormat.Large || !single) {
            // RemoteViews may be reapplied to a recycled layout with a different count.
            for (i in 0 until format.slots) {
                setViewVisibility(rowIds[i],if (i<rows.size) View.VISIBLE else View.GONE)
            }
        }
        rows.forEachIndexed { i,h ->
            if (format==WidgetFormat.Ring) {
                val reading=h.reading(now)
                setImageViewBitmap(R.id.progress_ring,ringImage(h,reading,look))
                setContentDescription(R.id.row1,"${h.label}, ${reading.count} ${h.scale.unit(reading.count)}")
                if (preview==null) setOnClickPendingIntent(R.id.row1,openPage(h.id))
                return@forEachIndexed
            }
            val n=h.fullDays(now)
            val unit=unitDays(n)
            val separateUnit=format==WidgetFormat.Square && single
            val date=format==WidgetFormat.Wide
            if (format!=WidgetFormat.Tiny) {
                setImageViewBitmap(icons[i],h.artwork(look.text==WidgetInk.Graphite))
                write(names[i],h.label,look)
            }
            write(counts[i],if(separateUnit || format==WidgetFormat.Tiny) "$n" else "$n $unit",look,true)
            if (separateUnit) write(R.id.detail,unit,look)
            if (date) write(if(single) R.id.detail else dates[i],h.dateLabel,look)
            setContentDescription(rowIds[i],listOfNotNull(h.label,"$n $unit",h.dateLabel.takeIf { date }).joinToString(", "))
            if (preview==null) setOnClickPendingIntent(rowIds[i],openPage(h.id))
        }
    }
}
