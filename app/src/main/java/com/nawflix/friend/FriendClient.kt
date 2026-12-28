package com.nawflix.friend

import com.nuvio.tv.core.party.*

import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom

internal fun JsonObject.str(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()
internal fun JsonObject.flag(name: String) = str(name) == "true"
internal fun JsonObject.rows(name: String) = (get(name) as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
internal fun ByteArray.hex() = joinToString("") { (it.toInt() and 255).toString(16).padStart(2, '0') }
internal fun fingerprint(value: String) = MessageDigest.getInstance("SHA-256").digest(value.toByteArray()).hex()
internal fun deviceKey() = ByteArray(32).also { SecureRandom().nextBytes(it) }.hex()
internal class FriendError(val reason: String, val status: Int = 0) : Exception(reason)

// An existing device remains paired on timeouts, rate limits and validation errors.
// Only a rejected initial registration or a revoked device loses its local key.
internal fun forgetDevice(status: Int?, registering: Boolean) =
    status == 401 || registering && status in listOf(400,410,429)

internal class FriendClient(
    private val domain: String,
    private val key: String,
    private val valid: () -> Boolean,
    val repo: PartyRepository,
) {
    suspend fun call(action: String, body: JsonObjectBuilder.() -> Unit = {}): JsonObject =
        request(action,null,body)

    // Called only by the explicit “Continuer avec Nuvio” action, never on a timer.
    suspend fun connectNuvio(owner: String, google:String=""): JsonObject {
        if (domain!=friendDomain || !valid()) throw FriendError("Le profil a changé.")
        return request("f-account",owner) {
            put("consent","nuvio-account-v1")
            if(google.isNotEmpty())put("google",google)
            put("expected",fingerprint("nawflix:account:v1:"+owner.lowercase()))
        }
    }

    private suspend fun request(action:String,owner:String?,body: JsonObjectBuilder.() -> Unit):JsonObject = withContext(Dispatchers.IO) {
        if (!valid()) throw FriendError("Le profil a changé.")
        if (!domain.matches(Regex("[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?"))) throw FriendError("Vérifie le sous-domaine Cloudflare.")
        val endpoint = "https://nawflix-duo.$domain.workers.dev/v1/$action"
        val conn = URL(endpoint).openConnection() as HttpURLConnection
        try {
            conn.instanceFollowRedirects = false
            conn.connectTimeout = 8000
            conn.readTimeout = 10000
            conn.requestMethod = "POST"
            conn.doOutput = true
            conn.setRequestProperty("Content-Type","application/json")
            conn.useCaches = false
            if (owner == null) {
                conn.setRequestProperty("Authorization","Bearer $key")
            } else {
                check(domain == friendDomain && action == "f-account")
                if (!repo.confirmNawflixAccount(owner,conn)) throw FriendError("Vérifie le profil à transférer.")
                conn.setRequestProperty("X-Nawflix-Device",key)
                conn.setRequestProperty("Cache-Control","no-store")
            }
            val payload = buildJsonObject{
                body()
                if(action=="f-google-finish")put("defaults","lounge-friends-v1")
            }.toString().toByteArray()
            conn.setFixedLengthStreamingMode(payload.size)
            if (!valid()) throw FriendError("Le profil a changé.")
            conn.outputStream.use { it.write(payload) }
            val status = conn.responseCode
            if (status != 200) throw FriendError(when (status) {
                400 -> "Vérifie le code ou le texte saisi."
                401 -> "Cet appareil n’est plus associé."
                403 -> "Accès refusé pour ce profil. Vérifie ton compte Lounge."
                409 -> "La séance ou la liste a changé. Actualise Lounge."
                410 -> "Ce code est expiré ou déjà utilisé."
                422 -> "La liste est pleine. Réessaie plus tard."
                429 -> "Trop de tentatives. Réessaie dans une minute."
                else -> "Service Lounge indisponible ($status). Vérifie le serveur."
            }, status)
            val text = conn.inputStream.bufferedReader().use {
                val buf = CharArray(4096)
                val result = StringBuilder()
                while (true) {
                    val n = it.read(buf)
                    if (n < 0) break
                    if (result.length + n > (if(action=="f-letterboxd" || action=="f-lists" || action=="f-addons" || action=="f-addons-save")1100000 else 524288)) throw FriendError("Réponse Lounge invalide.")
                    result.append(buf, 0, n)
                }
                result.toString()
            }
            if (!valid()) throw FriendError("Le profil a changé.")
            Json.parseToJsonElement(text).jsonObject
        } finally {
            conn.disconnect()
        }
    }

}
