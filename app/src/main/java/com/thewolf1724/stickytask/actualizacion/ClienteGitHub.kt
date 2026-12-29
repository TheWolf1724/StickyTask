// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Peticiones a la API de GitHub, siguiendo las redirecciones a mano para no reenviar el
 * Authorization fuera de ella. Los fallos salen como [FalloActualizacion]; no se registra ni se propaga la excepción
 * original, que podría llevar la cabecera dentro.
 */
class ClienteGitHub(
    private val token: String,
    private val abrir: (String) -> HttpURLConnection = { URL(it).openConnection() as HttpURLConnection },
) {

    /** Cuerpo de la respuesta, leído entero y acotado. */
    fun obtener(url: String): String = pedir(url, "application/vnd.github+json") { conexion ->
        conexion.inputStream.use(::leerAcotado).decodeToString()
    }

    /**
     * Descarga en [parte], continuando lo que ya tuviera si el servidor responde 206.
     * Al terminar, [parte] mide exactamente [tamano]. [comprobar] puede lanzar para cancelar.
     */
    fun descargar(url: String, parte: File, tamano: Long, comprobar: () -> Unit, progreso: (Long) -> Unit) {
        val desde = parte.length()
        pedir(url, "application/octet-stream", desde) { conexion ->
            val continua = conexion.responseCode == HttpURLConnection.HTTP_PARTIAL
            try {
                if (continua && conexion.getHeaderField("Content-Range")?.startsWith("bytes $desde-") != true) {
                    throw FalloActualizacion(ErrorActualizacion.RESPUESTA)
                }
                conexion.inputStream.use { copiar(it, parte, if (continua) desde else 0, tamano, comprobar, progreso) }
            } catch (e: FalloActualizacion) {
                // Sin espacio o con datos que no cuadran, lo descargado no sirve para continuar.
                parte.delete()
                throw e
            }
        }
        // Se cortó antes de tiempo: lo descargado se conserva para continuar en el próximo intento.
        if (parte.length() < tamano) throw FalloActualizacion(ErrorActualizacion.RED)
    }

    private fun copiar(
        entrada: InputStream,
        parte: File,
        desde: Long,
        tamano: Long,
        comprobar: () -> Unit,
        progreso: (Long) -> Unit,
    ) {
        val salida = escribiendo { FileOutputStream(parte, desde > 0) }
        var total = desde
        salida.use {
            val bloque = ByteArray(64 * 1024)
            while (true) {
                val leidos = entrada.read(bloque)
                // Después de leer: es donde se espera, y tras cancelar no hay que avisar de más progreso.
                comprobar()
                if (leidos < 0) break
                total += leidos
                if (total > tamano) throw FalloActualizacion(ErrorActualizacion.VERIFICACION)
                escribiendo { salida.write(bloque, 0, leidos) }
                progreso(total)
            }
        }
    }

    private fun <T> escribiendo(accion: () -> T): T = try {
        accion()
    } catch (_: IOException) {
        throw FalloActualizacion(ErrorActualizacion.ESPACIO)
    }

    private fun <T> pedir(url: String, tipo: String, desde: Long = 0, usar: (HttpURLConnection) -> T): T {
        var actual = url
        var autorizar = true
        try {
            repeat(MAX_SALTOS) {
                // Una vez fuera de la API ya no se vuelve a enviar, aunque la redirección devuelva a ella.
                autorizar = autorizar && llevaAutorizacion(actual)
                val conexion = abrir(actual)
                try {
                    if (autorizar) {
                        if (token.isNotEmpty()) conexion.setRequestProperty("Authorization", "Bearer $token")
                        conexion.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
                    }
                    conexion.setRequestProperty("Accept", tipo)
                    conexion.setRequestProperty("User-Agent", "StickyTask-Updater")
                    if (desde > 0) {
                        conexion.setRequestProperty("Range", "bytes=$desde-")
                        conexion.setRequestProperty("Accept-Encoding", "identity")
                    }
                    conexion.instanceFollowRedirects = false
                    conexion.connectTimeout = TIEMPO
                    conexion.readTimeout = TIEMPO
                    when (val codigo = conexion.responseCode) {
                        in 200..299 -> return usar(conexion)
                        301, 302, 303, 307, 308 ->
                            actual = resolverRedireccion(actual, conexion.getHeaderField("Location"))
                                ?: throw FalloActualizacion(ErrorActualizacion.RESPUESTA)
                        else -> throw FalloActualizacion(errorDe(codigo))
                    }
                } finally {
                    conexion.disconnect()
                }
            }
        } catch (_: IOException) {
            throw FalloActualizacion(ErrorActualizacion.RED)
        } catch (_: IllegalArgumentException) {
            // Un token con caracteres imposibles en una cabecera.
            throw FalloActualizacion(ErrorActualizacion.TOKEN)
        }
        throw FalloActualizacion(ErrorActualizacion.RESPUESTA)
    }

    companion object {
        private const val TIEMPO = 10_000
        private const val MAX_BYTES = 256 * 1024
        private const val MAX_SALTOS = 5

        /**
         * El Authorization solo viaja por HTTPS y a la API de GitHub, que redirige a sí misma si el
         * repositorio cambia de nombre. Nunca a otro servidor, ni siquiera de GitHub.
         */
        fun llevaAutorizacion(url: String): Boolean {
            val destino = try {
                URL(url)
            } catch (_: IOException) {
                return false
            }
            return destino.protocol == "https" && destino.host.equals("api.github.com", ignoreCase = true) &&
                destino.port in setOf(-1, 443) && destino.userInfo == null
        }

        fun errorDe(codigo: Int): ErrorActualizacion = when (codigo) {
            401 -> ErrorActualizacion.TOKEN
            403, 429 -> ErrorActualizacion.LIMITE
            404 -> ErrorActualizacion.NO_ENCONTRADA
            else -> ErrorActualizacion.RED
        }

        /** Lee hasta el final: una sola lectura puede devolver solo un trozo de la respuesta. */
        fun leerAcotado(entrada: InputStream): ByteArray {
            val salida = ByteArrayOutputStream()
            val bloque = ByteArray(8 * 1024)
            while (true) {
                val leidos = entrada.read(bloque)
                if (leidos < 0) return salida.toByteArray()
                if (salida.size() + leidos > MAX_BYTES) throw FalloActualizacion(ErrorActualizacion.RESPUESTA)
                salida.write(bloque, 0, leidos)
            }
        }

        /** URL destino de una redirección: resuelve una relativa y solo acepta HTTPS; null si no vale. */
        fun resolverRedireccion(actual: String, location: String?): String? {
            if (location.isNullOrBlank()) return null
            val destino = try {
                URL(URL(actual), location).toString()
            } catch (_: IOException) {
                return null
            }
            return if (destino.startsWith("https://")) destino else null
        }
    }
}
