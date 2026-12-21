package moe.susil.sonora

import androidx.compose.animation.animateContentSize
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import java.io.File
import kotlinx.coroutines.delay
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.playback.*
import org.json.JSONObject

internal fun android.content.Context.smallAvatar(uri:Uri):String {
    val opts=BitmapFactory.Options().apply {inJustDecodeBounds=true}
    contentResolver.openInputStream(uri)!!.use {BitmapFactory.decodeStream(it,null,opts)}
    require(opts.outWidth>0 && opts.outHeight>0)
    opts.inSampleSize=(maxOf(opts.outWidth,opts.outHeight)/180).coerceAtLeast(1)
    opts.inJustDecodeBounds=false
    val photo=contentResolver.openInputStream(uri)!!.use {BitmapFactory.decodeStream(it,null,opts)}!!
    return java.io.ByteArrayOutputStream().use {photo.compress(Bitmap.CompressFormat.JPEG,78,it);encode(it.toByteArray())}.also {require(it.length<48000)}
}

@Composable internal fun Portrait(name:String,avatar:String="",diameter:Int=42){
    val bytes=remember(avatar){runCatching {decode(avatar)}.getOrNull()}
    Box(Modifier.size(diameter.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),contentAlignment=Alignment.Center){
        Text(name.take(1).uppercase(),color=MaterialTheme.colorScheme.onSecondaryContainer)
        if(avatar.isNotBlank())AsyncImage(bytes,null,Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
    }
}

@Composable private fun Bars(values:List<Float>,progress:Float){
    val color=MaterialTheme.colorScheme.primary
    Canvas(Modifier.width(126.dp).height(32.dp)){
        val step=size.width/40
        values.takeLast(40).forEachIndexed{i,v->
            val h=size.height*(.06f+.4f*v.coerceIn(0f,1f))
            drawLine(color.copy(alpha=if(i<progress*40)1f else .4f),Offset(step*i,size.height/2-h),Offset(step*i,size.height/2+h),step*.62f)
        }
    }
}

@Composable internal fun VoiceCapture(enabled:Boolean,send:(String)->Unit,fail:(String)->Unit){
    val context=LocalContext.current
    var recorder by remember {mutableStateOf<MediaRecorder?>(null)}
    var file by remember {mutableStateOf<File?>(null)}
    var bars by remember {mutableStateOf(listOf<Float>())}
    var ticks by remember{mutableIntStateOf(0)}
    var recorded by remember{mutableStateOf("")}
    fun stop(keep:Boolean){
        val rec=recorder
        recorder=null
        val f=file
        file=null
        val ok=if(rec!=null)runCatching{rec.stop()}.isSuccess else false
        runCatching{rec?.release()}
        if(keep && ok && f!=null && f.length() in 1L..120000L){
            recorded="voice1|"+bars.takeLast(40).joinToString(","){(it*100).toInt().toString()}+"|"+encode(f.readBytes())
        }else if(keep)fail("Recording too short or too large.")
        f?.delete()
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){granted->
        if(!granted)fail("Microphone access required.")
        else runCatching {
            bars=emptyList();ticks=0;recorded=""
            file=File.createTempFile("note",".m4a",context.cacheDir)
            val rec=MediaRecorder()
            recorder=rec
            rec.setAudioSource(MediaRecorder.AudioSource.MIC)
            rec.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            rec.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            rec.setAudioSamplingRate(22050)
            rec.setAudioEncodingBitRate(32000)
            rec.setOutputFile(file!!.absolutePath)
            rec.prepare();rec.start()
        }.onFailure {stop(false);fail("Recording unavailable.")}
    }
    val owner=context as? LifecycleOwner
    DisposableEffect(owner){
        val obs=LifecycleEventObserver{_,event->if(event==Lifecycle.Event.ON_STOP && recorder!=null)stop(false)}
        owner?.lifecycle?.addObserver(obs)
        onDispose {owner?.lifecycle?.removeObserver(obs);stop(false)}
    }
    LaunchedEffect(recorder){
        val rec=recorder?:return@LaunchedEffect
        repeat(200){delay(100);ticks=it+1;bars=(bars+runCatching {rec.maxAmplitude/32767f}.getOrDefault(0f)).takeLast(40)}
        stop(true)
    }
    when{
        recorder!=null->Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Surface(shape=CircleShape,color=Color(0xffc8203d)){Icon(Icons.Rounded.Mic,null,Modifier.padding(8.dp).size(20.dp),tint=Color.White)}
                Column(Modifier.weight(1f)){
                    Text("Recording · "+(ticks/10)+"s / 20s",style=MaterialTheme.typography.labelMedium)
                    Bars(bars,1f)
                }
                IconButton(onClick={stop(false)}){Icon(Icons.Rounded.Close,"Discard recording")}
                FilledTonalIconButton(onClick={stop(true)}){Icon(Icons.Rounded.Stop,"Finish recording")}
            }
            LinearProgressIndicator(progress={ticks/200f},modifier=Modifier.fillMaxWidth())
        }
        recorded.isNotEmpty()->Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Text("Review voice note",style=MaterialTheme.typography.labelMedium)
            VoiceBubble(recorded)
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                TextButton(onClick={recorded=""}){Text("Discard")}
                Button(enabled=enabled,onClick={send(recorded);recorded=""}){Text("Send voice note")}
            }
        }
        else->OutlinedButton(enabled=enabled,onClick={permission.launch(android.Manifest.permission.RECORD_AUDIO)},modifier=Modifier.fillMaxWidth()){
            Icon(Icons.Rounded.Mic,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text("Record voice note")
        }
    }
}

@Composable private fun VoiceBubble(text:String){
    val context=LocalContext.current
    val fields=remember(text){text.split('|',limit=3)}
    val bars=remember(text){fields.getOrNull(1).orEmpty().take(200).split(',').map{(it.toFloatOrNull()?:0f)/100}}
    var playing by remember(text){mutableStateOf(false)}
    var progress by remember(text){mutableFloatStateOf(0f)}
    var failed by remember(text){mutableStateOf(false)}
    LaunchedEffect(playing,text){
        if(!playing)return@LaunchedEffect
        val f=File.createTempFile("play",".m4a",context.cacheDir)
        val player=MediaPlayer()
        try{
            f.writeBytes(decode(fields[2]))
            player.setDataSource(f.absolutePath)
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO){player.prepare()}
            player.start()
            while(player.isPlaying){progress=player.currentPosition.toFloat()/player.duration.coerceAtLeast(1);delay(70)}
        }catch(e:Exception){if(e !is kotlinx.coroutines.CancellationException)failed=true}
        finally{player.release();f.delete();playing=false;progress=0f}
    }
    Row(verticalAlignment=Alignment.CenterVertically){
        TextButton(onClick={playing=!playing}){Text(if(playing)"Stop" else "Play")}
        Bars(bars,progress)
    }
    if(failed)Text("Audio unavailable")
}

@Composable internal fun LyricCard(body:String,tone:Int){
    val colors=when(tone){
        1->listOf(Color(0xff84402c),Color(0xff361127))
        2->listOf(Color(0xff14655d),Color(0xff0e2634))
        else->listOf(Color(0xff614391),Color(0xff201932))
    }
    Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(Brush.linearGradient(colors)).padding(18.dp)){
        Text("♪  SONORA",color=Color.White,style=MaterialTheme.typography.labelSmall)
        Text(body,Modifier.padding(vertical=14.dp),color=Color.White,style=MaterialTheme.typography.titleLarge)
    }
}

@Composable internal fun Bubble(n:Note,seen:Long,reply:(String)->Unit,react:(String)->Unit,play:(Song)->Unit){
    val uri=LocalUriHandler.current
    val context=LocalContext.current
    var menu by remember(n){mutableStateOf(false)}
    val body=n.text
    val excerpt=when {n.expires>0L->"Timed message";body.startsWith("voice1|")->"Voice message";else->body.take(90)}
    val song=remember(body){if(body.startsWith("track1|"))runCatching {
        val obj=JSONObject(body.removePrefix("track1|"))
        val id=obj.getString("id")
        require(id.matches(Regex("[A-Za-z0-9_-]{11}")))
        Song(videoId=id,title=obj.getString("title").take(200),artist=obj.optString("artist").take(150),thumbnailUrl="https://i.ytimg.com/vi/"+id+"/hqdefault.jpg")
    }.getOrNull() else null}
    Row(Modifier.fillMaxWidth(),horizontalArrangement=if(n.mine)Arrangement.End else Arrangement.Start){
        Surface(Modifier.widthIn(max=310.dp).pointerInput(n){
            var distance=0f
            detectHorizontalDragGestures(onDragStart={distance=0f},onDragEnd={if(distance>54.dp.toPx() && n.valid)reply(excerpt)}){_,dx->distance+=dx}
        }.clickable{menu=!menu},shape=RoundedCornerShape(topStart=20.dp,topEnd=20.dp,bottomStart=if(n.mine)20.dp else 5.dp,bottomEnd=if(n.mine)5.dp else 20.dp),color=if(n.mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHigh){
            Column(Modifier.padding(horizontal=13.dp,vertical=9.dp).animateContentSize(),verticalArrangement=Arrangement.spacedBy(4.dp)){
                when{
                    body.startsWith("voice1|")->VoiceBubble(body)
                    body.startsWith("lyrics1|")->LyricCard(body.substringAfter('|').substringAfter('|'),body.substringAfter('|').substringBefore('|').toIntOrNull()?:0)
                    song!=null->{
                        AsyncImage(song.thumbnailUrl,null,Modifier.fillMaxWidth().height(124.dp).clip(MaterialTheme.shapes.large),contentScale=ContentScale.Crop)
                        Text(song.title,style=MaterialTheme.typography.titleMedium)
                        Text(song.artist)
                        TextButton(onClick={play(song)}){Text("Play in Sonora")}
                    }
                    else->{
                        Text(body.take(5000),style=MaterialTheme.typography.bodyLarge)
                        val link=body.take(5000).split(" ","\n").firstOrNull{it.startsWith("https://music.youtube.com/")||it.startsWith("https://youtu.be/")||it.startsWith("sonora://party/")||it.startsWith(BuildConfig.LISTEN_TOGETHER_SERVER.trimEnd('/')+"/invite/")}
                        if(link!=null){
                            val invite=link.startsWith("sonora:") || link.startsWith(BuildConfig.LISTEN_TOGETHER_SERVER.trimEnd('/')+"/invite/")
                            TextButton(onClick={runCatching{
                                if(invite)context.startActivity(android.content.Intent(context,MainActivity::class.java)
                                    .setAction(android.content.Intent.ACTION_VIEW).setData(Uri.parse(link)))
                                else uri.openUri(link)
                            }}){Text(if(invite)"Review invite" else "Open music")}
                        }
                    }
                }
                if(n.at>0)Text(java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(n.at))+
                    (if(n.mine)if(seen>=n.at)"  ·  Read" else "  ·  Sent" else "")+(if(n.expires>0)"  ·  Timed" else ""),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(menu && n.valid) Row(Modifier.horizontalScroll(rememberScrollState())){
                    TextButton(onClick={reply(excerpt);menu=false}){Text("Reply")}
                    for(emoji in listOf("❤️","👏","🔥","😂"))TextButton(onClick={react(emoji+" · "+excerpt);menu=false}){Text(emoji)}
                }
            }
        }
    }
}
