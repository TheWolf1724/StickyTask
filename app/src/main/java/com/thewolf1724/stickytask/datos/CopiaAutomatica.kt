// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import android.content.ContentResolver
import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import java.io.FileNotFoundException
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** La carpeta elegida, reducida a lo que necesita la copia. */
interface CarpetaCopias {
    fun nombres(): List<String>
    fun leer(nombre: String): ByteArray
    fun escribir(nombre: String, contenido: ByteArray)
    fun borrar(nombre: String)
}

/**
 * Un fichero por día, sobrescrito tras cada cambio; se guardan los [CONSERVADAS] días más recientes.
 *
 * Nunca se pierde una copia buena: una lista vacía no escribe nada, al estrenar carpeta se aparta la que ya
 * hubiera de hoy y lo nuevo se deja primero en un fichero temporal, que queda si la escritura se corta.
 */
object CopiaAutomatica {

    const val CONSERVADAS = 7

    /** Solo se borran ficheros con este nombre exacto: en la carpeta puede haber cualquier otra cosa. */
    private val NOMBRE = Regex("""stickytask-\d{4}-\d{2}-\d{2}\.json""")

    const val TEMPORAL = "stickytask-nueva.json"

    private val cerrojo = Mutex()

    fun nombre(instante: Long): String =
        "stickytask-" + SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date(instante)) + ".json"

    /** [estreno]: es la primera copia en esta carpeta, así que lo que haya no lo ha escrito este móvil. */
    fun guardar(carpeta: CarpetaCopias, contenido: ByteArray, ahora: Long, estreno: Boolean = false) {
        val hoy = nombre(ahora)
        // Con un fallo que se repite, se conserva la primera apartada del día y no una por intento.
        val apartada = carpeta.nombres()
            .any { it.startsWith("stickytask-anterior-") && it.endsWith(hoy.removePrefix("stickytask")) }
        if (estreno && !apartada && hoy in carpeta.nombres()) {
            // Con otro nombre, que no se borra nunca.
            carpeta.escribir(hoy.replace("stickytask-", "stickytask-anterior-$ahora-"), carpeta.leer(hoy))
        }
        carpeta.escribir(TEMPORAL, contenido)
        carpeta.escribir(hoy, contenido)
        carpeta.borrar(TEMPORAL)
        // Las de fecha posterior (reloj adelantado) ni ocupan sitio ni se borran.
        carpeta.nombres().filter { NOMBRE.matches(it) && it < hoy }
            .sortedDescending().drop(CONSERVADAS - 1)
            .forEach(carpeta::borrar)
    }

    /**
     * Guarda la copia si está encendida. Devuelve false si tocaba y no se ha podido; nunca lanza, porque el
     * cambio que la provoca ya está hecho.
     */
    suspend fun tras(context: Context): Boolean = withContext(Dispatchers.IO) {
        cerrojo.withLock {
            val marcas = MarcasLocales(context)
            val destino = marcas.carpetaCopia
            // Con la base recién perdida, no pisar las copias buenas hasta que el usuario lo sepa.
            if (!marcas.activa(Funcion.COPIA) || destino == null || marcas.baseDanada) return@withLock true
            val ahora = System.currentTimeMillis()
            try {
                val dao = TaskDatabase.dao(context)
                val tareas = dao.todas()
                if (tareas.isEmpty()) return@withLock true
                val contenido = CopiaJson.escribir(tareas, dao.categorias(), dao.todoElHistorial()).toByteArray()
                val carpeta = CarpetaDelSistema(context.contentResolver, Uri.parse(destino))
                guardar(carpeta, contenido, ahora, estreno = marcas.ultimaCopia == 0L || marcas.ultimaCopiaFallo || marcas.copiaAparte)
                marcas.anotarCopia(ahora, fallo = false)
                marcas.copiaAparte = false
                true
            } catch (e: Exception) {
                Registro.error("No se ha podido guardar la copia", e)
                marcas.anotarCopia(ahora, fallo = true)
                false
            }
        }
    }
}

/** Carpeta elegida con el selector de Android (Storage Access Framework). */
private class CarpetaDelSistema(private val resolver: ContentResolver, private val arbol: Uri) : CarpetaCopias {

    private val raiz = DocumentsContract.getTreeDocumentId(arbol)

    private fun documentos(): Map<String, Uri> {
        val hijos = DocumentsContract.buildChildDocumentsUriUsingTree(arbol, raiz)
        val columnas = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        )
        val cursor = resolver.query(hijos, columnas, null, null, null) ?: throw IOException("Carpeta inaccesible")
        return cursor.use {
            buildMap {
                while (it.moveToNext()) {
                    put(it.getString(1), DocumentsContract.buildDocumentUriUsingTree(arbol, it.getString(0)))
                }
            }
        }
    }

    override fun nombres(): List<String> = documentos().keys.toList()

    override fun escribir(nombre: String, contenido: ByteArray) {
        val fichero = documentos()[nombre] ?: DocumentsContract.createDocument(
            resolver,
            DocumentsContract.buildDocumentUriUsingTree(arbol, raiz),
            "application/json",
            nombre,
        ) ?: throw FileNotFoundException(nombre)
        val salida = resolver.openOutputStream(fichero, "wt") ?: throw FileNotFoundException(nombre)
        salida.use { it.write(contenido) }
    }

    override fun leer(nombre: String): ByteArray {
        val fichero = documentos()[nombre] ?: throw FileNotFoundException(nombre)
        val entrada = resolver.openInputStream(fichero) ?: throw FileNotFoundException(nombre)
        return entrada.use { it.readBytes() }
    }

    override fun borrar(nombre: String) {
        documentos()[nombre]?.let { DocumentsContract.deleteDocument(resolver, it) }
    }
}
