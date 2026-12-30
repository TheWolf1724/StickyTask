// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.Strictness
import com.google.gson.stream.JsonReader
import com.google.gson.stream.JsonToken
import com.google.gson.stream.MalformedJsonException
import java.io.EOFException
import java.io.FilterInputStream
import java.io.InputStream

/** La copia no se puede importar; [causa] se enseña al usuario. */
class CopiaRechazada(val causa: String) : Exception(causa)

/**
 * Formato de la copia: lista de objetos id, title, description, dueDate, notifyBefore y done,
 * más repeat y anchor en las que se repiten.
 * Es el mismo de la aplicación antigua, para poder importar sus tareas.
 */
object CopiaJson {

    private const val NO_VALIDA = "el fichero no es una copia de tareas"
    private const val DEMASIADO_GRANDE = "la copia pesa más de 5 MB"
    private const val DEMASIADAS = "la copia tiene más de ${Limites.TAREAS} tareas"

    fun escribir(tareas: List<Task>): String {
        val lista = JsonArray()
        for (tarea in tareas) {
            lista.add(JsonObject().apply {
                addProperty("id", tarea.id)
                addProperty("title", tarea.title)
                tarea.description?.let { addProperty("description", it) }
                addProperty("dueDate", tarea.dueDate)
                addProperty("notifyBefore", tarea.notifyBefore)
                addProperty("done", tarea.done)
                // Solo si se repite: así la copia de las demás sigue como antes.
                if (tarea.repeticion != 0) {
                    addProperty("repeat", Repeticion.de(tarea.repeticion).codigo)
                    addProperty("anchor", tarea.ancla)
                }
            })
        }
        return GsonBuilder().setPrettyPrinting().create().toJson(lista)
    }

    /**
     * O se lee entera o lanza [CopiaRechazada] y no se importa nada. Se lee sobre la marcha, sin montar
     * antes el documento completo, para que un fichero desmesurado no agote la memoria. Los demás errores de
     * lectura salen tal cual: no dicen nada del contenido.
     */
    fun leer(entrada: InputStream): List<Task> = try {
        val lector = JsonReader(Acotada(entrada).reader())
        lector.strictness = Strictness.LENIENT
        val tareas = mutableListOf<Task>()
        lector.beginArray()
        while (lector.hasNext()) {
            if (tareas.size == Limites.TAREAS) throw CopiaRechazada(DEMASIADAS)
            val tarea = leerTarea(lector)
            impedimento(tarea)?.let { throw CopiaRechazada(it) }
            tareas += tarea
        }
        lector.endArray()
        if (lector.peek() != JsonToken.END_DOCUMENT) throw CopiaRechazada(NO_VALIDA)
        tareas
    } catch (_: IllegalStateException) {
        throw CopiaRechazada(NO_VALIDA)
    } catch (_: IllegalArgumentException) {
        throw CopiaRechazada(NO_VALIDA)
    } catch (_: MalformedJsonException) {
        throw CopiaRechazada(NO_VALIDA)
    } catch (_: EOFException) {
        throw CopiaRechazada(NO_VALIDA)
    }

    /** Por qué no se podría volver a importar una copia de [tareas] que ocupa [bytes]; null si se puede. */
    fun impedimento(tareas: List<Task>, bytes: Int): String? = when {
        bytes > Limites.BYTES -> DEMASIADO_GRANDE
        tareas.size > Limites.TAREAS -> DEMASIADAS
        else -> tareas.firstNotNullOfOrNull(::impedimento)
    }

    private fun impedimento(tarea: Task): String? {
        val titulo = tarea.title
        val nombre = "«" + (if (titulo.length > 20) titulo.take(20).trimEnd() + "…" else titulo) + "»"
        return when {
            titulo.length > Limites.TITULO -> "$nombre pasa de ${Limites.TITULO} caracteres de título"
            tarea.description.orEmpty().length > Limites.DESCRIPCION ->
                "$nombre pasa de ${Limites.DESCRIPCION} caracteres de descripción"
            tarea.dueDate !in Limites.FECHAS -> "$nombre tiene una fecha fuera de rango"
            tarea.notifyBefore > Limites.PREAVISO -> "$nombre tiene un preaviso fuera de rango"
            else -> null
        }
    }

    private fun leerTarea(lector: JsonReader): Task {
        val valores = mutableMapOf<String, String?>()
        lector.beginObject()
        while (lector.hasNext()) {
            val campo = lector.nextName()
            if (campo in CAMPOS) valores[campo] = leerValor(lector) else lector.skipValue()
        }
        lector.endObject()
        val repeticion = Repeticion.deCodigo(valores["repeat"])
        val ancla = valores["anchor"]?.let(::entero) ?: 0
        return Task(
            id = valores["id"]?.let(::entero) ?: 0,
            title = requireNotNull(valores["title"]),
            description = valores["description"],
            dueDate = entero(requireNotNull(valores["dueDate"])),
            notifyBefore = (valores["notifyBefore"]?.let(::entero) ?: 0).coerceAtLeast(0),
            done = valores["done"].toBoolean(),
            repeticion = repeticion.valor,
            ancla = if (repeticion != Repeticion.NINGUNA && ancla in Limites.FECHAS) ancla else 0,
        )
    }

    private fun leerValor(lector: JsonReader): String? = when (lector.peek()) {
        JsonToken.NULL -> {
            lector.nextNull()
            null
        }
        JsonToken.BOOLEAN -> lector.nextBoolean().toString()
        else -> lector.nextString()
    }

    /** Admite también 1.7e12; lo que no quepa en un Long queda en su extremo y se rechaza por fuera de rango. */
    private fun entero(texto: String): Long =
        texto.toLongOrNull() ?: texto.toDouble().also { require(!it.isNaN()) }.toLong()

    private val CAMPOS = setOf("id", "title", "description", "dueDate", "notifyBefore", "done", "repeat", "anchor")

    /** Corta la lectura en cuanto se pasa del tamaño admitido. */
    private class Acotada(entrada: InputStream) : FilterInputStream(entrada) {
        private var leidos = 0L

        override fun read(): Int = super.read().also { if (it >= 0) contar(1) }

        override fun read(b: ByteArray, off: Int, len: Int): Int =
            super.read(b, off, len).also { if (it > 0) contar(it) }

        private fun contar(cuantos: Int) {
            leidos += cuantos
            if (leidos > Limites.BYTES) throw CopiaRechazada(DEMASIADO_GRANDE)
        }
    }
}
