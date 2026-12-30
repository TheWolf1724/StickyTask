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

/** Una tarea tal como viene en la copia: la categoría va por su nombre. */
class Copiada(
    val tarea: Task,
    val categoria: String? = null,
    val color: Int = 0,
    val historial: List<Long> = emptyList(),
    /** Categorías sin ninguna tarea; vienen en la primera. */
    val otras: List<Categoria> = emptyList(),
)

/**
 * Formato de la copia: lista de objetos id, title, description, dueDate, notifyBefore y done,
 * más repeat, anchor, every y weekdays en las que se repiten, noDate y pinned en las que no tienen fecha,
 * category y categoryColor en las que tienen categoría, y history. Las categorías sin tareas van en categories,
 * dentro de la primera: la lista sigue siendo solo de tareas, que las versiones anteriores saben leer.
 * Es el mismo de la aplicación antigua, para poder importar sus tareas.
 */
object CopiaJson {

    private const val NO_VALIDA = "el fichero no es una copia de tareas"
    private const val DEMASIADO_GRANDE = "la copia pesa más de 5 MB"
    private const val DEMASIADAS = "la copia tiene más de ${Limites.TAREAS} tareas"

    fun escribir(
        tareas: List<Task>,
        categorias: List<Categoria> = emptyList(),
        historial: List<Hecho> = emptyList(),
    ): String {
        val porId = categorias.associateBy { it.id }
        val veces = historial.groupBy { it.tarea }
        val lista = JsonArray()
        val usadas = tareas.mapTo(HashSet()) { it.categoria }
        var vacias = categorias.filter { !it.fija && it.id !in usadas }
        for (tarea in tareas) {
            lista.add(JsonObject().apply {
                addProperty("id", tarea.id)
                addProperty("title", tarea.title)
                tarea.description?.let { addProperty("description", it) }
                if (tarea.sinFecha) {
                    addProperty("noDate", true)
                    if (tarea.fija) addProperty("pinned", true)
                } else {
                    addProperty("dueDate", tarea.dueDate)
                }
                addProperty("notifyBefore", tarea.notifyBefore)
                addProperty("done", tarea.done)
                // Solo si se repite: así la copia de las demás sigue como antes.
                if (tarea.repeticion != 0) {
                    addProperty("repeat", Repeticion.de(tarea.repeticion).codigo)
                    addProperty("anchor", tarea.ancla)
                    if (tarea.cada > 1) addProperty("every", tarea.cada)
                    if (tarea.diasSemana != 0) addProperty("weekdays", tarea.diasSemana)
                }
                porId[tarea.categoria]?.let {
                    addProperty("category", it.nombre)
                    addProperty("categoryColor", it.color)
                }
                if (vacias.isNotEmpty()) {
                    add("categories", JsonArray().also { otras ->
                        vacias.forEach {
                            otras.add(JsonObject().apply {
                                addProperty("name", it.nombre)
                                addProperty("color", it.color)
                            })
                        }
                    })
                    vacias = emptyList()
                }
                veces[tarea.id]?.let { hechas ->
                    add("history", JsonArray().also { lista -> hechas.forEach { lista.add(it.instante) } })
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
    fun leer(entrada: InputStream): List<Task> = leerCompleta(entrada).map { it.tarea }

    /** Como [leer], con la categoría y el historial de cada una. */
    fun leerCompleta(entrada: InputStream): List<Copiada> = try {
        val lector = JsonReader(Acotada(entrada).reader())
        lector.strictness = Strictness.LENIENT
        val tareas = mutableListOf<Copiada>()
        lector.beginArray()
        while (lector.hasNext()) {
            if (tareas.size == Limites.TAREAS) throw CopiaRechazada(DEMASIADAS)
            val tarea = leerTarea(lector)
            impedimento(tarea.tarea)?.let { throw CopiaRechazada(it) }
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
            !tarea.sinFecha && tarea.dueDate !in Limites.FECHAS -> "$nombre tiene una fecha fuera de rango"
            tarea.notifyBefore > Limites.PREAVISO -> "$nombre tiene un preaviso fuera de rango"
            else -> null
        }
    }

    private fun leerTarea(lector: JsonReader): Copiada {
        val valores = mutableMapOf<String, String?>()
        var historial = emptyList<Long>()
        var otras = emptyList<Categoria>()
        lector.beginObject()
        while (lector.hasNext()) {
            val campo = lector.nextName()
            when (campo) {
                in CAMPOS -> valores[campo] = leerValor(lector)
                "history" -> historial = leerHistorial(lector)
                "categories" -> otras = leerCategorias(lector)
                else -> lector.skipValue()
            }
        }
        lector.endObject()
        val sinFecha = valores["noDate"].toBoolean()
        // Sin fecha no hay preaviso ni repetición.
        val repeticion = if (sinFecha) Repeticion.NINGUNA else Repeticion.deCodigo(valores["repeat"])
        val repite = repeticion != Repeticion.NINGUNA
        val ancla = valores["anchor"]?.let(::entero) ?: 0
        val cada = valores["every"]?.let(::entero) ?: 1
        val dias = valores["weekdays"]?.let(::entero) ?: 0
        val tarea = Task(
            id = valores["id"]?.let(::entero) ?: 0,
            title = requireNotNull(valores["title"]),
            description = valores["description"],
            // Sin la marca, ni la fecha más lejana puede pasar por una tarea sin fecha.
            dueDate = if (sinFecha) SIN_FECHA else entero(requireNotNull(valores["dueDate"])).coerceAtMost(SIN_FECHA - 1),
            notifyBefore = if (sinFecha) 0 else (valores["notifyBefore"]?.let(::entero) ?: 0).coerceAtLeast(0),
            done = valores["done"].toBoolean(),
            repeticion = repeticion.valor,
            ancla = if (repite && ancla in Limites.FECHAS) ancla else 0,
            fija = sinFecha && valores["pinned"].toBoolean(),
            cada = if (repite) cada.coerceIn(1L, Repeticion.INTERVALOS.last.toLong()).toInt() else 1,
            diasSemana = if (repeticion == Repeticion.SEMANAL) dias.toInt() and Repeticion.TODOS_LOS_DIAS else 0,
        )
        val categoria = nombreDeCategoria(valores["category"])
        return Copiada(tarea, categoria, color(valores["categoryColor"]), historial, otras)
    }

    private fun nombreDeCategoria(texto: String?): String? =
        texto?.trim()?.take(Limites.NOMBRE_CATEGORIA)?.ifEmpty { null }

    private fun color(texto: String?): Int =
        (texto?.let(::entero) ?: 0).coerceIn(0L, Categoria.COLORES - 1L).toInt()

    private fun leerCategorias(lector: JsonReader): List<Categoria> {
        if (lector.peek() != JsonToken.BEGIN_ARRAY) {
            lector.skipValue()
            return emptyList()
        }
        val leidas = mutableListOf<Categoria>()
        lector.beginArray()
        while (lector.hasNext()) {
            val valores = mutableMapOf<String, String?>()
            lector.beginObject()
            while (lector.hasNext()) {
                val campo = lector.nextName()
                if (campo == "name" || campo == "color") valores[campo] = leerValor(lector) else lector.skipValue()
            }
            lector.endObject()
            val nombre = nombreDeCategoria(valores["name"]) ?: continue
            if (leidas.size < Limites.CATEGORIAS) leidas += Categoria(nombre = nombre, color = color(valores["color"]))
        }
        lector.endArray()
        return leidas
    }

    /** Se guardan las primeras, que son las más recientes. */
    private fun leerHistorial(lector: JsonReader): List<Long> {
        if (lector.peek() != JsonToken.BEGIN_ARRAY) {
            lector.skipValue()
            return emptyList()
        }
        val veces = mutableListOf<Long>()
        lector.beginArray()
        while (lector.hasNext()) {
            val instante = leerValor(lector)?.let(::entero) ?: continue
            if (veces.size < Limites.HISTORIAL && instante in Limites.FECHAS) veces += instante
        }
        lector.endArray()
        return veces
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

    private val CAMPOS = setOf(
        "id", "title", "description", "dueDate", "notifyBefore", "done", "repeat", "anchor", "every", "weekdays",
        "noDate", "pinned", "category", "categoryColor",
    )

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
