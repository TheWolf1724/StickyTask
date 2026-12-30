// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.avisos

import com.thewolf1724.stickytask.datos.Registro
import android.app.AlarmManager
import android.app.KeyguardManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import com.thewolf1724.stickytask.datos.Completado
import com.thewolf1724.stickytask.datos.Deshacible
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.PorConfirmar
import com.thewolf1724.stickytask.datos.Pospuesta
import com.thewolf1724.stickytask.datos.TaskDatabase
import com.thewolf1724.stickytask.ui.Permisos
import com.thewolf1724.stickytask.widget.WidgetTareas
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Lleva a la práctica lo que decide [decidirAviso]. */
object GestorAvisos {

    const val EXTRA_TASK_ID = "extra_task_id"

    /** Token de la confirmación a la que responde un botón; ver [Notificaciones.confirmacionVigente]. */
    const val EXTRA_TOKEN = "extra_token"

    /** Tiempo para confirmar «Hecha» o «Posponer» antes de que vuelvan los botones normales. */
    const val PLAZO_CONFIRMAR = 10_000L
    private const val ESPERA_CONFIRMAR = 700L

    /** Un aviso tan reciente suena aunque entre por un hueco: puede que su propia alarma aún no haya llegado. */
    private const val RECIENTE = 10 * 60 * 1000L

    private val alcance = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // La tarea se lee siempre dentro del cerrojo, para no aplicar datos que otro cambio dejó viejos.
    private val cerrojo = Mutex()

    suspend fun revisar(context: Context, id: Long, motivo: Motivo) =
        revisarVarias(context, listOf(id), motivo)

    /** Como [revisar] para varias tareas, repartiendo los cupos una sola vez. */
    suspend fun revisarVarias(context: Context, ids: List<Long>, motivo: Motivo) =
        cerrojo.withLock { repartir(context, ids, motivo) }

    suspend fun revisarTodas(context: Context, motivo: Motivo) = cerrojo.withLock { repartir(context, null, motivo) }

    /** Bajo el mismo cerrojo que los cambios, para no pintar una lista ya vieja. */
    suspend fun pintarWidget(context: Context) = cerrojo.withLock { pintar(context) }

    private suspend fun pintar(context: Context) =
        WidgetTareas.actualizar(context, TaskDatabase.dao(context).pendientes())

    /** Pone al día los avisos de [ids], o los de todas las tareas si es null. */
    private suspend fun repartir(context: Context, ids: List<Long>?, motivo: Motivo) {
        val pendientes = TaskDatabase.dao(context).pendientes()
        val porId = pendientes.associateBy { it.id }
        val ahora = System.currentTimeMillis()
        val marcas = MarcasLocales(context)
        val pospuestas = repasarPospuestas(marcas, porId.keys, ids, motivo, ahora)
        val reparto = repartirAvisos(pendientes, ahora, pospuestas)
        val visibles = Notificaciones.idsVisibles(context).toSet()
        val habiaResumen = Notificaciones.resumenVisible(context)
        val revisadas = (ids ?: pendientes.map { it.id }).toSet()
        val acciones = revisadas.associateWith { decidirAviso(porId[it], ahora, motivo, pospuestas[it]) }

        // Primero se liberan los huecos y después se ocupan.
        reparto.sinAlarma.forEach { cancelarAlarma(context, it.id) }
        acciones.filterValues { it !is AccionAviso.Programar }.keys.forEach { cancelarAlarma(context, it) }
        val sobran = reparto.enResumen.map { it.id.toInt() }.filter { it in visibles } +
            acciones.filterValues { it !is AccionAviso.Mostrar }.keys.map { it.toInt() } +
            if (ids == null) visibles - porId.keys.map { it.toInt() }.toSet() else emptySet()
        retirar(context, sobran.toSet())

        // Con el cupo de alarmas lleno, el cambio puede meter una tarea en él o sacarla: se reparte de nuevo.
        // Cuentan también las vencidas: la que acaba de dispararse deja un hueco.
        var fallidos = 0
        fun aislando(accion: () -> Unit) = try {
            accion()
        } catch (e: RuntimeException) {
            Registro.error("No se pudo poner un aviso", e)
            fallidos++
        }
        reparto.conAlarma.filter { it.id in revisadas || pendientes.size >= MAX_ALARMAS }
            .forEach { aislando { programarAlarma(context, it.id, instanteDelAviso(it, pospuestas[it.id], ahora)) } }

        val conHueco = habiaResumen || reparto.enResumen.isNotEmpty()
        val avisadas = mutableMapOf<Long, Pospuesta>()
        for (tarea in reparto.conNotificacion) {
            val pospuesta = pospuestas[tarea.id]
            val accion = acciones[tarea.id]
            val enSilencio = when {
                accion is AccionAviso.Mostrar -> accion.enSilencio
                conHueco && tarea.id.toInt() !in visibles ->
                    pospuesta?.avisada != false && instanteDelAviso(tarea, pospuesta, ahora) < ahora - RECIENTE
                else -> continue
            }
            aislando {
                Notificaciones.mostrar(context, tarea, enSilencio)
                if (pospuesta?.avisada == false) avisadas[tarea.id] = pospuesta.copy(avisada = true)
            }
        }
        Notificaciones.resumir(context, reparto.enResumen.size)
        marcas.cambiarPospuestas(avisadas)
        // Todo cambio en las tareas pasa por aquí.
        WidgetTareas.actualizar(context, pendientes)
        check(fallidos == 0) { "$fallidos avisos sin poner" }
    }

    /** Olvida lo pospuesto de las tareas cambiadas, hechas o borradas y devuelve lo que sigue valiendo. */
    private fun repasarPospuestas(
        marcas: MarcasLocales,
        pendientes: Set<Long>,
        ids: List<Long>?,
        motivo: Motivo,
        ahora: Long,
    ): Map<Long, Pospuesta> {
        val cambiadas = if (motivo == Motivo.GUARDADA) ids.orEmpty().toSet() else emptySet()
        val cambios = marcas.pospuestas().mapNotNull { (id, pospuesta) ->
            when {
                id !in pendientes || id in cambiadas -> id to null
                // Se ha atrasado el reloj: que no espere más de lo que se pidió.
                !pospuesta.avisada && pospuesta.hasta > ahora + pospuesta.tope ->
                    id to pospuesta.copy(hasta = ahora + pospuesta.tope)
                else -> null
            }
        }.toMap()
        marcas.cambiarPospuestas(cambios)
        return marcas.pospuestas()
    }

    /**
     * Android retira las notificaciones con retraso y, mientras, cuentan para su límite: se espera un poco
     * a que desaparezcan antes de publicar otras.
     */
    private suspend fun retirar(context: Context, codigos: Set<Int>) {
        if (codigos.isEmpty()) return
        codigos.forEach { Notificaciones.quitar(context, it) }
        repeat(20) {
            if (Notificaciones.idsVisibles(context).none { it in codigos }) return
            delay(50)
        }
    }

    /** Primer toque en un botón: la notificación pasa a pedir confirmación durante [PLAZO_CONFIRMAR]. */
    suspend fun pedirConfirmacion(context: Context, id: Long, accion: AccionTarea) = cerrojo.withLock {
        val tarea = TaskDatabase.dao(context).porId(id)
        if (tarea == null || tarea.done) return@withLock retirar(context, setOf(id.toInt()))
        if (id.toInt() !in Notificaciones.idsVisibles(context) || bloqueado(context)) return@withLock
        val token = SystemClock.elapsedRealtime() + PLAZO_CONFIRMAR
        // No va "en silencio": si se pulsa en el aviso emergente, la pregunta tiene que verse en él. No suena
        // porque la notificación ya está a la vista y solo se avisa una vez.
        Notificaciones.mostrar(context, tarea, enSilencio = false, Confirmacion(accion, token))
        programar(context, AlarmManager.ELAPSED_REALTIME, token, Notificaciones.caducidad(context, id, token))
        // Sin el permiso, esa alarma tardaría minutos. Si el proceso muere antes, confirmar ya no hará nada.
        if (!Permisos.alarmasExactas(context)) {
            alcance.launch {
                delay(PLAZO_CONFIRMAR)
                try {
                    descartarConfirmacion(context, id, token)
                } catch (e: Exception) {
                    Registro.error("No se pudieron reponer los botones", e)
                }
            }
        }
    }

    /** Vuelven los botones normales, si la notificación sigue pidiendo la confirmación [token]. */
    suspend fun descartarConfirmacion(context: Context, id: Long, token: Long) = cerrojo.withLock {
        if (Notificaciones.confirmacionVigente(context, id) == token) reponer(context, id)
    }

    /** Segundo toque. Fuera de plazo, o si la notificación ya es otra, no hace nada más que reponerla. */
    suspend fun confirmar(
        context: Context,
        id: Long,
        accion: AccionTarea,
        token: Long,
        plazo: Plazo = Plazo.HORA,
    ) = cerrojo.withLock {
        if (Notificaciones.confirmacionVigente(context, id) != token || bloqueado(context)) return@withLock
        val ahora = SystemClock.elapsedRealtime()
        if (ahora >= token) return@withLock reponer(context, id)
        // «Confirmar» sale donde estaba «Hecha»: un doble toque sin querer no puede valer por los dos.
        if (ahora < token - PLAZO_CONFIRMAR + ESPERA_CONFIRMAR) return@withLock
        val dao = TaskDatabase.dao(context)
        val tarea = dao.porId(id)
        if (tarea == null || tarea.done) return@withLock retirar(context, setOf(id.toInt()))
        when (accion) {
            AccionTarea.HECHA -> {
                if (completar(context, id, tarea.dueDate) != Completado.Nada) {
                    repartir(context, listOf(id), Motivo.GUARDADA)
                }
            }
            AccionTarea.POSPONER -> {
                val hasta = plazo.hasta(System.currentTimeMillis())
                MarcasLocales(context).cambiarPospuestas(mapOf(id to Pospuesta(hasta, tope = plazo.tope)))
                repartir(context, listOf(id), Motivo.POSPUESTA)
            }
        }
        // Lo último: si algo ha fallado antes, la alarma repondrá los botones.
        context.getSystemService(AlarmManager::class.java).cancel(Notificaciones.caducidad(context, id, token))
    }

    /** La única forma de dar por hecha una tarea, venga de la aplicación, de la notificación o del widget. */
    suspend fun completar(context: Context, id: Long, vence: Long): Completado {
        val marcas = MarcasLocales(context)
        val dao = TaskDatabase.dao(context)
        val antes = dao.porId(id)
        val ahora = System.currentTimeMillis()
        val hecho = dao.completar(
            id,
            vence,
            repetir = marcas.activa(Funcion.REPETIR),
            ahora = ahora,
            // El modo sencillo esconde el historial, pero no deja huecos en él.
            apuntar = marcas.encendida(Funcion.HISTORIAL),
        )
        if (antes != null && hecho is Completado.Repetida) {
            val ancla = if (antes.ancla != 0L) antes.ancla else antes.dueDate
            marcas.anotarDeshacer(id, Deshacible(antes.dueDate, ancla, hecho.vence, ahora), ahora)
        }
        return hecho
    }

    /**
     * «Hecha» en el widget, con los mismos dos toques que en la notificación. [vence] es la fecha que enseñaba
     * la fila: si la tarea ya es otra, no se toca. Devuelve true si la ha dado por hecha.
     */
    suspend fun hechaEnWidget(context: Context, id: Long, vence: Long): Boolean = cerrojo.withLock {
        val marcas = MarcasLocales(context)
        if (!marcas.activa(Funcion.WIDGET) || !marcas.activa(Funcion.WIDGET_HECHA) || bloqueado(context)) {
            return@withLock false
        }
        val ahora = SystemClock.elapsedRealtime()
        val pedida = marcas.porConfirmar?.takeIf { it.id == id && it.vigente(ahora, PLAZO_CONFIRMAR) }
        if (pedida == null) {
            val hasta = ahora + PLAZO_CONFIRMAR
            marcas.porConfirmar = PorConfirmar(id, hasta)
            pintar(context)
            programar(context, AlarmManager.ELAPSED_REALTIME, hasta, Notificaciones.caducidadWidget(context))
            if (!Permisos.alarmasExactas(context)) {
                alcance.launch {
                    delay(PLAZO_CONFIRMAR)
                    try {
                        caducarWidget(context)
                    } catch (e: Exception) {
                        Registro.error("No se pudo reponer el widget", e)
                    }
                }
            }
            return@withLock false
        }
        if (ahora < pedida.hasta - PLAZO_CONFIRMAR + ESPERA_CONFIRMAR) return@withLock false
        marcas.porConfirmar = null
        val hecho = completar(context, id, vence) != Completado.Nada
        // El cambio ya está guardado: si fallan los avisos, la copia tiene que hacerse igual.
        try {
            repartir(context, listOf(id), if (hecho) Motivo.GUARDADA else Motivo.APERTURA)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Registro.error("No se pudo poner al día el aviso", e)
        }
        hecho
    }

    /** Se acaba el plazo para confirmar en el widget. */
    suspend fun caducarWidget(context: Context) = cerrojo.withLock {
        val marcas = MarcasLocales(context)
        if (marcas.porConfirmar?.vigente(SystemClock.elapsedRealtime(), PLAZO_CONFIRMAR) == false) {
            marcas.porConfirmar = null
        }
        pintar(context)
    }

    /** Con el móvil bloqueado los botones no hacen nada, aunque algún sistema llegara a mostrarlos. */
    private fun bloqueado(context: Context) =
        context.getSystemService(KeyguardManager::class.java).isDeviceLocked

    private suspend fun reponer(context: Context, id: Long) {
        val tarea = TaskDatabase.dao(context).porId(id)
        if (tarea == null || tarea.done) retirar(context, setOf(id.toInt()))
        else Notificaciones.mostrar(context, tarea, enSilencio = true)
    }

    private fun programarAlarma(context: Context, id: Long, instante: Long) =
        programar(context, AlarmManager.RTC_WAKEUP, instante, intentAlarma(context, id))

    private fun programar(context: Context, reloj: Int, instante: Long, intent: PendingIntent) {
        val alarmas = context.getSystemService(AlarmManager::class.java)
        if (Permisos.alarmasExactas(context)) {
            try {
                alarmas.setExactAndAllowWhileIdle(reloj, instante, intent)
                return
            } catch (e: SecurityException) {
                Registro.error("Sin permiso de alarmas exactas", e)
            } catch (e: IllegalStateException) {
                return avisarTope(e)
            }
        }
        // Sin el permiso, el aviso puede retrasarse unos minutos, pero llega.
        try {
            alarmas.setAndAllowWhileIdle(reloj, instante, intent)
        } catch (e: SecurityException) {
            Registro.error("Android no deja programar la alarma", e)
            throw e
        } catch (e: IllegalStateException) {
            avisarTope(e)
        }
    }

    /** Red de seguridad por si un fabricante admite menos de [MAX_ALARMAS]. */
    private fun avisarTope(e: IllegalStateException) {
        Registro.error("Demasiadas alarmas programadas", e)
    }

    private fun cancelarAlarma(context: Context, id: Long) =
        context.getSystemService(AlarmManager::class.java).cancel(intentAlarma(context, id))

    private fun intentAlarma(context: Context, id: Long): PendingIntent = PendingIntent.getBroadcast(
        context,
        id.toInt(),
        Intent(context, TaskReminderReceiver::class.java).putExtra(EXTRA_TASK_ID, id),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
