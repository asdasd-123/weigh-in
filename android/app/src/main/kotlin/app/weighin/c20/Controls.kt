package app.weighin.c20

import android.app.TimePickerDialog
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import java.time.LocalTime

@Composable fun ListeningCard() {
    val c=LocalContext.current
    val plan=Listening.plan
    var warning by remember(plan) { mutableStateOf(false) }
    val accent=Color(0xff123d40)
    val dark=Color(0xff456361)
    fun edit(start:Boolean) {
        val initial=if(start) plan.start else plan.end
        TimePickerDialog(c,{ _,h,m ->
            val value=LocalTime.of(h,m)
            warning=value==if(start) plan.end else plan.start
            if(!warning) Listening.save(c,if(start) plan.copy(start=value) else plan.copy(end=value))
        },initial.hour,initial.minute,true).show()
    }
    Column(Modifier.fillMaxWidth().background(Color.White,RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(9.dp)) {
        Text("Listening",fontWeight=FontWeight.SemiBold,fontSize=16.sp)
        Row(Modifier.fillMaxWidth().selectableGroup().background(Color(0xffeff4f2),RoundedCornerShape(14.dp)).padding(3.dp)) {
            Mode.entries.forEach { mode ->
                val chosen=plan.mode==mode
                Box(Modifier.weight(if(mode==Mode.SCHEDULED) 1.32f else 1f)
                    .background(if(chosen) accent else Color.Transparent,RoundedCornerShape(12.dp))
                    .selectable(chosen,role=Role.RadioButton) { if(!chosen) Listening.save(c,plan.copy(mode=mode)) }
                    .heightIn(min=44.dp),contentAlignment=Alignment.Center) {
                    Text(mode.title,fontSize=14.sp,color=if(chosen) Color.White else accent,fontWeight=FontWeight.Medium)
                }
            }
        }
        when(plan.mode) {
            Mode.MANUAL -> Text("Only while Weigh In is open. Leaving the app stops the scan.",color=dark,fontSize=14.sp)
            Mode.ALWAYS -> Text("Listening day and night, including when locked.",color=dark,fontSize=14.sp)
            Mode.SCHEDULED -> {
                Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    for(start in listOf(true,false)) {
                        OutlinedButton(modifier=Modifier.weight(1f),onClick={ edit(start) },contentPadding=PaddingValues(6.dp)) {
                            Text(if(start) "From  ${plan.start}" else "Until  ${plan.end}",fontSize=15.sp)
                        }
                    }
                }
                if(warning) Text("Choose different start and end times.",color=Color(0xff98391a))
                val hours = if (plan.start<plan.end) "these hours" else "this overnight window"
                Text("Listens whenever Weigh In is open. Background listening runs during $hours.",
                    color=dark,fontSize=13.sp,lineHeight=18.sp)
                if(!Listening.precise) {
                    Text("Android may delay the schedule or mute background pings. Allow Alarms & reminders for precise timing.",
                        fontSize=13.sp,lineHeight=18.sp,color=Color(0xff8b4a15))
                    TextButton(onClick={
                        val target=Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,Uri.parse("package:"+c.packageName))
                        runCatching { c.startActivity(target) }.onFailure {
                            c.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,target.data))
                        }
                    },contentPadding=PaddingValues(0.dp)) { Text("Allow precise timing") }
                }
            }
        }
        if(Listening.soundLimited) Text("Open Weigh In to restore background pings.",color=dark,fontSize=13.sp)
    }
}
