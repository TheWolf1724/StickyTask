// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import java.io.File
import java.security.MessageDigest

/** Deja en [carpeta] el APK completo y comprobado, o lanza [FalloActualizacion]. */
class GestorDescarga(
    private val carpeta: File,
    private val cliente: ClienteGitHub,
    private val espacioLibre: () -> Long = { carpeta.usableSpace },
) {

    fun descargar(apk: ApkPublicado, comprobar: () -> Unit, progreso: (Long) -> Unit): File {
        // El nombre sale de la huella: un trozo de otra versión nunca se mezcla con esta.
        val completo = File(carpeta, "${apk.sha256}.apk")
        val parte = File(carpeta, "${apk.sha256}.part")
        carpeta.mkdirs()
        carpeta.listFiles()?.filter { it != completo && it != parte }?.forEach { it.delete() }

        if (completo.isFile) {
            if (esCorrecto(completo, apk)) return completo
            completo.delete()
        }
        if (parte.length() > apk.tamano) parte.delete()

        // Además de la descarga, Android hace su propia copia al instalar.
        if (espacioLibre() < (apk.tamano - parte.length()) + apk.tamano + MARGEN) {
            parte.delete()
            throw FalloActualizacion(ErrorActualizacion.ESPACIO)
        }
        if (parte.length() < apk.tamano) {
            cliente.descargar(apk.url, parte, apk.tamano, comprobar, progreso)
        }
        if (!esCorrecto(parte, apk)) {
            parte.delete()
            throw FalloActualizacion(ErrorActualizacion.VERIFICACION)
        }
        if (!parte.renameTo(completo)) throw FalloActualizacion(ErrorActualizacion.ESPACIO)
        return completo
    }

    private fun esCorrecto(fichero: File, apk: ApkPublicado) =
        fichero.length() == apk.tamano && sha256(fichero) == apk.sha256

    companion object {
        private const val MARGEN = 10L * 1024 * 1024

        fun carpeta(cache: File) = File(cache, "actualizacion")

        fun sha256(fichero: File): String {
            val resumen = MessageDigest.getInstance("SHA-256")
            fichero.inputStream().use { entrada ->
                val bloque = ByteArray(64 * 1024)
                while (true) {
                    val leidos = entrada.read(bloque)
                    if (leidos < 0) break
                    resumen.update(bloque, 0, leidos)
                }
            }
            return hexadecimal(resumen.digest())
        }

        fun hexadecimal(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
    }
}
