package moe.susil.sonora

import android.app.*
import android.content.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import com.google.firebase.messaging.*
import java.io.File
import java.net.URL
import javax.net.ssl.HttpsURLConnection
import org.json.JSONObject

internal fun Context.inboxFile(id:String)=File(noBackupFilesDir,"whispers-"+id)
internal fun Context.inboxValue(id:String)=inboxFile(id).takeIf {it.exists()}?.readText().orEmpty()

@Composable internal fun InboxHomeButton(){
    val context=LocalContext.current
    IconButton(onClick={context.startActivity(Intent(context,InboxActivity::class.java))}) {
        Icon(Icons.Rounded.ChatBubbleOutline,"Whispers")
    }
}

internal fun Context.inboxPost(q:JSONObject,token:String=inboxValue("token")): JSONObject {
    val conn=URL(BuildConfig.LISTEN_TOGETHER_SERVER.trimEnd('/')+"/api/inbox").openConnection() as HttpsURLConnection
    try {
        conn.instanceFollowRedirects=false
        conn.connectTimeout=8000
        conn.readTimeout=15000
        conn.requestMethod="POST"
        conn.doOutput=true
        conn.setRequestProperty("Content-Type","application/json")
        conn.setRequestProperty("X-Sonora-Inbox",token)
        conn.outputStream.use { it.write(q.toString().toByteArray()) }
        check(conn.responseCode==200) {
            when(conn.responseCode) {
                503 -> "Inbox disabled on this server."
                403 -> "Username unavailable or access denied."
                404 -> "User or inbox unavailable."
                429 -> "Too many requests. Try again later."
                else -> "Could not complete request."
            }
        }
        return JSONObject(conn.inputStream.bufferedReader().use {it.readText()})
    } finally {conn.disconnect()}
}

class InboxPush: FirebaseMessagingService(){
    override fun onNewToken(token:String){
        if(inboxValue("native")=="on") runCatching {
            inboxPost(JSONObject().put("name",inboxValue("name")).put("action","device").put("push",token))
        }
    }
    override fun onMessageReceived(message:RemoteMessage){
        if(inboxValue("native")!="on" || message.data["whispers"]!="1") return
        val manager=getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel("whispers","Whispers",NotificationManager.IMPORTANCE_DEFAULT))
        val open=PendingIntent.getActivity(this,41,Intent(this,InboxActivity::class.java),PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        if(manager.areNotificationsEnabled()) runCatching {
            manager.notify(41,Notification.Builder(this,"whispers").setSmallIcon(android.R.drawable.ic_dialog_email)
                .setContentTitle("Sonora Whispers").setContentText("New activity in your inbox")
                .setVisibility(Notification.VISIBILITY_PRIVATE).setContentIntent(open).setAutoCancel(true).build())
        }
    }
}
