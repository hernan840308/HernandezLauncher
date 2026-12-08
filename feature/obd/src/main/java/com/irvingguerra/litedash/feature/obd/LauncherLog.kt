package com.irvingguerra.litedash.feature.obd

import android.content.Context
import android.os.Build
import android.os.Process
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.BufferedWriter
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/**
 * Motor de registro de SHT Car: mientras está encendido guarda en la radio el logcat del propio proceso
 * (errores, avisos y trazas) y las excepciones no capturadas. El texto se puede enviar a AI Taller desde
 * Ajustes → Taller → AI Taller para revisarlo en el panel o interpretarlo con la IA.
 *
 * Solo se lee el log del propio UID: Android no permite a una app leer los avisos de las demás.
 */
class LauncherLog(private val context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val dir = File(context.filesDir, "launcher-log").apply { mkdirs() }
    private val current = File(dir, "current.log")
    private val previous = File(dir, "previous.log")
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val lock = Any()

    private var writer: BufferedWriter? = null
    @Volatile private var lineCount = 0
    private var capture: Job? = null
    private var logcatProcess: java.lang.Process? = null
    private var crashHandlerInstalled = false

    /** El interruptor de Ajustes: al encenderlo empieza a guardar. */
    var enabled by mutableStateOf(prefs.getBoolean(KEY_ENABLED, false))
        private set
    /** Tamaño del archivo actual (y del anterior), para mostrarlo en Ajustes. */
    var bytes by mutableStateOf(0L)
        private set
    /** Líneas guardadas (aproximadas: se cuentan al refrescar y al escribir). */
    var lines by mutableStateOf(0)
        private set
    var sending by mutableStateOf(false)
        private set
    var lastSentAt by mutableStateOf(prefs.getLong(KEY_LAST_SENT, 0L))
        private set
    var lastLogId by mutableStateOf(prefs.getString(KEY_LAST_ID, "") ?: "")
        private set
    var lastError by mutableStateOf<String?>(null)
        private set

    /** Arranca el motor si el interruptor está encendido. Idempotente. */
    fun start() {
        installCrashHandler()
        if (enabled) startCapture()
        refresh()
    }

    fun enable(on: Boolean) {
        if (on == enabled) return
        enabled = on
        prefs.edit().putBoolean(KEY_ENABLED, on).apply()
        if (on) startCapture() else stopCapture()
    }

    /** Deja el registro vacío; si el motor está encendido sigue guardando desde cero. */
    fun clear() {
        synchronized(lock) {
            closeWriter()
            current.delete()
            previous.delete()
        }
        bytes = 0
        lines = 0
        lineCount = 0
        lastError = null
        if (enabled) {
            append("I", TAG, "registro borrado; captura reiniciada")
            startCapture()
        }
    }

    /** Relee el tamaño y el número de líneas del archivo (para Ajustes). */
    fun refresh() {
        scope.launch {
            val size = current.length() + previous.length()
            val count = runCatching { current.useLines { it.count() } + previous.useLines { it.count() } }.getOrDefault(0)
            lineCount = count
            bytes = size
            lines = count
        }
    }

    /**
     * Envía el registro a AI Taller (`POST /api/log.php`) con el token de la radio. Se manda la cola
     * más reciente, recortada si hace falta para no pasar el límite del servidor.
     */
    fun send(endpoint: String, token: String, deviceId: String, deviceName: String, appVersion: String) {
        if (sending) return
        if (token.isBlank()) {
            lastError = "Falta el token de la radio"
            return
        }
        if (endpoint.isBlank()) {
            lastError = "Falta el servidor"
            return
        }
        sending = true
        lastError = null
        scope.launch {
            try {
                flush()
                val (text, truncated, totalBytes) = readRecent()
                if (text.isBlank()) {
                    lastError = "Todavía no hay registro. Enciende el motor y usa la app un rato."
                    return@launch
                }
                val created = current.lastModified().takeIf { it > 0 } ?: System.currentTimeMillis()
                val payload = JSONObject().apply {
                    put("schema", 1)
                    put("device", JSONObject().apply {
                        put("id", deviceId)
                        put("name", deviceName)
                        put("vehicle", TallerSnapshot.VEHICLE)
                        put("app", "SHT Car $appVersion")
                    })
                    put("log", JSONObject().apply {
                        put("created_at", created / 1000)
                        put("bytes", totalBytes)
                        put("lines", text.count { it == '\n' } + 1)
                        put("truncated", truncated)
                        put("text", text)
                    })
                }
                val (code, body) = post(logUrl(endpoint), payload.toString(), token)
                if (code in 200..299) {
                    val id = runCatching { JSONObject(body).optString("id") }.getOrDefault("")
                    lastLogId = id
                    lastSentAt = System.currentTimeMillis()
                    prefs.edit().putLong(KEY_LAST_SENT, lastSentAt).putString(KEY_LAST_ID, id).apply()
                    lastError = null
                    append("I", TAG, "registro enviado a AI Taller (${id.ifBlank { "sin id" }})")
                } else {
                    lastError = when (code) {
                        401 -> "Token inválido (401)"
                        413 -> "El registro es demasiado grande (413)"
                        404 -> "El servidor no tiene /api/log.php (404)"
                        else -> "Servidor HTTP $code"
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                lastError = t.message ?: t.javaClass.simpleName
            } finally {
                sending = false
            }
        }
    }

    // —— Captura ——

    private fun startCapture() {
        if (capture?.isActive == true) return
        installCrashHandler()
        current.parentFile?.mkdirs()
        append("I", TAG, "captura iniciada · SHT Car ${appVersion()} · Android ${Build.VERSION.RELEASE} · ${deviceName()}")
        capture = scope.launch {
            try {
                val cmd = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    arrayOf("logcat", "-v", "threadtime", "--pid=${Process.myPid()}")
                } else {
                    arrayOf("logcat", "-v", "threadtime")
                }
                val p = ProcessBuilder(*cmd).redirectErrorStream(true).start()
                logcatProcess = p
                p.inputStream.bufferedReader().use { reader ->
                    while (currentCoroutineContext().isActive) {
                        val line = reader.readLine() ?: break
                        appendRaw(line)
                    }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                append("E", TAG, "no se pudo leer logcat: ${t.message ?: t.javaClass.simpleName}")
            } finally {
                logcatProcess = null
            }
        }
    }

    private fun stopCapture() {
        capture?.cancel()
        capture = null
        runCatching { logcatProcess?.destroy() }
        logcatProcess = null
        flush()
    }

    private fun installCrashHandler() {
        if (crashHandlerInstalled) return
        crashHandlerInstalled = true
        val previousHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            runCatching {
                append("E", "CRASH", "hilo ${thread.name}: ${error.javaClass.name}: ${error.message}\n${error.stackTraceToString()}")
                flush()
            }
            if (previousHandler != null) previousHandler.uncaughtException(thread, error) else Process.killProcess(Process.myPid())
        }
    }

    private fun append(level: String, tag: String, message: String) {
        val line = "${timestamp()} ${level.first()} $tag: $message"
        appendRaw(line)
        flush()
    }

    private fun appendRaw(line: String) {
        synchronized(lock) {
            rotateIfNeeded()
            val w = writer ?: openWriter()
            runCatching {
                w.appendLine(line)
            }
            lineCount += 1
            if (lineCount % 64 == 0) {
                w.flush()
                bytes = current.length() + previous.length()
                lines = lineCount
            }
        }
    }

    private fun openWriter(): BufferedWriter {
        current.parentFile?.mkdirs()
        val out = BufferedWriter(FileOutputStream(current, true).bufferedWriter())
        writer = out
        return out
    }

    private fun rotateIfNeeded() {
        if (current.length() < MAX_FILE_BYTES) return
        closeWriter()
        previous.delete()
        if (!current.renameTo(previous)) {
            runCatching { previous.writeBytes(current.readBytes()) }
            current.delete()
        }
    }

    private fun flush() {
        synchronized(lock) {
            runCatching { writer?.flush() }
        }
    }

    private fun closeWriter() {
        runCatching { writer?.flush() }
        runCatching { writer?.close() }
        writer = null
    }

    private fun readRecent(): Triple<String, Boolean, Long> {
        val cap = MAX_SEND_BYTES
        val all = buildList {
            if (previous.isFile) add(previous.readBytes())
            if (current.isFile) add(current.readBytes())
        }.fold(ByteArray(0)) { acc, part -> acc + part }
        val total = all.size.toLong()
        if (all.isEmpty()) return Triple("", false, 0)
        val tail = if (all.size > cap) all.copyOfRange(all.size - cap, all.size) else all
        val text = String(tail, Charsets.UTF_8)
        return Triple(if (all.size > cap) "…[recortado: se envían los últimos ${cap / 1024} KB]\n$text" else text, all.size > cap, total)
    }

    private fun post(url: String, body: String, token: String): Pair<Int, String> {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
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
            val stream = if (code in 200..299) connection.inputStream else connection.errorStream
            val text = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            code to text
        } finally {
            connection.disconnect()
        }
    }

    private fun logUrl(endpoint: String): String {
        val base = endpoint.trim().trimEnd('/')
        return if (base.endsWith("/api/log.php")) base else "$base/api/log.php"
    }

    private fun timestamp(): String = String.format(Locale.US, "%s", java.text.SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(java.util.Date()))

    private fun deviceName(): String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()

    private fun appVersion(): String = runCatching {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty()

    private companion object {
        const val TAG = "SHTLOG"
        const val PREFS = "launcher_log"
        const val KEY_ENABLED = "enabled"
        const val KEY_LAST_SENT = "last_sent"
        const val KEY_LAST_ID = "last_id"
        /** Se rota al llegar a 1 MB; se conserva el archivo anterior (2 MB en total). */
        const val MAX_FILE_BYTES = 1_000_000L
        /** Texto máximo que se envía (el servidor acepta cuerpos de hasta 2 MB). */
        const val MAX_SEND_BYTES = 1_200_000
    }
}
