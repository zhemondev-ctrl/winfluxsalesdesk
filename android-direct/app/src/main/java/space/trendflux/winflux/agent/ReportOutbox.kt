package space.trendflux.winflux.agent

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyStore
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** One bounded, encrypted outbox per user + organization. Never holds credentials. */
internal class ReportOutbox(context:Context,userId:String,orgId:String) {
    private val prefs=context.applicationContext.getSharedPreferences("authorized_report_outbox",Context.MODE_PRIVATE)
    private val org=UUID.fromString(orgId).toString()
    private val scope=UUID.fromString(userId).toString()+":"+org
    private val lock=globalLock
    private fun getKey(create:Boolean):SecretKey {
        val store=KeyStore.getInstance("AndroidKeyStore").apply{load(null)}
        (store.getKey(KEY,null) as? SecretKey)?.let{return it}
        check(create) { "Report encryption key unavailable" }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(KEY,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setKeySize(256).setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    private fun decode():List<JSONObject>{
        val saved=prefs.getString(scope,null) ?: return emptyList()
        val packed=Base64.decode(saved,Base64.NO_WRAP)
        check(packed.size>28)
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,getKey(false),GCMParameterSpec(128,packed.copyOfRange(0,12)))
        cipher.updateAAD(scope.toByteArray(Charsets.UTF_8))
        val rows=JSONArray(cipher.doFinal(packed.copyOfRange(12,packed.size)).toString(Charsets.UTF_8))
        return (0 until rows.length()).map{rows.getJSONObject(it)}
    }
    private fun save(rows:List<JSONObject>){
        if(rows.isEmpty()) {
            check(prefs.edit().remove(scope).commit())
            return
        }
        val cipher=Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,getKey(true))
        cipher.updateAAD(scope.toByteArray(Charsets.UTF_8))
        check(cipher.iv.size==12)
        val content=JSONArray().apply{rows.forEach{put(it)}}.toString().toByteArray(Charsets.UTF_8)
        check(prefs.edit().putString(scope,Base64.encodeToString(cipher.iv+cipher.doFinal(content),Base64.NO_WRAP)).commit())
    }
    fun pending():List<JSONObject> = synchronized(lock){decode()}
    fun add(body:JSONObject):Int=synchronized(lock){
        require(body.getString("p_org")==org && body.getString("p_note").length<=4000)
        UUID.fromString(body.getString("p_report"))
        val task=UUID.fromString(body.getString("p_task")).toString()
        val rows=decode()
        if(rows.any{it.optString("p_task")==task}) throw ReportAlreadyPending()
        check(rows.size<30)
        save(rows+JSONObject(body.toString()))
        rows.size+1
    }
    fun remove(reportId:String):Int=synchronized(lock){
        val rows=decode().filterNot{it.optString("p_report")==reportId}
        save(rows)
        rows.size
    }
    private companion object {
        const val KEY="salesdesk_report_outbox_v1"
        val globalLock=Any()
    }
}
internal class ReportAlreadyPending:IllegalStateException("A report for this task is already saved.")
