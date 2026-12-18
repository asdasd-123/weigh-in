package app.weighin.c20

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.health.connect.client.HealthConnectClient
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun ReviewWeights(entries: List<ChartWeight>, hidden: Set<String>, day: LocalDate?,
                  close: () -> Unit, toggle: (String) -> Unit) {
    val c = LocalContext.current
    var order by remember { mutableStateOf("Recent") }
    var target by remember { mutableStateOf<ChartWeight?>(null) }
    var failed by remember { mutableStateOf(false) }
    val rows = remember(order,entries,hidden,day) {
        val source = if (day==null) entries else entries.filter { it.reading.at().toLocalDate()==day }
        when (order) {
            "Highest" -> source.sortedByDescending { it.reading.rawKg }
            "Lowest" -> source.sortedBy { it.reading.rawKg }
            "Hidden" -> source.filter { it.id in hidden }.asReversed()
            else -> source.asReversed()
        }
    }
    val date = day?.format(DateTimeFormatter.ofPattern("d MMM yyyy"))
    Dialog(onDismissRequest=close,properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Surface(Modifier.fillMaxSize(),color=fog,contentColor=ink) {
            Column(Modifier.safeDrawingPadding().padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text(date ?: "Review weights",Modifier.weight(1f),fontSize=23.sp,fontWeight=FontWeight.Bold)
                    TextButton(close) { Text("Done") }
                }
                Text("Other apps’ weights · all hours. Hide skips a reading in Weigh In only. Tap Show to undo.",color=dim,fontSize=14.sp)
                ChoiceRow(listOf("Recent","Highest","Lowest","Hidden"),order) { order=it }
                if (rows.isEmpty()) Text(when {
                    order=="Hidden" -> "No hidden weights here."
                    else -> "No external weights here. Manage Weigh In’s own entries in History."
                },color=dim)
                key(order) {
                    LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                        items(rows,key={ it.id }) { entry ->
                            val r = entry.reading
                            val excluded = entry.id in hidden
                            val name = remember(entry.source) {
                                runCatching { c.packageManager.getApplicationLabel(
                                    c.packageManager.getApplicationInfo(entry.source,0)).toString() }
                                    .getOrDefault(entry.source)
                            }
                            Column(card) {
                                Text(r.date(),fontSize=13.sp,color=dim)
                                Row(verticalAlignment=Alignment.CenterVertically) {
                                    Text(r.kg()+" kg",Modifier.weight(1f),fontWeight=FontWeight.Bold,fontSize=22.sp)
                                    OutlinedButton({toggle(entry.id)}) { Text(if (excluded) "Show" else "Hide") }
                                }
                                Text(name + if (excluded) " · Hidden" else "",color=dim,fontSize=13.sp)
                                TextButton({target=entry},contentPadding=PaddingValues(0.dp)) {
                                    Text("Delete in Health Connect…")
                                }
                            }
                        }
                    }
                }
            }
        }
        target?.let { selected ->
            AlertDialog(onDismissRequest={target=null},title={Text("Find this entry in Health Connect")},
                text={Text(selected.reading.kg()+" kg  ·  "+selected.reading.date()+
                    "\n\nOpen Data and access → Body measurements → Weight. Find this date and weight, tap ⋮ beside the entry and choose Delete entry."+
                    "\n\nThe original app may keep a copy. To remove it only from this chart, use Hide."+
                    if (failed) "\n\nOpen Health Connect from Android Settings." else "")},
                confirmButton={TextButton({
                    runCatching { c.startActivity(Intent(HealthConnectClient.ACTION_HEALTH_CONNECT_SETTINGS)) }
                        .onSuccess { target=null }.onFailure { failed=true }
                }) { Text("Open Health Connect") }},
                dismissButton={TextButton({target=null}) { Text("Cancel") }})
        }
    }
}
