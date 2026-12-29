// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import com.thewolf1724.stickytask.avisos.AccionAviso
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.avisos.decidirAviso
import com.thewolf1724.stickytask.avisos.maxNotificaciones
import com.thewolf1724.stickytask.avisos.momentoDelAviso
import com.thewolf1724.stickytask.avisos.repartirAvisos
import com.thewolf1724.stickytask.datos.Pospuesta
import com.thewolf1724.stickytask.datos.Task
import java.util.GregorianCalendar
import java.util.TimeZone
import org.junit.Assert.assertEquals
import org.junit.Test

class ReglasAvisosTest {

    private val ahora = 1_000_000_000L
    private val futura = Task(1, "a", null, ahora + 10_000, 4_000)
    private val vencida = Task(2, "b", "", ahora + 1_000, 5_000)

    @Test
    fun `un aviso futuro se programa sea cual sea el motivo`() {
        for (motivo in Motivo.entries) {
            assertEquals(AccionAviso.Programar(ahora + 6_000), decidirAviso(futura, ahora, motivo))
        }
    }

    @Test
    fun `al descartar la notificacion reaparece en silencio`() {
        assertEquals(AccionAviso.Mostrar(enSilencio = true), decidirAviso(vencida, ahora, Motivo.DESCARTADA))
    }

    @Test
    fun `una tarea hecha o borrada nunca avisa`() {
        for (motivo in Motivo.entries) {
            assertEquals(AccionAviso.Retirar, decidirAviso(vencida.copy(done = true), ahora, motivo))
            assertEquals(AccionAviso.Retirar, decidirAviso(futura.copy(done = true), ahora, motivo))
            assertEquals(AccionAviso.Retirar, decidirAviso(null, ahora, motivo))
        }
    }

    @Test
    fun `alarma, guardado y reinicio suenan y la apertura no`() {
        for (motivo in listOf(Motivo.ALARMA, Motivo.GUARDADA, Motivo.REINICIO)) {
            assertEquals(AccionAviso.Mostrar(enSilencio = false), decidirAviso(vencida, ahora, motivo))
        }
        assertEquals(AccionAviso.Mostrar(enSilencio = true), decidirAviso(vencida, ahora, Motivo.APERTURA))
    }

    @Test
    fun `los dias del preaviso son de calendario aunque cambie la hora`() {
        val anterior = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))
        try {
            fun a(anio: Int, mes: Int, dia: Int, hora: Int, minuto: Int = 0) =
                GregorianCalendar(anio, mes - 1, dia, hora, minuto).timeInMillis
            val dia = 86_400_000L
            // El 28/03/2027 dura 23 horas y el 31/10/2027, 25.
            assertEquals(a(2027, 3, 27, 10), momentoDelAviso(Task(1, "a", null, a(2027, 3, 28, 10), dia)))
            assertEquals(a(2027, 10, 30, 10), momentoDelAviso(Task(1, "a", null, a(2027, 10, 31, 10), dia)))
            assertEquals(a(2027, 3, 27, 7, 30), momentoDelAviso(Task(1, "a", null, a(2027, 3, 28, 10), dia + 9_000_000)))
            // Solo horas: se restan tal cual.
            assertEquals(a(2027, 3, 28, 10) - 43_200_000, momentoDelAviso(Task(1, "a", null, a(2027, 3, 28, 10), 43_200_000)))
        } finally {
            TimeZone.setDefault(anterior)
        }
    }

    @Test
    fun `un aviso pospuesto espera, vuelve sonando y despues se comporta como los demas`() {
        val pospuesta = Pospuesta(ahora + 1_000)
        for (motivo in Motivo.entries) {
            assertEquals(AccionAviso.Programar(ahora + 1_000), decidirAviso(vencida, ahora, motivo, pospuesta))
            assertEquals(AccionAviso.Mostrar(enSilencio = false), decidirAviso(vencida, ahora + 1_000, motivo, pospuesta))
        }
        val avisada = pospuesta.copy(avisada = true)
        assertEquals(AccionAviso.Mostrar(enSilencio = true), decidirAviso(vencida, ahora + 2_000, Motivo.APERTURA, avisada))
        // Con el reloj atrasado no se esconde otra vez.
        assertEquals(AccionAviso.Mostrar(enSilencio = true), decidirAviso(vencida, ahora, Motivo.APERTURA, avisada))
        // Pospuesta no ocupa sitio ni cuenta en el resumen.
        val reparto = repartirAvisos(listOf(vencida, vencida.copy(id = 9)), ahora, mapOf(2L to pospuesta), maximo = 0)
        assertEquals(listOf(9L), reparto.enResumen.map { it.id })
        assertEquals(listOf(vencida), reparto.conAlarma)
    }

    @Test
    fun `el tope de notificaciones depende de la version`() {
        assertEquals(listOf(45, 20, 20, 45), listOf(28, 29, 30, 31).map(::maxNotificaciones))
    }

    @Test
    fun `se muestran las 45 mas recientes y el resto va al resumen`() {
        val vencidas = (1L..50L).map { Task(it, "T$it", null, ahora - it * 1_000, 0) }
        val reparto = repartirAvisos(vencidas.shuffled() + futura, ahora, maximo = 45)
        assertEquals((1L..45L).toList(), reparto.conNotificacion.map { it.id })
        assertEquals((46L..50L).toList(), reparto.enResumen.map { it.id })
        assertEquals(listOf(futura), reparto.conAlarma)
    }

    @Test
    fun `en el instante exacto del aviso ya se muestra`() {
        assertEquals(AccionAviso.Mostrar(enSilencio = false), decidirAviso(futura, ahora + 6_000, Motivo.ALARMA))
    }
}
