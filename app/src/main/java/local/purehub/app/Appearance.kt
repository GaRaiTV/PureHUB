package local.purehub.app

import kotlinx.serialization.Serializable

enum class RingTone(private val labelText: Words, val light: Long, val dark: Long) {
    Lime(Words("Лайм","Lime","Limon yeşili"), 0xFF44C900, 0xFF77FA00),
    Mint(Words("Мята","Mint","Nane"), 0xFF009B86, 0xFF36E4BF),
    Sky(Words("Синий","Blue","Mavi"), 0xFF1675F8, 0xFF5BA6FF),
    Violet(Words("Фиолетовый","Violet","Mor"), 0xFF8650EB, 0xFFB28CFF),
    Pink(Words("Розовый","Pink","Pembe"), 0xFFDC4283, 0xFFFF73A9),
    Orange(Words("Оранжевый","Orange","Turuncu"), 0xFFF17B19, 0xFFFFAB4A),
    Coral(Words("Коралл","Coral","Mercan"), 0xFFE94B43, 0xFFFF766E);

    val label get()=labelText.value
}

enum class Symbol(private val labelText: Words) {
    Default(Words("По умолчанию","Default","Varsayılan")), Sprout(Words("Росток","Sprout","Filiz")), Sun(Words("Солнце","Sun","Güneş")), Star(Words("Звезда","Star","Yıldız")),
    Heart(Words("Сердце","Heart","Kalp")), Bolt(Words("Молния","Lightning","Şimşek")), Gem(Words("Кристалл","Gem","Kristal")), Crown(Words("Корона","Crown","Taç")),
    Watch(Words("Часы","Watch","Saat")), Cup(Words("Кубок","Trophy","Kupa")), Moon(Words("Луна","Moon","Ay")), Drop(Words("Капля","Drop","Damla")),
    Smoke(Words("Сигарета","Cigarette","Sigara")), Glass(Words("Бокал","Glass","Kadeh")),
    Cake(Words("Кекс","Cupcake","Kek")), Tea(Words("Чашка","Mug","Fincan")),
    Phone(Words("Телефон","Phone","Telefon")), Wallet(Words("Кошелёк","Wallet","Cüzdan")),
    Target(Words("Мишень","Target","Hedef tahtası")), Medal(Words("Медаль","Medal","Madalya")),
    Book(Words("Книга","Book","Kitap")), Dumbbell(Words("Гантель","Dumbbell","Dambıl")),
    Leaf(Words("Лист","Leaf","Yaprak")), Music(Words("Музыка","Music","Müzik")),
    Walk(Words("Прогулка","Walking","Yürüyüş")), Mountain(Words("Горы","Mountains","Dağlar")),
    Apple(Words("Яблоко","Apple","Elma")), Bed(Words("Сон","Sleep","Uyku")),
    Game(Words("Игры","Gaming","Oyun")), Smile(Words("Улыбка","Smile","Gülümseme")),
    Lotus(Words("Лотос","Lotus","Lotus"));

    val label get()=labelText.value
}
enum class Weight(private val labelText: Words, val ratio: Float) {
    Thin(Words("Тонкое","Thin","İnce"), .023f), Regular(Words("Обычное","Regular","Normal"), .039f), Bold(Words("Толстое","Thick","Kalın"), .058f);

    val label get()=labelText.value
}
enum class Speed(private val labelText: Words, val factor: Float) {
    Slow(Words("Плавно","Smooth","Yumuşak"), .65f), Normal(Words("Обычно","Normal","Normal"), 1f), Fast(Words("Быстро","Fast","Hızlı"), 1.6f);

    val label get()=labelText.value

    fun duration(ms: Int) = (ms/factor).toInt()
}
@Serializable
data class CounterStyle(val tone: RingTone = RingTone.Lime, val weight: Weight = Weight.Regular,
                        val symbol: Symbol = Symbol.Default)
enum class Neutral(private val title:Words, val argb:Long) {
    White(Words("Чистый белый","Pure white","Saf beyaz"),0xFFFFFFFF),
    Milk(Words("Молочный","Milk","Süt beyazı"),0xFFFFE9CF),
    Silver(Words("Серебристый","Silver","Gümüş"),0xFFB0C4D9),
    Graphite(Words("Графитовый","Graphite","Grafit"),0xFF2C2C2E),
    Black(Words("Глубокий чёрный","Deep black","Derin siyah"),0xFF09090B);
    val label get()=title.value
}

@Serializable
data class Appearance(
    val transparency: Int = 31,
    val speed: Speed = Speed.Normal,
    val motivation: Boolean = true,
    val glass: Boolean = false,
    val frost: Int = 64,
    val shine: Int = 62,
    val tint: RingTone = RingTone.Sky,
    // Kept for strict decoding of old files. Only a transient copy in the UI can enable this.
    val reducedEffects: Boolean = false,
    val neutral: Neutral? = null,
    val glassTransparency: Int = transparency,
    val showGoal: Boolean = true,
    val showSavings: Boolean = false,
    val classicPanel: Int = 31,
    val profiles: Map<String,GlassProfile> = emptyMap()
) {
    internal fun automatic() = if (reducedEffects) copy(reducedEffects=false) else this
    fun valid() = currentGlass.valid() && classicPanel in 0..100 &&
        profiles.all { (key,profile) -> key in profileKeys && profile.valid() }
}

// Update active slots only. Don't revive deleted counters, reorder hidden ones or overwrite
// edits, notification credits, the selected page or a widget's independent row order.
fun Prefs.reorder(ids: List<String>): Prefs {
    val byId = active.associateBy { it.id }
    if (ids.size != byId.size || ids.toSet() != byId.keys) return this
    val order = ids.iterator()
    return copy(habits=habits.map { if (it.active) byId.getValue(order.next()) else it })
}

enum class WidgetFormat(private val labelText: Words, val slots: Int, val ratio: Float) {
    Tiny(Words("1×1"),1,1f), Pair(Words("2×1"),1,2f), Square(Words("2×2"),3,1f),
    Ring(Words("2×2 · Кольцо","2×2 · Ring","2×2 · Halka"),1,1f), Strip(Words("4×1"),1,4f), Wide(Words("4×2"),3,2f),
    Large(Words("4×3"),5,4f/3f), Timer(Words("4×2 · Таймер","4×2 · Timer","4×2 · Sayaç"),0,2f),
    Quote(Words("4×3 · Цитата","4×3 · Quote","4×3 · Söz"),1,4f/3f);

    val label get()=labelText.value

    val wide get() = ratio>1f
}
enum class WidgetInk(private val labelText: Words, val argb: Long) {
    White(Words("Белый","White","Beyaz"),0xffffffff), Graphite(Words("Графит","Graphite","Grafit"),0xff10121a), Ice(Words("Голубой","Sky","Açık mavi"),0xffa1d7ff),
    Mint(Words("Мятный","Mint green","Nane yeşili"),0xff8bffce), Lemon(Words("Жёлтый","Yellow","Sarı"),0xffffe889), Rose(Words("Розовый","Pink","Pembe"),0xffffb1d2);

    val label get()=labelText.value
}
