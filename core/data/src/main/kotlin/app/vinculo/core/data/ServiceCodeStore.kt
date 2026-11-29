package app.vinculo.core.data

import android.content.Context
import app.vinculo.core.model.BuiltInCodes
import app.vinculo.core.model.ServiceCode
import app.vinculo.core.model.ServiceCodeFormat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.File
import java.util.UUID

/**
 * Biblioteca de códigos del usuario: los integrados de Nexora más sus cambios (editar,
 * ocultar, favoritos, orden) y sus códigos propios. Se guarda en un archivo privado
 * («codigos_servicio.txt») y se publica en [codes]: el panel del marcador y los ajustes
 * leen el mismo estado, así los cambios se ven al momento en los dos sitios.
 */
class ServiceCodeStore private constructor(context: Context) {
    private val file = File(context.applicationContext.filesDir, "codigos_servicio.txt")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mutex = Mutex()
    private var deleted: Set<String> = emptySet()
    private val _codes = MutableStateFlow<List<ServiceCode>>(emptyList())
    private val _loaded = MutableStateFlow(false)

    /** Todos los códigos en su orden (también los ocultos). */
    val codes: StateFlow<List<ServiceCode>> = _codes.asStateFlow()
    val loaded: StateFlow<Boolean> = _loaded.asStateFlow()

    init {
        scope.launch { mutex.withLock { load() } }
    }

    private fun load() {
        val saved = runCatching { if (file.exists()) ServiceCodeFormat.decode(file.readText()) else null }.getOrNull()
        if (saved == null) {
            deleted = emptySet()
            _codes.value = BuiltInCodes.all
        } else {
            deleted = saved.second
            _codes.value = ServiceCodeFormat.merge(saved.first, saved.second)
        }
        _loaded.value = true
    }

    private fun save() {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(ServiceCodeFormat.encode(_codes.value, deleted))
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        }
    }

    private fun edit(block: (MutableList<ServiceCode>) -> Unit) {
        scope.launch {
            mutex.withLock {
                if (!_loaded.value) load()
                val list = _codes.value.toMutableList()
                block(list)
                _codes.value = list
                save()
            }
        }
    }

    fun newId(): String = "p_" + UUID.randomUUID().toString().take(8)

    /** Añade o sustituye (mismo id). Los nuevos van al final de su biblioteca. */
    fun upsert(code: ServiceCode) = edit { list ->
        val i = list.indexOfFirst { it.id == code.id }
        if (i >= 0) list[i] = code else list.add(code)
    }

    fun delete(id: String) = edit { list ->
        val removed = list.firstOrNull { it.id == id } ?: return@edit
        list.removeAll { it.id == id }
        if (removed.builtIn) deleted = deleted + id
    }

    fun setFavorite(id: String, favorite: Boolean) = edit { list -> update(list, id) { it.copy(favorite = favorite) } }
    fun setHidden(id: String, hidden: Boolean) = edit { list -> update(list, id) { it.copy(hidden = hidden) } }

    /** Mueve un código un puesto dentro de su biblioteca (-1 arriba, +1 abajo). */
    fun move(id: String, delta: Int) = edit { list ->
        val code = list.firstOrNull { it.id == id } ?: return@edit
        val sameLibrary = list.withIndex().filter { it.value.library == code.library }
        val pos = sameLibrary.indexOfFirst { it.value.id == id }
        val target = pos + delta
        if (target !in sameLibrary.indices) return@edit
        val a = sameLibrary[pos].index
        val b = sameLibrary[target].index
        list[a] = list[b].also { list[b] = list[a] }
    }

    /** Vuelve a los códigos de Nexora en [library] (los propios del usuario se conservan). */
    fun restoreDefaults(library: String) = edit { list ->
        val builtIns = BuiltInCodes.of(library)
        val custom = list.filter { it.library == library && !it.builtIn }
        val others = list.filter { it.library != library }
        deleted = deleted - builtIns.map { it.id }.toSet()
        list.clear()
        list.addAll(others + builtIns + custom)
    }

    private inline fun update(list: MutableList<ServiceCode>, id: String, change: (ServiceCode) -> ServiceCode) {
        val i = list.indexOfFirst { it.id == id }
        if (i >= 0) list[i] = change(list[i])
    }

    companion object {
        @Volatile private var instance: ServiceCodeStore? = null
        fun get(context: Context): ServiceCodeStore =
            instance ?: synchronized(this) { instance ?: ServiceCodeStore(context).also { instance = it } }
    }
}
