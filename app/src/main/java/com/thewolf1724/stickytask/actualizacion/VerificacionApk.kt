// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import java.io.File
import java.security.MessageDigest

data class IdentidadApk(val paquete: String, val versionCode: Long, val certificados: Set<String>)

/** Mismo paquete, misma firma y versión mayor; null si todo cuadra. */
fun compararApk(instalada: IdentidadApk, nueva: IdentidadApk?): ErrorActualizacion? = when {
    nueva == null || nueva.paquete != instalada.paquete -> ErrorActualizacion.PAQUETE
    nueva.certificados.isEmpty() || nueva.certificados != instalada.certificados -> ErrorActualizacion.FIRMA
    nueva.versionCode <= instalada.versionCode -> ErrorActualizacion.VERSION
    else -> null
}

object VerificacionApk {

    fun comprobar(context: Context, apk: File): ErrorActualizacion? {
        val gestor = context.packageManager
        val instalada = identidad { gestor.getPackageInfo(context.packageName, it) }
            ?: return ErrorActualizacion.INSTALACION
        return compararApk(instalada, identidad { gestor.getPackageArchiveInfo(apk.path, it) })
    }

    @Suppress("DEPRECATION") // GET_SIGNATURES es lo único que hay antes de Android 9.
    private fun identidad(leer: (Int) -> PackageInfo?): IdentidadApk? {
        var info: PackageInfo? = null
        var firmas: Array<Signature>? = null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info = leer(PackageManager.GET_SIGNING_CERTIFICATES)
            firmas = info?.signingInfo?.apkContentsSigners
        }
        // Algunas versiones no rellenan signingInfo al leer un fichero.
        if (firmas.isNullOrEmpty()) {
            info = leer(PackageManager.GET_SIGNATURES)
            firmas = info?.signatures
        }
        return info?.let { IdentidadApk(it.packageName, PackageInfoCompat.getLongVersionCode(it), huellas(firmas)) }
    }

    private fun huellas(firmas: Array<Signature>?): Set<String> = firmas.orEmpty().map {
        GestorDescarga.hexadecimal(MessageDigest.getInstance("SHA-256").digest(it.toByteArray()))
    }.toSet()
}
