package local.purehub.app

import kotlinx.serialization.Serializable

enum class RingTone(val label: String, val light: Long, val dark: Long) {
    Lime("Лайм", 0xFF44C900, 0xFF77FA00),
    Mint("Мята", 0xFF009B86, 0xFF36E4BF),
    Sky("Синий", 0xFF1675F8, 0xFF5BA6FF),
    Violet("Фиолетовый", 0xFF8650EB, 0xFFB28CFF),
    Pink("Розовый", 0xFFDC4283, 0xFFFF73A9),
    Orange("Оранжевый", 0xFFF17B19, 0xFFFFAB4A),
    Coral("Коралл", 0xFFE94B43, 0xFFFF766E)
}

enum class Symbol(val label: String) {
    Default("По умолчанию"), Sprout("Росток"), Sun("Солнце"), Star("Звезда"),
    Heart("Сердце"), Bolt("Молния"), Gem("Кристалл"), Crown("Корона"),
    Watch("Часы"), Cup("Кубок"), Moon("Луна"), Drop("Капля")
}
enum class Weight(val label: String, val ratio: Float) {
    Thin("Тонкое", .023f), Regular("Обычное", .039f), Bold("Толстое", .058f)
}
enum class Speed(val label: String, val factor: Float) {
    Slow("Плавно", .65f), Normal("Обычно", 1f), Fast("Быстро", 1.6f);
    fun duration(ms: Int) = (ms/factor).toInt()
}
@Serializable
data class CounterStyle(val tone: RingTone = RingTone.Lime, val weight: Weight = Weight.Regular,
                        val symbol: Symbol = Symbol.Default)
@Serializable
data class Appearance(val transparency: Int = 31, val speed: Speed = Speed.Normal, val motivation: Boolean = true)

// Update active slots only. Don't revive deleted counters, reorder hidden ones or overwrite
// edits, notification credits, the selected page or a widget's independent row order.
fun Prefs.reorder(ids: List<String>): Prefs {
    val byId = active.associateBy { it.id }
    if (ids.size != byId.size || ids.toSet() != byId.keys) return this
    val order = ids.iterator()
    return copy(habits=habits.map { if (it.active) byId.getValue(order.next()) else it })
}

enum class WidgetFormat(val label: String, val slots: Int, val ratio: Float) {
    Tiny("1×1",1,1f), Pair("2×1",1,2f), Square("2×2",3,1f),
    Ring("2×2 · Кольцо",1,1f), Strip("4×1",1,4f), Wide("4×2",3,2f),
    Large("4×3",5,4f/3f), Timer("4×2 · Таймер",0,2f);
    val wide get() = ratio>1f
}
enum class WidgetInk(val label: String, val argb: Long) {
    White("Белый",0xffffffff), Graphite("Графит",0xff10121a), Ice("Голубой",0xffa1d7ff),
    Mint("Мятный",0xff8bffce), Lemon("Жёлтый",0xffffe889), Rose("Розовый",0xffffb1d2)
}
