package moe.susil.sonora

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import moe.susil.sonora.ui.theme.SonoraTheme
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
        enableEdgeToEdge()
        setContent {
            SonoraTheme {
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
                    if(locked)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Button(onClick={authenticate()}){Text("Unlock Whispers")}}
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
        var inboxData by remember{mutableStateOf(JSONObject())}
        val drafts=remember{mutableMapOf<String,String>()}
        var syncing by remember{mutableStateOf(false)}
        var pendingSync by remember{mutableStateOf(false)}
        var addFriend by remember{mutableStateOf(false)}
        var search by remember{mutableStateOf("")}
        var requests by remember{mutableStateOf(false)}
        var unreadOnly by remember{mutableStateOf(false)}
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
            if(busy || (kind=="sync" && syncing)){if(kind=="sync")pendingSync=true;return}
            if(kind=="sync")syncing=true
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
                        if(origin=="" && target=="")inboxData=result.data
                        if(kind=="register"){me=target;name="";refresh++}
                        if(kind=="request"){name="";addFriend=false;refresh++}
                        if(kind=="send"){if(previous==draft && (text==draft || text.endsWith("\n"+draft) || text.startsWith("lyrics1|")))draft="";reply="";drafts[origin]=draft}
                        if(kind=="device")native=text.isNotEmpty()
                        if(kind=="report")status="Report saved for server review."
                        if(kind=="profile"){lastTrack=extra.optString("listening");if(foreground)status="Profile updated"}
                        if(origin!="" && target==origin && result.key.isEmpty()){peer="";draft="";thread=ThreadData(inboxData);refresh++}
                        if(origin=="" && target!="" && kind!="register"){thread=ThreadData(result.data);refresh++}
                    }
                }catch(e:CancellationException){throw e}
                catch(e:Exception){status=if(e is IllegalStateException)e.message.orEmpty() else "Could not sync. Check your connection."}
                finally{if(foreground)busy=false else syncing=false
                    if(pendingSync && !busy && !syncing){pendingSync=false;refresh++}
                }
            }
        }
        fun send(body:String){if(!thread.changed && thread.key.isNotBlank())action("send",peer,body)}
        fun profileData(display:String,avatar:String,taste:String,now:String)=JSONObject().put("display",display).put("avatar",avatar).put("taste",taste).put("listening",now)
        LaunchedEffect(me){
            if(me.isBlank())return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
                try{
                    while(isActive){
                        try{inboxEvents(me).collect{connected=true;refresh++}}catch(e:CancellationException){throw e}catch(_:Exception){}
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
                peer!=""->{drafts[peer]=draft;peer="";draft="";thread=ThreadData(inboxData);refresh++}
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
        var headerMenu by remember(peer){mutableStateOf(false)}
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal=14.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Row(Modifier.fillMaxWidth().padding(vertical=8.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                IconButton(onClick={closePage()}){Icon(Icons.Rounded.ArrowBack,"Back",tint=MaterialTheme.colorScheme.onBackground)}
                if(peer!="" && !profile)Portrait(peer,data.optString("peerAvatar"))
                Column(Modifier.weight(1f)){
                    Text(if(profile)"Your profile" else if(peer=="")"Whispers" else data.optString("peerDisplay").ifBlank{"@"+peer},
                        style=if(peer=="")MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,
                        fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                    if(me!="")Text(if(peer=="")"@"+me else if(data.optBoolean("typing"))"Typing…" else "@"+peer,
                        style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
                }
                if(peer=="" && !profile && me!=""){
                    IconButton(enabled=!busy,onClick={addFriend=true}){Icon(Icons.Rounded.PersonAdd,"Add friend")}
                    Box(Modifier.clip(CircleShape).clickable(enabled=!busy && data.has("display")){profile=true}){Portrait(me,data.optString("avatar"))}
                }
                if(peer!="" && !profile){
                    Box{
                        IconButton(onClick={headerMenu=true}){Icon(Icons.Rounded.MoreVert,"Conversation options")}
                        DropdownMenu(expanded=headerMenu,onDismissRequest={headerMenu=false}){
                            listOf("verify" to "Verify contact","taste" to "Music compatibility","report" to "Report contact","block" to "Block contact").forEach{(key,label)->
                                DropdownMenuItem(text={Text(label)},onClick={headerMenu=false;confirm=key})
                            }
                        }
                    }
                }
            }
            if(me!="" && !connected)Surface(color=MaterialTheme.colorScheme.surfaceContainer,shape=MaterialTheme.shapes.small){
                Text("Connecting · updates may be delayed",Modifier.fillMaxWidth().padding(8.dp),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if(status!="")Surface(color=MaterialTheme.colorScheme.surfaceContainerHigh,shape=MaterialTheme.shapes.medium){
                Row(Modifier.fillMaxWidth().padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
                    Text(status,Modifier.weight(1f),style=MaterialTheme.typography.bodySmall)
                    IconButton(onClick={status=""}){Icon(Icons.Rounded.Close,"Dismiss")}
                }
            }
            if(profile){
                Profile(me,data,native,player.queue.filter { it.videoId.matches(Regex("[A-Za-z0-9_-]{11}")) && !isDeviceFileId(it.videoId) }.take(10).flatMap { listOf(it.artist, "♫ "+it.title) }.distinct().joinToString(", ").take(220),shareNow,{shareNow=it},{display,avatar,taste->
                    action("profile","",extra=profileData(display,avatar,taste,if(shareNow)playing else ""))
                },{
                    if(native)action("device","","")
                    else if(android.os.Build.VERSION.SDK_INT>=33)permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                    else enablePush()
                },{action("push","")},{status=it},{me=inboxValue("name");profile=false;name="";refresh++})
            }else if(peer==""){
                if(me==""){
                    Column(Modifier.weight(1f).fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally){
                        Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surfaceContainerHigh){Icon(Icons.Rounded.ChatBubbleOutline,null,Modifier.padding(22.dp).size(36.dp))}
                        Spacer(Modifier.height(20.dp))
                        Text("Your music. Your people.",style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)
                        Text("Choose a username to start private conversations.",Modifier.padding(vertical=12.dp),color=MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedTextField(name,{name=it.lowercase().take(24)},Modifier.fillMaxWidth(),label={Text("Username")},supportingText={Text("3–24 letters, numbers or underscores")},singleLine=true,shape=MaterialTheme.shapes.large)
                        Button(enabled=!busy && name.matches(Regex("[a-z][a-z0-9_]{2,23}")),onClick={action("register",name)},modifier=Modifier.fillMaxWidth()){Text("Create profile")}
                        TextButton(onClick={profile=true}){Text("Restore encrypted backup")}
                    }
                }else{
                    val links=thread.links
                    val counts=data.optJSONObject("unread")?:JSONObject()
                    val summaries=data.optJSONObject("conversations")?:JSONObject()
                    val all=links.keys().asSequence().toList()
                    val incoming=all.count{links.optString(it)=="incoming"}
                    OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),placeholder={Text("Search conversations")},singleLine=true,
                        leadingIcon={Icon(Icons.Rounded.Search,null)},trailingIcon={if(search.isNotEmpty())IconButton(onClick={search=""}){Icon(Icons.Rounded.Close,"Clear search")}},shape=RoundedCornerShape(24.dp))
                    Row(Modifier.padding(vertical=4.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        FilterChip(selected=!requests && !unreadOnly,onClick={requests=false;unreadOnly=false},label={Text("All chats")})
                        FilterChip(selected=!requests && unreadOnly,onClick={requests=false;unreadOnly=true},label={Text("Unread")})
                        FilterChip(selected=requests,onClick={requests=true;unreadOnly=false},label={Text(if(incoming>0)"Requests · "+incoming else "Requests")})
                    }
                    if(shared!="" && draft!="")Text("Choose a chat to share your text",style=MaterialTheme.typography.labelMedium)
                    val visible=all.filter{id->
                        val state=links.optString(id)
                        (if(requests)state!="friend" else state=="friend" && (!unreadOnly || counts.optInt(id)>0)) &&
                            (id.contains(search,true)||(summaries.optJSONObject(id)?.optString("Display")?:"").contains(search,true))
                    }.sortedWith(compareByDescending<String>{if(requests && links.optString(it)=="incoming")1 else 0}
                        .thenByDescending{summaries.optJSONObject(it)?.optLong("At")?:0L}.thenBy{it})
                    LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(bottom=16.dp)){
                        if(visible.isEmpty())item{
                            Column(Modifier.fillMaxWidth().padding(vertical=44.dp),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
                                Icon(if(requests)Icons.Rounded.PersonAdd else Icons.Rounded.ChatBubbleOutline,null,Modifier.size(36.dp),tint=MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(if(search.isNotEmpty())"No matches" else if(requests)"No requests" else if(unreadOnly)"You’re all caught up" else "Start a conversation",style=MaterialTheme.typography.titleMedium)
                                if(!requests && !unreadOnly && search.isBlank())Button(onClick={addFriend=true}){Text("Add a friend")}
                            }
                        }
                        items(visible,key={it}){id->
                            val state=links.optString(id)
                            val summary=summaries.optJSONObject(id)?:JSONObject()
                            val label=summary.optString("Display").ifBlank{"@"+id}
                            val count=counts.optInt(id)
                            if(state=="friend"){
                                val at=summary.optLong("At")
                                val preview=summary.optString("preview").ifBlank{when{summary.optLong("Expires")>0L->"Timed message";at>0L->"Encrypted message";else->"Start chatting"}}
                                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).clickable(enabled=!busy){
                                    val initial=if(shared.isNotEmpty() && draft==shared)shared else drafts[id].orEmpty()
                                    inboxData=data;thread=ThreadData();peer=id;draft=initial;status=""
                                }.padding(horizontal=6.dp,vertical=12.dp).animateItem(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                    Portrait(label,summary.optString("Avatar"),54)
                                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                                        Text(label,style=MaterialTheme.typography.titleMedium,fontWeight=if(count>0)FontWeight.Bold else FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
                                        Text((if(summary.optString("From")==me)"You: " else "")+preview,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
                                    }
                                    Column(horizontalAlignment=Alignment.End,verticalArrangement=Arrangement.spacedBy(5.dp)){
                                        if(at>0L)Text(inboxListTime(at),style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                                        if(count>0)Badge(containerColor=WhisperAccent,contentColor=Color.White){Text(if(count>99)"99+" else count.toString())}
                                    }
                                }
                                HorizontalDivider(Modifier.padding(start=72.dp),color=MaterialTheme.colorScheme.outlineVariant.copy(alpha=.4f))
                            }else{
                                Row(Modifier.fillMaxWidth().padding(vertical=10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                                    Portrait(id)
                                    Column(Modifier.weight(1f)){
                                        Text("@"+id,style=MaterialTheme.typography.titleMedium)
                                        Text(when(state){"incoming"->"Wants to chat";"sent"->"Request sent";else->"Blocked"},color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodySmall)
                                    }
                                    if(state=="incoming")TextButton(enabled=!busy,onClick={action("accept",id)}){Text("Accept")}
                                    TextButton(enabled=!busy,onClick={action("remove",id)}){Text(when(state){"blocked"->"Unblock";"incoming"->"Decline";else->"Cancel"})}
                                    if(state=="incoming")IconButton(enabled=!busy,onClick={action("report",id)}){Icon(Icons.Rounded.Flag,"Report request")}
                                }
                            }
                        }
                    }
                    if(addFriend)AlertDialog(onDismissRequest={addFriend=false},title={Text("New conversation")},
                        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Text("Enter your friend's exact Whispers username.")
                            OutlinedTextField(name,{name=it.lowercase().take(24)},label={Text("Username")},singleLine=true)
                        }},
                        confirmButton={Button(enabled=!busy && name.matches(Regex("[a-z][a-z0-9_]{2,23}")) && name!=me,onClick={action("request",name)}){Text("Send request")}},
                        dismissButton={TextButton(onClick={addFriend=false}){Text("Cancel")}})
                }
            }else if(thread.key.isEmpty()){
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){if(status.isBlank())CircularProgressIndicator() else TextButton(onClick={refresh++}){Text("Retry")}}
            }else{
                val available=!busy && !thread.changed
                var showLyricPreview by remember{mutableStateOf(false)}
                var tone by remember{mutableIntStateOf(0)}
                var tools by remember{mutableStateOf(false)}
                if(thread.changed)Text("Contact key changed. Verify the code together before continuing.",color=MaterialTheme.colorScheme.error)
                if(data.optString("listening")!="")Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainer){Text("♫ "+data.optString("listening"),Modifier.fillMaxWidth().padding(10.dp),maxLines=1,overflow=TextOverflow.Ellipsis)}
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
                val listState=rememberLazyListState()
                val newest=thread.notes.firstOrNull()?.identity
                LaunchedEffect(newest){if(listState.firstVisibleItemIndex<2 || thread.notes.firstOrNull()?.mine==true){if(thread.notes.isNotEmpty())listState.animateScrollToItem(0)}}
                Box(Modifier.weight(1f).fillMaxWidth()){
                LazyColumn(Modifier.fillMaxSize(),state=listState,reverseLayout=true,contentPadding=PaddingValues(vertical=8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    if(thread.notes.isEmpty())item{Text("Say hello!",Modifier.fillMaxWidth().padding(30.dp),textAlign=androidx.compose.ui.text.style.TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    itemsIndexed(thread.notes,key={_,it->it.identity}){index,note->
                        Column(Modifier.animateItem()){
                            val older=thread.notes.getOrNull(index+1)
                            if(note.at>0 && (older==null || inboxDay(note.at)!=inboxDay(older.at)))Box(Modifier.fillMaxWidth().padding(vertical=10.dp),contentAlignment=Alignment.Center){
                                Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surfaceContainer){Text(inboxDay(note.at),Modifier.padding(horizontal=12.dp,vertical=5.dp),style=MaterialTheme.typography.labelSmall)}
                            }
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
                if(listState.firstVisibleItemIndex>2)SmallFloatingActionButton(onClick={scope.launch{listState.animateScrollToItem(0)}},modifier=Modifier.align(Alignment.BottomEnd).padding(8.dp)){Icon(Icons.Rounded.KeyboardArrowDown,"Latest message")}
                }
                if(data.optBoolean("typing"))Text("● ● ●  "+peer+" is typing",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                if(reply!="")Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainerHigh){
                    Row(Modifier.fillMaxWidth().padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){Text("Replying to message",style=MaterialTheme.typography.labelSmall);Text(reply,maxLines=1,overflow=TextOverflow.Ellipsis)}
                        IconButton(onClick={reply=""}){Icon(Icons.Rounded.Close,"Cancel reply")}
                    }
                }
                if(tools){
                    Surface(shape=RoundedCornerShape(24.dp),color=MaterialTheme.colorScheme.surfaceContainer){Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Text("Share in chat",Modifier.weight(1f),style=MaterialTheme.typography.titleSmall,fontWeight=FontWeight.SemiBold)
                        IconButton(onClick={tools=false}){Icon(Icons.Rounded.Close,"Close attachments")}
                    }
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        AttachmentTile(Modifier.weight(1f),Icons.Rounded.MusicNote,"Song",available && song!=null){
                            song?.let{send("track1|"+JSONObject().put("id",it.videoId).put("title",it.title).put("artist",it.artist));tools=false}
                        }
                        AttachmentTile(Modifier.weight(1f),Icons.Rounded.Group,"Room",available && party.inParty){
                            party.code?.let{draft=ListenTogether.inviteLink(it);tools=false}
                        }
                        AttachmentTile(Modifier.weight(1f),Icons.Rounded.FormatQuote,"Lyrics",available && draft.isNotBlank()){showLyricPreview=!showLyricPreview}
                        AttachmentTile(Modifier.weight(1f),Icons.Rounded.Timer,when(timer){0->"Timer";60->"1 min";3600->"1 hr";else->"1 day"},true){timer=when(timer){0->60;60->3600;3600->86400;else->0}}
                    }
                    if(showLyricPreview && draft.isNotBlank()){
                        LyricCard(draft.take(160),tone)
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                            TextButton(onClick={tone=(tone+1)%3}){Text("Change colour")}
                            Button(enabled=available,onClick={send("lyrics1|"+tone+"|"+draft);showLyricPreview=false;tools=false}){Text("Send lyrics")}
                        }
                    }
                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    VoiceCapture(available,{send(it);tools=false},{status=it})
                    if(timer>0)Text("New messages disappear after the selected time.",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }}
                }
                Row(Modifier.fillMaxWidth().padding(vertical=6.dp),verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    FilledTonalIconButton(onClick={tools=!tools}){Icon(if(tools)Icons.Rounded.Close else Icons.Rounded.Add,"Attachments")}
                    OutlinedTextField(draft,{
                        draft=it.take(1800)
                        val now=System.currentTimeMillis()
                        if(now-typingAt>3000 && available && it.isNotBlank()){
                            typingAt=now
                            val id=peer
                            scope.launch(Dispatchers.IO){runCatching{session.typing(id)}}
                        }
                    },Modifier.weight(1f),placeholder={Text(if(timer>0)"Timed message" else "Message")},maxLines=4,shape=RoundedCornerShape(24.dp))
                    FilledIconButton(enabled=available && draft.isNotBlank(),onClick={send(if(reply=="")draft else "↪ "+reply+"\n"+draft)},colors=IconButtonDefaults.filledIconButtonColors(containerColor=WhisperAccent,contentColor=Color.White)){Icon(Icons.Rounded.Send,"Send message")}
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
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=24.dp),verticalArrangement=Arrangement.spacedBy(14.dp)){
            if(me!=""){
                WhisperPanel{
                    Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(6.dp)){
                        Portrait(display.ifBlank{me},avatar,88)
                        Text(display.ifBlank{me},style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)
                        Text("@"+me,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            OutlinedButton(onClick={picking=true;photo.launch("image/*")}){Text("Change photo")}
                            if(avatar.isNotEmpty())TextButton(onClick={avatar=""}){Text("Remove")}
                        }
                    }
                    OutlinedTextField(display,{display=it.take(24)},modifier=Modifier.fillMaxWidth(),label={Text("Display name")},singleLine=true,shape=MaterialTheme.shapes.large)
                    OutlinedTextField(taste,{taste=it.take(220)},modifier=Modifier.fillMaxWidth(),label={Text("Favourite artists & songs")},supportingText={Text("Separate with commas · visible to friends and server")},shape=MaterialTheme.shapes.large)
                    if(suggestions.isNotBlank())TextButton(onClick={taste=suggestions}){Text("Preview favourites from queue")}
                    Button(onClick={update(display,avatar,taste)},modifier=Modifier.fillMaxWidth()){Text("Save profile")}
                }
                Text("Privacy & notifications",Modifier.padding(horizontal=6.dp),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
                WhisperPanel{
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Icon(Icons.Rounded.MusicNote,null)
                        Column(Modifier.weight(1f)){
                            Text("Listening status",style=MaterialTheme.typography.titleSmall)
                            Text("Expires after 90 seconds. Local tracks stay private.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(share,changeShare)
                    }
                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Icon(Icons.Rounded.Lock,null)
                        Column(Modifier.weight(1f)){
                            Text("Chat lock",style=MaterialTheme.typography.titleSmall)
                            Text("Unlock with biometrics",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(protect,{if(it)authenticate(true)else{protect=false;inboxFile("lock").delete()}})
                    }
                    HorizontalDivider(color=MaterialTheme.colorScheme.outlineVariant)
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Icon(Icons.Rounded.Notifications,null)
                        Column(Modifier.weight(1f)){
                            Text("Push notifications",style=MaterialTheme.typography.titleSmall)
                            Text(if(data.optBoolean("pushReady")||native)"New activity alerts" else "Unavailable on server",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked=native,onCheckedChange={toggle()},enabled=native||data.optBoolean("pushReady"))
                    }
                    if(inboxValue("alerts")!="")TextButton(onClick=legacy){Text("Disable old ntfy alerts")}
                    Text("Server history limit · "+data.optInt("history")+" per conversation",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Text(if(me=="")"Restore your account" else "Account & backup",Modifier.padding(horizontal=6.dp),style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold)
            WhisperPanel{
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surfaceContainerHighest){Icon(Icons.Rounded.Lock,null,Modifier.padding(14.dp).size(24.dp))}
                    Column(Modifier.weight(1f)){
                        Text("Encrypted backup",style=MaterialTheme.typography.titleMedium)
                        Text("Keep your account access and recent permanent texts safe.",style=MaterialTheme.typography.bodySmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                var expanded by remember{mutableStateOf(me=="")}
                TextButton(onClick={expanded=!expanded}){Text(if(expanded)"Hide recovery details" else "How recovery works")}
                if(expanded)Text("Includes account access and a separate archive of recent permanent text messages. Excludes voice and timed messages. Restoring signs out the previous device and changes your keys. Older messages stay in the archive only. Keep the file and password safe.",style=MaterialTheme.typography.bodySmall)
                OutlinedTextField(pass,{pass=it},modifier=Modifier.fillMaxWidth(),label={Text("Password · 12+ characters")},visualTransformation=PasswordVisualTransformation(),singleLine=true,shape=MaterialTheme.shapes.large)
                Button(enabled=!working && pass.length>=12,onClick={
                    picking=true
                    if(me=="")open.launch(arrayOf("*/*"))else create.launch("whispers.backup")
                },modifier=Modifier.fillMaxWidth()){Text(if(me=="")"Restore and replace old device" else "Save backup")}
                if(working)LinearProgressIndicator(Modifier.fillMaxWidth())
                if(inboxFile("archive").exists())TextButton(enabled=pass.length>=12,onClick={
                    scope.launch{runCatching{withContext(Dispatchers.IO){session.history(pass)}}.onSuccess{history=it}.onFailure{message("Could not open archive.")}}
                }){Text("Open restored archive")}
                if(history!="")Text(history)
            }
        }
    }
}

private fun inboxDay(at:Long):String {
    val fmt=java.text.SimpleDateFormat("EEE, d MMM yyyy",java.util.Locale.getDefault())
    val day=fmt.format(java.util.Date(at))
    return if(day==fmt.format(java.util.Date()))"Today" else day
}
private fun inboxListTime(at:Long):String=if(inboxDay(at)=="Today")java.text.DateFormat.getTimeInstance(java.text.DateFormat.SHORT).format(java.util.Date(at)) else java.text.SimpleDateFormat("d MMM",java.util.Locale.getDefault()).format(java.util.Date(at))

private val WhisperAccent=Color(0xFFC8203D)

@Composable private fun AttachmentTile(modifier:Modifier,icon:ImageVector,label:String,enabled:Boolean,onClick:()->Unit){
    Column(modifier.clip(RoundedCornerShape(16.dp)).clickable(enabled=enabled,onClick=onClick).padding(vertical=5.dp),
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(5.dp)){
        Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surfaceContainerHighest){
            Icon(icon,null,Modifier.padding(13.dp).size(22.dp),tint=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurface.copy(alpha=.35f))
        }
        Text(label,style=MaterialTheme.typography.labelSmall,color=if(enabled)MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
    }
}

@Composable private fun WhisperPanel(content:@Composable ColumnScope.()->Unit){
    Surface(Modifier.fillMaxWidth(),color=MaterialTheme.colorScheme.surfaceContainer,shape=RoundedCornerShape(24.dp)){
        Column(Modifier.fillMaxWidth().padding(16.dp),verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
    }
}
