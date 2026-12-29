package local.purehub.app

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.TextStyle

// Attribute each completed 24 h interval to the month in which it ended.
fun Habit.paidDays(month:YearMonth,now:Instant):Long {
    val zoneId=ZoneId.of(zone)
    val low=month.atDay(1).atStartOfDay(zoneId).toEpochSecond()
    val high=month.plusMonths(1).atDay(1).atStartOfDay(zoneId).toEpochSecond()
    fun count(begin:Long,end:Long):Long {
        fun before(edge:Long)=(minOf(end,edge-1)-begin).coerceAtLeast(0)/DAY
        return before(high)-before(low)
    }
    return journal.runs.sumOf { count(it.begin,it.end) }+count(requireNotNull(epoch),now.epochSecond)
}

data class Bucket(val month:YearMonth,val log:PeriodCount,val full:Long)
fun Habit.yearly(year:Int,now:Instant,log:MonthLog=MonthLog(this,at(now.epochSecond).toLocalDate())):List<Bucket> {
    return (1..12).map { i ->
        val month=YearMonth.of(year,i)
        Bucket(month,log.count(month.atDay(1),month.lengthOfMonth()),paidDays(month,now))
    }
}

@Composable
fun Statistics(h:Habit,now:Instant,scroll:ScrollState,data:MonthLog,share:()->Unit,choices:List<Habit>,save:Save) {
    val current=YearMonth.from(h.at(now.epochSecond))
    val first=YearMonth.from(data.first)
    var selected by rememberSaveable(h.id) { mutableStateOf(current.toString()) }
    val month=YearMonth.parse(selected).coerceIn(first,current)
    val stats=remember(month.year,h,data,h.fullDays(now)) { h.yearly(month.year,now,data) }
    val detail=stats[month.monthValue-1]
    val rate=h.journal.saving
    val streak=remember(h,h.fullDays(now)) { h.streaks(now) }
    val totals=remember(data) { data.totals() }
    val success=if(ink.luminance()>.5f) Color(0xff47d9ad) else Color(0xff008568)
    val reset=if(ink.luminance()>.5f) Color(0xffff9a87) else Color(0xffbd3434)
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(bottom=DockSpace),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        StreakCard(streak)
        Panel {
            Row(Modifier.fillMaxWidth().padding(15.dp),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(loc("Успешные дни за всё время","Successful days overall","Tüm başarılı günler"),fontWeight=FontWeight.Medium)
                    Text(if(totals.tracked==0L) loc("Пока нет итогов","No completed dates yet","Henüz sonuç yok")
                        else loc("${totals.successes} из ${totals.tracked}","${totals.successes} of ${totals.tracked}","${totals.successes} / ${totals.tracked}"),
                        color=secondary,fontSize=14.sp)
                }
                Text(totals.percent?.let { "$it%" } ?: "—",fontWeight=FontWeight.Bold,color=success,fontSize=26.sp)
            }
        }
        Panel {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                IconButton(onClick={ selected=month.minusYears(1).coerceAtLeast(first).toString() },
                    enabled=month.year>first.year,modifier=Modifier.semantics { contentDescription=loc("Предыдущий год","Previous year","Önceki yıl") }) { Glyph(Mark.Back) }
                Box(Modifier.weight(1f),contentAlignment=Alignment.Center) {
                    Text(month.year.toString(),fontSize=21.sp,fontWeight=FontWeight.Bold)
                }
                IconButton(onClick={ selected=month.plusYears(1).coerceAtMost(current).toString() },
                    enabled=month.year<current.year,modifier=Modifier.semantics { contentDescription=loc("Следующий год","Next year","Sonraki yıl") }) { Glyph(Mark.Right) }
            }
            var series by rememberSaveable { mutableIntStateOf(0) }
            val labels=listOf(loc("Успех","Success","Başarı"),loc("Срывы","Resets","Sıfırlama")) + if(rate!=null) listOf(loc("Экономия","Savings","Tasarruf")) else emptyList()
            val index=series.coerceAtMost(labels.lastIndex)
            Row(Modifier.fillMaxWidth().padding(horizontal=10.dp),horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                labels.forEachIndexed { i,label ->
                    BoxWithConstraints(Modifier.weight(1f).clip(RoundedCornerShape(20.dp))
                        .background(if(index==i) accent.copy(.13f) else Color.Transparent)
                        .clickable { series=i }.height(40.dp),contentAlignment=Alignment.Center) {
                        Fitted(label,maxWidth-5.dp,30.dp,14.sp,FontWeight.Medium,if(index==i) accent else secondary)
                    }
                }
            }
            val values=stats.map { when(index) { 0 -> it.log.successes; 1 -> it.log.restarts; else -> it.full.toInt() } }
            val highest=values.maxOrNull()?.coerceAtLeast(1) ?: 1
            val tint=when(index) { 0->success; 1->reset; else->accent }
            val total=if(index==2 && rate!=null) rate.amount(values.sum().toLong()) else values.sum().toString()
            Text(total,Modifier.padding(start=15.dp,top=10.dp),fontSize=27.sp,fontWeight=FontWeight.Bold)
            Row(Modifier.fillMaxWidth().padding(horizontal=8.dp,vertical=10.dp)) {
                stats.forEachIndexed { i,item ->
                    val picked=item.month==month
                    val available=item.month in first..current
                    val name=item.month.month.getDisplayName(TextStyle.FULL_STANDALONE,appLocale)
                    val value=values[i]
                    val desc=if(index==2 && rate!=null) rate.amount(value.toLong()) else value.toString()
                    Column(Modifier.weight(1f).clip(RoundedCornerShape(8.dp))
                        .background(if(picked) tint.copy(.12f) else Color.Transparent)
                        .clickable(available) { selected=item.month.toString() }
                        .semantics { contentDescription="$name · $desc"; this.selected=picked },
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        Box(Modifier.padding(vertical=8.dp).height(118.dp).fillMaxWidth(.56f)
                            .background(track.copy(.58f),RoundedCornerShape(8.dp)),contentAlignment=Alignment.BottomCenter) {
                            if(value>0) Box(Modifier.fillMaxWidth().fillMaxHeight(value.toFloat()/highest)
                                .background(tint.copy(if(picked) 1f else .68f),RoundedCornerShape(8.dp)))
                        }
                        BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom=6.dp),contentAlignment=Alignment.Center) {
                            Fitted(name.take(1).uppercase(appLocale),maxWidth,22.dp,13.sp,FontWeight.Medium,if(picked) tint else secondary)
                        }
                    }
                }
            }
            Text(loc("Нажми на столбец, чтобы выбрать месяц.","Tap a bar to select a month.","Ay seçmek için sütuna dokun."),color=secondary,fontSize=14.sp,modifier=Modifier.padding(13.dp))
        }
        Section(month.month.getDisplayName(TextStyle.FULL_STANDALONE,appLocale).replaceFirstChar { it.uppercase(appLocale) }+" "+month.year)
        Panel {
            Option(Mark.Calendar,loc("Успешные дни","Successful days","Başarılı günler"),detail.log.successes.toString())
            Rule()
            Option(Mark.Refresh,loc("Срывы","Resets","Sıfırlama"),detail.log.restarts.toString())
            if(rate!=null && month!=current) {
                Rule()
                Option(Mark.Wallet,loc("Экономия","Savings","Tasarruf"),rate.amount(detail.full))
            }
        }
        Text(loc("Процент считается по датам с итогом. Несколько срывов за день влияют на него один раз.",
            "Only dates with a result count. Several resets on one date count once for this percentage.",
            "Yalnızca sonucu olan günler sayılır. Aynı gündeki sıfırlamalar oranı bir kez etkiler."),
            color=secondary,fontSize=14.sp,modifier=Modifier.padding(horizontal=6.dp))
        SavingsSummary(h,now,streak,choices,save)
        Primary(loc("Поделиться достижением","Share achievement","Başarıyı paylaş"),action=share)
    }
}

// All totals use integer minor units. Do not mix amounts with different currencies.
internal fun List<Habit>.totalSavings(now:Instant):Map<MoneyUnit,Long> {
    val totals=linkedMapOf<MoneyUnit,Long>()
    for(habit in this) {
        if(!habit.active) continue
        val rate=habit.journal.saving ?: continue
        totals[rate.unit]=totals.getOrDefault(rate.unit,0L)+rate.minor*habit.streaks(now).total
    }
    return totals.toSortedMap()
}

@Composable
private fun SavingsSummary(h:Habit,now:Instant,stats:Streaks,choices:List<Habit>,save:Save) {
    val rate=h.journal.saving
    var opening by rememberSaveable(h.id) { mutableStateOf(false) }
    val current=YearMonth.from(h.at(now.epochSecond))
    val amounts=remember(choices,choices.map { it.fullDays(now) }) { choices.totalSavings(now) }
    val showCombined=choices.count { it.active && it.journal.saving!=null }>1
    Panel {
        if(rate==null) {
            Option(Mark.Wallet,loc("Учёт экономии","Track savings","Tasarruf takibi"),action={opening=true})
        } else {
            Option(Mark.Wallet,loc("Экономия за всё время","All-time savings","Toplam tasarruf"),
                rate.amount(stats.total),iconTint=accent,action={opening=true})
            Rule()
            Column(Modifier.padding(horizontal=14.dp,vertical=10.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                AmountLine(loc("За текущий месяц","This month","Bu ay"),rate.amount(h.paidDays(current,now)))
                AmountLine(loc("Прогноз на 365 дней","365-day forecast","365 günlük tahmin"),rate.amount(365))
            }
        }
        if(showCombined) {
            Rule()
            Column(Modifier.padding(horizontal=14.dp,vertical=12.dp)) {
                Text(loc("По всем активным счётчикам","Across active counters","Tüm etkin sayaçlarda"),fontSize=14.sp,color=secondary)
                amounts.forEach { (unit,minor) ->
                    Text(Saving(minor,unit).amount(1),fontWeight=FontWeight.SemiBold,fontSize=21.sp,lineHeight=27.sp)
                }
            }
        }
    }
    if(opening) SavingEditor(h,stats,{opening=false}) { next ->
        save { state -> state.editHabit(h.id) { it.copy(journal=it.journal.copy(saving=next)) } }
        opening=false
    }
}

@Composable
private fun AmountLine(caption:String,amount:String) {
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Text(caption,Modifier.weight(1f),fontSize=15.sp,lineHeight=20.sp,color=secondary)
        Spacer(Modifier.width(8.dp))
        Text(amount,Modifier.weight(1f),fontWeight=FontWeight.Medium,fontSize=16.sp,
            textAlign=androidx.compose.ui.text.style.TextAlign.End)
    }
}
