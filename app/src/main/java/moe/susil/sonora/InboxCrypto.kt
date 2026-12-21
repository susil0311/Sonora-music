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

internal fun encode(b: ByteArray) = Base64.encodeToString(b, Base64.NO_WRAP)
internal fun decode(s: String) = Base64.decode(s, Base64.DEFAULT)
internal fun randomHex() = ByteArray(32).also { SecureRandom().nextBytes(it) }.joinToString("") { "%02x".format(it) }
private fun publicKey(s: String) = KeyFactory.getInstance("RSA").generatePublic(X509EncodedKeySpec(decode(s)))
private fun rsa(mode: Int, key: Key, bytes: ByteArray) =
    Cipher.getInstance("RSA/ECB/OAEPWithSHA-256AndMGF1Padding").run {
        init(mode, key, OAEPParameterSpec("SHA-256", "MGF1", MGF1ParameterSpec.SHA1, PSource.PSpecified.DEFAULT))
        doFinal(bytes)
    }

internal class InboxKeys {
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


internal fun fingerprint(a:String,b:String):String =
    MessageDigest.getInstance("SHA-256").digest(listOf(a,b).sorted().joinToString("|").toByteArray())
        .joinToString(""){"%02x".format(it)}.chunked(8).joinToString(" ")

internal fun archive(data:ByteArray,pass:String,restore:Boolean):ByteArray {
    require(pass.length>=12)
    val salt=if(restore) data.copyOfRange(0,16) else ByteArray(16).also {SecureRandom().nextBytes(it)}
    val key=SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(pass.toCharArray(),salt,600000,256))
    val aes=SecretKeySpec(key.encoded,"AES")
    val c=Cipher.getInstance("AES/GCM/NoPadding")
    if(restore){
        c.init(Cipher.DECRYPT_MODE,aes,GCMParameterSpec(128,data.copyOfRange(16,28)))
        return c.doFinal(data,28,data.size-28)
    }
    c.init(Cipher.ENCRYPT_MODE,aes)
    return salt+c.iv+c.doFinal(data)
}
