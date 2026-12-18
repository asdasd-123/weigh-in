package app.weighin.c20

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.text.SimpleDateFormat
import java.util.*

internal val ink=Color(0xff123d40)
private val green=Color(0xffa3f3cc)
internal val fog=Color(0xfff3f6f4)
private val tint=Color(0xffc1ded9)
internal val dim=Color(0xff456361)
internal fun Reading.kg() = "%.2f".format(rawKg/100.0)
internal fun Reading.ohms() = ohm10?.let { "%.1f Ω".format(it/10.0) }
internal fun Reading.pulse() = bpm?.let { "$it bpm" }
internal fun Reading.date() = SimpleDateFormat("d MMM yyyy  ·  HH:mm:ss",Locale.getDefault()).format(Date(time))

class MainActivity : ComponentActivity() {
    private val permissions = arrayOf(Manifest.permission.BLUETOOTH_SCAN,Manifest.permission.BLUETOOTH_CONNECT)
    private var allowed by mutableStateOf(false)
    private var denied by mutableStateOf(false)
    private val notificationRequest = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }
    private val request=registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refresh()
        denied=!allowed
    }
    private fun refresh(retry:Boolean=false) {
        allowed=Listening.permission(this)
        Listening.sync(this,retry)
        val prompts=getSharedPreferences("prompts",MODE_PRIVATE)
        if(allowed && android.os.Build.VERSION.SDK_INT>=33 && !prompts.getBoolean("listener",false) &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED) {
            prompts.edit().putBoolean("listener",true).apply()
            notificationRequest.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    override fun onStart() {
        super.onStart()
        Listening.visible=true
        Scale.load(this)
    }
    override fun onPostResume() { super.onPostResume(); refresh() }
    override fun onStop() { Listening.hide(this); super.onStop() }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(colorScheme=lightColorScheme(primary=ink,background=fog,onBackground=ink)) {
                Surface(Modifier.fillMaxSize(),color=fog,contentColor=ink) {
                    Dashboard(allowed,denied,
                        { if(denied) startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:$packageName")))
                          else if(!allowed) request.launch(permissions)
                          else refresh(true) })
                }
            }
        }
    }
}

@Composable private fun Metric(label:String,value:String,modifier:Modifier) {
    Column(modifier.background(Color(0xff215256),RoundedCornerShape(16.dp)).padding(14.dp)) {
        Text(label,color=tint,fontSize=13.sp)
        Text(value,color=Color.White,fontSize=21.sp,fontWeight=FontWeight.SemiBold)
    }
}

@Composable private fun SoundCard() {
    val context=androidx.compose.ui.platform.LocalContext.current
    var enabled by remember { mutableStateOf(Sounds.enabled(context)) }
    var alarms by remember { mutableStateOf(Sounds.alarms(context)) }
    var loud by remember { mutableStateOf(Sounds.loud(context)) }
    var playing by remember { mutableStateOf(false) }
    LaunchedEffect(playing) {
        if(playing) {
            kotlinx.coroutines.delay(1550)
            playing=false
        }
    }
    Column(Modifier.fillMaxWidth().background(Color.White,RoundedCornerShape(20.dp)).padding(horizontal=16.dp,vertical=8.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Text("Confirmation pings",fontSize=16.sp,fontWeight=FontWeight.SemiBold,modifier=Modifier.weight(1f))
            Switch(checked=enabled,onCheckedChange={ enabled=it; Sounds.setEnabled(context,it); Listening.sync(context) })
        }
        if(enabled) {
            Text("Low · weight saved   /   Mid · impedance   /   High · heart rate",color=dim,fontSize=13.sp,lineHeight=18.sp)
            HorizontalDivider(Modifier.padding(top=12.dp,bottom=4.dp),color=fog)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Use alarm volume",modifier=Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.Medium)
                Switch(checked=alarms,onCheckedChange={ alarms=it; Sounds.setAlarms(context,it) })
            }
            Text(if(alarms) "Sounds on silent or vibrate. Do Not Disturb must allow alarms."
                else "Uses notification volume. Silent and vibrate mute the pings.",
                color=dim,fontSize=13.sp,lineHeight=18.sp)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("Louder pings",modifier=Modifier.weight(1f),fontSize=15.sp,fontWeight=FontWeight.Medium)
                Switch(checked=loud,onCheckedChange={ loud=it; Sounds.setLoud(context,it) })
            }
            TextButton(onClick={ playing=true; Sounds.play(context,Ping.entries.toList()) }, enabled=!playing,
                contentPadding=PaddingValues(horizontal=0.dp)) {
                Text(if(playing) "Playing preview…" else "Preview all three pings",color=Color(0xff126654))
            }
        }
    }
}
@Composable private fun Dashboard(allowed:Boolean,denied:Boolean,connect:()->Unit) {
    val starting=allowed && Listening.scan==ScanMode.OFF && Scale.problem==null
    val status=if(starting) "Starting listener…" else Scale.status
    val adHoc=Listening.plan.mode==Mode.SCHEDULED && Listening.scan==ScanMode.VISIBLE_ONLY
    val previous=if(adHoc && Scale.latest==null && status=="Listening for C20") Scale.rows.firstOrNull() else null
    val current=Scale.latest ?: previous
    val error=Scale.problem
    val c = androidx.compose.ui.platform.LocalContext.current
    var tab by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("Scale") }
    var profile by remember { mutableStateOf(readProfile(c)) }
    var editing by remember { mutableStateOf(false) }
    if (editing) ProfileDialog(profile, { editing = false }) {
        saveProfile(c,it)
        profile = it
        editing = false
    }
    Column(Modifier.safeDrawingPadding().fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
            Text("Weigh In",fontSize=29.sp,fontWeight=FontWeight.Bold,modifier=Modifier.weight(1f))
            TextButton(onClick={ editing=true }) { Text(if(profile==null) "Set profile" else "Edit profile") }
        }
        ChoiceRow(listOf("Scale","History","Trends","Sync"),tab,Modifier.padding(horizontal=16.dp)) { tab=it }
        val pages = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
        pages.SaveableStateProvider(tab) {
            when(tab) {
                "History" -> HistoryPage(profile)
                "Sync" -> SyncPage(profile) { editing = true }
                "Trends" -> TrendsPage(profile) { editing = true }
                else -> LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(20.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    item {
                        Column(Modifier.fillMaxWidth().background(ink,RoundedCornerShape(28.dp)).padding(21.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Box(Modifier.size(9.dp).background(if(starting) tint else if(!allowed || error!=null || status=="Settling") Color(0xffffd38a) else green,CircleShape))
                                Spacer(Modifier.width(9.dp))
                                Text(if(!allowed) "Set up Bluetooth" else if(error!=null) "Check Bluetooth" else status,color=green,fontWeight=FontWeight.SemiBold)
                            }
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Text(current?.kg() ?: if(status=="Settling") "···" else "—",color=Color.White,fontSize=58.sp,fontWeight=FontWeight.SemiBold)
                                Text("  kg",color=tint,fontSize=22.sp)
                            }
                            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                                Metric("Impedance",current?.ohms()?:"—",Modifier.weight(1f))
                                Metric("Heart rate",current?.pulse()?:"—",Modifier.weight(1f))
                            }
                            current?.let { row ->
                                profile?.estimate(row,row.at().toLocalDate())?.let { e ->
                                    Text(e.summary(),color=green,fontSize=14.sp)
                                }
                            }
                            Text(when {
                                !allowed -> "Allow Nearby devices to read your scale. Readings stay on this phone."
                                error!=null -> error
                                starting -> "Getting ready to weigh…"
                                previous!=null -> "Last saved · "+previous.date()+". Step on for a new reading."
                                status=="Settling" -> "Stand still until your weight locks."
                                status=="Saved" -> "Saved on this phone. Ready for the next weigh-in."
                                current!=null -> "Step off now or stay on barefoot for more readings."
                                else -> "Step on and stand still. Your weight saves as soon as it settles."
                            },color=Color.White,fontSize=15.sp,lineHeight=21.sp)
                            if(!allowed || error!=null) Button(onClick=connect,colors=ButtonDefaults.buttonColors(containerColor=green,contentColor=ink)) {
                                Text(if(allowed) "Retry" else if(denied) "Open permissions" else "Allow nearby devices")
                            }
                        }
                    }
                    if(allowed) item { ListeningCard() }
                    item { SoundCard() }
                }
            }
        }
    }
}
