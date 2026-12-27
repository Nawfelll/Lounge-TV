package com.nuvio.tv.data.mediaserver.disk

import android.content.Context
import android.util.AtomicFile
import com.nuvio.tv.data.mediaserver.*
import com.nuvio.tv.domain.model.Subtitle
import java.io.File
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal data class LinkStatus(
    val title: String = "Tes films sur grand écran",
    val note: String = "Démarre Lounge Server sur ton PC et sélectionne « Associer une télé ».",
    val pcs: List<RemoteCinema> = emptyList(),
    val paired: Boolean = false,
    val busy: Boolean = false,
    val code: String? = null,
    val library: DiskIndex? = null
)

internal object LoungeLink {
    private val json = Json { ignoreUnknownKeys = true }
    private val commands = Channel<() -> Unit>(Channel.UNLIMITED)
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private var started = false
    private var profile = -1
    private lateinit var repo: ServerRepository
    private val id = diskConnectionId(LOUNGE_DISK)
    private var transport: CinemaTransport? = null
    @Volatile private var playback: CinemaPlayback? = null
    @Volatile private var current: CinemaIndex? = null
    private var tag: String? = null
    private var waiting = false
    private var retries = 0
    val state = MutableStateFlow(LinkStatus())
    val index: DiskIndex? get() = current?.library

    fun search(ip: String = "") {
        commands.trySend {
            if (transport == null) {
                state.value = LinkStatus("Recherche sur le réseau…", "Laisse le PC et la télé sur le même réseau.",busy=true)
                state.value = runCatching {
                    val results = discover(ip.trim())
                    if (results.isEmpty()) LinkStatus("Aucun PC trouvé", "Vérifie le réseau privé et l’adresse du PC. Tu peux aussi saisir son adresse IP.")
                    else LinkStatus("Choisis ton PC", "Compare son identifiant avec celui affiché dans Lounge Server.", results)
                }.getOrElse { LinkStatus("Adresse inaccessible", "Utilise une adresse locale, par exemple 192.168.1.15.") }
            }
        }
    }

    fun pair(pc: RemoteCinema) {
        commands.trySend {
            if (transport == null) {
                state.value = LinkStatus("Connexion au PC…",pc.ip,busy=true)
                runCatching { CinemaTransport(ScreenAccess(pc,screenSecret())) }
                    .onSuccess { transport = it; waiting = true }
                    .onFailure { state.value = LinkStatus("Connexion impossible", "Relance la recherche et vérifie l’heure de la télé.") }
            }
        }
    }

    fun refresh() { commands.trySend { tag = null } }
    fun forget() { commands.trySend { detach(true) } }

    private lateinit var folder: File
    private fun storage() = AtomicFile(File(folder, "lounge-screen-$profile.json"))
    private fun remember(access: ScreenAccess) {
        val file = storage()
        val out = file.startWrite()
        try {
            out.write(json.encodeToString(access).toByteArray())
            file.finishWrite(out)
        } catch(e: Exception) { file.failWrite(out); throw e }
    }

    @Synchronized fun start(context: Context, repository: ServerRepository) {
        if (started) return
        started = true
        repo = repository
        folder = context.noBackupFilesDir
        scope.launch {
            while (isActive) {
                try {
                    if (profile != repo.screenProfile) {
                        detach(false)
                        profile = repo.screenProfile
                        if (repo.connection(id) != null) {
                            transport = runCatching {
                                CinemaTransport(json.decodeFromString<ScreenAccess>(storage().readFully().decodeToString()))
                            }.getOrNull()
                        }
                    }
                    val peer = transport
                    if (peer != null) {
                        if (waiting) checkPair(peer) else sync(peer)
                    }
                } catch (_: Exception) {
                    if (waiting) {
                        detach(false)
                        state.value = LinkStatus("Connexion interrompue", "Relance l’association depuis ton PC.")
                    } else if (transport != null) {
                        disconnectMedia()
                        state.value = LinkStatus("PC hors ligne", "Lounge réessaiera automatiquement. Vérifie que le PC est éveillé.", paired=true)
                        if (++retries % 3 == 0) runCatching { relocate() }
                    }
                }
                val timeout = if (waiting) 1500L else if (transport == null) 3000L else 12000L
                val command = withTimeoutOrNull(timeout) { commands.receive() }
                if (command != null && profile == repo.screenProfile) runCatching { command() }
                    .onFailure { state.update { it.copy(note="Le changement a échoué. Réessaie.") } }
            }
        }
    }

    private fun relocate() {
        val old = transport ?: return
        val found = discover().firstOrNull { it.certificate == old.access.pc.certificate } ?: return
        if (profile != repo.screenProfile || found.ip == old.access.pc.ip) return
        val access = old.access.copy(pc=found)
        remember(access)
        transport = CinemaTransport(access)
        old.close()
    }

    private fun disconnectMedia() {
        current = null
        tag = null
        repo.attachCinema(false)
        playback?.stop()
        playback = null
    }

    private fun detach(remove: Boolean) {
        disconnectMedia()
        transport?.close()
        transport = null
        retries = 0
        waiting = false
        if (remove && profile == repo.screenProfile) {
            storage().delete()
            repo.remove(id)
        }
        state.value = LinkStatus()
    }

    private suspend fun checkPair(peer: CinemaTransport) {
        peer.request("pair").use { reply ->
            if (profile != repo.screenProfile) return
            val pc = peer.access.pc
            when(reply.code) {
                202 -> {
                    val number = reply.body!!.source().readUtf8(6)
                    require(number.all { it.isDigit() })
                    state.value = LinkStatus(number.chunked(3).joinToString(" "),
                        "PC ${pc.id}  ·  Vérifie les deux codes puis autorise la télé sur ton PC.", code=number)
                }
                204 -> {
                    remember(peer.access)
                    repo.store(ServerConnection(id,DISK_PROVIDER_ID,"Lounge Server","",LOUNGE_DISK,"","",id,useCatalogMetadata=true), "disk")
                    waiting = false
                    state.value = LinkStatus("Télé associée","Chargement des films et séries…",paired=true)
                }
                else -> {
                    detach(false)
                    state.value = LinkStatus("Association fermée","Sur le PC, sélectionne « Associer une télé », puis réessaie.")
                }
            }
        }
        if (!waiting && transport === peer) sync(peer)
    }

    private suspend fun sync(peer: CinemaTransport) {
        if (repo.connection(id) == null) { detach(false); return }
        peer.request("index",tag=tag).use { reply ->
            if (profile != repo.screenProfile) return
            if (reply.code == 401) {
                detach(true)
                state.value = LinkStatus("Accès retiré", "Associe de nouveau cette télé pour retrouver les films.")
                return
            }
            retries = 0
            if (reply.code == 304) return
            check(reply.code == 200)
            val bytes = reply.body!!
            require(bytes.contentLength() in 1..32_000_000L)
            val data = json.decodeFromString<CinemaIndex>(bytes.string())
            if (profile != repo.screenProfile) return
            val paths = data.library.files.map { it.path } + data.captions.values.flatten()
            val keys = paths.mapTo(mutableSetOf()) { it.substringBefore('/') }
            val pattern = Regex("[a-f0-9]{64}")
            require(keys.all { pattern.matches(it) })
            val local = playback ?: CinemaPlayback(peer).also { it.start(15000,true); playback = it }
            local.keys = keys
            current = data
            repo.attachCinema(true)
            repo.refreshLibraries(id)
            tag = reply.header("ETag")
            val count = data.library.groups.size
            state.value = LinkStatus("PC connecté  ·  ${peer.access.pc.id}",
                if (count == 0) "Sur ton PC, coche un dossier de vidéos à partager."
                else "$count titres  ·  ${data.library.files.size} vidéos en lecture directe",
                paired=true,library=data.library)
        }
    }

    fun media(path: String, request: ServerPlaybackRequest): ServerPlaybackSession {
        val local = playback ?: throw ServerException(ServerFailure.UNREACHABLE)
        val data = current ?: throw ServerException(ServerFailure.UNREACHABLE)
        if (profile != repo.screenProfile || data.library.files.none { it.path == path })
            throw ServerException(ServerFailure.NOT_FOUND)
        val subs = data.captions[path.substringBefore('/')].orEmpty().map { track ->
            val names = track.substringAfter('/').lowercase().split('.','-','_',' ')
            val lang = DiskProvider.LANGUAGES.entries.firstOrNull { it.value.any(names::contains) }?.key ?: "fr"
            Subtitle(id="cinema:${track.substringBefore('/')}", url=local.url(track), lang=lang,
                addonName="Lounge Server",addonLogo=null,isStreamProvided=true)
        }
        return ServerPlaybackSession(target=request.target,mediaSourceId=path,url=local.url(path),
            headers=emptyMap(),subtitles=subs,playSessionId=null,playMethod=ServerPlayMethod.DIRECT_PLAY)
    }
}
