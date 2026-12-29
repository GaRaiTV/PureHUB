package local.purehub.app

import android.content.Context
import android.graphics.*
import android.net.Uri
import androidx.core.graphics.createBitmap
import android.os.Build
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.*

/** Only a small, metadata-free crop is retained. No file or wallpaper permission is needed. */
object WidgetGlass {
    private fun width(wide: Boolean) = if (wide) 384 else 224
    private fun height(wide: Boolean) = if (wide) 192 else 224

    fun read(context: Context, uri: Uri, wide: Boolean): String {
        require(uri.scheme=="content")
        val resolver = context.contentResolver
        val input = if (Build.VERSION.SDK_INT >= 28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)) { decoder, info, _ ->
                val longest = max(info.size.width,info.size.height)
                val scale = min(1f, 1200f/longest)
                decoder.setTargetSize((info.size.width*scale).roundToInt().coerceAtLeast(1),
                    (info.size.height*scale).roundToInt().coerceAtLeast(1))
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        } else {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds=true; inSampleSize=1 }
            resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) }
            require(options.outWidth>0 && options.outHeight>0)
            options.inJustDecodeBounds=false
            while (max(options.outWidth,options.outHeight)/options.inSampleSize>1400) options.inSampleSize*=2
            checkNotNull(resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) })
        }
        return crop(input,wide)
    }

    fun crop(input: Bitmap, wide: Boolean): String {
        val w=width(wide)
        val h=height(wide)
        val scale=max(w.toFloat()/input.width,h.toFloat()/input.height)
        val rect=RectF(0f,0f,input.width*scale,input.height*scale)
        rect.offset((w-rect.width())/2,(h-rect.height())/2)
        val output=createBitmap(w,h)
        Canvas(output).drawBitmap(input,null,rect,Paint(Paint.FILTER_BITMAP_FLAG))
        val bytes=ByteArrayOutputStream()
        check(output.compress(Bitmap.CompressFormat.JPEG,88,bytes))
        return Base64.encodeToString(bytes.toByteArray(),Base64.NO_WRAP)
    }

    // Running sums keep the cost independent of radius. Two separable passes soften hard edges.
    private fun soften(source: Bitmap, radius: Int): Bitmap {
        if (radius == 0) return source
        val w=source.width
        val h=source.height
        val data=IntArray(w*h)
        val tmp=IntArray(w*h)
        source.getPixels(data,0,w,0,0,w,h)
        fun pass(src: IntArray, dst: IntArray, length: Int, lines: Int, stride: Int, step: Int) {
            val n=radius*2+1
            for (line in 0 until lines) {
                val base=line*step
                var red=0
                var green=0
                var blue=0
                for (j in -radius..radius) {
                    val px=src[base+j.coerceIn(0,length-1)*stride]
                    red+=Color.red(px)
                    green+=Color.green(px)
                    blue+=Color.blue(px)
                }
                for (j in 0 until length) {
                    dst[base+j*stride]=Color.rgb(red/n,green/n,blue/n)
                    val a=src[base+max(0,j-radius)*stride]
                    val b=src[base+min(length-1,j+radius+1)*stride]
                    red+=Color.red(b)-Color.red(a)
                    green+=Color.green(b)-Color.green(a)
                    blue+=Color.blue(b)-Color.blue(a)
                }
            }
        }
        repeat(2) {
            pass(data,tmp,w,h,1,w)
            pass(tmp,data,h,w,w,1)
        }
        return Bitmap.createBitmap(data,w,h,Bitmap.Config.ARGB_8888)
    }

    fun render(look: WidgetLook, wide: Boolean, widthDp:Int=if(wide) 320 else 154, heightDp:Int=0): Bitmap {
        val w=width(wide)
        val h=if(heightDp>0) (w*heightDp.toFloat()/widthDp.coerceAtLeast(1)).roundToInt().coerceIn(40,384) else look.format?.let { (w/it.ratio).roundToInt() } ?: height(wide)
        val alpha=look.frost.coerceIn(0,100)
        val photo=look.photo?.let {
            val bytes=Base64.decode(it,Base64.NO_WRAP)
            BitmapFactory.decodeByteArray(bytes,0,bytes.size)
        }?.let { soften(it,if(look.glassTone==null) (look.blur.coerceIn(0,100)*.36f).roundToInt() else look.blur.coerceIn(0,25)) }
        val result=createBitmap(w,h)
        val canvas=Canvas(result)
        val rect=RectF(1f,1f,w-1f,h-1f)
        val radius=if(look.glassTone==null) min(w,h)*look.corners.coerceIn(0,100)/200f else min(min(w,h)*.48f,w*look.corners.coerceIn(8,36)/widthDp.toFloat())
        val graphite=look.text==WidgetInk.Graphite
        val opacity=255*(100-look.transparency.coerceIn(0,100))/100
        if (opacity==0) return result
        val layer=canvas.saveLayerAlpha(0f,0f,w.toFloat(),h.toFloat(),opacity)
        val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (photo!=null) {
            val scale=max(w.toFloat()/photo.width,h.toFloat()/photo.height)
            paint.shader=BitmapShader(photo,Shader.TileMode.CLAMP,Shader.TileMode.CLAMP).apply {
                setLocalMatrix(Matrix().apply {
                    setScale(scale,scale)
                    postTranslate((w-photo.width*scale)/2,(h-photo.height*scale)/2)
                })
            }
            canvas.drawRoundRect(rect,radius,radius,paint)
        }
        val a=if(photo!=null) 42+alpha*149/100 else if(look.glassTone==null) 105+alpha*137/100 else 255
        val (top,bottom)=when(look.glassTone) {
            WidgetGlassTone.Colour -> if(graphite) 0xCCFFF5 to 0x90C6FF else 0x007982 to 0x092B79
            WidgetGlassTone.Neutral -> if(graphite) 0xFFFFFF to 0xDEEAF4 else 0x354655 to 0x101A27
            else -> if(graphite && look.glassTone==null) 0xFFFFFF to 0xE7ECF7 else 0x11131B to 0x030407
        }
        fun shade(rgb:Int,a:Int):Int {
            val gray=if(graphite) 255 else 94
            fun mix(ch:Int)=ch+(gray-ch)*alpha/340
            return Color.argb(a.coerceIn(0,255),mix(Color.red(rgb)),mix(Color.green(rgb)),mix(Color.blue(rgb)))
        }
        paint.shader=LinearGradient(0f,0f,w.toFloat(),h.toFloat(),shade(top,a),shade(bottom,a+13),Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect,radius,radius,paint)
        val shine=look.shine.coerceIn(0,100)
        paint.shader=LinearGradient(0f,0f,w*.07f,h*.52f,
            Color.argb(shine*2,255,255,255),Color.TRANSPARENT,Shader.TileMode.CLAMP)
        canvas.drawRoundRect(rect,radius,radius,paint)
        paint.shader=null
        paint.style=Paint.Style.STROKE
        paint.strokeWidth=1.4f
        paint.color=Color.argb(120+shine,255,255,255)
        canvas.drawRoundRect(rect,radius,radius,paint)
        canvas.restoreToCount(layer)
        return result
    }
}
