// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Los fallos, apuntados en el propio móvil para poder enseñarlos. De cada uno se guarda dónde ha sido, el tipo
 * de excepción y las líneas de código, pero no su mensaje: podría llevar datos de una tarea.
 */
object Registro {

    private const val NOMBRE = "errores.log"
    private const val ANTERIOR = "errores.1.log"
    private const val MAXIMO = 100_000L
    private const val LINEAS = 25

    @Volatile
    private var carpeta: File? = null

    private var version = ""

    /** Un fallo que se repite cada pocos segundos no puede echar del fichero al que lo empezó. */
    private var ultimo = ""

    /** Además apunta lo que cierre la aplicación, y deja que Android siga haciendo lo suyo. */
    fun iniciar(context: Context) {
        carpeta = context.filesDir
        version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
            .getOrNull().orEmpty()
        val delSistema = Thread.getDefaultUncaughtExceptionHandler()
        if (delSistema is Manejador) return
        Thread.setDefaultUncaughtExceptionHandler(Manejador(delSistema))
    }

    private class Manejador(private val siguiente: Thread.UncaughtExceptionHandler?) : Thread.UncaughtExceptionHandler {
        override fun uncaughtException(hilo: Thread, fallo: Throwable) {
            apuntar("Cierre inesperado", fallo)
            siguiente?.uncaughtException(hilo, fallo)
        }
    }

    fun error(donde: String, fallo: Throwable) {
        Log.e("StickyTask", donde, fallo)
        apuntar(donde, fallo)
    }

    @Synchronized
    private fun apuntar(donde: String, fallo: Throwable) {
        val destino = carpeta ?: return
        // Si no se puede ni escribir, no hay nada que hacer: registrar un fallo no puede causar otro.
        runCatching {
            val traza = traza(fallo)
            if (donde + traza == ultimo) return
            ultimo = donde + traza
            val fichero = File(destino, NOMBRE)
            if (fichero.length() > MAXIMO) {
                val anterior = File(destino, ANTERIOR)
                anterior.delete()
                fichero.renameTo(anterior)
            }
            val cuando = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.ROOT).format(Date())
            fichero.appendText(
                "$cuando · $version · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}\n" +
                    "$donde\n$traza\n",
            )
        }
    }

    private fun traza(fallo: Throwable): String = generateSequence(fallo) { it.cause }.take(4).joinToString("") {
        it.javaClass.name + "\n" + it.stackTrace.take(LINEAS).joinToString("") { linea -> "    $linea\n" }
    }

    @Synchronized
    fun leer(): String {
        val destino = carpeta ?: return ""
        return runCatching {
            listOf(ANTERIOR, NOMBRE).map { File(destino, it) }.filter { it.exists() }
                .joinToString("") { it.readText() }
        }.getOrDefault("")
    }

    @Synchronized
    fun borrar() {
        val destino = carpeta ?: return
        ultimo = ""
        File(destino, NOMBRE).delete()
        File(destino, ANTERIOR).delete()
    }
}
