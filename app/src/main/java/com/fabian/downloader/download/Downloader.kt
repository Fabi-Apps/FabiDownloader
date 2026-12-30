package com.fabian.downloader.download

import android.util.Log
import com.fabian.downloader.MyApplication
import com.fabian.downloader.configs.Config
import com.fabian.downloader.network.ConnectionService
import com.fabian.downloader.services.YtdlpErrorResolver
import com.fabian.downloader.ui.AppSettings
import com.fabian.downloader.utils.YtdlpParser
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.fabian.downloader.util.DownloadUtil

/**
 * EJECUTOR DEL MOTOR (estructura portada de Seal: `Downloader.kt` / `DownloaderV2Impl`)
 *
 * Filosofía de Seal: UNA ejecución limpia por intento, con el proceso
 * identificado por taskId y cancelable vía `destroyProcessById`. Sin watchdogs
 * que maten descargas sanas (el antiguo watchdog abortaba el proceso a los
 * 35-60s sin salida, cuando yt-dlp puede tardar más resolviendo retos JS),
 * sin cascadas de 4 niveles y sin borrado de parciales: los ".part" se
 * reutilizan gracias a `--continue`.
 *
 * El progreso se reporta con el mismo contrato que la UI ya espera:
 * `(progress: Float, sizeText: String, speedText: String)`.
 */
object Downloader {

    private const val TAG = "DownloadEngine"
    private const val MAX_TRANSIENT_RETRIES_PER_LEVEL = 2
    private val engineScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lastOutputPaths = java.util.concurrent.ConcurrentHashMap<String, String>()

    private val MERGER_PATH_REGEX = Regex("""\[Merger\]\s+Merging formats into\s+"([^"]+)"""")
    private val EXTRACT_AUDIO_REGEX = Regex("""\[ExtractAudio\]\s+Destination:\s+(.+)$""")
    private val VIDEO_CONVERTOR_REGEX = Regex("""\[VideoConvertor\].*?Destination:\s+(.+)$""")
    private val DOWNLOAD_DEST_REGEX = Regex("""\[download\]\s+Destination:\s+(.+)$""")
    private val ALREADY_DOWNLOADED_REGEX = Regex("""\[download\]\s+(.+?)\s+has already been downloaded""")

    fun consumeLastOutputPath(taskId: String): String? = lastOutputPaths.remove(taskId)

    private fun extractOutputPath(line: String): String? {
        val trimmed = line.trim()
        MERGER_PATH_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it.trim() }
        VIDEO_CONVERTOR_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it.trim() }
        EXTRACT_AUDIO_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it.trim() }
        ALREADY_DOWNLOADED_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it.trim() }
        DOWNLOAD_DEST_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.let { return it.trim() }
        return null
    }

    /**
     * Descarga una tarea con el motor de yt-dlp o descarga directa para imágenes HTTP.
     *
     * @return true si la descarga se completó; lanza excepción en caso contrario.
     * @throws CancellationException si la tarea fue pausada, cancelada o borrada.
     * @throws Exception con prefijo [Config.STATUS_FAILED_PREFIX] y mensaje
     *         apto para el usuario si la descarga falló de forma irrecuperable.
     */
    suspend fun downloadVideo(
        task: DownloadTask,
        customizer: ((com.yausername.youtubedl_android.YoutubeDLRequest) -> Unit)? = null,
        onProgress: (progress: Float, sizeText: String, speedText: String) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val connectionService = ConnectionService()
        var lastLine = ""
        var lastError: Throwable = Exception("Error en la descarga")
        lastOutputPaths.remove(task.taskId)

        // Imágenes: intentar descarga HTTP directa si es un enlace http/https válido.
        if (com.fabian.downloader.utils.PathUtils.isImageFormat(task.format)) {
            val isDirectHttp = task.url.startsWith("http://", ignoreCase = true) ||
                task.url.startsWith("https://", ignoreCase = true)
            if (isDirectHttp) {
                try {
                    val destFile = java.io.File(task.destFolder, "${task.fileNameWithoutExt}.${task.format.lowercase()}")
                    val ok = com.fabian.downloader.services.SnapChunkDownloader.downloadDirectMedia(
                        mediaUrl = task.url,
                        destFolder = task.destFolder,
                        fileNameWithoutExt = task.fileNameWithoutExt,
                        format = task.format,
                        processId = task.taskId
                    ) { progress, sizeText, speedText ->
                        onProgress(progress, sizeText, speedText)
                    }
                    if (ok && destFile.exists() && destFile.length() > 0L) {
                        lastOutputPaths[task.taskId] = destFile.absolutePath
                        return@withContext true
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w(TAG, "Descarga directa de imagen falló (taskId=${task.taskId}): ${e.message}")
                    lastError = e
                }
            }
            val appCtx = try { MyApplication.getInstance() } catch (_: Exception) { null }
            val msg = appCtx?.getString(com.fabian.downloader.R.string.downloads_error_image_unsupported)
                ?: "No se pudo descargar la imagen desde este enlace"
            throw Exception(Config.STATUS_FAILED_PREFIX + msg)
        }

        MyApplication.getInstance().ensureInitialized()

        // Asegurar que no quede un proceso huérfano con el mismo id.
        destroyQuietly(task.taskId)

        val isYoutube = com.fabian.downloader.utils.UrlUtils.isYoutubeUrl(task.url)
        val aria2cReadyAtLevel0 = com.fabian.downloader.util.DownloadUtil.shouldUseAria2c(0)

        // Progresión de niveles del motor (siempre activa ante fallos recuperables):
        // - Con YouTube y aria2c: 0 (aria2c + cliente por defecto) -> 1 (nativo + formato flexible) -> 2 (nativo + clientes ios,mweb sin embeds opcionales)
        // - Con YouTube sin aria2c: 0 (nativo + cliente por defecto) -> 1 (nativo + clientes ios,mweb sin embeds opcionales)
        // - Otros sitios con aria2c: 0 (aria2c) -> 1 (nativo + formato flexible)
        // - Otros sitios sin aria2c: 0 (nativo) -> 1 (si autoRetry, formato flexible sin embeds opcionales)
        val maxLevels = when {
            isYoutube && aria2cReadyAtLevel0 -> 3
            isYoutube || aria2cReadyAtLevel0 -> 2
            AppSettings.autoRetry -> 2
            else -> 1
        }
        var level = 0
        var transientRetriesThisLevel = 0
        val recentLines = ArrayDeque<String>()
        val errorLines = mutableListOf<String>()

        fun recordDiagnosticLine(rawLine: String) {
            val trimmed = rawLine.trim()
            if (trimmed.isEmpty()) return
            if (recentLines.size >= 15) recentLines.removeFirst()
            recentLines.addLast(trimmed)
            val lower = trimmed.lowercase()
            if (lower.contains("error:") || lower.contains("failed") || lower.contains("unable to") ||
                lower.contains("http error") || lower.contains("exception") || lower.contains("aria2c")
            ) {
                if (errorLines.size >= 8) errorLines.removeAt(0)
                errorLines.add(trimmed)
            }
        }

        fun buildDiagnosticLine(): String {
            return errorLines.lastOrNull()
                ?: recentLines.lastOrNull()
                ?: lastLine
        }

        while (level < maxLevels) {
            throwIfCancelled()
            destroyQuietly(task.taskId)
            recentLines.clear()
            errorLines.clear()

            try {
                val request = TaskFactory.buildRequest(
                    task = task,
                    fallbackLevel = level,
                    customizer = customizer
                )

                onProgress(0f, Config.STATUS_CALCULATING, Config.STATUS_CONNECTING)
                Log.i(TAG, "Iniciando descarga taskId=${task.taskId} (nivel=$level/${maxLevels - 1}, reintento=$transientRetriesThisLevel, aria2c=${level == 0 && aria2cReadyAtLevel0}, url=${task.url})")

                var lastUiUpdate = 0L
                var lastReportedProgress = -1f
                var maxObservedRawProgress = 0f
                var isSecondTrack = false
                var lastDetectedSpeed = Config.STATUS_CONNECTING
                var lastDetectedSize = Config.STATUS_CALCULATING

                YoutubeDL.getInstance().execute(request, task.taskId) { rawProgress, _, line ->
                    lastLine = line
                    recordDiagnosticLine(line)
                    Log.d(TAG, "[${task.taskId}] $line")

                    extractOutputPath(line)?.let { capturedPath ->
                        if (capturedPath.isNotBlank()) {
                            lastOutputPaths[task.taskId] = capturedPath
                        }
                    }

                    DownloadUtil.parseSpeed(line)?.let { lastDetectedSpeed = it }
                    DownloadUtil.parseSize(line)?.let { lastDetectedSize = it }

                    val isPostProc = DownloadUtil.isPostProcessingLine(line)

                    // Descarga en dos pistas (video + audio): al terminar la
                    // primera (~100%), la segunda reinicia el progreso bruto.
                    if (!isSecondTrack && maxObservedRawProgress >= 80f &&
                        rawProgress < 20f && lowerContainsDownload(line)
                    ) {
                        isSecondTrack = true
                        maxObservedRawProgress = 0f
                    }
                    if (rawProgress > maxObservedRawProgress) {
                        maxObservedRawProgress = rawProgress
                    }

                    val computedProgress: Float = when {
                        isPostProc -> 99f
                        isSecondTrack -> 85f + (maxObservedRawProgress * 0.13f)
                        else -> maxObservedRawProgress.coerceIn(0f, 98f)
                    }

                    val smoothedProgress =
                        if (computedProgress >= lastReportedProgress || isPostProc) computedProgress
                        else lastReportedProgress

                    val now = System.currentTimeMillis()
                    val isProgressAdvanced = (smoothedProgress - lastReportedProgress) >= 0.5f
                    val isMilestone = smoothedProgress == 0f || smoothedProgress >= 99f || isPostProc
                    val isTimeElapsed = now - lastUiUpdate >= 250

                    if (isMilestone || (isProgressAdvanced && now - lastUiUpdate >= 150) || isTimeElapsed) {
                        lastUiUpdate = now
                        lastReportedProgress = smoothedProgress

                        var speedText = lastDetectedSpeed
                        var sizeText = lastDetectedSize

                        if (smoothedProgress >= 98f || isPostProc) {
                            speedText = Config.STATUS_FINALIZING
                        } else if (speedText == Config.STATUS_CONNECTING &&
                            (smoothedProgress > 0f || line.lowercase().contains("[download]"))
                        ) {
                            speedText = Config.STATUS_DOWNLOADING
                        }

                        val cleanSpeed = YtdlpParser.formatSpeed(speedText)
                        val cleanSize = YtdlpParser.formatSize(sizeText)
                        onProgress(smoothedProgress, cleanSize, cleanSpeed)
                    }
                }

                // Éxito: salida limpia.
                destroyQuietly(task.taskId)
                return@withContext true
            } catch (t: Throwable) {
                lastError = t
                if (t is YoutubeDL.CanceledException) {
                    lastOutputPaths.remove(task.taskId)
                    throw CancellationException("Descarga cancelada/pausada")
                }
                if (t is CancellationException) {
                    lastOutputPaths.remove(task.taskId)
                    throw t
                }
                if (!isActive) {
                    lastOutputPaths.remove(task.taskId)
                    throw CancellationException("Descarga cancelada/pausada")
                }

                destroyQuietly(task.taskId)
                val diagLine = buildDiagnosticLine()
                Log.w(TAG, "Intento fallido taskId=${task.taskId} (nivel=$level): ${t.message} | $diagLine")

                if (YtdlpErrorResolver.isFatalUnrecoverableError(t, diagLine)) {
                    lastOutputPaths.remove(task.taskId)
                    Log.w(TAG, "Error irrecuperable (taskId=${task.taskId}): $diagLine")
                    throw failed(t, diagLine, recentLines.toList())
                }

                // Auto-sanado en segundo plano si el extractor/firma quedó desactualizado.
                if (YtdlpErrorResolver.isExtractorOrCipherError(t, diagLine)) {
                    try {
                        val appCtx = MyApplication.getInstance()
                        engineScope.launch {
                            try {
                                com.fabian.downloader.managers.YtdlpUpdateManager
                                    .autoUpdateSilentlyOnFailure(appCtx)
                            } catch (updEx: Exception) {
                                Log.w(TAG, "Auto-actualización de yt-dlp falló: ${updEx.message}")
                            }
                        }
                    } catch (_: Exception) {
                    }
                }

                val isNetworkOrTemporary = !connectionService.checkConnection() ||
                    YtdlpErrorResolver.isNetworkOrTemporaryError(t, diagLine)

                if (isNetworkOrTemporary && transientRetriesThisLevel < MAX_TRANSIENT_RETRIES_PER_LEVEL) {
                    transientRetriesThisLevel++
                    Log.w(TAG, "Error de red transitorio (taskId=${task.taskId}, intento $transientRetriesThisLevel/$MAX_TRANSIENT_RETRIES_PER_LEVEL): ${t.message}")
                    var secondsWaited = 0
                    while (secondsWaited < 5 && !connectionService.checkConnection()) {
                        throwIfCancelled()
                        delay(1000)
                        secondsWaited++
                    }
                    if (connectionService.checkConnection()) {
                        onProgress(-1f, Config.STATUS_DOWNLOADING, Config.STATUS_RETRYING)
                        delay(1500L * transientRetriesThisLevel)
                        continue
                    }
                }

                // Sin reintentos transitorios restantes en este nivel: pasar al siguiente.
                if (level + 1 < maxLevels) {
                    Log.w(TAG, "Nivel $level fallido (taskId=${task.taskId}). Pasando a nivel de reintento alternativo ${level + 1}...")
                    onProgress(-1f, Config.STATUS_DOWNLOADING, Config.STATUS_RETRYING)
                    delay(800)
                }
                level++
                transientRetriesThisLevel = 0
            }
        }

        lastOutputPaths.remove(task.taskId)
        throw failed(lastError, buildDiagnosticLine(), recentLines.toList())
    }

    // ------------------------------------------------------------------------

    private fun failed(e: Throwable, diagnosticLine: String, outputTail: List<String>): Exception {
        val message = YtdlpErrorResolver.resolveUserFacingError(e, diagnosticLine.ifEmpty { e.message ?: "" })
        return Exception(Config.STATUS_FAILED_PREFIX + message, e).apply {
            if (outputTail.isNotEmpty()) {
                addSuppressed(RuntimeException("yt-dlp output tail:\n${outputTail.joinToString("\n")}"))
            }
        }
    }

    private fun lowerContainsDownload(line: String): Boolean {
        return line.contains("[download] destination:", ignoreCase = true)
    }

    private fun destroyQuietly(processId: String) {
        try {
            YoutubeDL.getInstance().destroyProcessById(processId)
        } catch (_: Exception) {
        }
    }

    private suspend fun throwIfCancelled() {
        if (!kotlinx.coroutines.currentCoroutineContext().isActive) {
            throw CancellationException("Descarga cancelada/pausada")
        }
    }
}
