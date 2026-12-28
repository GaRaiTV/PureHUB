package local.purehub.app

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import androidx.core.content.FileProvider
import kotlinx.coroutines.*
import java.io.File
import java.time.*

enum class ShareSize(val ratio:String,val height:Int) { Square("1:1",1080), Portrait("4:5",1350), Story("9:16",1920) }

fun renderCard(context:Context,h:Habit,now:Instant,format:ShareSize,showName:Boolean):Bitmap {
    val height=format.height
    val result=androidx.core.graphics.createBitmap(1080,height)
    val canvas=Canvas(result)
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    val white=0xffffffff.toInt()
    val soft=0xffc2d6de.toInt()
    val tint=h.style.tone.dark.toInt()
    paint.shader=LinearGradient(100f,height.toFloat(),1010f,0f,
        intArrayOf(0xff0b193c.toInt(),0xff0b2031.toInt(),0xff055b5c.toInt()),null,Shader.TileMode.CLAMP)
    canvas.drawRect(0f,0f,1080f,height.toFloat(),paint)
    // A soft colour wash behind the card uses the counter's own accent.
    val rgb=tint and 0x00ffffff
    paint.shader=RadialGradient(1010f,height*.16f,920f,0x3d000000 or rgb,rgb,Shader.TileMode.CLAMP)
    canvas.drawRect(0f,0f,1080f,height.toFloat(),paint)
    paint.shader=null
    fun label(text:String,x:Float,y:Float,size:Float,color:Int,bold:Boolean=false,width:Float=940f,icon:Boolean=false) {
        paint.style=Paint.Style.FILL
        paint.color=color
        paint.textAlign=Paint.Align.CENTER
        paint.typeface=Typeface.create("sans-serif",if(bold) Typeface.BOLD else Typeface.NORMAL)
        paint.textSize=size
        val symbol=if(icon) size*1.12f else 0f
        val leading=if(icon) symbol+size*.31f else 0f
        val actual=paint.measureText(text)
        if(actual>width-leading) paint.textSize=size*(width-leading)/actual
        if(icon) canvas.drawHabitMark(h,x-(paint.measureText(text)+leading-symbol)/2f,y,symbol,tint)
        canvas.drawText(text,x+leading/2f,y-(paint.ascent()+paint.descent())/2f,paint)
    }
    val y=height*.52f
    val r=if(height==1080) 314f else if(height==1350) 368f else 425f
    val top=y-r
    val gap=top*.52f
    val logo=checkNotNull(context.getDrawable(R.mipmap.purehub))
    logo.setBounds(397,gap.toInt()-32,461,gap.toInt()+32)
    logo.draw(canvas)
    label("PureHUB",585f,gap,52f,white,true)
    paint.shader=LinearGradient(540-r,y-r,540+r,y+r,0x1cffffff,0x00ffffff,Shader.TileMode.CLAMP)
    canvas.drawCircle(540f,y,r,paint)
    paint.shader=null
    paint.style=Paint.Style.STROKE
    paint.strokeCap=Paint.Cap.ROUND
    paint.strokeWidth=2f
    paint.color=0x35ffffff
    canvas.drawCircle(540f,y,r+32f,paint)
    paint.strokeWidth=(r*2*h.style.weight.ratio).coerceIn(14f,38f)
    paint.color=0x35ffffff
    canvas.drawCircle(540f,y,r,paint)
    val days=h.fullDays(now)
    val target=h.journal.target
    val fraction=(days.toFloat()/(target?.toLong() ?: h.progress(now).total)).coerceIn(0f,1f)
    paint.color=tint
    if(fraction>0) {
        canvas.drawArc(RectF(540-r,y-r,540+r,y+r),-90f,360f*fraction,false,paint)
        val angle=2*Math.PI*fraction-Math.PI/2
        val x=540f+Math.cos(angle).toFloat()*r
        val endY=y+Math.sin(angle).toFloat()*r
        paint.style=Paint.Style.FILL
        canvas.drawCircle(x,endY,paint.strokeWidth*.72f,paint)
        paint.color=white
        canvas.drawCircle(x,endY,paint.strokeWidth*.38f,paint)
    }
    label(if(showName) h.label else loc("Мой результат","My progress","İlerlemem"),540f,y-r*.55f,r*.145f,soft,false,r*1.39f,icon=showName)
    label(days.toString(),540f,y,r*.71f,white,true,r*1.74f)
    label(unitDays(days),540f,y+r*.53f,r*.17f,tint,true)
    label(h.dateLabel,540f,y+r+(height-y-r)*.49f,46f,soft)
    return result
}

fun sharePng(context:Context,bitmap:Bitmap):Intent {
    val folder=File(context.cacheDir,"cards").apply { mkdirs() }
    folder.listFiles()?.filter { it.lastModified()<System.currentTimeMillis()-86400000L }?.forEach { it.delete() }
    val file=File.createTempFile("PureHUB-", ".png",folder)
    file.outputStream().use { check(bitmap.compress(Bitmap.CompressFormat.PNG,100,it)) }
    val uri=FileProvider.getUriForFile(context,context.packageName+".cards",file)
    return Intent(Intent.ACTION_SEND).apply {
        type="image/png"
        clipData=ClipData.newUri(context.contentResolver,"PureHUB",uri)
        putExtra(Intent.EXTRA_STREAM,uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

@Composable
fun ShareResult(h:Habit,clock:Clock,back:()->Unit) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var selected by rememberSaveable { mutableStateOf(ShareSize.Square) }
    var showName by rememberSaveable { mutableStateOf(true) }
    var fault by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    val now=remember { clock.instant() }
    val bitmap=remember(selected,showName,h) { renderCard(context,h,now,selected,showName) }
    TopBar(back=back)
    Column(Modifier.verticalScroll(rememberScrollState()).fillMaxWidth().padding(bottom=LocalDockOverlay.current+18.dp),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Heading(loc("Карточка достижения","Achievement card","Başarı kartı"))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceEvenly) {
            ShareSize.entries.forEach { size ->
                FilterChip(selected==size,onClick={selected=size},label={Text(size.ratio,fontSize=17.sp)})
            }
        }
        Image(bitmap.asImageBitmap(),selected.ratio,
            Modifier.padding(vertical=9.dp).widthIn(max=(390f*1080f/selected.height).dp)
                .fillMaxWidth().aspectRatio(1080f/selected.height).clip(RoundedCornerShape(20.dp)))
        Panel { Option(Mark.Note,loc("Показать привычку","Show habit name","Alışkanlık adını göster"),checked=showName,toggle={showName=it}) }
        Text(loc("На карточке будут видны результат и дата начала.","The card shows your result and start date.","Kartta sonuç ve başlangıç tarihi görünür."),fontSize=14.sp,color=secondary,modifier=Modifier.padding(9.dp))
        if(fault) Text(loc("Не удалось поделиться изображением.","Could not share the image.","Görsel paylaşılamadı."),color=MaterialTheme.colorScheme.error)
        Primary(loc("Поделиться","Share","Paylaş"),!busy) {
            busy=true
            scope.launch {
                try {
                    val intent=withContext(Dispatchers.IO) { sharePng(context,bitmap) }
                    context.startActivity(Intent.createChooser(intent,"PureHUB"))
                } catch(e:CancellationException) { throw e }
                catch(_:Exception) { fault=true }
                finally { busy=false }
            }
        }
    }
}
