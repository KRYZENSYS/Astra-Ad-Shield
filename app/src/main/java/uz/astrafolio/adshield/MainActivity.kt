package uz.astrafolio.adshield

import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

private val Back = Color(0xFF08070E)
private val CardBg = Color(0xFF15121F)
private val Purple = Color(0xFF9B5CFF)
private val Mint = Color(0xFF35D07F)

class MainActivity : ComponentActivity() {
 private val permission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result -> if(result.resultCode==Activity.RESULT_OK) startShield() }
 override fun onCreate(savedInstanceState: Bundle?) {
  super.onCreate(savedInstanceState)
  setContent { ShieldScreen(
   enable={ val ask=VpnService.prepare(this); if(ask!=null) permission.launch(ask) else startShield() },
   disable={ stopService(Intent(this,ShieldVpnService::class.java)) },
   update={ ShieldVpnService.updateHosts(this) }
  ) }
 }
 private fun startShield() { startForegroundService(Intent(this,ShieldVpnService::class.java).setAction(ShieldVpnService.START)) }
}

@Composable private fun ShieldScreen(enable:()->Unit, disable:()->Unit, update:()->Unit) {
 val context=androidx.compose.ui.platform.LocalContext.current
 var active by remember { mutableStateOf(ShieldVpnService.active) }
 var blocked by remember { mutableStateOf(ShieldVpnService.blocked) }
 var mode by remember { mutableStateOf(context.getSharedPreferences("astra",0).getString("mode","BALANCED") ?: "BALANCED") }
 LaunchedEffect(Unit) { while(true){ active=ShieldVpnService.active; blocked=context.getSharedPreferences("astra",0).getInt("blocked",0); delay(900) } }
 MaterialTheme(colorScheme=darkColorScheme(primary=Purple,background=Back,surface=CardBg)) {
  Surface(Modifier.fillMaxSize(),color=Back) {
   LazyColumn(contentPadding=PaddingValues(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
    item { Row(verticalAlignment=Alignment.CenterVertically) { Icon(Icons.Default.Shield,null,tint=Purple,modifier=Modifier.size(36.dp)); Spacer(Modifier.width(10.dp)); Column { Text("ASTRA",fontSize=25.sp,fontWeight=FontWeight.Black,color=Color.White); Text("AD SHIELD · DNS FIREWALL",fontSize=10.sp,color=Purple,letterSpacing=2.sp) } } }
    item { Card(colors=CardDefaults.cardColors(containerColor=CardBg),shape=RoundedCornerShape(24.dp)) { Column(Modifier.fillMaxWidth().padding(22.dp),horizontalAlignment=Alignment.Center) {
     Box(Modifier.size(128.dp).background(if(active) Color(0x2235D07F) else Color(0x229B5CFF),CircleShape),contentAlignment=Alignment.Center){ Icon(Icons.Default.Shield,null,tint=if(active) Mint else Purple,modifier=Modifier.size(82.dp)) }
     Spacer(Modifier.height(12.dp)); Text(if(active)"PROTECTION ACTIVE" else "PROTECTION OFF",color=if(active)Mint else Color.White,fontSize=18.sp,fontWeight=FontWeight.Bold)
     Text(if(active)"Local DNS filtering enabled" else "Device-wide DNS filtering",color=Color.LightGray,fontSize=12.sp)
     Spacer(Modifier.height(16.dp)); Button(onClick={if(active)disable() else enable()},modifier=Modifier.fillMaxWidth().height(52.dp),colors=ButtonDefaults.buttonColors(containerColor=if(active)Color(0xFF45244F) else Purple)){Text(if(active)"STOP PROTECTION" else "BLOCK ADS EVERYWHERE",fontWeight=FontWeight.Bold)}
    } } }
    item { Row(horizontalArrangement=Arrangement.spacedBy(10.dp)) { Stat("BLOCKED DNS",blocked.toString(),Modifier.weight(1f)); Stat("FILTER MODE",mode,Modifier.weight(1f)) } }
    item { Card(colors=CardDefaults.cardColors(containerColor=CardBg),shape=RoundedCornerShape(18.dp)){Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
     Text("FILTER PROFILE",color=Purple,fontWeight=FontWeight.Bold)
     Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){ listOf("BALANCED","MAXIMUM").forEach { value-> FilterChip(selected=mode==value,onClick={mode=value;context.getSharedPreferences("astra",0).edit().putString("mode",value).apply()},label={Text(value)}) } }
     Feature("Known advertising domains",active); Feature("Trackers and analytics domains",active); Feature("Local VPN, no remote server",active); Feature("Embedded/same-domain ads",false)
     OutlinedButton(onClick=update,modifier=Modifier.fillMaxWidth()){Icon(Icons.Default.Refresh,null);Spacer(Modifier.width(6.dp));Text("UPDATE FILTER LIST")}
    }}}
    item { Card(colors=CardDefaults.cardColors(containerColor=CardBg),shape=RoundedCornerShape(18.dp)){Column(Modifier.padding(16.dp)){Text("PROTECTION COVERAGE",color=Purple,fontWeight=FontWeight.Bold);Spacer(Modifier.height(8.dp)); listOf("Web browsers","Many apps and games","Ad network DNS requests","Known tracker hostnames").forEach{Feature(it,true)};Spacer(Modifier.height(8.dp));Text("DNS blocking cannot remove ads embedded in content, served from the same domain, cached, or delivered through encrypted DNS used directly by an app. This prototype currently filters IPv4 DNS only.",fontSize=11.sp,color=Color.LightGray)} } }
    item { Text("ASTRA AD SHIELD · Privacy-first local DNS filter",fontSize=11.sp,color=Color.Gray) }
   }
  }
 }
}
@Composable private fun Stat(title:String,value:String,modifier:Modifier=Modifier){Card(modifier,colors=CardDefaults.cardColors(containerColor=CardBg),shape=RoundedCornerShape(16.dp)){Column(Modifier.padding(15.dp)){Text(title,fontSize=10.sp,color=Color.Gray);Text(value,fontSize=21.sp,fontWeight=FontWeight.Bold,color=Color.White)}}}
@Composable private fun Feature(label:String,enabled:Boolean){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Icon(if(enabled)Icons.Default.CheckCircle else Icons.Default.Info,null,tint=if(enabled)Mint else Color(0xFFFFB74D),modifier=Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text(label,color=Color.White,fontSize=13.sp)}}
