package uz.astrafolio.adshield

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class ShieldVpnService: VpnService() {
 companion object {
  const val START="astra.start"; const val CH="astra_vpn"
  @Volatile var active=false
  @Volatile var blocked=0
  fun updateHosts(context:Context){ thread {
   try {
    val conn=java.net.URL("https://raw.githubusercontent.com/StevenBlack/hosts/master/hosts").openConnection()
    conn.connectTimeout=10000;conn.readTimeout=15000
    val entries=conn.getInputStream().bufferedReader().useLines{ lines->lines.mapNotNull{line->val clean=line.substringBefore("#").trim(); if(clean.isBlank())null else clean.split(Regex("\\s+")).lastOrNull()?.takeIf{it.contains(".")&&it!="localhost"} }.distinct().take(180000).toList() }
    context.getSharedPreferences("astra",0).edit().putString("hosts",entries.joinToString("\n")).putLong("updated",System.currentTimeMillis()).apply()
   }catch(_:Exception){}
  } }
 }
 private val running=AtomicBoolean(false)
 private var tun:ParcelFileDescriptor?=null
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int { if(intent?.action==START) begin();return START_STICKY }
 private fun begin(){
  if(running.get())return
  createChannel();startForeground(41,notification())
  tun=Builder().setSession("ASTRA AD SHIELD").setMtu(1500).addAddress("10.0.0.1",32).addDnsServer("10.0.0.2").addRoute("10.0.0.2",32).establish()
  val pfd=tun?:run{stopSelf();return}
  running.set(true);active=true
  thread(name="AstraDNS"){ tunnelLoop(pfd) }
 }
 private fun tunnelLoop(pfd:ParcelFileDescriptor){
  val input=FileInputStream(pfd.fileDescriptor);val output=FileOutputStream(pfd.fileDescriptor);val buf=ByteArray(32767)
  while(running.get()){
   try {
    val n=input.read(buf);if(n&lt;=0)continue
    val pkt=buf.copyOf(n);val parsed=Packet.parse(pkt)?:continue
    if(parsed.dst=="10.0.0.2"&amp;&amp;parsed.port==53){
     val query=pkt.copyOfRange(parsed.payloadOffset,parsed.payloadOffset+parsed.payloadLength)
     val domain=DnsName.parse(query);val deny=domain.isNotBlank()&amp;&amp;Filter.blocked(this,domain)
     val dns=if(deny)DnsResponse.nx(query)else upstream(query)
     if(deny){blocked++;getSharedPreferences("astra",0).edit().putInt("blocked",blocked).apply()}
     output.write(Packet.response(pkt,parsed,dns));output.flush()
    }
   }catch(_:Exception){if(!running.get())break}
  }
 }
 private fun upstream(query:ByteArray):ByteArray{
  var socket:DatagramSocket?=null
  return try{socket=DatagramSocket();protect(socket);socket.soTimeout=5000;val ip=InetAddress.getByName("1.1.1.1");socket.send(DatagramPacket(query,query.size,ip,53));val bytes=ByteArray(4096);val response=DatagramPacket(bytes,bytes.size);socket.receive(response);bytes.copyOf(response.length)}catch(_:Exception){DnsResponse.fail(query)}finally{socket?.close()}
 }
 private fun createChannel(){if(Build.VERSION.SDK_INT&gt;=26)getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CH,"ASTRA Protection",NotificationManager.IMPORTANCE_LOW))}
 private fun notification():Notification{val b=if(Build.VERSION.SDK_INT&gt;=26)Notification.Builder(this,CH)else Notification.Builder(this);return b.setContentTitle("ASTRA AD SHIELD").setContentText("Local DNS protection active").setSmallIcon(android.R.drawable.ic_lock_lock).setOngoing(true).build()}
 override fun onDestroy(){running.set(false);active=false;try{tun?.close()}catch(_:Exception){};tun=null;super.onDestroy()}
}

object Filter {
 private val rules=setOf("doubleclick.net","googlesyndication.com","googleadservices.com","adservice.google.com","adnxs.com","adsrvr.org","appsflyer.com","adjust.com","branch.io","criteo.com","taboola.com","outbrain.com","unityads.unity3d.com","applovin.com","vungle.com","ironsource.com","chartboost.com","inmobi.com","pubmatic.com","openx.net","rubiconproject.com","smartadserver.com","analytics.google.com","firebase-analytics.com")
 fun blocked(ctx:Context,domain:String):Boolean{
  val hosts=ctx.getSharedPreferences("astra",0).getString("hosts","")?.lineSequence()?.toSet()?:emptySet()
  return (rules+hosts).any{domain==it||domain.endsWith("."+it)}
 }
}
data class PacketInfo(val dst:String,val port:Int,val payloadOffset:Int,val payloadLength:Int,val ipLen:Int)
object Packet {
 private fun u16(a:ByteArray,i:Int)=((a[i].toInt()and 255)shl 8)or(a[i+1].toInt()and 255)
 fun parse(a:ByteArray):PacketInfo?{if(a.size&lt;28||(a[0].toInt()and 0xF0)!=0x40)return null;val ihl=(a[0].toInt()and 15)*4;if(a.size&lt;ihl+8||(a[9].toInt()and 255)!=17)return null;val len=u16(a,ihl+4);if(len&lt;8||ihl+len&gt;a.size)return null;val dst=InetAddress.getByAddress(a.copyOfRange(16,20)).hostAddress?:return null;return PacketInfo(dst,u16(a,ihl+2),ihl+8,len-8,ihl)}
 fun response(orig:ByteArray,p:PacketInfo,dns:ByteArray):ByteArray{val total=p.ipLen+8+dns.size;val o=ByteArray(total);o[0]=orig[0];o[2]=(total shr 8).toByte();o[3]=total.toByte();o[4]=orig[4];o[5]=orig[5];o[8]=64;o[9]=17;orig.copyInto(o,12,16,20);orig.copyInto(o,16,12,16);o[20]=orig[p.ipLen+2];o[21]=orig[p.ipLen+3];o[22]=orig[p.ipLen];o[23]=orig[p.ipLen+1];val udp=8+dns.size;o[24]=(udp shr 8).toByte();o[25]=udp.toByte();dns.copyInto(o,28);val c=checksum(o,p.ipLen);o[10]=(c shr 8).toByte();o[11]=c.toByte();return o}
 private fun checksum(b:ByteArray,len:Int):Int{var sum=0L;var i=0;while(i&lt;len){sum+=((b[i].toInt()and 255)shl 8);if(i+1&lt;len)sum+=(b[i+1].toInt()and 255);i+=2};while(sum shr 16!=0L)sum=(sum and 65535)+(sum shr 16);return sum.inv().toInt()and 65535}
}
object DnsName { fun parse(b:ByteArray):String{if(b.size&lt;17)return "";var i=12;val parts=mutableListOf&lt;String&gt;();var count=0;while(i&lt;b.size&amp;&amp;count++&lt;48){val n=b[i].toInt()and 255;if(n==0)break;if((n and 192)==192)break;i++;if(i+n&gt;b.size)return "";parts.add(String(b,i,n,Charsets.US_ASCII));i+=n};return parts.joinToString(".").lowercase()} }
object DnsResponse {
 fun nx(q:ByteArray):ByteArray{if(q.size&lt;12)return fail(q);val o=q.copyOf();o[2]=0x81.toByte();o[3]=0x83.toByte();for(i in 6..11)o[i]=0;return o}
 fun fail(q:ByteArray):ByteArray{if(q.size&lt;12)return q;val o=q.copyOf();o[2]=0x81.toByte();o[3]=0x82.toByte();for(i in 6..11)o[i]=0;return o}
}
