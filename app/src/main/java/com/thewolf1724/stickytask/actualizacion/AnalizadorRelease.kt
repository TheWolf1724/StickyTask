// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import org.json.JSONException
import org.json.JSONObject

/** Lógica pura de "¿hay versión nueva?", separada de la red para poder probarla. */
object AnalizadorRelease {

    private const val MAX_LINEAS = 12
    private const val MAX_CARACTERES = 900
    private const val MAX_TAMANO = 200L * 1024 * 1024
    private val HUELLA = Regex("sha256:([0-9a-fA-F]{64})")

    /**
     * Interpreta la respuesta de releases/latest frente a [instalada]. La dirección del APK no se toma
     * de la respuesta: se compone con [urlAssets] y su id, así no puede apuntar a otro repositorio.
     */
    fun interpretar(cuerpo: String, instalada: Version, urlAssets: String): ResultadoActualizacion {
        val json = try {
            JSONObject(cuerpo)
        } catch (_: JSONException) {
            return ResultadoActualizacion.Fallo(ErrorActualizacion.RESPUESTA)
        }
        if (json.optBoolean("draft") || json.optBoolean("prerelease")) return ResultadoActualizacion.AlDia

        val version = Version.analizar(json.optString("tag_name"))
            ?: return ResultadoActualizacion.Fallo(ErrorActualizacion.RESPUESTA)
        if (version <= instalada) return ResultadoActualizacion.AlDia

        val apk = buscarApk(json, urlAssets) ?: return ResultadoActualizacion.Fallo(ErrorActualizacion.SIN_APK)
        val notas = if (json.isNull("body")) "" else acotar(json.optString("body"))
        return ResultadoActualizacion.HayNueva(version, notas, apk)
    }

    /** Primer .apk subido por completo, de tamaño razonable y con huella SHA-256; null si no hay ninguno. */
    private fun buscarApk(json: JSONObject, urlAssets: String): ApkPublicado? {
        val adjuntos = json.optJSONArray("assets") ?: return null
        return (0 until adjuntos.length()).firstNotNullOfOrNull { i ->
            val adjunto = adjuntos.optJSONObject(i) ?: return@firstNotNullOfOrNull null
            val id = adjunto.optLong("id")
            val tamano = adjunto.optLong("size")
            val huella = HUELLA.matchEntire(adjunto.optString("digest"))?.groupValues?.get(1)
            val valido = adjunto.optString("name").endsWith(".apk", ignoreCase = true) &&
                adjunto.optString("state", "uploaded") == "uploaded" && id > 0 && tamano in 1..MAX_TAMANO
            if (valido && huella != null) ApkPublicado("$urlAssets$id", tamano, huella.lowercase()) else null
        }
    }

    private fun acotar(notas: String): String {
        val texto = notas.replace("\r\n", "\n").trim()
        val recortado = texto.lineSequence().take(MAX_LINEAS).joinToString("\n")
        return if (recortado.length <= MAX_CARACTERES) recortado else recortado.take(MAX_CARACTERES).trimEnd() + "…"
    }
}
