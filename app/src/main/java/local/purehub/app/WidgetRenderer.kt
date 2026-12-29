package local.purehub.app

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.*
import android.graphics.text.LineBreaker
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
    WidgetFormat.Quote -> R.layout.widget_quote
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
        val initial=paint.textSize
        var low=0
        var high=kotlin.math.ceil(initial-5f).toInt().coerceAtLeast(0)
        var step=0
        while(true) {
            paint.textSize=initial-step
            val layout=StaticLayout.Builder.obtain(text,0,text.length,paint,width)
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setIncludePad(false)
                .apply {
                    setBreakStrategy(LineBreaker.BREAK_STRATEGY_BALANCED)
                }.build()
            val fits=layout.lineCount<=lines && layout.height<=height &&
                (0 until layout.lineCount).all { layout.getLineWidth(it)<=width+1f }
            if (fits) high=step else low=step+1
            if (low>=high && step==high) return layout
            step=(low+high)/2
        }
    }
    return listOf(
        label(habit.label,153,41,28f,2),
        label(reading.count.toString(),225,96,72f*look.number/100f,bold=true),
        label(habit.scale.unit(reading.count),173,38,30f)
    )
}

// 0.1 degrees is less than a quarter of a pixel at the ring's radius.
// Cache and renderer share the same value, including rollovers inside a minute.
internal val Reading.arcTenths get()=if(remainder<=0) 0 else
    ((remainder*3600L+span/2)/span).toInt().coerceIn(1,3600)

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
    if (reading.arcTenths>0) canvas.drawArc(21f,21f,299f,299f,-90f,reading.arcTenths/10f,false,paint)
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

internal data class TimerLabel(val percent:String,val description:String)
internal fun timerLabel(timer: Countdown?,now:Instant):TimerLabel {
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
    return TimerLabel(percent,description)
}

private fun RemoteViews.timerContent(timer: Countdown?, now: Instant, look: WidgetLook) {
    val title=timer?.title ?: loc("Таймер","Timer","Zamanlayıcı")
    val (percent,description)=timerLabel(timer,now)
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


data class WidgetSize(val width:Int,val height:Int)
internal fun WidgetFormat.normalSize():WidgetSize {
    val width=when(this) {
        WidgetFormat.Tiny -> 78
        WidgetFormat.Square,WidgetFormat.Ring -> 163
        WidgetFormat.Pair -> 168
        WidgetFormat.Large,WidgetFormat.Quote -> 286
        else -> 348
    }
    return WidgetSize(width,(width/ratio).toInt())
}

internal fun Context.widgetSize(id:Int,f:WidgetFormat):WidgetSize {
    val options=AppWidgetManager.getInstance(this).getAppWidgetOptions(id)
    val landscape=resources.configuration.orientation==android.content.res.Configuration.ORIENTATION_LANDSCAPE
    val w=options.getInt(if(landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val h=options.getInt(if(landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    return if(w>0 && h>0) WidgetSize(w,h) else f.normalSize()
}

internal fun WidgetFormat.defaultCaption(h:Habit?)=when(this) {
    WidgetFormat.Square -> loc("Мой прогресс","My progress","İlerlemem")
    WidgetFormat.Wide -> loc("Мои привычки","My habits","Alışkanlıklarım")
    WidgetFormat.Large -> loc("Мой список","My list","Listem")
    WidgetFormat.Timer -> loc("Событие","Event","Etkinlik")
    WidgetFormat.Quote -> caption
    else -> h?.settingName ?: "PureHUB"
}

internal fun Context.emptyWidget(id:Int):RemoteViews {
    val configure=Intent(this,MainActivity::class.java).setAction(CONFIGURE)
        .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id)
    return RemoteViews(packageName,R.layout.empty_widget).apply {
        setOnClickPendingIntent(R.id.pick,PendingIntent.getActivity(this@emptyWidget,id,configure,FLAGS))
    }
}

internal fun WidgetSize.capacity(f:WidgetFormat,scale:Float,count:Int,caption:Boolean):Int {
    val room=height-if(caption) 20 else 0
    val need=((if(f==WidgetFormat.Square) 31 else 28)*scale.coerceIn(1f,1.35f)).toInt()
    return if(count*need<=room) count else ((room-24)/need).coerceAtLeast(1).coerceAtMost(count)
}

fun Context.widgetViews(prefs: Prefs, id: Int, format: WidgetFormat, now: Instant,
                        preview: Bitmap? = null,size:WidgetSize=format.normalSize()): RemoteViews {
    val selected=prefs.rows(id).take(format.slots)
    val timer=format==WidgetFormat.Timer
    if(selected.isEmpty() && !timer) return emptyWidget(id)
    val look=(prefs.looks[id] ?: newLook(format)).copy(format=format)
    val caption=look.showCaption && size.height>=62
    val scale=resources.configuration.fontScale
    val rows=selected.take(size.capacity(format,scale,selected.size,caption))
    val single=rows.size==1
    val hidden=selected.size-rows.size
    val footer=if(caption) 20 else 0
    val height=(size.height-footer).coerceAtLeast(1)
    fun px(dp:Int)=(resources.displayMetrics.density*dp+.5f).toInt()
    return RemoteViews(packageName,format.layout(single)).apply {
        fun show(view:Int,visible:Boolean)=setViewVisibility(view,if(visible) View.VISIBLE else View.GONE)
        setViewPadding(R.id.glass_body,0,0,0,px(footer))
        setImageViewBitmap(R.id.frost,preview ?: WidgetImages.background(look,format.wide,size.width,height))
        show(R.id.widget_label,caption)
        if(caption) {
            setTextViewText(R.id.widget_label,look.caption.ifBlank { format.defaultCaption(rows.firstOrNull()) })
            if(preview==null) setOnClickPendingIntent(R.id.widget_label,openPage(if(timer) TIMER_ID else rows.first().id,
                if(format==WidgetFormat.Quote) Extra.Motivation else null))
        }
        show(R.id.overflow_rows,hidden>0)
        if(hidden>0) {
            write(R.id.overflow_rows,"+$hidden",look)
            if(preview==null) setOnClickPendingIntent(R.id.overflow_rows,openPage(rows.first().id,Extra.Counters))
        }
        if(format.slots>1) {
            val pad=if(format==WidgetFormat.Square) 7 else 12
            val stack=if(single && format!=WidgetFormat.Large) R.id.row1 else R.id.row_stack
            setViewPadding(stack,px(pad),px(5),px(pad),px(if(hidden>0) 25 else 5))
        }
        if(timer) {
            timerContent(prefs.countdown,now,look)
            show(R.id.date1,look.showDate && height>=96)
            if(preview==null) setOnClickPendingIntent(R.id.row1,openPage(TIMER_ID))
            return@apply
        }
        if(format==WidgetFormat.Large || !single) {
            for(i in 0 until format.slots) show(rowIds[i],i<rows.size)
        }
        rows.forEachIndexed { i,h ->
            if(format==WidgetFormat.Ring) {
                val reading=h.reading(now)
                setImageViewBitmap(R.id.progress_ring,ringImage(h,reading,look))
                setContentDescription(R.id.row1,"${h.label}, ${reading.count} ${h.scale.unit(reading.count)}")
                if(preview==null) setOnClickPendingIntent(R.id.row1,openPage(h.id))
                return@forEachIndexed
            }
            if(format!=WidgetFormat.Tiny) {
                val icon=look.showIcon && size.width>=102 && (format!=WidgetFormat.Quote || height>=100)
                show(icons[i],icon)
                // Keep the anchor used by RelativeLayout even when the icon is hidden.
                if(!icon && format in listOf(WidgetFormat.Wide,WidgetFormat.Large))
                    setViewVisibility(icons[i],View.INVISIBLE)
                if(icon) setImageViewBitmap(icons[i],WidgetImages.icon(h,look.text==WidgetInk.Graphite))
            }
            if(format==WidgetFormat.Quote) {
                val phrase=h.notes()[h.quoteIndex(now)]
                write(R.id.quote_text,phrase,look,true)
                setContentDescription(R.id.row1,phrase)
                if(preview==null) setOnClickPendingIntent(R.id.row1,openPage(h.id,Extra.Motivation))
                return@forEachIndexed
            }
            val n=h.fullDays(now)
            val unit=unitDays(n)
            val separateUnit=format==WidgetFormat.Square && single
            val tiny=format==WidgetFormat.Tiny
            val date=format==WidgetFormat.Wide && look.showDate && size.width>=228 &&
                (height-(if(hidden>0) 24 else 0))/rows.size>=33*scale.coerceAtMost(1.25f)
            if(!tiny) {
                val limit=when {
                    format==WidgetFormat.Square && scale>1.2f -> 14
                    size.width<=290 && format==WidgetFormat.Large -> 13
                    size.width<305 && format in listOf(WidgetFormat.Wide,WidgetFormat.Strip) -> 14
                    size.width<130 -> 13
                    size.width<280 && format!=WidgetFormat.Square -> 17
                    else -> 24
                }
                val name=if(h.label.length>limit) h.label.take(limit-1).trimEnd { it.isHighSurrogate() || it==' ' }+"…" else h.label
                write(names[i],name,look)
            }
            write(counts[i],if(separateUnit || tiny) "$n" else "$n $unit",look,true)
            if(separateUnit || tiny) {
                show(R.id.detail,separateUnit || look.showDetail && height>=54 && size.width>=52)
                write(R.id.detail,unit,look)
            }
            val dateText=if(date) h.dateLabel else null
            if(format==WidgetFormat.Wide) {
                show(dates[i],date)
                if(dateText!=null) write(dates[i],dateText,look)
            }
            if(format==WidgetFormat.Strip) {
                val goal=h.journal.target?.toLong()?.takeIf { it>n } ?: h.progress(now).total
                show(R.id.ribbon,look.showDetail && height>=54)
                setProgressBar(R.id.ribbon,100,progressPercent(n,goal),false)
            }
            setContentDescription(rowIds[i],listOfNotNull(h.label,"$n $unit",dateText).joinToString(", "))
            if(preview==null) setOnClickPendingIntent(rowIds[i],openPage(h.id))
        }
    }
}
