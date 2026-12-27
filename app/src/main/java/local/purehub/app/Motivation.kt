package local.purehub.app

private val alcoholNotes = listOf(
    Words("Завтрашнее утро начинается с твоего выбора сегодня.","Tomorrow morning starts with today’s choice.","Yarın sabah, bugün yaptığın seçimle başlar."),
    Words("За встречу можно поднять и бокал воды.","A glass of water works for a toast too.","Birlikte suyla da kadeh kaldırabilirsin."),
    Words("Вспомни один вечер, который хочется повторить трезвым.","Think of an evening you’d love to enjoy sober again.","Yeniden ayık geçirmek istediğin bir akşamı hatırla."),
    Words("Ты можешь уйти с вечеринки, когда захочешь.","You can leave the party whenever you want.","Partiden istediğin zaman ayrılabilirsin."),
    Words("Для отказа хватит двух слов. «Нет, спасибо».","“No, thanks” is enough.","“Hayır, teşekkürler” demek yeterli."),
    Words("Назначь на утро встречу, которую ждёшь с радостью.","Make a morning plan you look forward to.","Sabah için heyecanla bekleyeceğin bir plan yap."),
    Words("Трезвый выходной можно спланировать с самого утра.","Plan your alcohol-free day off from the morning.","Alkolsüz izin gününü sabahtan planla."),
    Words("Пусть сегодня в центре внимания будет разговор.","Let the conversation take centre stage today.","Bugün sohbet ön planda olsun."),
    Words("Оставь себе право не объяснять, почему ты не пьёшь.","You don’t owe anyone an explanation for not drinking.","İçmemeyi neden seçtiğini açıklamak zorunda değilsin."),
    Words("Выбери любимый безалкогольный напиток заранее.","Pick a favourite alcohol-free drink in advance.","Sevdiğin alkolsüz içeceği önceden seç."),
    Words("Вечер без выпивки тоже заслуживает праздника.","An alcohol-free evening is worth celebrating.","Alkolsüz geçen bir akşam da kutlanmayı hak eder."),
    Words("Кому можно написать, если сегодня трудно?","Who could you message if today feels difficult?","Bugün zorlanırsan kime yazabilirsin?"),
    Words("Сегодня можно просто поужинать и пораньше лечь.","Dinner and an early night can be enough today.","Bugün yemek yiyip erkenden yatmak yeterli olabilir."),
    Words("Вспомни, ради чего ты выбрал трезвость.","Remember why you chose sobriety.","Neden ayık kalmayı seçtiğini hatırla."),
    Words("Один трезвый день уже стоит того, чтобы его отметить.","Even one sober day is worth celebrating.","Ayık geçen tek bir gün bile kutlamaya değer."),
    Words("Придумай новый пятничный ритуал.","Start a new Friday ritual.","Yeni bir cuma alışkanlığı edin."),
    Words("Потрать сэкономленное на то, что давно хотелось.","Use your savings for something you’ve wanted for a while.","Biriktirdiğin parayla uzun süredir istediğin bir şey al."),
    Words("Если за столом неуютно, выйди на короткую прогулку.","If dinner feels awkward, take a short walk.","Sofrada rahat değilsen kısa bir yürüyüşe çık."),
    Words("Какой момент сегодняшнего вечера хочется запомнить?","What moment from tonight would you like to remember?","Bu akşamın hangi anını hatırlamak istersin?"),
    Words("Ты сам решаешь, чем наполнить свой бокал.","You decide what goes into your glass.","Bardağına ne koyacağına sen karar verirsin.")
)

private val smokeNotes = listOf(
    Words("Перерыв остаётся твоим и без сигареты.","A break is still yours without a cigarette.","Sigara olmadan da mola senin."),
    Words("Выйди на воздух и оставь руки свободными.","Step outside for fresh air with your hands free.","Ellerin serbest, temiz hava almaya çık."),
    Words("К утреннему кофе сегодня можно выбрать музыку.","Try music with your morning coffee today.","Bugün sabah kahvene müzik eşlik etsin."),
    Words("Пройди один квартал вместо привычного перекура.","Walk around the block during your usual smoke break.","Sigara molanda mahallende kısa bir tur at."),
    Words("Освободившиеся пять минут можно потратить на звонок другу.","Use those spare five minutes to call a friend.","Boşa çıkan beş dakikada bir arkadaşını ara."),
    Words("После обеда попробуй немного прогуляться.","Try a short walk after lunch.","Öğle yemeğinden sonra biraz yürümeyi dene."),
    Words("Если потянуло закурить, дай себе несколько минут.","When you feel the urge to smoke, give yourself a few minutes.","Sigara içmek istersen kendine birkaç dakika ver."),
    Words("Сделай глоток воды и вернись к своему делу.","Take a sip of water and go back to what you were doing.","Bir yudum su iç ve işine dön."),
    Words("Сегодня ты снова выбираешь день без дыма.","Today you’re choosing another smoke-free day.","Bugün de dumansız bir gün seçiyorsun."),
    Words("В очереди можно послушать любимый трек.","Listen to a favourite song while you wait in line.","Sırada beklerken sevdiğin bir şarkıyı dinle."),
    Words("Заметь, какой запах встретил тебя на улице.","Notice the first scent you encounter outdoors.","Dışarı çıktığında aldığın ilk kokuyu fark et."),
    Words("Придумай, чем занять руки во время паузы.","Find something to do with your hands during a break.","Molada ellerini meşgul edecek bir şey bul."),
    Words("По дороге домой можно пройти мимо табачной лавки.","You can walk right past the tobacco shop on your way home.","Eve dönerken tütüncünün önünden durmadan geçebilirsin."),
    Words("Отложи стоимость пачки на маленькую мечту.","Set aside the price of a pack for a small dream.","Küçük bir hayalin için bir paket parasını kenara ayır."),
    Words("Скажи друзьям, что тебе больше не нужно предлагать сигареты.","Tell friends they can stop offering you cigarettes.","Arkadaşlarına artık sana sigara teklif etmemelerini söyle."),
    Words("Запомни, что помогло пропустить последний перекур.","Remember what helped you skip your last smoke break.","Son sigara molasını atlamana neyin yardım ettiğini hatırla."),
    Words("Попробуй встретить утро у открытого окна.","Try starting your morning by an open window.","Sabaha açık pencerenin yanında başlamayı dene."),
    Words("Даже в напряжённый день можно сделать паузу без дыма.","Even on a stressful day, you can take a smoke-free break.","Gergin bir günde bile dumansız mola verebilirsin."),
    Words("Ты можешь выйти из компании курящих в любой момент.","You can step away from a group of smokers at any time.","Sigara içenlerin yanından istediğin an ayrılabilirsin."),
    Words("Сегодня у тебя на один повод меньше искать зажигалку.","One less reason to look for a lighter today.","Bugün çakmak aramak için bir nedenin daha az.")
)

private val sugarNotes = listOf(
    Words("Пусть сегодня у чая будет свой вкус.","Let your tea taste like tea today.","Bugün çayın kendi tadını keşfet."),
    Words("Что ещё, кроме десерта, может порадовать тебя вечером?","What else could brighten your evening besides dessert?","Bu akşam tatlı dışında seni ne mutlu edebilir?"),
    Words("Если хочется сладкого, прислушайся к себе. Может, пора поесть?","Craving sweets? Pause for a moment. Is it time for a meal?","Canın tatlı mı çekti? Bir düşün. Yemek vakti gelmiş olabilir mi?"),
    Words("В кино можно взять любимый несладкий перекус.","Take your favourite savoury snack to the cinema.","Sinemaya sevdiğin tuzlu atıştırmalığı götür."),
    Words("Положи в сумку перекус, который подходит твоей цели.","Pack a snack that fits your goal.","Çantana hedefine uygun bir atıştırmalık koy."),
    Words("Попробуй новый рецепт без привычной ложки сахара.","Try a new recipe without the usual spoonful of sugar.","Alıştığın o kaşık şekeri eklemeden yeni bir tarif dene."),
    Words("Найди в любимом блюде вкус, которого раньше не замечал.","Find a flavour in a favourite dish you hadn’t noticed before.","Sevdiğin bir yemekte daha önce fark etmediğin bir tat bul."),
    Words("Для встречи с другом достаточно и чашки чая.","A cup of tea is enough for a catch-up with a friend.","Bir arkadaşla sohbet için bir fincan çay yeter."),
    Words("Пусть на виду будет то, что ты сам хочешь выбрать.","Keep the food you want to choose in plain sight.","Seçmek istediğin yiyecekleri göz önünde tut."),
    Words("Выбери угощение заранее, пока есть время подумать.","Choose a treat in advance while you have time to think.","İkramını düşünmeye vaktin varken önceden seç."),
    Words("Отметь маленькую победу прогулкой или хорошим фильмом.","Celebrate a small win with a walk or a good film.","Küçük bir zaferi yürüyüşle ya da güzel bir filmle kutla."),
    Words("Сделай обеденный перерыв настоящим отдыхом.","Make your lunch break a real rest.","Öğle molasında gerçekten dinlen."),
    Words("Если устал, можно просто отдохнуть.","If you’re tired, it’s fine to rest.","Yorgunsan dinlenebilirsin."),
    Words("Какая несладкая еда сегодня понравилась больше всего?","Which savoury food did you enjoy most today?","Bugün en çok hangi şekersiz yiyeceği sevdin?"),
    Words("Попробуй кофе без сиропа и заметь разницу.","Try coffee without syrup and notice the difference.","Kahveni şurupsuz dene ve farkı hisset."),
    Words("Вместо привычного десерта можно сменить обстановку.","A change of scenery can replace your usual dessert.","Her zamanki tatlının yerine ortam değiştirmeyi dene."),
    Words("Твоё решение за праздничным столом заслуживает уважения.","Your choice at a celebration deserves respect.","Kutlama sofrasındaki seçimin saygıyı hak ediyor."),
    Words("Собери список любимых несладких завтраков.","Make a list of favourite savoury breakfasts.","Sevdiğin şekersiz kahvaltıların listesini yap."),
    Words("Попробуй добавить в чай мяту или дольку лимона.","Try mint or a slice of lemon in your tea.","Çayına nane veya bir dilim limon eklemeyi dene."),
    Words("Сохрани идею перекуса, который сегодня пришёлся кстати.","Save the snack idea that worked well today.","Bugün işine yarayan atıştırmalığı not et.")
)

private val personalNotes = listOf(
    Words("Что сегодня помогло тебе продолжить?","What helped you keep going today?","Bugün devam etmene ne yardım etti?"),
    Words("Выбери один небольшой шаг на завтра.","Choose a small step for tomorrow.","Yarın için küçük bir adım seç."),
    Words("Сравни сегодняшний день с тем, когда всё началось.","Compare today with the day you started.","Bugünü başladığın günle karşılaştır."),
    Words("Даже пять минут для своей цели имеют значение.","Even five minutes towards your goal matter.","Hedefin için beş dakika bile değerli."),
    Words("Напомни себе, почему ты начал.","Remind yourself why you started.","Neden başladığını kendine hatırlat."),
    Words("Отметь то, что уже получается без усилий.","Notice what comes easily to you now.","Artık kolayca yaptığın şeyleri fark et."),
    Words("Сохрани время для себя и своей цели.","Save time for yourself and your goal.","Kendine ve hedefine zaman ayır.")
)

fun Habit.notes() = when(kind) {
    Kind.Alcohol -> alcoholNotes
    Kind.Smoke -> smokeNotes
    Kind.Sugar -> sugarNotes
    null -> personalNotes
}.map { it.value }
