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
import moe.susil.sonora.ui.components.QrCode
import moe.susil.sonora.ui.MainViewModel
import moe.susil.sonora.data.model.Song
import moe.susil.sonora.download.Downloads
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.animation.core.*
import androidx.compose.ui.draw.alpha
import android.net.Uri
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
    private var lockEpoch by mutableIntStateOf(0)
    private var activeContact=""
    private val musicViewModel by lazy{ViewModelProvider(this)[MainViewModel::class.java]}
    private fun contactGate(success:()->Unit){
        val prompt=BiometricPrompt(this,androidx.core.content.ContextCompat.getMainExecutor(this),object:BiometricPrompt.AuthenticationCallback(){
            override fun onAuthenticationSucceeded(result:BiometricPrompt.AuthenticationResult){success()}
        })
        prompt.authenticate(BiometricPrompt.PromptInfo.Builder().setTitle("Unlock conversation").setNegativeButtonText("Cancel").build())
    }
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
        if(!picking && activeContact.isNotEmpty() && inboxValue("lock-"+activeContact)=="on")lockEpoch++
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
        val invite=if(intent.action==Intent.ACTION_VIEW && intent.data?.scheme=="sonora" && intent.data?.host=="whispers")intent.data?.lastPathSegment?.takeIf{it.matches(Regex("[a-z][a-z0-9_]{2,23}"))}.orEmpty() else ""
        setContent {
            SonoraTheme {
                Surface(Modifier.fillMaxSize(),color=MaterialTheme.colorScheme.background){
                    if(locked)Box(Modifier.fillMaxSize(),contentAlignment=Alignment.Center){Button(onClick={authenticate()}){Text("Unlock Whispers")}}
                    else Inbox(shared,invite)
                }
            }
        }
    }
    @Composable private fun Inbox(shared:String,invite:String){
        val scope=rememberCoroutineScope()
        var me by remember{mutableStateOf(inboxValue("name"))}
        var peer by remember{mutableStateOf("")}
        var draft by remember{mutableStateOf(shared)}
        var name by remember{mutableStateOf(invite)}
        var profile by remember{mutableStateOf(false)}
        var thread by remember{mutableStateOf(ThreadData())}
        var inboxData by remember{mutableStateOf(JSONObject())}
        val drafts=remember{mutableMapOf<String,String>()}
        var syncing by remember{mutableStateOf(false)}
        var pendingSync by remember{mutableStateOf(false)}
        var addFriend by remember{mutableStateOf(invite.isNotEmpty()&&me.isNotEmpty())}
        var qrOpen by remember{mutableStateOf(false)}
        var prefVersion by remember{mutableIntStateOf(0)}
        var contactPage by remember(peer){mutableStateOf(false)}
        var mediaPage by remember(peer){mutableStateOf(false)}
        var chatSearch by remember(peer){mutableStateOf(false)}
        var chatQuery by remember(peer){mutableStateOf("")}
        var jumpTarget by remember(peer){mutableStateOf("")}
        var editNote by remember(peer){mutableStateOf<Note?>(null)}
        var deleteNote by remember(peer){mutableStateOf<Note?>(null)}
        var forwardChoice by remember{mutableStateOf<Note?>(null)}
        var forwardBody by remember{mutableStateOf<String?>(null)}
        val failedSends=remember{mutableStateMapOf<String,Pair<String,Int>>()}
        val haptic=LocalHapticFeedback.current
        var search by remember{mutableStateOf("")}
        var requests by remember{mutableStateOf(false)}
        var unreadOnly by remember{mutableStateOf(false)}
        var status by remember{mutableStateOf("")}
        var busy by remember{mutableStateOf(false)}
        var connected by remember{mutableStateOf(false)}
        var refresh by remember{mutableIntStateOf(0)}
        var timer by remember(peer){mutableIntStateOf(0)}
        var reply by remember(peer){mutableStateOf("")}
        var replyId by remember(peer){mutableStateOf("")}
        var typingAt by remember(peer){mutableLongStateOf(0)}
        var confirm by remember(peer){mutableStateOf("")}
        var native by remember{mutableStateOf(inboxValue("native")=="on")}
        var shareNow by remember{mutableStateOf(false)}
        var lastTrack by remember{mutableStateOf("")}
        var reconnectDelay by remember{mutableLongStateOf(1500L)}
        val controller=rememberMediaController()
        val player=rememberPlayerState(controller)
        val party by ListenTogether.state.collectAsState()
        val song=player.song?.takeIf{!isDeviceFileId(it.videoId) && it.videoId.matches(Regex("[A-Za-z0-9_-]{11}"))}
        val playing=if(player.isPlaying && song!=null)(song.title+" · "+song.artist).take(110) else ""
        val data=thread.data
        val vm=musicViewModel
        val qrPicker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
            picking=false
            if(uri!=null)scope.launch{runCatching{withContext(Dispatchers.IO){readWhisperQr(uri)}}.onSuccess{name=it;addFriend=true;qrOpen=false}.onFailure{status="No valid Whispers QR code found."}}
        }
        fun openChat(id:String,forwarded:String?=null){
            val open:()->Unit={
                if(peer.isNotBlank())drafts[peer]=draft
                val initial=if(shared.isNotEmpty() && draft==shared)shared else drafts[id].orEmpty()
                if(peer.isEmpty())inboxData=data
                thread=ThreadData();peer=id;draft=initial;forwardBody=forwarded;status="";activeContact=id;refresh++
            }
            if(inboxValue("lock-"+id)=="on")contactGate(open)else open()
        }
        LaunchedEffect(lockEpoch){if(peer.isNotEmpty()&&inboxValue("lock-"+peer)=="on"){peer="";activeContact="";draft="";forwardBody=null;thread=ThreadData(inboxData);refresh++}}
        DisposableEffect(Unit){onDispose{activeContact=""}}
        val mutex=remember{kotlinx.coroutines.sync.Mutex()}
        fun action(kind:String,target:String=peer,text:String="",extra:JSONObject=JSONObject(),ttlOverride:Int?=null){
            if(busy || (kind=="sync" && syncing)){if(kind=="sync")pendingSync=true;return}
            if(kind=="sync")syncing=true
            val foreground=kind!="sync"
            if(foreground){busy=true;status=""}
            val origin=peer
            val previous=draft
            val ttl=ttlOverride?:timer
            scope.launch {
                try{
                    mutex.withLock {
                        if(peer!=origin)return@withLock
                        val result=withContext(Dispatchers.IO){session.call(if(kind=="page")"sync" else kind,target,thread,text,ttl,extra)}
                        if(peer!=origin)return@withLock
                        thread=result
                        if(origin=="" && target=="")inboxData=result.data
                        if(kind=="register"){me=target;name="";refresh++;if(invite.isNotEmpty()&&invite!=me){name=invite;addFriend=true}}
                        if(kind=="request"){name="";addFriend=false;refresh++}
                        if(kind=="send"){
                            if(previous==draft && (inboxPayload(text).text==draft || text.startsWith("lyrics1|")))draft=""
                            reply="";replyId="";forwardBody=null;failedSends.remove(origin);drafts[origin]=draft
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                        if(kind=="edit"){editNote=null;draft="";haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)}
                        if(kind=="deleteMessage")deleteNote=null
                        if(kind=="deleteAccount"&&result.data.optBoolean("deleted")){protect=false;finish()}
                        if(kind=="device")native=text.isNotEmpty()
                        if(kind=="report")status="Report saved for server review."
                        if(kind=="profile"){lastTrack=extra.optString("listening");if(foreground)status="Profile updated"}
                        if(origin!="" && target==origin && result.key.isEmpty()){peer="";draft="";thread=ThreadData(inboxData);refresh++}
                        if(origin=="" && target!="" && kind!="register"){thread=ThreadData(result.data);refresh++}
                    }
                }catch(e:CancellationException){throw e}
                catch(e:Exception){if(kind=="send")failedSends[origin]=text to ttl;if(kind=="page")jumpTarget="";status=if(e is IllegalStateException)e.message.orEmpty() else "Could not sync. Check your connection."}
                finally{if(foreground)busy=false else syncing=false
                    if(pendingSync && !busy && !syncing){pendingSync=false;refresh++}
                }
            }
        }
        fun send(body:String){if(!thread.changed && thread.key.isNotBlank())action("send",peer,if(replyId.isNotEmpty())inboxWrap(body,replyId,reply)else body)}
        fun playMusic(track:Song,queueOnly:Boolean=false){
            val c=controller
            if(party.inParty){status="Leave the room before changing playback here.";return}
            if(c==null){status="Player unavailable.";return}
            if(queueOnly){c.addMediaItem(track.toMediaItem());status="Added to queue";return}
            if(c.currentMediaItem?.mediaId==track.videoId){if(c.isPlaying)c.pause()else c.play()}
            else{val at=if(c.mediaItemCount==0)0 else (c.currentMediaItemIndex+1).coerceIn(0,c.mediaItemCount);c.addMediaItem(at,track.toMediaItem());c.seekToDefaultPosition(at);c.prepare();c.play()}
        }
        fun likeMusic(track:Song){if(vm.signedIn.value){vm.toggleLike(track.videoId);status="Like updated"}else status="Connect YouTube Music to like songs."}
        fun downloadMusic(track:Song){runCatching{Downloads.enqueue(this@InboxActivity,track,null)}.onSuccess{status="Download requested"}.onFailure{status="Download unavailable"}}
        fun inviteRoom(){scope.launch{if(party.inParty)party.code?.let{draft=ListenTogether.inviteLink(it)}else{
            status="Creating listening room…";ListenTogether.createParty().onSuccess{code->draft=ListenTogether.inviteLink(code);status="Room ready. Send the invitation."}.onFailure{status="Could not create room."}
        }}}
        fun profileData(display:String,avatar:String,taste:String,now:String)=JSONObject().put("display",display).put("avatar",avatar).put("taste",taste).put("listening",now)
        LaunchedEffect(me){
            if(me.isBlank())return@LaunchedEffect
            lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED){
                try{
                    while(isActive){
                        try{inboxEvents(me).collect{connected=true;reconnectDelay=1500L;refresh++}}catch(e:CancellationException){throw e}catch(_:Exception){}
                        connected=false
                        delay(reconnectDelay+(0..500).random());reconnectDelay=(reconnectDelay*2).coerceAtMost(30000L)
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
                        val track=if(shareNow && song!=null && player.isPlaying)"track1|"+JSONObject().put("id",song.videoId).put("title",song.title.take(200)).put("artist",song.artist.take(150)) else ""
                        val info=JSONObject().put("listening",now).put("track",track)
                        runCatching{withContext(Dispatchers.IO){session.call("listening","",ThreadData(),extra=info)}}.onSuccess{lastTrack=now}
                    }
                    delay(55000)
                }while(shareNow)
            }
        }
        fun closePage(){
            if(busy)return
            when{
                profile->profile=false
                contactPage->contactPage=false
                mediaPage->mediaPage=false
                chatSearch->{chatSearch=false;chatQuery=""}
                peer!=""->{drafts[peer]=draft;peer="";activeContact="";draft="";forwardBody=null;thread=ThreadData(inboxData);refresh++}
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
                if(peer!="" && !profile)Box(Modifier.clickable{contactPage=true}){Portrait(peer,data.optString("peerAvatar"))}
                Column(Modifier.weight(1f)){
                    AnimatedContent(targetState=if(profile)"Your profile" else if(peer=="")"Whispers" else data.optString("peerDisplay").ifBlank{"@"+peer},label="header"){title->
                        Text(title,style=if(peer=="")MaterialTheme.typography.headlineMedium else MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                    }
                    if(me!="")Text(if(peer=="")"@"+me else if(data.optBoolean("typing"))"Typing…" else if(data.optBoolean("peerOnline"))"Online" else if(data.optLong("peerLastSeen")>0L)"Last seen "+inboxListTime(data.optLong("peerLastSeen")) else "@"+peer,
                        style=MaterialTheme.typography.labelMedium,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1)
                }
                if(peer=="" && !profile && me!=""){
                    IconButton(enabled=!busy,onClick={qrOpen=true}){Icon(Icons.Rounded.QrCode,"Friend QR")}
                    IconButton(enabled=!busy,onClick={addFriend=true}){Icon(Icons.Rounded.PersonAdd,"Add friend")}
                    Box(Modifier.clip(CircleShape).clickable(enabled=!busy && data.has("display")){profile=true}){Portrait(me,data.optString("avatar"))}
                }
                if(peer!="" && !profile){
                    IconButton(enabled=thread.key.isNotBlank()&&!thread.changed,onClick={inviteRoom()}){Icon(Icons.Rounded.Headphones,"Listen Together")}
                    Box{
                        IconButton(onClick={headerMenu=true}){Icon(Icons.Rounded.MoreVert,"Conversation options")}
                        DropdownMenu(expanded=headerMenu,onDismissRequest={headerMenu=false}){
                            DropdownMenuItem(text={Text("Contact profile")},onClick={headerMenu=false;contactPage=true})
                            DropdownMenuItem(text={Text("Search messages")},onClick={headerMenu=false;chatSearch=true;action("page",peer,extra=JSONObject().put("limit",500))})
                            DropdownMenuItem(text={Text("Shared media")},onClick={headerMenu=false;mediaPage=true;action("page",peer,extra=JSONObject().put("limit",500))})
                            val pinned=inboxValue("pin-"+peer)=="on"
                            DropdownMenuItem(text={Text(if(pinned)"Unpin chat" else "Pin chat")},onClick={headerMenu=false;if(pinned)inboxFile("pin-"+peer).delete() else inboxFile("pin-"+peer).writeText("on");prefVersion++})
                            val muted=data.optJSONObject("muted")?.optBoolean(peer)==true
                            DropdownMenuItem(text={Text(if(muted)"Unmute" else "Mute chat")},onClick={headerMenu=false;action("mute",peer,extra=JSONObject().put("muted",!muted))})
                            val chatLocked=inboxValue("lock-"+peer)=="on"
                            DropdownMenuItem(text={Text(if(chatLocked)"Unlock chat permanently" else "Lock chat")},onClick={headerMenu=false;val id=peer;contactGate{if(chatLocked)inboxFile("lock-"+id).delete()else inboxFile("lock-"+id).writeText("on");prefVersion++}})
                            listOf("background" to "Conversation background","verify" to "Verify contact","taste" to "Music compatibility","report" to "Report contact","block" to "Block contact").forEach{(key,label)->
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
                },{action("push","")},{status=it},{me=inboxValue("name");profile=false;name="";refresh++},{online,last->action("privacy","",extra=JSONObject().put("showOnline",online).put("showLastSeen",last))},{action("deleteAccount","")})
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
                    }.sortedWith(compareByDescending<String>{if(prefVersion>=0 && inboxValue("pin-"+it)=="on" && !requests)1 else 0}.thenByDescending{if(requests && links.optString(it)=="incoming")1 else 0}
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
                                val preview=if(inboxValue("lock-"+id)=="on")"Locked conversation" else summary.optString("preview").ifBlank{when{summary.optLong("Expires")>0L->"Timed message";at>0L->"Encrypted message";else->"Start chatting"}}
                                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).pointerInput(id,busy,data){
                                    var distance=0f
                                    detectHorizontalDragGestures(onDragStart={distance=0f},onDragEnd={if(!busy&&kotlin.math.abs(distance)>64.dp.toPx()){haptic.performHapticFeedback(HapticFeedbackType.LongPress);if(distance>0)openChat(id)else action("mute",id,extra=JSONObject().put("muted",data.optJSONObject("muted")?.optBoolean(id)!=true))}}){_,dx->distance+=dx}
                                }.clickable(enabled=!busy){
                                    openChat(id)
                                }.padding(horizontal=6.dp,vertical=12.dp).animateItem(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                                    Portrait(label,summary.optString("Avatar"),54)
                                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)){
                                        Text(label,style=MaterialTheme.typography.titleMedium,fontWeight=if(count>0)FontWeight.Bold else FontWeight.Medium,maxLines=1,overflow=TextOverflow.Ellipsis)
                                        Text((if(summary.optString("From")==me)"You: " else "")+preview,color=MaterialTheme.colorScheme.onSurfaceVariant,maxLines=1,overflow=TextOverflow.Ellipsis,style=MaterialTheme.typography.bodyMedium)
                                    }
                                    Column(horizontalAlignment=Alignment.End,verticalArrangement=Arrangement.spacedBy(5.dp)){
                                        if(inboxValue("pin-"+id)=="on")Icon(Icons.Rounded.PushPin,"Pinned",Modifier.size(14.dp))
                                        if(data.optJSONObject("muted")?.optBoolean(id)==true)Icon(Icons.Rounded.NotificationsOff,"Muted",Modifier.size(14.dp))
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
                    if(qrOpen)AlertDialog(onDismissRequest={qrOpen=false},title={Text("Your friend QR")},
                        text={Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(10.dp)){
                            QrCode("sonora://whispers/"+me,size=200.dp)
                            Text("@"+me)
                            TextButton(onClick={startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,"sonora://whispers/"+me),"Share Whispers profile"))}){Text("Share invite")}
                            TextButton(onClick={picking=true;qrPicker.launch("image/*")}){Text("Scan QR from image")}
                        }},confirmButton={TextButton(onClick={qrOpen=false}){Text("Done")}})
                    if(addFriend)AlertDialog(onDismissRequest={addFriend=false},title={Text("New conversation")},
                        text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Text("Enter your friend's exact Whispers username.")
                            TextButton(onClick={picking=true;qrPicker.launch("image/*")}){Text("Scan QR from image")}
                            OutlinedTextField(name,{name=it.lowercase().take(24)},label={Text("Username")},singleLine=true)
                        }},
                        confirmButton={Button(enabled=!busy && name.matches(Regex("[a-z][a-z0-9_]{2,23}")) && name!=me,onClick={action("request",name)}){Text("Send request")}},
                        dismissButton={TextButton(onClick={addFriend=false}){Text("Cancel")}})
                }
            }else if(thread.key.isEmpty()){
                Box(Modifier.weight(1f).fillMaxWidth(),contentAlignment=Alignment.Center){if(status.isBlank())CircularProgressIndicator() else TextButton(onClick={refresh++}){Text("Retry")}}
            }else{
                val available=!busy && !thread.changed
                val background=remember(peer,prefVersion){inboxValue("background-"+peer)}
                if(contactPage){
                    ContactPage(peer,data,thread.code,inboxValue("verified-"+peer)==thread.code&&thread.code.isNotEmpty(),{confirm="verify";contactPage=false},{mediaPage=true;contactPage=false;action("page",peer,extra=JSONObject().put("limit",500))},{inviteRoom();contactPage=false})
                }else if(mediaPage){
                    val media=thread.notes.filter{it.valid&&!it.deleted&&it.expires==0L&&inboxIsMedia(it.text)}
                    Text("Shared media",style=MaterialTheme.typography.titleLarge)
                    LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(8.dp)){
                        if(media.isEmpty())item{Text("No shared media yet",Modifier.padding(16.dp))}
                        items(media,key={it.identity}){n->Bubble(n,data.optLong("seen"),data.optLong("delivered"),{mediaPage=false;replyId=n.serverId;reply=inboxPreview(n.text)}, {emoji->action("react",peer,emoji,JSONObject().put("target",n.serverId))},{mediaPage=false;editNote=n;draft=n.text},{deleteNote=n},{forwardChoice=n},{id->mediaPage=false;jumpTarget=id},song?.videoId==inboxTrack(n.text)?.videoId && player.isPlaying,{playMusic(it)},{playMusic(it,true)},{likeMusic(it)},{downloadMusic(it)})}
                    }
                    if(data.optBoolean("more"))TextButton(onClick={action("page",peer,extra=JSONObject().put("limit",(thread.limit+50).coerceAtMost(500)))}){Text("Load older media")}
                }else{
                if(chatSearch)OutlinedTextField(chatQuery,{chatQuery=it},Modifier.fillMaxWidth(),placeholder={Text("Search this conversation")},singleLine=true,leadingIcon={Icon(Icons.Rounded.Search,null)},trailingIcon={IconButton(onClick={chatSearch=false;chatQuery=""}){Icon(Icons.Rounded.Close,"Close search")}})
                var showLyricPreview by remember{mutableStateOf(false)}
                var tone by remember{mutableIntStateOf(0)}
                var tools by remember{mutableStateOf(false)}
                if(thread.changed)Text("Contact key changed. Verify the code together before continuing.",color=MaterialTheme.colorScheme.error)
                if(data.optString("listening")!="")Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainer){
                    Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        val listening=inboxTrack(data.optString("listeningTrack"))
                        if(listening!=null)coil3.compose.AsyncImage(listening.thumbnailUrl,null,Modifier.size(42.dp).clip(MaterialTheme.shapes.small))
                        Column(Modifier.weight(1f)){Text("Now listening",style=MaterialTheme.typography.labelSmall);Text(data.optString("listening"),maxLines=1,overflow=TextOverflow.Ellipsis)}
                        if(listening!=null)FilledTonalIconButton(onClick={playMusic(listening)}){Icon(Icons.Rounded.PlayArrow,"Play the same song")}
                    }
                }
                if(confirm=="background")AlertDialog(onDismissRequest={confirm=""},title={Text("Conversation background")},text={Column{listOf("default" to "Sonora","midnight" to "Midnight","warm" to "Warm","cool" to "Cool").forEach{(key,label)->TextButton(onClick={inboxFile("background-"+peer).writeText(key);prefVersion++;confirm=""}){Text(label)}}}},confirmButton={TextButton(onClick={confirm=""}){Text("Done")}})
                if(confirm!="" && confirm!="background"){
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
                    AlertDialog(onDismissRequest={confirm=""},title={Text(when(confirm){"verify"->"Contact code";"taste"->"Music compatibility";else->confirm.replaceFirstChar{it.uppercase()}})},text={Column(Modifier.verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(8.dp)){
                            Text(description)
                            if(confirm=="verify"&&thread.code.isNotEmpty())Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){QrCode("sonora-whispers-key:"+thread.code,size=160.dp)}
                        }},
                        confirmButton={TextButton(enabled=!busy,onClick={
                            if(confirm=="verify" && thread.code.isNotEmpty()){if(thread.changed){inboxFile("peer-"+peer).writeText(thread.key);refresh++};inboxFile("verified-"+peer).writeText(thread.code);prefVersion++}
                            if(confirm=="block" || confirm=="report")action(confirm)
                            confirm=""
                        }){Text(if(confirm=="verify")"Codes match" else "OK")}},
                        dismissButton={TextButton(onClick={confirm=""}){Text("Cancel")}})
                }
                val listState=rememberLazyListState()
                val visibleNotes=if(chatSearch && chatQuery.isNotBlank())thread.notes.filter{!it.deleted&&(it.text.contains(chatQuery,true)||it.quote.contains(chatQuery,true))}else thread.notes
                LaunchedEffect(jumpTarget,visibleNotes.size,busy){if(jumpTarget.isNotBlank()&&!busy){val index=visibleNotes.indexOfFirst{it.serverId==jumpTarget};if(index>=0){listState.animateScrollToItem(index);jumpTarget=""}else if(data.optBoolean("more")&&thread.limit<500)action("page",peer,extra=JSONObject().put("limit",(thread.limit+50).coerceAtMost(500)))else{status="Original message is no longer available.";jumpTarget=""}}}
                val newest=thread.notes.firstOrNull()?.identity
                LaunchedEffect(newest){if(listState.firstVisibleItemIndex<2 || thread.notes.firstOrNull()?.mine==true){if(visibleNotes.isNotEmpty())listState.animateScrollToItem(0)}}
                Box(Modifier.weight(1f).fillMaxWidth().clip(MaterialTheme.shapes.large).background(whisperBackground(background))){
                LazyColumn(Modifier.fillMaxSize(),state=listState,reverseLayout=true,contentPadding=PaddingValues(vertical=8.dp),verticalArrangement=Arrangement.spacedBy(5.dp)){
                    if(visibleNotes.isEmpty())item{Text(if(chatSearch)"No matching messages" else "Say hello!",Modifier.fillMaxWidth().padding(30.dp),textAlign=androidx.compose.ui.text.style.TextAlign.Center,color=MaterialTheme.colorScheme.onSurfaceVariant)}
                    itemsIndexed(visibleNotes,key={_,it->it.identity}){index,note->
                        Column(Modifier.animateItem()){
                            val older=visibleNotes.getOrNull(index+1)
                            if(note.at>0 && (older==null || inboxDay(note.at)!=inboxDay(older.at)))Box(Modifier.fillMaxWidth().padding(vertical=10.dp),contentAlignment=Alignment.Center){
                                Surface(shape=CircleShape,color=MaterialTheme.colorScheme.surfaceContainer){Text(inboxDay(note.at),Modifier.padding(horizontal=12.dp,vertical=5.dp),style=MaterialTheme.typography.labelSmall)}
                            }
                            Bubble(note,data.optLong("seen"),data.optLong("delivered"),
                                {replyId=note.serverId;reply=if(note.expires>0L)"Timed message" else inboxPreview(note.text);editNote=null},
                                {emoji->action("react",peer,emoji,JSONObject().put("target",note.serverId))},
                                {editNote=note;draft=note.text;reply="";replyId=""},
                                {deleteNote=note},{forwardChoice=note},{id->chatQuery="";jumpTarget=id},
                                song?.videoId==inboxTrack(note.text)?.videoId&&player.isPlaying,{playMusic(it)},{playMusic(it,true)},{likeMusic(it)},{downloadMusic(it)})

                        }
                    }
                    if(data.optBoolean("more"))item{TextButton(enabled=!busy,onClick={action("page",peer,extra=JSONObject().put("limit",(thread.limit+50).coerceAtMost(500)))},modifier=Modifier.fillMaxWidth()){Text("Load older messages")}}
                }
                if(listState.firstVisibleItemIndex>2)SmallFloatingActionButton(onClick={scope.launch{listState.animateScrollToItem(0)}},modifier=Modifier.align(Alignment.BottomEnd).padding(8.dp)){Icon(Icons.Rounded.KeyboardArrowDown,"Latest message")}
                }
                AnimatedVisibility(visible=data.optBoolean("typing")){TypingDots(peer)}
                if(reply!="")Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainerHigh){
                    Row(Modifier.fillMaxWidth().padding(start=12.dp),verticalAlignment=Alignment.CenterVertically){
                        Column(Modifier.weight(1f)){Text("Replying to message",style=MaterialTheme.typography.labelSmall);Text(reply,maxLines=1,overflow=TextOverflow.Ellipsis)}
                        IconButton(onClick={reply="";replyId=""}){Icon(Icons.Rounded.Close,"Cancel reply")}
                    }
                }
                failedSends[peer]?.let{failed->Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.errorContainer){Row(Modifier.fillMaxWidth().padding(start=8.dp),verticalAlignment=Alignment.CenterVertically){Text(if(busy)"Sending…" else "Message failed",Modifier.weight(1f),style=MaterialTheme.typography.labelMedium);TextButton(enabled=available,onClick={action("send",peer,failed.first,ttlOverride=failed.second)}){Text("Retry")};IconButton(onClick={failedSends.remove(peer)}){Icon(Icons.Rounded.Close,"Dismiss failed message")}}}}
                if(editNote!=null)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Editing message",Modifier.weight(1f),style=MaterialTheme.typography.labelMedium);IconButton(onClick={editNote=null;draft=""}){Icon(Icons.Rounded.Close,"Cancel edit")}}
                if(forwardBody!=null)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){Text("Forwarding · "+inboxPreview(forwardBody!!),Modifier.weight(1f),maxLines=1,overflow=TextOverflow.Ellipsis);IconButton(onClick={forwardBody=null}){Icon(Icons.Rounded.Close,"Cancel forward")}}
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
                        AttachmentTile(Modifier.weight(1f),Icons.Rounded.Group,"Room",available){inviteRoom();tools=false}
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
                    FilledIconButton(enabled=available && (draft.isNotBlank()||forwardBody!=null),onClick={val editing=editNote;val forwarded=forwardBody;when{editing!=null->action("edit",peer,if(editing.replyId.isNotBlank()||editing.forwarded)inboxWrap(draft,editing.replyId,editing.quote,editing.forwarded)else draft,JSONObject().put("target",editing.serverId));forwarded!=null->action("send",peer,inboxWrap(forwarded,forwarded=true));else->send(draft)}},colors=IconButtonDefaults.filledIconButtonColors(containerColor=WhisperAccent,contentColor=Color.White)){Icon(Icons.Rounded.Send,"Send message")}
                }
                }
                deleteNote?.let{n->AlertDialog(onDismissRequest={deleteNote=null},title={Text("Delete message?")},text={Text("Remove this message from both live conversations. Previously saved copies may remain.")},confirmButton={TextButton(enabled=!busy,onClick={action("deleteMessage",peer,extra=JSONObject().put("target",n.serverId))}){Text("Delete")}},dismissButton={TextButton(onClick={deleteNote=null}){Text("Cancel")}})}
                forwardChoice?.let{n->val links=data.optJSONObject("links")?:JSONObject();AlertDialog(onDismissRequest={forwardChoice=null},title={Text("Forward to…")},text={Column(Modifier.heightIn(max=300.dp).verticalScroll(rememberScrollState())){links.keys().asSequence().filter{links.optString(it)=="friend"}.sorted().forEach{id->TextButton(onClick={forwardChoice=null;if(id==peer)forwardBody=n.text else openChat(id,n.text)}){Text("@"+id)}}}},confirmButton={TextButton(onClick={forwardChoice=null}){Text("Cancel")}})}
            }
        }
    }

    @Composable private fun Profile(me:String,data:JSONObject,native:Boolean,suggestions:String,share:Boolean,changeShare:(Boolean)->Unit,
        update:(String,String,String)->Unit,toggle:()->Unit,legacy:()->Unit,message:(String)->Unit,done:()->Unit,privacy:(Boolean,Boolean)->Unit,deleteAccount:()->Unit){
        var display by remember{mutableStateOf(data.optString("display"))}
        var avatar by remember{mutableStateOf(data.optString("avatar"))}
        var taste by remember{mutableStateOf(data.optString("taste"))}
        var pass by remember{mutableStateOf("")}
        var history by remember{mutableStateOf("")}
        var working by remember{mutableStateOf(false)}
        var danger by remember{mutableStateOf(false)}
        var deleteText by remember{mutableStateOf("")}
        var exportWarning by remember{mutableStateOf(false)}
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
        val export=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")){uri->picking=false;if(uri!=null)scope.launch{working=true;runCatching{withContext(Dispatchers.IO){session.export(uri)}}.onSuccess{message("Readable export saved.")}.onFailure{message("Export failed.")};working=false}}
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
                        Icon(Icons.Rounded.Visibility,null)
                        Column(Modifier.weight(1f)){Text("Online status",style=MaterialTheme.typography.titleSmall);Text("Let friends see when you are active",style=MaterialTheme.typography.bodySmall)}
                        Switch(data.optBoolean("showOnline"),{privacy(it,data.optBoolean("showLastSeen"))})
                    }
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
                        Icon(Icons.Rounded.Schedule,null)
                        Column(Modifier.weight(1f)){Text("Last seen",style=MaterialTheme.typography.titleSmall);Text("Share your last active time",style=MaterialTheme.typography.bodySmall)}
                        Switch(data.optBoolean("showLastSeen"),{privacy(data.optBoolean("showOnline"),it)})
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
            if(me!=""){
                WhisperPanel{
                    Text("Your data",style=MaterialTheme.typography.titleMedium)
                    OutlinedButton(enabled=!working,onClick={exportWarning=true},modifier=Modifier.fillMaxWidth()){Text("Export readable messages")}
                    TextButton(onClick={danger=true},modifier=Modifier.fillMaxWidth()){Text("Delete Whispers account",color=MaterialTheme.colorScheme.error)}
                }
            }
            if(exportWarning)AlertDialog(onDismissRequest={exportWarning=false},title={Text("Export readable data?")},text={Text("This file will be unencrypted. It includes your profile, friends and recent permanent verified text messages, excluding voice notes and timed messages.")},confirmButton={TextButton(onClick={exportWarning=false;picking=true;export.launch("whispers-export.json")}){Text("Export")}},dismissButton={TextButton(onClick={exportWarning=false}){Text("Cancel")}})
            if(danger)AlertDialog(onDismissRequest={danger=false},title={Text("Delete your account permanently?")},text={Column(verticalArrangement=Arrangement.spacedBy(8.dp)){Text("Your Whispers profile, friendships, live conversations and attachments will be deleted. Copies and backups already saved elsewhere may remain. Your Sonora music library is unaffected.");OutlinedTextField(deleteText,{deleteText=it},label={Text("Type DELETE to confirm")},singleLine=true)}},confirmButton={TextButton(enabled=deleteText=="DELETE",onClick={danger=false;deleteAccount()}){Text("Delete account",color=MaterialTheme.colorScheme.error)}},dismissButton={TextButton(onClick={danger=false}){Text("Cancel")}})
        }
    }
    private fun readWhisperQr(uri:Uri):String{
        val opts=android.graphics.BitmapFactory.Options().apply{inJustDecodeBounds=true}
        contentResolver.openInputStream(uri)!!.use{android.graphics.BitmapFactory.decodeStream(it,null,opts)}
        require(opts.outWidth>0&&opts.outHeight>0)
        opts.inSampleSize=(maxOf(opts.outWidth,opts.outHeight)/1600).coerceAtLeast(1);opts.inJustDecodeBounds=false
        val bmp=contentResolver.openInputStream(uri)!!.use{android.graphics.BitmapFactory.decodeStream(it,null,opts)}!!
        try{
            val pixels=IntArray(bmp.width*bmp.height);bmp.getPixels(pixels,0,bmp.width,0,0,bmp.width,bmp.height)
            val source=com.google.zxing.RGBLuminanceSource(bmp.width,bmp.height,pixels)
            val decoded=com.google.zxing.qrcode.QRCodeReader().decode(com.google.zxing.BinaryBitmap(com.google.zxing.common.HybridBinarizer(source))).text
            val link=Uri.parse(decoded);require(link.scheme=="sonora"&&link.host=="whispers")
            return link.lastPathSegment!!.also{require(it.matches(Regex("[a-z][a-z0-9_]{2,23}")))}
        }finally{bmp.recycle()}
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

@Composable private fun whisperBackground(mode:String):Color {
    val base=MaterialTheme.colorScheme.background
    val tint=when(mode){"midnight"->Color(0xff303952);"warm"->Color(0xff8f5b46);"cool"->Color(0xff236b71);else->base}
    return androidx.compose.ui.graphics.lerp(base,tint,if(mode=="default"||mode.isEmpty())0f else .15f)
}
private fun inboxIsMedia(text:String):Boolean=text.startsWith("track1|")||text.startsWith("lyrics1|")||text.startsWith("voice1|")||text.contains("https://music.youtube.com/")||text.contains("https://youtu.be/")
@Composable private fun TypingDots(peer:String){
    val anim=rememberInfiniteTransition(label="typing")
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(4.dp),modifier=Modifier.padding(6.dp)){
        for(i in 0..2){
            val alpha by anim.animateFloat(initialValue=.25f,targetValue=1f,animationSpec=infiniteRepeatable(tween(500,delayMillis=i*110),RepeatMode.Reverse),label="dot")
            Box(Modifier.size(7.dp).alpha(alpha).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        }
        Text("  "+peer+" is typing",style=MaterialTheme.typography.labelSmall,color=MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
@Composable private fun ContactPage(peer:String,data:JSONObject,code:String,verified:Boolean,verify:()->Unit,media:()->Unit,room:()->Unit){
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(vertical=12.dp),verticalArrangement=Arrangement.spacedBy(14.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Portrait(data.optString("peerDisplay").ifBlank{peer},data.optString("peerAvatar"),112)
        Text(data.optString("peerDisplay").ifBlank{"@"+peer},style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)
        Text("@"+peer,color=MaterialTheme.colorScheme.onSurfaceVariant)
        WhisperPanel{
            Text(if(verified)"Contact code verified" else "Verify your contact code",style=MaterialTheme.typography.titleMedium)
            Text("Compare the code over a trusted channel before sharing private information.",style=MaterialTheme.typography.bodySmall)
            OutlinedButton(enabled=code.isNotEmpty(),onClick=verify,modifier=Modifier.fillMaxWidth()){Text("View verification code")}
        }
        WhisperPanel{
            Text("Music together",style=MaterialTheme.typography.titleMedium)
            if(data.optString("peerTaste").isNotBlank())Text(data.optString("peerTaste"),style=MaterialTheme.typography.bodyMedium)
            Button(onClick=media,modifier=Modifier.fillMaxWidth()){Text("Shared media")}
            OutlinedButton(onClick=room,modifier=Modifier.fillMaxWidth()){Text("Listen Together")}
        }
    }
}
