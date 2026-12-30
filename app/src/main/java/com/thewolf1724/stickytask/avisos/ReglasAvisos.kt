// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.avisos

import android.os.Build
import com.thewolf1724.stickytask.datos.Limites
import com.thewolf1724.stickytask.datos.Pospuesta
import com.thewolf1724.stickytask.datos.SIN_FECHA
import com.thewolf1724.stickytask.datos.Task
import java.util.Calendar

/** Qué ha provocado que se revise el aviso de una tarea. */
enum class Motivo { ALARMA, GUARDADA, APERTURA, REINICIO, DESCARTADA, POSPUESTA }

sealed interface AccionAviso {
    /** Sin alarma ni notificación. */
    data object Retirar : AccionAviso

    /** Alarma en [instante] y ninguna notificación a la vista. */
    data class Programar(val instante: Long) : AccionAviso

    /** Notificación visible y ninguna alarma pendiente. */
    data class Mostrar(val enSilencio: Boolean) : AccionAviso
}

private const val DIA = 24 * 60 * 60 * 1000L

/**
 * Los días del preaviso son días de calendario: con el cambio de hora por medio, un día antes sigue siendo
 * a la misma hora. Las horas y los minutos se restan tal cual.
 */
fun momentoDelAviso(task: Task): Long {
    // Sin fecha: la fija avisa desde que se crea y las demás, nunca.
    if (task.sinFecha) return if (task.fija) 0 else SIN_FECHA
    val dias = task.notifyBefore / DIA
    // Más de lo que admite el formulario solo puede venir de una copia importada sin límites (1.0.0).
    if (dias == 0L || task.notifyBefore > Limites.PREAVISO) return task.dueDate - task.notifyBefore
    val fecha = Calendar.getInstance()
    fecha.timeInMillis = task.dueDate
    fecha.add(Calendar.DAY_OF_MONTH, -dias.toInt())
    return fecha.timeInMillis - task.notifyBefore % DIA
}

/** Lo que se retrasa un aviso con «Posponer» si no se puede elegir. */
const val POSPONER = 60 * 60 * 1000L

private const val HORA_DE_MANANA = 9

/** Lo que se puede elegir al posponer. [tope] es lo máximo que puede llegar a esperar. */
enum class Plazo(val boton: String, val tope: Long) {
    CUARTO("15 min", POSPONER / 4),
    HORA("1 hora", POSPONER),

    /** Mañana a las 9:00: desde pasada la medianoche son 33 horas, más la del cambio de hora. */
    MANANA("Mañana", 34 * POSPONER);

    fun hasta(ahora: Long): Long {
        if (this != MANANA) return ahora + tope
        val fecha = Calendar.getInstance()
        fecha.timeInMillis = ahora
        fecha.add(Calendar.DAY_OF_MONTH, 1)
        fecha.set(Calendar.HOUR_OF_DAY, HORA_DE_MANANA)
        fecha.set(Calendar.MINUTE, 0)
        fecha.set(Calendar.SECOND, 0)
        fecha.set(Calendar.MILLISECOND, 0)
        return fecha.timeInMillis
    }
}

/** Cuándo toca el aviso, contando con que se haya pospuesto. */
fun instanteDelAviso(task: Task, pospuesta: Pospuesta?, ahora: Long): Long {
    val momento = momentoDelAviso(task)
    // Si ya volvió a avisar y después se atrasa el reloj, no se esconde otra vez.
    if (pospuesta == null || pospuesta.avisada && pospuesta.hasta > ahora) return momento
    return maxOf(momento, pospuesta.hasta)
}

/** Única regla que decide el estado del aviso de una tarea; [task] es null si ya no existe. */
fun decidirAviso(task: Task?, ahora: Long, motivo: Motivo, pospuesta: Pospuesta? = null): AccionAviso {
    if (task == null || task.done || task.sinFecha && !task.fija) return AccionAviso.Retirar
    val instante = instanteDelAviso(task, pospuesta, ahora)
    if (ahora < instante) return AccionAviso.Programar(instante)
    // Un aviso pospuesto suena al volver, sea lo que sea lo que lo traiga.
    val vuelve = pospuesta?.avisada == false
    // La de una tarea sin fecha no tiene un momento en el que sonar.
    val callada = task.sinFecha || motivo == Motivo.APERTURA || motivo == Motivo.DESCARTADA
    return AccionAviso.Mostrar(enSilencio = !vuelve && callada)
}

/** Android admite unas 500 alarmas por aplicación: se deja margen y van las más próximas. */
const val MAX_ALARMAS = 450

/**
 * Android descarta las notificaciones de una aplicación a partir de 50, y de 25 en Android 10 (en el 11
 * depende del móvil). Se deja margen para la de resumen y las del actualizador.
 */
fun maxNotificaciones(sdk: Int = Build.VERSION.SDK_INT): Int =
    if (sdk == Build.VERSION_CODES.Q || sdk == Build.VERSION_CODES.R) 20 else 45

/** Cómo se reparten las tareas pendientes entre lo que Android admite. */
class RepartoAvisos(
    /** Aún no han avisado, de la más próxima a la más lejana. */
    val conAlarma: List<Task>,
    val sinAlarma: List<Task>,
    /** Ya han avisado, de la más reciente a la más antigua. */
    val conNotificacion: List<Task>,
    val enResumen: List<Task>,
)

fun repartirAvisos(
    pendientes: List<Task>,
    ahora: Long,
    pospuestas: Map<Long, Pospuesta> = emptyMap(),
    maximo: Int = maxNotificaciones(),
): RepartoAvisos {
    val (futuras, vencidas) = pendientes.filterNot { it.sinFecha && !it.fija }
        .map { it to instanteDelAviso(it, pospuestas[it.id], ahora) }
        .partition { it.second > ahora }
    val proximas = futuras.sortedBy { it.second }.map { it.first }
    val recientes = vencidas
        .sortedWith(compareByDescending<Pair<Task, Long>> { it.second }.thenByDescending { it.first.id })
        .map { it.first }
    return RepartoAvisos(
        conAlarma = proximas.take(MAX_ALARMAS),
        sinAlarma = proximas.drop(MAX_ALARMAS),
        conNotificacion = recientes.take(maximo),
        enResumen = recientes.drop(maximo),
    )
}
