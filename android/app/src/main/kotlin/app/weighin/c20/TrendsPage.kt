package app.weighin.c20

import android.app.TimePickerDialog
import android.content.Context
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlin.math.*

private val longLabel = DateTimeFormatter.ofPattern("d MMM yyyy")

@Composable
fun TrendsPage(profile: Profile?, edit:()->Unit) {
    val c = LocalContext.current
    val settings = remember { c.getSharedPreferences("trends",Context.MODE_PRIVATE) }
    var metric by rememberSaveable { mutableStateOf(Measure.WEIGHT) }
    var period by remember {
        mutableIntStateOf(trendPeriod(settings.getInt("period",-1),settings.getBoolean("external",false)))
    }
    fun selectPeriod(days: Int) {
        period=days
        settings.edit().putInt("period",days).apply()
    }
    WeightHistory(onShow={selectPeriod(0)}, active=metric==Measure.WEIGHT) { extra, historyPanel, review ->
        TrendContent(profile,edit,metric,{metric=it},period,::selectPeriod,extra,historyPanel,review)
    }
}

@Composable
private fun TrendContent(profile: Profile?, edit:()->Unit, metric: Measure, select:(Measure)->Unit,
                         period: Int, setPeriod:(Int)->Unit, extra: List<Reading>, historyPanel: @Composable ()->Unit,
                         review:(LocalDate)->Unit) {
    val c = LocalContext.current
    val settings = remember { c.getSharedPreferences("trends",Context.MODE_PRIVATE) }
    var filter by remember { mutableStateOf(Schedule(
        if (settings.getBoolean("all",false)) Mode.ALWAYS else Mode.SCHEDULED,
        LocalTime.ofSecondOfDay(settings.getInt("from",300)*60L),
        LocalTime.ofSecondOfDay(settings.getInt("to",480)*60L))) }
    var warning by remember(filter) { mutableStateOf(false) }
    fun apply(p:Schedule) {
        filter=p
        settings.edit().putBoolean("all",p.mode==Mode.ALWAYS)
            .putInt("from",p.start.toSecondOfDay()/60).putInt("to",p.end.toSecondOfDay()/60).apply()
    }
    fun choose(start:Boolean) {
        val t=if(start) filter.start else filter.end
        TimePickerDialog(c,{ _,h,m ->
            val chosen=LocalTime.of(h,m)
            warning = chosen == if(start) filter.end else filter.start
            if(!warning) apply(if(start) filter.copy(start=chosen) else filter.copy(end=chosen))
        },t.hour,t.minute,true).show()
    }
    val today=LocalDate.now()
    val history = metricHistory(metric,filter,period,today)
    val local=remember(Scale.rows,extra,metric,profile,filter,today,period) {
        val source = if (metric==Measure.WEIGHT) Scale.rows + extra else Scale.rows
        daily(source,metric,profile,filter,today,period)
    }
    val points=remember(local,history.source,history.fill,history.enabled) {
        chartSeries(local,history.source?.points(),history.enabled,history.fill)
    }
    val weeks=remember(points) { weekly(points) }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Measure.entries.chunked(3).forEach { group ->
                    Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                        group.forEach { m ->
                            val selected=metric==m
                            OutlinedButton(onClick={select(m)},modifier=Modifier.weight(1f).semantics { this.selected=selected },
                                contentPadding=PaddingValues(horizontal=4.dp,vertical=6.dp),
                                colors=ButtonDefaults.outlinedButtonColors(containerColor=if(selected) ink else Color.White)) {
                                Text(m.label,fontSize=13.sp,color=if(selected) Color.White else ink)
                            }
                        }
                    }
                }
                ChoiceRow(trendRanges.values.toList(),trendRanges.getValue(period)) { label ->
                    setPeriod(trendRanges.entries.first { it.value==label }.key)
                }
                if (metric==Measure.WEIGHT) historyPanel() else history.panel()
            }
        }
        item {
            if (history.enabled && points.isEmpty() && !history.fill && local.isNotEmpty()) {
                Text("Choose Fill gaps to include Weigh In readings for these dates.",color=dim,fontSize=14.sp)
            } else if(metric.needsProfile && profile==null && !history.enabled) {
                Column(card) {
                    Text("Add a profile for estimates",fontSize=19.sp,fontWeight=FontWeight.SemiBold)
                    Text("Applies to saved weigh-ins with impedance. Your details stay on this phone.",color=dim)
                    TextButton(onClick=edit) { Text("Set profile") }
                }
            } else if(points.isEmpty()) {
                Column(card) {
                    Text("No matching readings",fontWeight=FontWeight.SemiBold,fontSize=18.sp)
                    if (((extra.isNotEmpty() && metric==Measure.WEIGHT) || history.source!=null) && filter.mode==Mode.SCHEDULED) {
                        TextButton({apply(filter.copy(mode=Mode.ALWAYS))}) { Text("Include all hours") }
                    }
                    Text("Try All day or a longer date range." + when {
                        history.source!=null -> ""
                        metric.needsProfile -> " Estimates need valid impedance and an eligible profile."
                        metric==Measure.WEIGHT -> ""
                        else -> " Stay on the scale for this measurement."
                    },color=dim)
                }
            } else Chart(points,metric,if (metric==Measure.WEIGHT && extra.isNotEmpty()) review else null,history,local)
        }
        item {
            Column(card,verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Trend hours",Modifier.weight(1f),fontSize=16.sp,fontWeight=FontWeight.SemiBold)
                    Text("All day  ",color=dim)
                    Switch(filter.mode==Mode.ALWAYS,{apply(filter.copy(mode=if(it) Mode.ALWAYS else Mode.SCHEDULED))})
                }
                if(filter.mode==Mode.SCHEDULED) Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    OutlinedButton({choose(true)},Modifier.weight(1f),contentPadding=PaddingValues(6.dp)) { Text("From  ${filter.start}") }
                    OutlinedButton({choose(false)},Modifier.weight(1f),contentPadding=PaddingValues(6.dp)) { Text("Until  ${filter.end}") }
                }
                if(warning) Text("Choose different start and end times.",color=Color(0xff98391a))
                Text("Filters this view only. Each day counts once, even if you weigh in several times.",color=dim,fontSize=13.sp)
                if(metric.needsProfile && (!history.enabled || history.fill)) Text(when(metric) {
                    Measure.FAT -> "Wu body fat estimate. Water shifts can change the result."
                    Measure.MUSCLE -> "P3 muscle estimate. Includes lean tissue other than skeletal muscle."
                    else -> "Experimental P3 body fat estimate."
                },color=accent,fontSize=13.sp)
            }
        }
        if(weeks.isNotEmpty()) item { Text("Weekly averages",fontSize=20.sp,fontWeight=FontWeight.SemiBold) }
        items(weeks) { (monday,days,mean) ->
            Row(card,verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Week of "+monday.format(longLabel),fontWeight=FontWeight.Medium)
                    Text("$days of 7 days in view",fontSize=13.sp,color=dim)
                }
                Text(metric.format(mean),fontSize=19.sp,fontWeight=FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun Chart(points:List<Point>,metric:Measure,review:((LocalDate)->Unit)?,
                  history: MetricView,local: List<Point>) {
    var index by remember(points,metric) { mutableIntStateOf(points.lastIndex) }
    val focus=points[index]
    val min=points.minOf { it.value }
    val max=points.maxOf { it.value }
    val span=points.elapsedDays()
    val dx=points.last().value-points.first().value
    val pad=max((max-min)*0.18,when(metric) { Measure.HEART, Measure.IMPEDANCE -> 1.0; else -> 0.2 })
    fun Point.fraction()=if(span==0L) 0.5f else (day.toEpochDay()-points.first().day.toEpochDay()).toFloat()/span
    Column(card,verticalArrangement=Arrangement.spacedBy(5.dp)) {
        val useLocal = history.source==null || (history.fill && local.any { it.day==focus.day })
        Text(metric.label + (if(metric.needsProfile && useLocal) " estimate" else "") + "  ·  daily mean",color=dim)
        Text(metric.format(focus.value),fontSize=31.sp,fontWeight=FontWeight.Bold)
        Text(focus.day.format(longLabel),fontSize=14.sp,color=accent)
        if (metric==Measure.HEART || metric==Measure.FAT) {
            val count = history.source?.days?.get(focus.day)?.count
            Text(if (useLocal) "Weigh In" else history.label + " · $count " + if (count==1L) "sample" else "samples",
                fontSize=13.sp,color=dim)
        }
        if(span==0L) {
            Text("One day recorded. A line will appear after another day.",color=dim)
        } else {
            Text(metric.format(max+pad),fontSize=12.sp,color=dim)
            Canvas(Modifier.fillMaxWidth().height(134.dp).semantics {
                contentDescription="${points.size} daily averages, from ${metric.format(points.first().value)} to ${metric.format(points.last().value)}"
            }.pointerInput(points) {
                detectTapGestures { tap ->
                    index=points.indices.minBy { abs(points[it].fraction()*(size.width-16.dp.toPx())+8.dp.toPx()-tap.x) }
                }
            }) {
                val inset=8.dp.toPx()
                fun pos(p:Point)=Offset(inset+p.fraction()*(size.width-2*inset),
                    ((max+pad-p.value)/(max-min+2*pad)*size.height).toFloat())
                for(i in 0..2) {
                    val y=size.height*i/2
                    drawLine(Color(0xffdae8e3),Offset(0f,y),Offset(size.width,y),1.dp.toPx())
                }
                val shade=Path().apply {
                    moveTo(inset,size.height)
                    points.forEach { p -> val xy=pos(p); lineTo(xy.x,xy.y) }
                    lineTo(size.width-inset,size.height)
                    close()
                }
                drawPath(shade,Brush.verticalGradient(listOf(Color(0x4424b589),Color.Transparent)))
                points.zipWithNext().forEach { (a,b) ->
                    val missed=b.day.toEpochDay()-a.day.toEpochDay()>1
                    drawLine(accent,pos(a),pos(b),2.dp.toPx(),StrokeCap.Round,
                        pathEffect=if(missed) PathEffect.dashPathEffect(floatArrayOf(9f,9f)) else null)
                }
                if(points.size<=60) points.forEach { drawCircle(accent,3.dp.toPx(),pos(it)) }
                drawCircle(Color.White,7.dp.toPx(),pos(focus))
                drawCircle(ink,5.dp.toPx(),pos(focus))
            }
            Text(metric.format(min-pad),fontSize=12.sp,color=dim)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Text(points.first().day.format(longLabel),fontSize=13.sp)
                Text(points.last().day.format(longLabel),fontSize=13.sp)
            }
            val unit=if(metric.unit=="%") "pp" else metric.unit
            val duration=if (span==1L) "1 day" else "$span days"
            Text("First to last   " + ("%+.${metric.digits}f".format(dx))+" $unit",fontWeight=FontWeight.Medium)
            Text("$duration elapsed · ${points.size} days measured",color=dim,fontSize=13.sp)
            Text("Tap a date on the line. Dashes mark gaps.",color=dim,fontSize=13.sp)
        }
        if (review!=null) TextButton({review(focus.day)}) { Text("Review this day") }
    }
}
