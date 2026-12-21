package moe.susil.sonora

import android.content.Context
import android.net.Uri
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import okhttp3.*
import org.json.*

private val liveClient by lazy { OkHttpClient.Builder().followRedirects(false).followSslRedirects(false).pingInterval(30,TimeUnit.SECONDS).build() }
internal fun Context.inboxEvents(name:String)=callbackFlow<Unit> {
    val origin=BuildConfig.LISTEN_TOGETHER_SERVER.trimEnd('/')
    require(origin.startsWith("https://"))
    val request=Request.Builder().url(origin+"/api/inbox/live")
        .header("X-Sonora-User",name).header("X-Sonora-Inbox",inboxValue("token")).build()
    val socket=liveClient.newWebSocket(request,object:WebSocketListener(){
        override fun onMessage(webSocket:WebSocket,text:String){trySend(Unit)}
        override fun onFailure(webSocket:WebSocket,t:Throwable,response:Response?){close()}
        override fun onClosed(webSocket:WebSocket,code:Int,reason:String){close()}
        override fun onClosing(webSocket:WebSocket,code:Int,reason:String){webSocket.close(1000,null);close()}
    })
    awaitClose {socket.cancel()}
}.conflate()

internal data class Note(val mine:Boolean,val text:String,val at:Long,val expires:Long,val valid:Boolean,val identity:String,val serverId:String="",val edited:Boolean=false,val deleted:Boolean=false,val reactions:Map<String,String> = emptyMap(),val replyId:String="",val quote:String="",val forwarded:Boolean=false)
internal data class ThreadData(val data:JSONObject=JSONObject(),val notes:List<Note> = emptyList(),val changed:Boolean=false,val code:String="",val limit:Int=50){
    val links get()=data.optJSONObject("links")?:JSONObject()
    val key get()=data.optString("key")
}

internal class WhisperSession(val context:Context){
    private val keys by lazy { InboxKeys() }
    private val cache=mutableMapOf<String,String>()
    private data class Pending(val peer:String,val text:String,val ttl:Int,val key:String,val id:String,val body:String)
    private var pending:Pending?=null
    private fun decrypt(me:String,peer:String,key:String,body:String):String {
        // Cache entries are scoped to the verified conversation and contact key.
        if(body.length>12000)return keys.open(me,peer,key,body)
        if(cache.size>=200)cache.clear()
        return cache.getOrPut(me+"|"+peer+"|"+key+"|"+body){keys.open(me,peer,key,body)}
    }
    private fun save(id:String,value:String)=context.inboxFile(id).writeText(value)
    private fun value(id:String)=context.inboxValue(id)
    private fun request(action:String,peer:String)=JSONObject().put("action",action).put("name",value("name")).put("peer",peer)
    fun typing(peer:String){context.inboxPost(request("typing",peer))}
    @Synchronized
    fun call(action:String,target:String,current:ThreadData,text:String="",ttl:Int=0,extra:JSONObject=JSONObject()):ThreadData{
        val peer=if(action=="register") "" else target
        val q=request(action,peer)
        for(k in extra.keys()) q.put(k,extra.get(k))
        val me=if(action=="register") target else value("name")
        if(action=="register"){
            if(value("token").isEmpty())save("token",randomHex())
            q.put("name",me).put("key",keys.id)
        }
        if(action=="send"){
            check(!current.changed && current.key.isNotEmpty() && current.key==value("peer-"+peer))
            val send=pending?.takeIf{it.peer==peer && it.text==text && it.ttl==ttl && it.key==current.key}
                ?: Pending(peer,text,ttl,current.key,randomHex(),keys.seal(me,peer,current.key,text)).also {pending=it}
            q.put("body",send.body).put("ttl",ttl).put("id",send.id).put("key",send.key)
        }
        if(peer.isEmpty())q.put("summary",true) else {q.put("threadOnly",true);if(!q.has("limit"))q.put("limit",current.limit)}
        if(action=="edit" || action=="react" || action=="deleteMessage"){
            check(!current.changed && current.key.isNotBlank() && current.key==value("peer-"+peer))
            q.put("key",current.key)
            if(action!="deleteMessage")q.put("body",if(action=="react" && text.isEmpty())"" else keys.seal(me,peer,current.key,text))
        }
        if(action=="sync" && peer.isNotBlank()){
            q.put("seen",current.notes.firstOrNull{!it.mine && it.valid}?.at?:0)
            if(!current.changed && q.optInt("limit")==current.limit){q.put("revision",current.data.optString("revision"));q.put("after",current.notes.firstOrNull()?.serverId.orEmpty())}
        }
        if(action=="device") q.put("push",text)
        if(action=="push") q.put("topic","")
        val data=if(action=="send")sendWithRetry(q) else context.inboxPost(q)
        if(action=="send")pending=null
        if(action=="deleteAccount" && data.optBoolean("deleted")){
            context.noBackupFilesDir.listFiles()?.filter{it.name.startsWith("whispers-")}?.forEach{it.delete()}
            val ks=java.security.KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
            runCatching{ks.deleteEntry("sonora.inbox.box");ks.deleteEntry("sonora.inbox.sign")};cache.clear();pending=null
            return ThreadData(data)
        }
        if(action=="register")save("name",me)
        if(action=="device")save("native",if(text.isBlank())"off" else "on")
        if(action=="push")save("alerts","")
        val key=data.optString("key")
        if(key.isBlank()){
            val summaries=data.optJSONObject("conversations")
            if(summaries!=null)for(id in summaries.keys()){
                if(!id.matches(Regex("[a-z][a-z0-9_]{2,23}")))continue
                val row=summaries.optJSONObject(id)?:continue
                val envelope=row.optString("Body")
                val contactKey=row.optString("Key")
                if(envelope.isNotBlank() && contactKey.isNotBlank() && value("peer-"+id)==contactKey){
                    val clear=runCatching{decrypt(me,id,contactKey,envelope)}.getOrNull()
                    if(clear!=null)row.put("preview",inboxPreview(clear))
                }
                row.remove("Body");row.remove("Key")
            }
            if(cache.size>200)cache.clear()
            return ThreadData(data)
        }
        require(peer.matches(Regex("[a-z][a-z0-9_]{2,23}")))
        val pin="peer-"+peer
        if(value(pin).isEmpty())save(pin,key)
        val code=fingerprint(keys.id,key)
        if(value(pin)!=key)return ThreadData(data,changed=true,code=code)
        val limit=data.optInt("limit",q.optInt("limit",50))
        if(data.optBoolean("unchanged") && current.key==key)return ThreadData(data,current.notes,false,code,limit)
        val mail=data.optJSONArray("mail")?:JSONArray()
        val notes=mutableListOf<Note>()
        for(i in 0 until mail.length()){
            val row=mail.getJSONObject(i)
            val body=row.getString("Body")
            val expiry=row.optLong("Expires")
            if(expiry>0 && expiry<=System.currentTimeMillis())continue
            val from=row.optString("From")
            val deleted=row.optBoolean("Deleted")
            val id=row.optString("ID").ifBlank{inboxLegacyId(from,row.optString("To"),row.optLong("At"),body)}
            val clear=if(deleted)null else runCatching{
                require(body.startsWith("1."+from+"."))
                decrypt(me,peer,key,body)
            }.getOrNull()
            val parsed=clear?.let{inboxPayload(it)}
            val reactions=mutableMapOf<String,String>()
            val rawReactions=row.optJSONObject("Reactions")
            if(!deleted && rawReactions!=null)for(actor in rawReactions.keys()){
                if(actor!=me && actor!=peer)continue
                val encrypted=rawReactions.optString(actor)
                val emoji=runCatching{require(encrypted.startsWith("1."+actor+"."));decrypt(me,peer,key,encrypted)}.getOrNull()
                if(emoji!=null && emoji in inboxEmojis)reactions[actor]=emoji
            }
            notes.add(Note(from==me,if(deleted)"Message deleted" else parsed?.text?:"Could not verify this message",row.optLong("At"),expiry,clear!=null||deleted,id+"-"+from,id,row.optLong("Edited")>0L&&!deleted,deleted,reactions,parsed?.replyId.orEmpty(),parsed?.quote.orEmpty(),parsed?.forwarded==true))
        }
        if(cache.size>200)cache.clear()
        val merged=if(data.optBoolean("delta"))(notes.reversed()+current.notes).distinctBy{it.identity}.take(limit) else notes.reversed()
        return ThreadData(data,merged,false,code,limit)
    }
    private fun sendWithRetry(q:JSONObject):JSONObject {
        for(attempt in 0..1){
            try{return context.inboxPost(q)}catch(e:Exception){
                val retry=e is java.io.IOException || (e is InboxHttpError && e.code in listOf(500,502,504))
                if(!retry || attempt==1)throw e
                Thread.sleep(500L)
            }
        }
        error("Send failed")
    }
    @Synchronized
    fun backup(uri:Uri,pass:String,restore:Boolean){
        val resolver=context.contentResolver
        if(restore){
            check(value("name").isEmpty())
            val raw=resolver.openInputStream(uri)!!.use {input->
                val out=java.io.ByteArrayOutputStream()
                val buf=ByteArray(8192)
                while(true){val n=input.read(buf);if(n<0)break;require(out.size()+n<16000000);out.write(buf,0,n)}
                out.toByteArray()
            }
            val doc=JSONObject(String(archive(raw,pass,true),Charsets.UTF_8))
            require(doc.getString("origin")==BuildConfig.LISTEN_TOGETHER_SERVER)
            val me=doc.getString("name")
            require(me.matches(Regex("[a-z][a-z0-9_]{2,23}")))
            val savedPending=value("pending").split("|")
            val next=if(savedPending.size==2 && savedPending[0]==me && savedPending[1].matches(Regex("[a-f0-9]{64}")))savedPending[1] else randomHex()
            save("pending",me+"|"+next)
            val restored=runCatching{context.inboxPost(JSONObject().put("name",me).put("action","sync"),next)}.isSuccess
            if(!restored)context.inboxPost(JSONObject().put("name",me).put("action","recover").put("key",keys.id).put("body",next),doc.getString("token"))
            save("token",next);save("name",me)
            for(id in doc.getJSONObject("pins").keys())if(id.matches(Regex("[a-z][a-z0-9_]{2,23}")))save("peer-"+id,doc.getJSONObject("pins").getString(id))
            // Keep the recovered text archive encrypted at rest.
            context.inboxFile("archive").writeBytes(raw)
            context.inboxFile("pending").delete()
        }else{
            val doc=JSONObject().put("origin",BuildConfig.LISTEN_TOGETHER_SERVER).put("name",value("name")).put("token",value("token"))
            val pins=JSONObject()
            val messages=JSONObject()
            val links=call("sync","",ThreadData()).links
            for(id in links.keys())if(links.optString(id)=="friend"){
                val conversation=call("sync",id,ThreadData(limit=500))
                check(!conversation.changed)
                pins.put(id,value("peer-"+id))
                val lines=JSONArray()
                for(n in conversation.notes.asReversed())if(n.valid && !n.deleted && n.expires==0L && n.text.length<=5000)
                    lines.put((if(n.mine)"You" else "@"+id)+" · "+n.text)
                messages.put(id,lines)
            }
            val data=doc.put("pins",pins).put("messages",messages).toString().toByteArray()
            require(data.size<15999000)
            resolver.openOutputStream(uri,"wt")!!.use {it.write(archive(data,pass,false))}
        }
    }
    @Synchronized
    fun export(uri:Uri){
        val me=value("name")
        val root=call("sync","",ThreadData()).data
        val conversations=JSONObject()
        val links=root.optJSONObject("links")?:JSONObject()
        for(id in links.keys())if(links.optString(id)=="friend"){
            val t=call("sync",id,ThreadData(limit=500))
            check(!t.changed)
            val entries=JSONArray()
            for(n in t.notes.asReversed())if(n.valid && !n.deleted && n.expires==0L && n.text.length<=5000)
                entries.put(JSONObject().put("from",if(n.mine)me else id).put("time",n.at).put("text",n.text))
            conversations.put(id,entries)
        }
        val output=JSONObject().put("username",me).put("displayName",root.optString("display")).put("friends",links).put("conversations",conversations)
        context.contentResolver.openOutputStream(uri,"wt")!!.use{it.write(output.toString(2).toByteArray())}
    }
    fun history(pass:String):String{
        val doc=JSONObject(String(archive(context.inboxFile("archive").readBytes(),pass,true),Charsets.UTF_8)).getJSONObject("messages")
        return doc.keys().asSequence().joinToString("\n\n"){id->"@"+id+"\n"+doc.getJSONArray(id).let {a->(0 until a.length()).joinToString("\n"){a.getString(it)}}}
    }
}

internal val inboxEmojis=listOf("❤️","👍","🔥","😂","🎵","😍")
internal data class InboxPayload(val text:String,val replyId:String="",val quote:String="",val forwarded:Boolean=false)
internal fun inboxPayload(text:String):InboxPayload=if(text.startsWith("chat2|"))runCatching{
    val j=JSONObject(text.removePrefix("chat2|"));InboxPayload(j.getString("text"),j.optString("reply").take(64),j.optString("quote").take(110),j.optBoolean("forwarded"))
}.getOrDefault(InboxPayload(text)) else InboxPayload(text)
internal fun inboxWrap(text:String,replyId:String="",quote:String="",forwarded:Boolean=false):String="chat2|"+JSONObject().put("text",text).put("reply",replyId).put("quote",quote.take(110)).put("forwarded",forwarded)
private fun inboxLegacyId(from:String,to:String,at:Long,body:String):String=java.security.MessageDigest.getInstance("SHA-256").digest((from+"|"+to+"|"+at+"|"+body).toByteArray()).joinToString(""){"%02x".format(it)}
internal fun inboxPreview(raw:String):String {val text=inboxPayload(raw).text;return when{
    text.startsWith("voice1|")->"Voice message"
    text.startsWith("lyrics1|")->"Lyrics card"
    text.startsWith("track1|")->runCatching{ "♫ "+JSONObject(text.removePrefix("track1|")).getString("title") }.getOrDefault("Music card")
    else->text.replace('\n',' ').take(110)
}

}
