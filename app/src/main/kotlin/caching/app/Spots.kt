package caching.app

import android.annotation.SuppressLint
import android.content.Context
import android.location.*
import android.os.Looper
import android.util.AtomicFile
import caching.core.Fix
import caching.race.Spot
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.*
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** The organizer's recorded spots. They live in this phone's private storage and nowhere else. */
class SpotStore(private val file: File) {
    private val atomic = AtomicFile(file); private val json = Json { ignoreUnknownKeys = true }; private val format = ListSerializer(Spot.serializer())
    /** True if the file exists but can't be read, so the app never quietly replaces it with an empty list. */
    var damaged = false; private set
    private val state = MutableStateFlow(load())
    val spots: StateFlow<List<Spot>> = state

    private fun load(): List<Spot> = if (!file.exists()) emptyList() else try { json.decodeFromString(format, String(atomic.readFully())) } catch (e: Exception) {
        damaged = true; file.copyTo(File(file.path + ".damaged"), overwrite = true); emptyList()
    }
    @Synchronized private fun write(list: List<Spot>) {
        val out = atomic.startWrite()
        try { out.write(json.encodeToString(format, list).toByteArray()); atomic.finishWrite(out) } catch (e: Exception) { atomic.failWrite(out); throw e }
        state.value = list
    }
    fun save(s: Spot) = write(listOf(s) + state.value.filter { it.id != s.id })
    fun delete(id: String) = write(state.value.filter { it.id != id })
}

/** Where GPS readings come from. Tests put their own in place of the phone's. */
object Gps {
    var override: Flow<Fix>? = null
    fun on(ctx: Context) = ctx.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)
    @SuppressLint("MissingPermission") // the screen asks first
    fun fixes(ctx: Context): Flow<Fix> = override ?: every(ctx, 1000L)
    /** How often a quest needs a reading. It slows to once a minute while nobody is moving, such as overnight. */
    val pace = kotlinx.coroutines.flow.MutableStateFlow(1000L)
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class) fun paced(ctx: Context): Flow<Fix> = override ?: pace.flatMapLatest { every(ctx, it) }
    @SuppressLint("MissingPermission") private fun every(ctx: Context, ms: Long): Flow<Fix> = callbackFlow {
        val m = ctx.getSystemService(LocationManager::class.java)
        val l = LocationListener { trySend(Fix(it.time, it.latitude, it.longitude, it.accuracy, it.isMock, if (it.hasAltitude()) it.altitude.toFloat() else null, if (android.os.Build.VERSION.SDK_INT >= 34 && it.hasMslAltitude()) it.mslAltitudeMeters.toFloat() else null)) }
        m.requestLocationUpdates(LocationManager.GPS_PROVIDER, ms, 0f, l, Looper.getMainLooper())
        awaitClose { m.removeUpdates(l) }
    }
}
