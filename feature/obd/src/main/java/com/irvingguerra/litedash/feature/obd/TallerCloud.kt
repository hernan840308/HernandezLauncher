package com.irvingguerra.litedash.feature.obd

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.irvingguerra.litedash.core.vehicle.Signal
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

/** Un PID leído en la instantánea. */
data class TallerPid(val code: String, val signal: String, val value: Float, val unit: String)

/** Un monitor de readiness tal como lo reporta el motor. */
data class TallerMonitor(val name: String, val complete: Boolean)

/**
 * Una lectura completa para AI Taller: reporte del motor + PIDs en vivo.
 * Se guarda como JSON en la radio y se envía al servidor cuando hay red.
 */
data class TallerSnapshot(
    val id: String = UUID.randomUUID().toString(),
    val ts: Long = System.currentTimeMillis(),
    val kind: String,
    val vin: String?,
    val adapter: String?,
    val protocol: String?,
    val voltage: Float?,
    val mil: Boolean,
    val monitors: List<TallerMonitor>,
    val stored: List<String>,
    val pending: List<String>,
    val permanent: List<String>,
    val pids: List<TallerPid>,
    val supported: List<String>,
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("ts", ts / 1000)
        put("kind", kind)
        put("profile", PROFILE)
        putNullable("vin", vin)
        putNullable("adapter", adapter)
        putNullable("protocol", protocol)
        putNullable("voltage", voltage?.toDouble())
        put("mil", mil)
        put("readiness", JSONObject().apply {
            put("mil", mil)
            put("monitors", JSONArray().apply {
                monitors.forEach { m ->
                    put(JSONObject().apply {
                        put("name", m.name)
                        put("complete", m.complete)
                    })
                }
            })
        })
        put("dtcs", JSONObject().apply {
            put("stored", JSONArray(stored))
            put("pending", JSONArray(pending))
            put("permanent", JSONArray(permanent))
        })
        put("pids", JSONArray().apply {
            pids.forEach { p ->
                put(JSONObject().apply {
                    put("code", p.code)
                    put("signal", p.signal)
                    put("value", p.value.toDouble())
                    put("unit", p.unit)
                })
            }
        })
        put("supported_pids", JSONArray(supported))
    }

    private fun JSONObject.putNullable(key: String, value: Any?) {
        put(key, value ?: JSONObject.NULL)
    }

    companion object {
        /** Perfil del auto en el servidor (data/vehicles.json). */
        const val PROFILE = "renault-symbol-2010"
        const val VEHICLE = "Renault Symbol 2010 1.6 16V"
    }
}

/** Unidad de cada señal del tablero (para que el servidor muestre tablas y ejes correctos). */
internal fun unitOf(signal: String): String = when (signal) {
    Signal.SPEED -> "km/h"
    Signal.RPM -> "rpm"
    Signal.COOLANT, Signal.INTAKE, Signal.AMBIENT, Signal.OIL -> "°C"
    Signal.FUEL, Signal.LOAD, Signal.THROTTLE, Signal.FUEL_TRIM_SHORT, Signal.FUEL_TRIM_LONG -> "%"
    Signal.VOLTAGE -> "V"
    Signal.MAP, Signal.BARO, Signal.FUEL_PRESSURE, Signal.BOOST -> "kPa"
    Signal.MAF -> "g/s"
    Signal.FUEL_RATE -> "L/h"
    Signal.RUN_TIME -> "s"
    Signal.DISTANCE_MIL -> "km"
    Signal.TIMING -> "°"
    Signal.CONSUMPTION -> "km/l"
    else -> ""
}

/** El intervalo de captura se mantiene entre 5 s y 5 min. */
internal fun clampInterval(seconds: Int): Int = seconds.coerceIn(5, 300)

/**
 * Guarda las lecturas en la radio y las sube a https://obd.yoyque.uk cuando hay
 * conexión. Si no hay red (o el servidor falla), los archivos quedan en la cola
 * local y se reintentan solos. La app no pierde datos al apagarse.
 */
class TallerSync(
    private val context: Context,
    private val obdProvider: () -> ObdRepository,
    private val moduleOn: () -> Boolean = { true },
) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val store = TallerStore(context)

    /** El registro de errores del launcher: interruptor y envío desde Ajustes → Taller → AI Taller. */
    val logs = LauncherLog(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val started = AtomicBoolean(false)

    @Volatile private var lastSnapshotElapsed = 0L
    @Volatile private var lastFlushAttempt = 0L
    @Volatile private var backoffUntil = 0L
    @Volatile private var failures = 0

    var enabled by mutableStateOf(prefs.getBoolean(KEY_ENABLED, true))
        private set
    var endpoint by mutableStateOf(prefs.getString(KEY_ENDPOINT, DEFAULT_ENDPOINT) ?: DEFAULT_ENDPOINT)
        private set
    var token by mutableStateOf(prefs.getString(KEY_TOKEN, "") ?: "")
        private set
    var intervalSeconds by mutableStateOf(clampInterval(prefs.getInt(KEY_INTERVAL, 15)))
        private set
    var pending by mutableStateOf(store.pendingCount())
        private set
    var lastSync by mutableStateOf(prefs.getLong(KEY_LAST_SYNC, 0L))
        private set
    var lastSnapshotAt by mutableStateOf(prefs.getLong(KEY_LAST_SNAPSHOT, 0L))
        private set
    var lastError by mutableStateOf<String?>(null)
        private set
    var syncing by mutableStateOf(false)
        private set
    var snapshots by mutableStateOf(prefs.getInt(KEY_SNAPSHOTS, 0))
        private set

    /** Identificador estable de esta radio (no cambia al reinstalar la app). */
    val deviceId: String = prefs.getString(KEY_DEVICE_ID, null)
        ?: UUID.randomUUID().toString().also { prefs.edit().putString(KEY_DEVICE_ID, it).apply() }

    fun start() {
        logs.start()
        if (!started.compareAndSet(false, true)) return
        if (enabled && moduleOn() && ObdRepository.hasSavedTarget(context)) {
            runCatching { obdProvider().keep() }
        }
        scope.launch { loop() }
    }

    fun enable(on: Boolean) {
        enabled = on
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        if (on) {
            start()
            if (moduleOn() && ObdRepository.hasSavedTarget(context)) runCatching { obdProvider().keep() }
        }
    }

    fun updateEndpoint(value: String) {
        endpoint = value.trim()
        prefs.edit().putString(KEY_ENDPOINT, endpoint).apply()
    }

    fun updateToken(value: String) {
        token = value.trim()
        prefs.edit().putString(KEY_TOKEN, token).apply()
        if (token.isNotEmpty()) lastError = null
    }

    fun updateIntervalSeconds(value: Int) {
        intervalSeconds = clampInterval(value)
        prefs.edit().putInt(KEY_INTERVAL, intervalSeconds).apply()
    }

    /** Envía el registro del launcher al servidor de AI Taller. */
    fun sendLog() = logs.send(endpoint, token, deviceId, deviceName(), appVersion())

    /** Envía ya lo pendiente, aunque el ciclo automático espere. */
    fun flushNow() {
        scope.launch { flush(force = true) }
    }

    fun refresh() {
        pending = store.pendingCount()
    }

    fun clearError() {
        lastError = null
    }

    private suspend fun loop() {
        while (currentCoroutineContext().isActive) {
            try {
                if (enabled && moduleOn()) {
                    maybeSnapshot()
                    maybeFlush()
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                lastError = t.message ?: t.javaClass.simpleName
            }
            delay(1_000)
        }
    }

    private suspend fun maybeSnapshot() {
        val obd = obdProvider()
        if (obd.state != ObdState.ON) return
        val now = SystemClock.elapsedRealtime()
        if (lastSnapshotElapsed != 0L && now - lastSnapshotElapsed < intervalSeconds * 1_000L) return
        val snapshot = try {
            obd.tallerSnapshot("periodic")
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            lastError = "Lectura: ${t.message ?: t.javaClass.simpleName}"
            null
        } ?: return
        lastSnapshotElapsed = now
        store.save(snapshot)
        pending = store.pendingCount()
        lastSnapshotAt = snapshot.ts
        snapshots += 1
        prefs.edit()
            .putLong(KEY_LAST_SNAPSHOT, lastSnapshotAt)
            .putInt(KEY_SNAPSHOTS, snapshots)
            .apply()
    }

    private suspend fun maybeFlush() {
        if (token.isBlank() || pending == 0) return
        val now = SystemClock.elapsedRealtime()
        if (now < backoffUntil) return
        if (now - lastFlushAttempt < 5_000) return
        lastFlushAttempt = now
        flush(force = false)
    }

    private suspend fun flush(force: Boolean) {
        if (syncing) return
        if (token.isBlank()) {
            lastError = "Falta el token de la radio"
            return
        }
        if (endpoint.isBlank()) {
            lastError = "Falta el servidor"
            return
        }
        if (!networkAvailable()) {
            if (force) lastError = "Sin conexión a Internet"
            return
        }
        syncing = true
        try {
            val files = store.batch(BATCH)
            if (files.isEmpty()) {
                pending = 0
                return
            }
            val scans = JSONArray()
            for (file in files) {
                runCatching { JSONObject(file.readText()) }.getOrNull()?.let { scans.put(it) }
            }
            if (scans.length() == 0) {
                store.delete(files)
                pending = store.pendingCount()
                return
            }
            val payload = JSONObject().apply {
                put("schema", 1)
                put("device", JSONObject().apply {
                    put("id", deviceId)
                    put("name", deviceName())
                    put("vehicle", TallerSnapshot.VEHICLE)
                    put("app", appVersion())
                })
                put("scans", scans)
            }
            val code = post(payload.toString())
            if (code in 200..299) {
                store.delete(files)
                failures = 0
                backoffUntil = 0
                lastSync = System.currentTimeMillis()
                lastError = null
                pending = store.pendingCount()
                prefs.edit().putLong(KEY_LAST_SYNC, lastSync).apply()
            } else {
                lastError = when (code) {
                    401 -> "Token inválido (401)"
                    413 -> "Lote demasiado grande (413)"
                    else -> "Servidor HTTP $code"
                }
                failures += 1
                backoffUntil = SystemClock.elapsedRealtime() + backoffMs()
            }
        } catch (c: CancellationException) {
            throw c
        } catch (t: Throwable) {
            lastError = t.message ?: t.javaClass.simpleName
            failures += 1
            backoffUntil = SystemClock.elapsedRealtime() + backoffMs()
        } finally {
            syncing = false
        }
    }

    private fun backoffMs(): Long {
        val seconds = (30L shl minOf(failures, 4).coerceAtLeast(0)).coerceAtMost(300L)
        return seconds * 1_000L
    }

    private fun post(body: String): Int {
        val connection = (URL(ingestUrl()).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = 15_000
            readTimeout = 30_000
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("User-Agent", "SHT-Car-AI-Taller")
        }
        return try {
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            runCatching { connection.errorStream?.close() }
            code
        } finally {
            connection.disconnect()
        }
    }

    private fun ingestUrl(): String {
        val base = endpoint.trim().trimEnd('/')
        return if (base.endsWith("/api/ingest.php")) base else "$base/api/ingest.php"
    }

    private fun networkAvailable(): Boolean {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val network = manager.activeNetwork ?: return false
        val caps = manager.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    private fun appVersion(): String = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull() ?: ""

    private companion object {
        const val PREFS = "ai_taller"
        const val KEY_ENABLED = "enabled"
        const val KEY_ENDPOINT = "endpoint"
        const val KEY_TOKEN = "token"
        const val KEY_INTERVAL = "interval"
        const val KEY_DEVICE_ID = "device_id"
        const val KEY_LAST_SYNC = "last_sync"
        const val KEY_LAST_SNAPSHOT = "last_snapshot"
        const val KEY_SNAPSHOTS = "snapshots"
        const val DEFAULT_ENDPOINT = "https://obd.yoyque.uk"
        const val BATCH = 10
    }
}

/** Cola local: un JSON por lectura, más un historial rotativo para no perder nada. */
internal class TallerStore(context: Context) {
    private val root = File(context.filesDir, "ai-taller").apply { mkdirs() }
    private val queue = File(root, "queue").apply { mkdirs() }
    private val history = File(root, "history.jsonl")

    fun save(snapshot: TallerSnapshot) {
        val name = String.format(Locale.US, "%013d-%s.json", snapshot.ts, snapshot.id)
        val target = File(queue, name)
        val tmp = File(queue, "$name.tmp")
        runCatching {
            tmp.writeText(snapshot.toJson().toString())
            if (!tmp.renameTo(target)) {
                target.writeText(tmp.readText())
                tmp.delete()
            }
        }
        appendHistory(snapshot)
        trimQueue()
    }

    fun pendingCount(): Int = files().size

    fun batch(max: Int): List<File> = files().take(max.coerceAtLeast(1))

    fun delete(files: List<File>) {
        files.forEach { runCatching { it.delete() } }
    }

    private fun files(): List<File> =
        queue.listFiles { file -> file.isFile && file.name.endsWith(".json") }
            ?.sortedBy { it.name }
            ?: emptyList()

    private fun appendHistory(snapshot: TallerSnapshot) {
        runCatching {
            if (history.length() > HISTORY_MAX_BYTES) {
                val old = File(root, "history.1.jsonl")
                old.delete()
                history.renameTo(old)
            }
            history.appendText(snapshot.toJson().toString() + "\n")
        }
    }

    private fun trimQueue() {
        val all = files()
        if (all.size > QUEUE_MAX) {
            all.take(all.size - QUEUE_MAX).forEach { runCatching { it.delete() } }
        }
    }

    private companion object {
        const val QUEUE_MAX = 5_000
        const val HISTORY_MAX_BYTES = 4_000_000L
    }
}
