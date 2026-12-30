// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import com.thewolf1724.stickytask.datos.Repeticion
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MS_MINUTO = 60_000L
private const val MS_HORA = 60 * MS_MINUTO
private const val MS_DIA = 24 * MS_HORA

fun textoRestante(ms: Long): String =
    if (ms < 0) "Atrasada: " + duracion(-ms) else duracion(ms) + " restantes"

fun textoAviso(ms: Long): String = if (ms < 0) "Aviso enviado" else "Aviso en " + duracion(ms)

/** La tarea ha avisado, pero su notificación no cabe y solo la cuenta la de resumen. */
const val AVISO_EN_RESUMEN = "Aviso en el resumen"

fun textoPospuesta(hasta: Long): String =
    "Pospuesta hasta " + SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(hasta))

private fun duracion(ms: Long): String =
    if (ms > 48 * MS_HORA) "${ms / MS_DIA} días" else "${ms / MS_HORA} h ${ms % MS_HORA / MS_MINUTO} m"

private val DIAS_DE_LA_SEMANA =
    listOf("lunes", "martes", "miércoles", "jueves", "viernes", "sábado", "domingo")

/** «Se repite cada 3 días», «Se repite cada semana: lunes y jueves»; null si no se repite. */
fun textoRepeticion(repeticion: Repeticion, cada: Int, diasSemana: Int): String? {
    if (repeticion == Repeticion.NINGUNA) return null
    val periodo = if (cada <= 1) repeticion.nombre.lowercase() else "cada $cada ${repeticion.plural}"
    val dias = if (repeticion == Repeticion.SEMANAL) {
        DIAS_DE_LA_SEMANA.filterIndexed { i, _ -> diasSemana and (1 shl i) != 0 }
    } else {
        emptyList()
    }
    val cuales = when (dias.size) {
        0 -> ""
        1 -> ": " + dias[0]
        else -> ": " + dias.dropLast(1).joinToString(", ") + " y " + dias.last()
    }
    return "Se repite $periodo$cuales"
}

/** Para buscar: en minúsculas y sin acentos. */
fun llano(texto: String): String =
    Normalizer.normalize(texto, Normalizer.Form.NFD).replace(MARCAS, "").lowercase()

private val MARCAS = Regex("\\p{Mn}+")

/** Preaviso en milisegundos. Cada campo se limita a unos cien años para que la cuenta no desborde. */
fun preavisoEnMs(dias: String, horas: String, minutos: String): Long =
    cantidad(dias, 36_500) * MS_DIA + cantidad(horas, 876_000) * MS_HORA + cantidad(minutos, 52_560_000) * MS_MINUTO

private fun cantidad(texto: String, maximo: Long): Long =
    if (texto.isEmpty()) 0 else (texto.toLongOrNull() ?: maximo).coerceIn(0, maximo)

/** Días, horas y minutos de un preaviso. */
fun desglosarPreaviso(ms: Long): Triple<Long, Long, Long> =
    Triple(ms / MS_DIA, ms % MS_DIA / MS_HORA, ms % MS_HORA / MS_MINUTO)
