package com.fabian.downloader.services

import com.fabian.downloader.R
import com.fabian.downloader.MyApplication
import com.fabian.downloader.ui.AppSettings
import com.fabian.downloader.utils.LocaleHelper

object YtdlpErrorResolver {

    fun resolveUserFacingError(e: Throwable, lastLine: String): String {
        val appCtx = try { MyApplication.getInstance() } catch (_: Exception) { null }
        val ctx = if (appCtx != null) {
            LocaleHelper.applyLocale(appCtx, AppSettings.language)
        } else null

        fun getStr(resId: Int, fallback: String): String = ctx?.getString(resId) ?: fallback

        val actualException = if (e is Exception && e.cause != null && e.message?.contains(e.cause!!.javaClass.name) == true) e.cause!! else e
        val msg = actualException.message ?: e.message ?: ""
        val lowerMsg = msg.lowercase()
        val lowerClass = actualException.javaClass.name.lowercase()
        val lowerLine = lastLine.lowercase()

        if (lowerClass.contains("youtubedlexception") || lowerClass.contains("youtubedl") || lowerMsg.contains("youtubedl")) {
            val combined = "$lowerMsg $lowerLine"
            if (combined.contains("process id already exists")) {
                return getStr(R.string.downloads_error_process_stuck, "Proceso atascado")
            }
            if (combined.contains("sign in to confirm") || combined.contains("private video") ||
                combined.contains("login required") || combined.contains("please log in") ||
                combined.contains("requires login") || combined.contains("only available to registered") ||
                combined.contains("not a bot")
            ) {
                return getStr(R.string.downloads_error_requires_login, "Requiere inicio de sesión")
            }
            if (combined.contains("http error 429") || combined.contains("too many requests")) {
                return getStr(R.string.downloads_error_rate_limited, "Demasiadas solicitudes. Intenta de nuevo en unos minutos.")
            }
            if (combined.contains("http error 404") || combined.contains("404 not found") || combined.contains("http error 410")) {
                return getStr(R.string.downloads_error_not_found, "El contenido ya no está disponible en el enlace indicado.")
            }
            if (combined.contains("geo") && (combined.contains("blocked") || combined.contains("not available") || combined.contains("country"))) {
                return getStr(R.string.downloads_error_geo_blocked, "Este contenido no está disponible en tu región.")
            }
            if (combined.contains("requested format") || combined.contains("format is not available") || combined.contains("no video formats found")) {
                return getStr(R.string.downloads_error_format_unavailable, "El formato o calidad solicitados no están disponibles para este enlace.")
            }
            if (combined.contains("unavailable") || combined.contains("has been removed")) {
                return getStr(R.string.downloads_error_unavailable, "Video no disponible o privado")
            }
            if (combined.contains("canceled") || lowerClass.contains("canceled")) {
                return getStr(R.string.downloads_error_interrupted, "Descarga interrumpida")
            }
            if (combined.contains("http error 403") || combined.contains("403 forbidden")) {
                return getStr(R.string.downloads_error_access_denied, "Acceso denegado (403)")
            }
            if (combined.contains("no space left") || combined.contains("enospc") || combined.contains("disk full")) {
                return getStr(R.string.downloads_error_storage, "Espacio insuficiente")
            }
            if (combined.contains("timed out") || combined.contains("timeout") || combined.contains("unable to resolve host") || combined.contains("network is unreachable") || combined.contains("connection reset")) {
                return getStr(R.string.downloads_error_network_retry, "Error de red — reintentar")
            }
            if (combined.contains("unable to extract") || combined.contains("signature") || combined.contains("cipher") || combined.contains("extractor error")) {
                return getStr(R.string.downloads_error_extractor, "Error interno del extractor (toca para ver detalles)")
            }
            val conciseDetail = extractConciseYtdlpError(msg, lastLine)
            if (conciseDetail.isNotEmpty()) {
                return conciseDetail
            }
            return getStr(R.string.downloads_error_generic, "No se pudo completar la descarga")
        }

        if (actualException is java.io.InterruptedIOException || lowerClass.contains("interruptedioexception") || lowerMsg.contains("interrupted")) {
            return getStr(R.string.downloads_error_interrupted, "Descarga interrumpida")
        }

        if (lowerMsg.contains("not initialized") || (lowerClass.contains("illegalstateexception") && lowerMsg.contains("initialized"))) {
            return getStr(R.string.downloads_error_retry, "Error — reintentar")
        }

        if (lowerMsg.contains("no space left") || lowerMsg.contains("enospc") || lowerMsg.contains("disk full")) {
            return getStr(R.string.downloads_error_storage, "Espacio insuficiente")
        }
        if (lowerMsg.contains("timeout") || lowerMsg.contains("connection") || lowerMsg.contains("network")) {
            return getStr(R.string.downloads_error_network_retry, "Error de red — reintentar")
        }

        val fallBackMsg = lastLine.ifEmpty { msg }
        return fallBackMsg.ifEmpty { getStr(R.string.downloads_error_unknown, "Error desconocido") }
    }

    /**
     * Detecta exclusivamente errores de red o fallos temporales susceptibles de
     * reintento en el mismo nivel. Errores persistentes como 403, 429 o fallos
     * de extracción pasan al siguiente nivel de fallback o fallan limpiamente.
     */
    fun isNetworkOrTemporaryError(e: Throwable, line: String): Boolean {
        if (e is java.io.InterruptedIOException) return true
        val lowerMsg = (e.message ?: "").lowercase()
        val lowerClass = e.javaClass.name.lowercase()
        val lowerLine = line.lowercase()
        val keywords = listOf(
            "timeout", "time out", "timed out", "connection reset", "connection refused",
            "connection closed", "connection aborted", "unable to resolve host",
            "network is unreachable", "502", "503", "504",
            "read error", "broken pipe", "ssl", "socket", "try again",
            "read interrupted", "interruptedioexception",
            "not initialized", "instance not initialized",
            "temporary failure", "handshake", "unexpected end of stream",
            "software caused connection abort"
        )
        return keywords.any { lowerMsg.contains(it) || lowerClass.contains(it) || lowerLine.contains(it) }
    }

    fun isFatalUnrecoverableError(e: Throwable, line: String): Boolean {
        val lowerMsg = (e.message ?: "").lowercase()
        val lowerClass = e.javaClass.name.lowercase()
        val lowerLine = line.lowercase()
        val fatalKeywords = listOf(
            "private video", "this video is private", "video unavailable",
            "this video has been removed", "account has been terminated",
            "http error 404", "404 not found", "requires payment",
            "members-only content", "drm protected", "login required",
            "sign in to confirm your age", "this video is only available to registered users",
            "unsupported url"
        )
        return fatalKeywords.any { lowerMsg.contains(it) || lowerClass.contains(it) || lowerLine.contains(it) }
    }

    fun isExtractorOrCipherError(e: Throwable, line: String = ""): Boolean {
        val lowerMsg = (e.message ?: "").lowercase()
        val lowerClass = e.javaClass.name.lowercase()
        val lowerLine = line.lowercase()
        val keywords = listOf(
            "player api", "player client", "web player api", "requested format",
            "format is not available", "no video formats found", "quickjs",
            "signature", "cipher", "nsig", "extract_yt_initial_data",
            "unable to extract", "extractor error",
            "unable to download webpage", "http error 403", "403 forbidden",
            "access denied", "unable to download json", "this video is unavailable from this endpoint",
            "solving js challenges", "streamgobbler", "signature extraction",
            "token parameter not found", "cannot download video data"
        )
        return keywords.any { lowerMsg.contains(it) || lowerClass.contains(it) || lowerLine.contains(it) }
    }

    private fun extractConciseYtdlpError(msg: String, lastLine: String): String {
        val candidates = (msg.lineSequence() + lastLine.lineSequence())
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .toList()

        val errorLine = candidates.lastOrNull { it.startsWith("ERROR:", ignoreCase = true) }
            ?: candidates.lastOrNull { line ->
                val l = line.lowercase()
                l.contains("error:") || l.contains("aria2c") || l.contains("ffmpeg") || l.contains("failed")
            }
            ?: candidates.lastOrNull()
            ?: return ""

        val cleaned = errorLine
            .removePrefix("ERROR:")
            .removePrefix("error:")
            .replace(Regex("""\s+"""), " ")
            .trim()
        if (cleaned.isEmpty() || cleaned.equals("youtubedl", ignoreCase = true)) {
            return ""
        }
        return if (cleaned.length > 160) cleaned.take(157) + "..." else cleaned
    }
}
