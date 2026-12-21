package moe.susil.sonora

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricPrompt
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.*
import com.google.firebase.messaging.FirebaseMessaging
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.withLock
import moe.susil.sonora.data.listentogether.ListenTogether
import moe.susil.sonora.playback.*
import org.json.JSONObject

class InboxActivity:FragmentActivity(){
    private val session by lazy {WhisperSession(applicationContext)}
    private var locked by mutableStateOf(false)
    private var protect by mutableStateOf(false)
    private var picking=false
    private fun authenticate(enable:Boolean=false){
        val prompt=BiometricPrompt(this,androidx.core.content.ContextCompat.getMainExecutor(this),object:BiometricPrompt.AuthenticationCallback(){
            override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){
                if(enable){protect=true;inboxFile("lock").writeText("on")}
                locked=false
            }
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock Whispers").setNegativeButtonText("Cancel").build())
    }
    override fun onStop(){
        if(protect && !picking)locked=true
        super.onStop()
    }
    override fun onCreate(state:Bundle?){
        super.onCreate(state)
        window.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        protect=inboxValue("lock")=="on"
        locked=protect
        val shared=if(intent.action==Intent.ACTION_SEND) intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().take(1800) else ""
        setContent {
            MaterialTheme(colorScheme=if(isSystemInDarkTheme())darkColorScheme() else lightColorScheme()){
                Surface(Modifier.fillMaxSize()){
                    if(locked)Box(contentAlignment=Alignment.Center){Button(onClick={authenticate()}){Text("Unlock Whispers")}}
                    else Inbox(shared)
                }
            }
        }
    }
    @Composable private fun Inbox(shared:String){
        val scope=rememberCoroutineScope()
        var me by remember{mutableStateOf(inboxValue("name"))}
        var peer by remember{mutableStateOf("")}
        var draft by remember{mutableStateOf(shared)}
        var name by remember{mutableStateOf("")}
        var profile by remember{mutableStateOf(false)}
        var thread by remember{mutableStateOf(ThreadData())}
        var status by remember{mutableStateOf("")}
        var busy by remember{mutableStateOf(false)}
        var connected by remember{mutableStateOf(false)}
        var refresh by remember{mutableIntStateOf(0)}
        var timer by remember(peer){mutableIntStateOf(0)}
        var reply by remember(peer){mutableStateOf("")}
        var typingAt by remember(peer){mutableLongStateOf(0)}
        var confirm by remember(peer){mutableStateOf("")}
        var native by remember{mutableStateOf(inboxValue("native")=="on")}
        var shareNow by remember{mutableStateOf(false)}
        var lastTrack by remember{mutableStateOf("")}
        val controller=rememberMediaController()
        val player=rememberPlayerState(controller)
        val party by ListenTogether.state.collectAsState()
        val song=player.song?.takeIf{!isDeviceFileId(it.videoId) && it.videoId.matches(Regex("[A-Za-z0-9_-]{11}"))}
        val playing=if(player.isPlaying && song!=null)(song.title+" · "+song.artist).take(110) else ""
        val data=thread.data
        val mutex=remember{kotlinx.coroutines.sync.Mutex()}
        fun action(kind:String,target:String=peer,text:String="",extra:JSONObject=JSONObject()){
            if(busy && kind!="sync")return
            val foreground=kind!="sync"
            if(foreground){busy=true;status=""}
            val origin=peer
            val previous=draft
            val ttl=timer
            scope.launch {
                try{
                    mutex.withLock {
                        if(peer!=origin)return@withLock
                        val result=withContext(Dispatchers.IO){session.call(kind,target,thread,text,ttl,extra)}
                        if(peer!=origin)return@withLock
                        thread=result
                        if(kind=="register"){me=target;name=""}
                        if(kind=="request")name=""
                        if(kind=="send"){if(previous==draft && (text==draft || text.endsWith("\n"+draft) || text.startsWith("lyrics1|")))draft="";reply=""}
                        if(kind=="device")native=text.isNotEmpty()
                        if(kind=="report")status="Report saved for server review."
                        if(kind=="profile"){lastTrack=extra.optString("listening");if(foreground)status="Profile updated"}
                        if(origin!="" && result.key.isEmpty()){peer="";draft=""}
                        if(origin=="" && target!="" && result.key.isNotEmpty()){thread=ThreadData(result.data);refresh++}
                    }
                }catch(e:CancellationException){throw e}
                catch(e:Exception){status=if(e is IllegalStateException)e.message.orEmpty() else "Could not sync. Check your connection."}
                finally{if(foreground)busy=false}
            }
        }
        fun send(body:String){if(!thread.changed && thread.key.isNotBlank())action("send",peer,body)}
        fun profileData(display:String,avatar:String,taste:String,now:String)=JSONObject().put("display",display).put("avatar",avatar).put("taste",taste).put("listening",now)
        LaunchedEffect(me){
            if(me.isBlank())return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
                try{
                    while(isActive){
                        runCatching{inboxEvents(me).collect{connected=true;refresh++}}
                        connected=false
                        delay(9000)
                    }
                }finally{connected=false}
            }
        }
        LaunchedEffect(me,peer,refresh){
            if(me.isBlank())return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
                while(isActive){
                    action("sync")
                    delay(if(connected)45000 else 12000)
                }
            }
        }
        LaunchedEffect(thread.notes.firstOrNull{!it.mine}?.at,peer){
            if(peer!="" && thread.notes.any{!it.mine && it.valid}){delay(450);if(lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED))refresh++}
        }
        LaunchedEffect(thread.notes,peer){
            val at=thread.notes.map{it.expires}.filter{it>0}.minOrNull()?:return@LaunchedEffect
            delay((at-System.currentTimeMillis()+150).coerceAtLeast(100))
            thread=thread.copy(notes=thread.notes.filter{it.expires==0L || it.expires>System.currentTimeMillis()})
            refresh++
        }
        LaunchedEffect(thread.data){
            if(data.optBoolean("typing")){delay(4600);refresh++}
        }
        LaunchedEffect(shareNow,playing){
            if(!shareNow && lastTrack=="")return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
                do{
                    val latest=thread.data
                    if(!busy && latest.has("display")){
                        val now=if(shareNow)playing else ""
                        val info=profileData(latest.optString("display"),latest.optString("avatar"),latest.optString("taste"),now)
                        runCatching{withContext(Dispatchers.IO){session.call("profile","",ThreadData(),extra=info)}}.onSuccess{lastTrack=now}
                    }
                    delay(55000)
                }while(shareNow)
            }
        }
        fun closePage(){
            if(busy)return
            when{
                profile->profile=false
                peer!=""->{peer="";draft="";thread=ThreadData(thread.data);refresh++}
                else->finish()
            }
        }
        BackHandler{closePage()}
        fun enablePush(){
            runCatching{FirebaseMessaging.getInstance().token.addOnCompleteListener{task->
                if(task.isSuccessful)action("device","",task.result)else status="Push registration failed."
            }}.onFailure{status="Firebase is unavailable in this build."}
        }
        val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()){if(it)enablePush()else status="Notifications declined."}
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal=16.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                Column(Modifier.weight(1f)){
                    Text(if(profile)"Your profile" else if(peer=="")"Whispers" else data.optString("peerDisplay").ifBlank{"@"+peer},style=MaterialTheme.typography.headlineSmall,maxLines=1)
                    if(me!="")Text((if(peer=="")"@"+me else "@"+peer)+" · "+(if(connected)"Live" else "Reconnecting"),style=MaterialTheme.typography.labelSmall)
                }
                if(peer=="" && !profile && me!="")TextButton(enabled=!busy && data.has("display"),onClick={profile=true}){Text("Profile")}
                TextButton(onClick={closePage()}){Text(if(peer=="" && !profile)"Close" else "Back")}
            }
            if(status!="")Text(status,Modifier.clickable{status=""},color=MaterialTheme.colorScheme.primary)
            if(profile){
                Profile(me,data,native,player.queue.filter { it.videoId.matches(Regex("[A-Za-z0-9_-]{11}")) && !isDeviceFileId(it.videoId) }.take(10).flatMap { listOf(it.artist, "♫ "+it.title) }.distinct().joinToString(", ").take(220),shareNow,{shareNow=it},{display,avatar,taste->
                    action("profile","",extra=profileData(display,avatar,taste,if(shareNow)playing else ""))
                },{
                    if(native)action("device","","")
                    else if(android.os.Build.VERSION.SDK_INT>=33)permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    else enablePush()
                },{action("push","")},{status=it},{me=inboxValue("name");profile=false;name="";refresh++})
            }else if(peer==""){
                LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    item{
                        if(me=="")Text("Choose a username with 3–24 letters, numbers or underscores. Start with a letter. Make an encrypted backup before changing phones.")
                        if(shared!="" && draft!="")Text("Choose a friend to review your shared text.")
                        OutlinedTextField(name,{name=it.lowercase().take(24)},Modifier.fillMaxWidth(),label={Text(if(me=="")"Username" else "Find a friend by username")},singleLine=true)
                        Button(enabled=!busy && name.matches(Regex("[a-z][a-z0-9_]{2,23}")) && name!=me,onClick={action(if(me=="")"register" else "request",name)}){Text(if(me=="")"Create profile" else "Send request")}
                        if(me=="")TextButton(onClick={profile=true}){Text("Restore encrypted backup")}
                    }
                    val links=thread.links
                    val counts=data.optJSONObject("unread")?:JSONObject()
                    items(links.keys().asSequence().sortedByDescending{counts.optInt(it)}.toList(),key={it}){id->
                        val state=links.optString(id)
                        Card(Modifier.fillMaxWidth().animateContentSize()){
                            Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                                Portrait(id)
                                Column(Modifier.weight(1f)){
                                    Text("@"+id,style=MaterialTheme.typography.titleMedium)
                                    Text(state,style=MaterialTheme.typography.labelSmall)
                                    if(counts.optInt(id)>0)Badge{Text(counts.optInt(id).toString())}
                                }
                                if(state=="friend")TextButton(enabled=!busy,onClick={thread=ThreadData();peer=id;status=""}){Text("Chat")}
                                else Column {
                                    if(state=="incoming"){
                                        TextButton(enabled=!busy,onClick={action("accept",id)}){Text("Accept")}
                                        TextButton(enabled=!busy,onClick={action("report",id)}){Text("Report")}
                                    }
                                    TextButton(enabled=!busy,onClick={action("remove",id)}){Text(when(state){"blocked"->"Unblock";"incoming"->"Decline";else->"Cancel"})}
                                }
                            }
                        }
                    }
                }
            }else if(thread.key.isEmpty()){
                LinearProgressIndicator(Modifier.fillMaxWidth())
            }else{
                val available=!busy && !thread.changed
                var tone by remember{mutableIntStateOf(0)}
                var tools by remember{mutableStateOf(false)}
                Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.horizontalScroll(rememberScrollState())){
                    Portrait(peer,data.optString("peerAvatar"))
                    TextButton(onClick={confirm="verify"}){Text("Verify")}
                    TextButton(onClick={confirm="taste"}){Text("Taste")}
                    TextButton(onClick={confirm="report"}){Text("Report")}
                    TextButton(onClick={confirm="block"}){Text("Block")}
                }
                if(thread.changed)Text("Contact key changed. Verify the code together before continuing.",color=MaterialTheme.colorScheme.error)
                if(data.optString("listening")!="")Text("♫ "+data.optString("listening"),maxLines=1)
                if(confirm!=""){
                    val mine=data.optString("taste").split(",").map{it.trim().lowercase()}.filter{it.isNotBlank()}.toSet()
                    val theirs=data.optString("peerTaste").split(",").map{it.trim().lowercase()}.filter{it.isNotBlank()}.toSet()
                    val common=mine intersect theirs
                    val description=when(confirm){
                        "verify"->"Compare this number in person or by a trusted call. Only accept if both match.\n\n"+thread.code
                        "taste"->if(mine.isEmpty() || theirs.isEmpty())"Both friends can share favourite artists and songs in Profile." else
                            (common.size*100/(mine union theirs).size).toString()+"% of your combined favourites overlap.\n"+common.joinToString()
                        "block"->"Delete shared server history for both people and prevent new requests?"
                        else->"Report @"+peer+" to the server operator? This sends usernames and time only."
                    }
                    AlertDialog(onDismissRequest={confirm=""},title={Text(when(confirm){"verify"->"Contact code";"taste"->"Music compatibility";else->confirm.replaceFirstChar{it.uppercase()}})},text={Text(description)},
                        confirmButton={TextButton(enabled=!busy,onClick={
                            if(confirm=="verify" && thread.changed){inboxFile("peer-"+peer).writeText(thread.key);refresh++}
                            if(confirm=="block" || confirm=="report")action(confirm)
                            confirm=""
                        }){Text(if(confirm=="verify" && thread.changed)"Codes match" else "OK")}},
                        dismissButton={TextButton(onClick={confirm=""}){Text("Cancel")}})
                }
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),reverseLayout=true,verticalArrangement=Arrangement.spacedBy(8.dp)){
                    items(thread.notes,key={it.identity}){note->
                        Box(Modifier.animateItem()){
                            Bubble(note,data.optLong("seen"),{reply=it},{send(it)}){track->
                                val c=controller
                                if(party.inParty)status="Leave the room before changing playback here."
                                else if(c==null)status="Player unavailable."
                                else if(c.currentMediaItem?.mediaId==track.videoId){if(c.isPlaying)c.pause()else c.play()}
                                else {val at=if(c.mediaItemCount==0)0 else (c.currentMediaItemIndex+1).coerceIn(0,c.mediaItemCount);c.addMediaItem(at,track.toMediaItem());c.seekToDefaultPosition(at);c.prepare();c.play()}
                            }
                        }
                    }
                }
                if(data.optBoolean("typing"))Text("@"+peer+" is typing…",style=MaterialTheme.typography.labelSmall)
                if(reply!="")Text("↪ "+reply+"   ×",Modifier.clickable{reply=""},maxLines=2)
                if(tools){
                    Row(Modifier.horizontalScroll(rememberScrollState())){
                        TextButton(enabled=available && song!=null,onClick={song?.let{
                            send("track1|"+JSONObject().put("id",it.videoId).put("title",it.title).put("artist",it.artist))
                        }}){Text("Current song")}
                        TextButton(enabled=available && party.inParty,onClick={party.code?.let{draft=ListenTogether.inviteLink(it)}}){Text("Room invite")}
                        TextButton(onClick={tone=(tone+1)%3}){Text("Colour "+(tone+1))}
                        TextButton(enabled=available && draft.isNotBlank(),onClick={send("lyrics1|"+tone+"|"+draft)}){Text("Send lyrics")}
                    }
                    if(draft.isNotBlank())LyricCard(draft.take(60),tone)
                }
                Row(Modifier.horizontalScroll(rememberScrollState()),verticalAlignment=Alignment.CenterVertically){
                    TextButton(onClick={tools=!tools}){Text(if(tools)"Hide" else "Music")}
                    TextButton(onClick={timer=when(timer){0->60;60->3600;3600->86400;else->0}}){Text(when(timer){0->"Timer off";60->"1 min";3600->"1 hour";else->"1 day"})}
                    VoiceCapture(available,{send(it)},{status=it})
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    OutlinedTextField(draft,{
                        draft=it.take(1800)
                        val now=System.currentTimeMillis()
                        if(now-typingAt>3000 && available && it.isNotBlank()){
                            typingAt=now
                            val id=peer
                            scope.launch(Dispatchers.IO){runCatching{session.typing(id)}}
                        }
                    },Modifier.weight(1f),placeholder={Text("Message or lyrics")},maxLines=3)
                    TextButton(enabled=available && draft.isNotBlank(),onClick={send(if(reply=="")draft else "↪ "+reply+"\n"+draft)}){Text("Send")}
                }
            }
        }
    }

    @Composable private fun Profile(me:String,data:JSONObject,native:Boolean,suggestions:String,share:Boolean,changeShare:(Boolean)->Unit,
        update:(String,String,String)->Unit,toggle:()->Unit,legacy:()->Unit,message:(String)->Unit,done:()->Unit){
        var display by remember{mutableStateOf(data.optString("display"))}
        var avatar by remember{mutableStateOf(data.optString("avatar"))}
        var taste by remember{mutableStateOf(data.optString("taste"))}
        var pass by remember{mutableStateOf("")}
        var history by remember{mutableStateOf("")}
        var working by remember{mutableStateOf(false)}
        val scope=rememberCoroutineScope()
        val photo=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
            picking=false
            if(uri!=null)scope.launch{
                runCatching{withContext(Dispatchers.IO){smallAvatar(uri)}}.onSuccess{avatar=it}.onFailure{message("Could not load picture.")}
            }
        }
        fun transfer(uri:android.net.Uri?,restore:Boolean){
            picking=false
            if(uri==null)return
            scope.launch{
                working=true
                runCatching{withContext(Dispatchers.IO){session.backup(uri,pass,restore)}}.onSuccess{
                    pass="";message(if(restore)"Restored. Verify new contact codes and make a fresh backup." else "Backup saved.")
                    done()
                }.onFailure{message("Backup operation failed. Check password, file and connection.")}
                working=false
            }
        }
        val create=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")){transfer(it,false)}
        val open=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){transfer(it,true)}
        Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(10.dp)){
            if(me!=""){
                Row(verticalAlignment=Alignment.CenterVertically){
                    Portrait(me,avatar)
                    TextButton(onClick={picking=true;photo.launch("image/*")}){Text("Choose photo")}
                    TextButton(onClick={avatar=""}){Text("Remove")}
                }
                Text("Your friends and server can see your profile, favourite artists and any listening status you share.")
                OutlinedTextField(display,{display=it.take(24)},label={Text("Display name")},singleLine=true)
                OutlinedTextField(taste,{taste=it.take(220)},label={Text("Artists and songs, comma separated")})
                if(suggestions.isNotBlank())TextButton(onClick={taste=suggestions}){Text("Preview favourites from queue")}
                Button(onClick={update(display,avatar,taste)}){Text("Save profile")}
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Share playback while here",Modifier.weight(1f))
                    Switch(share,changeShare)
                }
                Text("Status expires within 90 seconds. Device files stay private.")
                Row(verticalAlignment=Alignment.CenterVertically){
                    Text("Biometric lock",Modifier.weight(1f))
                    Switch(protect,{if(it)authenticate(true)else{protect=false;inboxFile("lock").delete()}})
                }
                if(inboxValue("alerts")!="")TextButton(onClick=legacy){Text("Disable old ntfy alerts")}
                TextButton(enabled=native || data.optBoolean("pushReady"),onClick=toggle){Text(if(native)"Disable notifications" else if(data.optBoolean("pushReady"))"Enable Google push alerts" else "Push unavailable on server")}
                Text("Server history limit · "+data.optInt("history")+" per conversation")
                HorizontalDivider()
            }
            Text("Encrypted backup",style=MaterialTheme.typography.titleLarge)
            Text("Includes account access and a separate archive of recent permanent text messages. Excludes voice and timed messages. Restoring signs out the previous device and changes your keys. Older messages stay in the archive only. Keep the file and password safe.")
            OutlinedTextField(pass,{pass=it},label={Text("Password · 12+ characters")},visualTransformation=PasswordVisualTransformation(),singleLine=true)
            Button(enabled=!working && pass.length>=12,onClick={
                picking=true
                if(me=="")open.launch(arrayOf("*/*"))else create.launch("whispers.backup")
            }){Text(if(me=="")"Restore and replace old device" else "Save backup")}
            if(working)LinearProgressIndicator()
            if(inboxFile("archive").exists())TextButton(enabled=pass.length>=12,onClick={
                scope.launch{runCatching{withContext(Dispatchers.IO){session.history(pass)}}.onSuccess{history=it}.onFailure{message("Could not open archive.")}}
            }){Text("Open restored archive")}
            if(history!="")Text(history)
        }
    }
}
