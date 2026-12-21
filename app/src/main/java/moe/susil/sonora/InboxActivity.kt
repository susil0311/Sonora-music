package moe.susil.sonora

import android.content.Intent
import android.os.Bundle
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.*
import org.json.JSONObject
import java.io.File
import java.net.URL
import java.security.*
import java.security.spec.*
import javax.crypto.*
import javax.crypto.spec.*
import javax.net.ssl.HttpsURLConnection

private fun encode(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
private fun decode(s: String) = Base64.decode(s, Base64.DEFAULT)
private fun randomHex() = ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
private fun publicKey(s: String) = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(decode(s)))
private fun rsa(mode: Int, key: Key, bytes: ByteArray) =
    Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding").run {
        init(mode, key, OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT))
        doFinal(bytes)
    }

private class InboxKeys {
    private val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
    private fun pair(alias: String, signing: Boolean): KeyPair {
        if (ks.containsAlias(alias)) return KeyPair(ks.getCertificate(alias).publicKey, ks.getKey(alias,null) as PrivateKey)
        val spec = KeyGenParameterSpec.Builder(alias, if (signing) KeyProperties.PURPOSE_SIGN else KeyProperties.PURPOSE_DECRYPT)
            .setKeySize(2048).setDigests("SHA-256","SHA-1")
        if (signing) spec.setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
        else spec.setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_RSA_OAEP)
        return KeyPairGenerator.getInstance("RSA","AndroidKeyStore").run { initialize(spec.build()); generateKeyPair() }
    }
    private val box = pair("sonora.inbox.box",false)
    private val signer = pair("sonora.inbox.sign",true)
    val id = encode(box.public.encoded)+"."+encode(signer.public.encoded)
    fun seal(me:String, peer:String, key:String, text:String):String {
        val aes = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE,aes)
        val body = listOf("1", me, peer, encode(c.iv), encode(rsa(Cipher.ENCRYPT_MODE,publicKey(id.substringBefore('.')),aes.encoded)),
            encode(rsa(Cipher.ENCRYPT_MODE,publicKey(key.substringBefore('.')),aes.encoded)),encode(c.doFinal(text.toByteArray()))).joinToString(".")
        val signature = Signature.getInstance("SHA256withRSA").run { initSign(signer.private);update(body.toByteArray());sign() }
        return body+"."+encode(signature)
    }
    fun open(me:String,peer:String,key:String,body:String):String {
        val a=body.split('.')
        require(a.size==8 && a[0]=="1")
        val mine=a[1]==me
        require(if(mine) a[2]==peer else a[1]==peer && a[2]==me)
        val pub=publicKey((if(mine) id else key).substringAfter('.'))
        require(Signature.getInstance("SHA256withRSA").run {
            initVerify(pub);update(body.substringBeforeLast('.').toByteArray());verify(decode(a[7]))
        })
        val aes=rsa(Cipher.DECRYPT_MODE,box.private,decode(a[if(mine) 4 else 5]))
        return Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE,SecretKeySpec(aes,"AES"),GCMParameterSpec(128,decode(a[3])))
            String(doFinal(decode(a[6])),Charsets.UTF_8)
        }
    }
}

private data class Letter(val mine:Boolean,val text:String)
private data class Snapshot(val links:Map<String,String>,val letters:List<Letter>,val key:String)

class InboxActivity : ComponentActivity() {
    private val keys by lazy { InboxKeys() }
    private val cache = mutableMapOf<String,String>()
    private fun saved(name:String)=File(noBackupFilesDir,"whispers-"+name)
    private fun secret(name:String):String {
        val file=saved(name)
        if(!file.exists()) file.writeText(randomHex())
        return file.readText()
    }
    private fun call(action:String,me:String,peer:String,peerKey:String,text:String):Snapshot {
        require(me.matches(Regex("[a-z][a-z0-9_]{2,23}")))
        val q=JSONObject().put("action",action).put("name",me).put("peer",peer)
        if(action=="register") q.put("key",keys.id)
        if(action=="push") q.put("topic",text)
        if(action=="send") q.put("body",keys.seal(me,peer,peerKey,text))
        val url=URL(BuildConfig.LISTEN_TOGETHER_SERVER.trimEnd('/')+"/api/inbox")
        val conn=url.openConnection() as HttpsURLConnection
        val data=try {
            conn.apply {
                instanceFollowRedirects=false
                connectTimeout=8000
                readTimeout=10000
                requestMethod="POST"
                doOutput=true
                setRequestProperty("Content-Type","application/json")
                setRequestProperty("X-Sonora-Inbox",secret("token"))
            }
            conn.outputStream.use { it.write(q.toString().toByteArray()) }
            check(conn.responseCode==200) {
                when(conn.responseCode) {
                    503 -> "Inbox is disabled on this server."
                    403 -> "Username unavailable or access denied."
                    404 -> "User or inbox service unavailable."
                    429 -> "Please try again later."
                    else -> "Could not complete the request."
                }
            }
            JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
        } finally { conn.disconnect() }
        if(action=="register") saved("name").writeText(me)
        if(action=="push") saved("alerts").writeText(text)
        val links=data.getJSONObject("links")
        val key=data.optString("key")
        val mail=data.optJSONArray("mail")
        val letters=mutableListOf<Letter>()
        if(key.isNotEmpty()) {
            require(peer.matches(Regex("[a-z][a-z0-9_]{2,23}")))
            val pin=saved("peer-"+peer)
            if(!pin.exists()) pin.writeText(key)
            check(pin.readText()==key) { "Contact key changed. Sending paused." }
            for(i in 0 until (mail?.length() ?: 0)) {
                val body=mail!!.getJSONObject(i).getString("Body")
                val clear=cache.getOrPut(body) { runCatching { keys.open(me,peer,key,body) }.getOrDefault("Message could not be verified") }
                letters.add(Letter(body.startsWith("1."+me+"."),clear))
            }
            if(cache.size>200) cache.clear()
        }
        return Snapshot(links.keys().asSequence().associateWith { links.getString(it) },letters.reversed(),key)
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        val shared=if(intent.action==Intent.ACTION_SEND) intent.getCharSequenceExtra(Intent.EXTRA_TEXT)?.toString().orEmpty().take(1800) else ""
        setContent {
            MaterialTheme(colorScheme=if(isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { Inbox(shared) }
            }
        }
    }

    @Composable private fun Inbox(shared:String) {
        var me by remember { mutableStateOf(saved("name").takeIf { it.exists() }?.readText().orEmpty()) }
        var peer by remember { mutableStateOf("") }
        var name by remember { mutableStateOf("") }
        var draft by remember { mutableStateOf(shared) }
        var result by remember { mutableStateOf(Snapshot(emptyMap(),emptyList(),"")) }
        var busy by remember { mutableStateOf(false) }
        var error by remember { mutableStateOf("") }
        var alerts by remember { mutableStateOf(saved("alerts").takeIf { it.exists() }?.readText().orEmpty()) }
        val scope=rememberCoroutineScope()
        val uri=LocalUriHandler.current
        fun runAction(action:String,target:String=peer,body:String="") {
            if(busy) return
            val user=me.ifEmpty { name }
            val key=result.key
            busy=true
            error=""
            scope.launch {
                try {
                    val next=withContext(Dispatchers.IO) { call(action,user,target,key,body) }
                    me=user
                    result=next
                    if(action=="send" && draft==body) draft=""
                    if(action=="push") alerts=body
                    if(action=="request" && name==target) name=""
                    if(peer!="" && next.key.isEmpty()) { peer=""; draft="" }
                } catch(e:Exception) {
                    error=if(e is IllegalStateException) e.message.orEmpty() else "Could not sync. Check your connection and try again."
                    if(error.startsWith("Contact key")) result=result.copy(key="")
                } finally { busy=false }
            }
        }
        LaunchedEffect(me,peer) {
            if(me.isNotBlank()) this@InboxActivity.lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) {
                while(isActive) {
                    runAction("sync")
                    delay(6000)
                }
            }
        }
        fun back() {
            if(peer.isEmpty()) finish()
            else if(!busy) { peer="";result=result.copy(letters=emptyList(),key="");draft="" }
        }
        BackHandler { back() }
        Column(Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Text(if(peer=="") "Whispers" else "@"+peer,Modifier.weight(1f),style=MaterialTheme.typography.headlineMedium)
                TextButton(onClick={back()}) {Text(if(peer=="") "Close" else "Back")}
            }
            if(error!="") Text(error,color=MaterialTheme.colorScheme.error)
            if(peer=="") {
                LazyColumn(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(10.dp)) {
                    item {
                        if(me=="") Text("Create a device-only profile. Your username is visible to contacts. Clearing app data loses access. The server keeps the last 100 encrypted messages per friendship and sees participants.")
                        else Text("@"+me,style=MaterialTheme.typography.titleLarge)
                        if(shared!="" && draft!="") Text("Choose a friend to review and send your shared text.")
                        OutlinedTextField(name,{name=it.lowercase().take(24)},Modifier.fillMaxWidth(),label={Text(if(me=="") "Choose a username" else "Friend’s username")},singleLine=true)
                        Button(enabled=!busy && name.matches(Regex("[a-z][a-z0-9_]{2,23}")) && name!=me,onClick={
                            if(me=="") runAction("register") else runAction("request",name)
                        }) {Text(if(me=="") "Create profile" else "Send friend request")}
                        Text("3–24 letters, digits or underscores. Start with a letter.",style=MaterialTheme.typography.bodySmall)
                    }
                    items(result.links.keys.sorted(),key={it}) { id ->
                        val status=result.links[id]
                        Card(Modifier.fillMaxWidth().animateContentSize()) {
                            Column(Modifier.padding(12.dp)) {
                                Text("@"+id+" · "+status)
                                Row {
                                    if(status=="incoming") TextButton(enabled=!busy,onClick={runAction("accept",id)}) {Text("Accept")}
                                    if(status=="friend") TextButton(enabled=!busy,onClick={peer=id;result=result.copy(key="",letters=emptyList())}) {Text("Chat")}
                                    if(status!="friend") TextButton(enabled=!busy,onClick={runAction("remove",id)}) {Text(when(status){"blocked"->"Unblock";"incoming"->"Decline";else->"Cancel"})}
                                }
                            }
                        }
                    }
                    if(me!="") item {
                        Text("Optional alerts",style=MaterialTheme.typography.titleMedium)
                        Text("Uses ntfy.sh. Subscribe to the private topic in ntfy. The service sees the topic and notification timing. Keep the topic private.")
                        TextButton(enabled=!busy,onClick={runAction("push","",if(alerts=="") randomHex() else "")}) {Text(if(alerts=="") "Enable alerts" else "Disable alerts")}
                        if(alerts!="") androidx.compose.foundation.text.selection.SelectionContainer {Text(alerts)}
                    }
                }
            } else {
                var confirm by remember(peer) { mutableStateOf(false) }
                TextButton(onClick={confirm=true}) {Text("Block and clear conversation")}
                if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Block @"+peer+"?")},text={Text("This deletes the shared history from the server for both people.")},confirmButton={TextButton(enabled=!busy,onClick={confirm=false;runAction("block")}){Text("Block")}},dismissButton={TextButton(onClick={confirm=false}){Text("Cancel")}})
                LazyColumn(Modifier.weight(1f).fillMaxWidth(),reverseLayout=true,verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    items(result.letters) { letter ->
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=if(letter.mine) Arrangement.End else Arrangement.Start) {
                            Surface(Modifier.fillMaxWidth(.86f),shape=MaterialTheme.shapes.large,color=if(letter.mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant) {
                                Column(Modifier.padding(12.dp)) {
                                    androidx.compose.foundation.text.selection.SelectionContainer { Text(letter.text) }
                                    val link=letter.text.split(" ","\n").firstOrNull { it.startsWith("https://music.youtube.com/") || it.startsWith("https://youtu.be/") }
                                    if(link!=null) TextButton(onClick={runCatching { uri.openUri(link) }}) {Text("Open music")}
                                }
                            }
                        }
                    }
                }
                OutlinedTextField(draft,{draft=it.take(1800)},Modifier.fillMaxWidth(),label={Text("Message, lyrics or music link")},maxLines=4)
                Button(enabled=!busy && result.key!="" && draft.isNotBlank(),onClick={runAction("send",peer,draft)}) {Text("Send")}
            }
        }
    }
}
