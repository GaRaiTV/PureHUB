package local.purehub.app

import android.graphics.Bitmap
import android.util.LruCache

// Immutable-by-convention images shared only by RemoteViews. Never retain the source photo,
// a rendered photo, a Context, user text, a habit object or the entire RemoteViews tree.
internal object WidgetImages {
    internal const val LIMIT=2*1024*1024
    private data class Background(val wide:Boolean,val w:Int,val h:Int,val frost:Int,val corners:Int,
        val shine:Int,val tone:WidgetGlassTone?,val graphite:Boolean,val transparency:Int)
    private data class Icon(val mark:Mark,val tone:RingTone,val light:Boolean)
    private val images=object:LruCache<Any,Bitmap>(LIMIT) {
        override fun sizeOf(key:Any,value:Bitmap)=value.allocationByteCount
    }
    @Volatile private var generation=0L
    private inline fun cached(key:Any,render:()->Bitmap):Bitmap {
        val before=generation
        images.get(key)?.let { return it }
        val image=render()
        synchronized(images) {
            if(generation==before) images.put(key,image)
        }
        return image
    }
    fun background(look:WidgetLook,wide:Boolean,width:Int,height:Int):Bitmap {
        if(look.photo!=null || height<1) return WidgetGlass.render(look,wide,width,height)
        val key=Background(wide,width,height,look.frost,look.corners,look.shine,
            look.glassTone,look.text==WidgetInk.Graphite,look.transparency)
        return cached(key) { WidgetGlass.render(look,wide,width,height) }
    }
    fun icon(h:Habit,light:Boolean)=cached(Icon(h.mark,h.style.tone,light)) { h.artwork(light) }
    fun clear()=synchronized(images) {
        generation++
        // RemoteViews may still reference these bitmaps. Never recycle them here.
        images.evictAll()
    }
    internal val bytes get()=images.size()
}
