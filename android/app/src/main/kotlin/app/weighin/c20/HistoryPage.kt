package app.weighin.c20

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import java.time.LocalDate
import java.time.format.*

private val red = Color(0xffa52e24)
internal val accent = Color(0xff006c5b)
internal val card = Modifier.fillMaxWidth().background(Color.White,RoundedCornerShape(20.dp)).padding(16.dp)
private val dateFormat = DateTimeFormatter.ofPattern("dd/MM/uuuu").withResolverStyle(ResolverStyle.STRICT)

fun Estimate.summary() = listOfNotNull(
    fat?.let { "Fat " + Measure.FAT.format(it) },
    "P3 fat " + Measure.COMPARISON.format(comparison),
    "P3 muscle " + Measure.MUSCLE.format(muscle)
).joinToString("  ·  ")

fun readProfile(c: Context): Profile? = runCatching {
    val prefs = c.getSharedPreferences("profile",Context.MODE_PRIVATE)
    Profile(prefs.getInt("height",0),LocalDate.parse(prefs.getString("birth",null)),
        prefs.getBoolean("male",false),prefs.getBoolean("athlete",false))
}.getOrNull()

fun saveProfile(c: Context,p: Profile?) {
    val edit = c.getSharedPreferences("profile",Context.MODE_PRIVATE).edit().clear()
    if (p != null) edit.putInt("height",p.height).putString("birth",p.birth.toString())
        .putBoolean("male",p.male).putBoolean("athlete",p.athlete)
    edit.apply()
    if (p != null && Export.FAT in c.enabledTypes()) c.requestSync(Destination.HEALTH)
}

@Composable
fun ChoiceRow(options: List<String>, selected: String, modifier: Modifier=Modifier, onPick:(String)->Unit) {
    Row(modifier.fillMaxWidth().selectableGroup()
        .background(Color(0xffe2ece8),RoundedCornerShape(14.dp)).padding(3.dp)) {
        options.forEach { label ->
            val active = label == selected
            Box(Modifier.weight(1f).background(if(active) ink else Color.Transparent,RoundedCornerShape(12.dp))
                .selectable(active,role=Role.RadioButton) { onPick(label) }.heightIn(min=44.dp),
                contentAlignment=Alignment.Center) {
                Text(label,fontWeight=FontWeight.SemiBold,color=if(active) Color.White else ink,fontSize=14.sp)
            }
        }
    }
}

@Composable
fun ProfileDialog(profile: Profile?, close:()->Unit, save:(Profile?)->Unit) {
    var height by remember { mutableStateOf(profile?.height?.toString().orEmpty()) }
    var birth by remember { mutableStateOf(profile?.birth?.format(dateFormat).orEmpty()) }
    var sex by remember { mutableStateOf(when(profile?.male) { true -> "Male"; false -> "Female"; null -> "" }) }
    var athlete by remember { mutableStateOf(profile?.athlete ?: false) }
    var error by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=close,containerColor=Color.White,
        title={ Text("Body estimates") },
        text={
            Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                Text("Optional and stored on this phone. Changes recalculate past estimates from your saved readings.")
                OutlinedTextField(height,{height=it.filter(Char::isDigit).take(3)},singleLine=true,
                    label={ Text("Height (cm)") },keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number))
                OutlinedTextField(birth,{birth=it.take(10)},singleLine=true,label={Text("Birth date · DD/MM/YYYY")})
                Text("Sex used by the equations",fontWeight=FontWeight.Medium)
                ChoiceRow(listOf("Female","Male"),sex) { sex=it }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Text("Athlete mode for P3",Modifier.weight(1f))
                    Switch(athlete,{athlete=it})
                }
                Text("Fat uses the Wu equation up to age 75. P3 values use a separate experimental model. Neither is validated on the C20.",fontSize=13.sp,color=dim)
                if(profile!=null) TextButton(onClick={save(null)}) { Text("Clear profile only",color=red) }
                if(error.isNotEmpty()) Text(error,color=red)
            }
        },confirmButton={
            Button(onClick={
                val dob=runCatching { LocalDate.parse(birth,dateFormat) }.getOrNull()
                val p=dob?.let { Profile(height.toIntOrNull() ?: 0,it,sex=="Male",athlete) }
                when {
                    p==null -> error="Use a valid date such as 24/09/1990."
                    p.height !in 90..220 -> error="Enter a height from 90 to 220 cm."
                    p.ageAt(LocalDate.now()) !in 18..99 -> error="Estimates are available for ages 18–99."
                    sex.isEmpty() -> error="Choose the sex used by the equations."
                    else -> save(p)
                }
            }) { Text("Save profile") }
        },dismissButton={TextButton(onClick=close) { Text("Cancel") }})
}

@Composable
fun HistoryPage(profile:Profile?) {
    val c=LocalContext.current
    var pending by remember { mutableStateOf<Reading?>(null) }
    pending?.let { target ->
        AlertDialog(onDismissRequest={pending=null},containerColor=Color.White,
            title={Text("Delete this weigh-in?")},
            text={Text("${target.kg()} kg  ·  ${target.date()}\n\nThis permanently removes the weigh-in from history and trends." +
                (if (c.enabledTypes().isNotEmpty()) " We’ll also remove our synced entries for enabled types from Health Connect. Other apps may keep copies." else "") +
                (if (c.sharing().contains("uri")) " The linked backup will update." else ""))},
            dismissButton={TextButton(onClick={pending=null}){ Text("Cancel") }},
            confirmButton={ Button(onClick={
                val deleted=Scale.remove(c,target.time)
                pending=null
                Toast.makeText(c,if(deleted) "Weigh-in deleted" else "Could not delete reading",Toast.LENGTH_SHORT).show()
            },colors=ButtonDefaults.buttonColors(containerColor=red)) { Text("Delete") } })
    }
    LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        item { Text(if(Scale.rows.isEmpty()) "Your first settled weight will appear here." else "All weigh-ins · ${Scale.rows.size}   ·   Swipe left to delete",color=dim) }
        items(Scale.rows,key={ it.time }) { row ->
            val swipe = rememberSwipeToDismissBoxState()
            LaunchedEffect(swipe.currentValue) {
                if (swipe.currentValue == SwipeToDismissBoxValue.EndToStart) {
                    pending = row
                    swipe.reset()
                }
            }
            SwipeToDismissBox(state=swipe, enableDismissFromStartToEnd=false,
                modifier=Modifier.clip(RoundedCornerShape(20.dp)),
                backgroundContent={
                    Box(Modifier.fillMaxSize().background(red).padding(end=26.dp),
                        contentAlignment=Alignment.CenterEnd) {
                        Text("Delete",color=Color.White,fontWeight=FontWeight.Bold)
                    }
                }) {
                HistoryRow(row,profile) { pending=row }
            }
        }
    }
}

@Composable
private fun HistoryRow(row: Reading, profile: Profile?, askToDelete: () -> Unit) {
    Column(card,verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(row.date(),fontSize=13.sp,color=dim)
                Text(row.kg()+" kg",fontWeight=FontWeight.Bold,fontSize=24.sp)
            }
            TextButton(onClick=askToDelete) { Text("Delete",color=red) }
        }
        val extras=listOfNotNull(row.ohms(),row.pulse())
        if(extras.isNotEmpty()) Text(extras.joinToString("   ·   "),color=dim)
        profile?.estimate(row,row.at().toLocalDate())?.let {
            Text("Est. "+it.summary(),fontSize=13.sp,color=accent)
        }
    }
}
