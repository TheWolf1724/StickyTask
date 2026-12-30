// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import com.thewolf1724.stickytask.atajos.borradorCompartido
import com.thewolf1724.stickytask.avisos.Plazo
import com.thewolf1724.stickytask.datos.CarpetaCopias
import com.thewolf1724.stickytask.datos.CopiaAutomatica
import com.thewolf1724.stickytask.datos.CopiaJson
import com.thewolf1724.stickytask.datos.Limites
import com.thewolf1724.stickytask.datos.Repeticion
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.siguienteRepeticion
import com.thewolf1724.stickytask.datos.sonIdenticas
import java.util.Calendar
import java.util.GregorianCalendar
import java.util.TimeZone
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Reglas sin Android: repeticiones, plazos, texto compartido, copia JSON y rotación de la copia automática. */
class RepeticionTest {

    private val zona = TimeZone.getDefault()

    @Before
    fun enMadrid() = TimeZone.setDefault(TimeZone.getTimeZone("Europe/Madrid"))

    @After
    fun reponer() = TimeZone.setDefault(zona)

    private fun fecha(anio: Int, mes: Int, dia: Int, hora: Int = 9, minuto: Int = 0): Long =
        GregorianCalendar(anio, mes - 1, dia, hora, minuto).timeInMillis

    private fun tarea(vence: Long, cada: Repeticion, ancla: Long = 0) =
        Task(id = 1, title = "T", description = null, dueDate = vence, notifyBefore = 0, repeticion = cada.valor, ancla = ancla)

    @Test
    fun `el dia 31 vuelve al 31 despues de un mes corto`() {
        val primera = tarea(fecha(2027, 1, 31), Repeticion.MENSUAL).siguienteRepeticion(fecha(2027, 1, 31))!!
        assertEquals(fecha(2027, 2, 28), primera.dueDate)
        assertEquals(fecha(2027, 1, 31), primera.ancla)
        assertEquals(fecha(2027, 3, 31), primera.siguienteRepeticion(fecha(2027, 2, 28))!!.dueDate)
    }

    @Test
    fun `lo del 29 de febrero vuelve al 29 en el siguiente bisiesto`() {
        val ancla = fecha(2028, 2, 29)
        val una = tarea(ancla, Repeticion.ANUAL).siguienteRepeticion(ancla)!!
        assertEquals(fecha(2029, 2, 28), una.dueDate)
        val cuarta = una.copy(dueDate = fecha(2031, 2, 28)).siguienteRepeticion(fecha(2031, 2, 28))!!
        assertEquals(fecha(2032, 2, 29), cuarta.dueDate)
    }

    @Test
    fun `con el cambio de hora sigue siendo a la misma hora`() {
        val antes = fecha(2027, 3, 27)
        assertEquals(fecha(2027, 3, 28), Repeticion.DIARIA.siguiente(antes, antes))
        assertEquals(fecha(2027, 10, 31), Repeticion.SEMANAL.siguiente(fecha(2027, 10, 24), fecha(2027, 10, 24)))
    }

    @Test
    fun `una atrasada salta a la primera fecha futura`() {
        val vieja = fecha(2020, 1, 1)
        val ahora = fecha(2027, 6, 15, 12)
        assertEquals(fecha(2027, 6, 16), tarea(vieja, Repeticion.DIARIA).siguienteRepeticion(ahora)!!.dueDate)
        assertEquals(fecha(2027, 7, 1), tarea(vieja, Repeticion.MENSUAL).siguienteRepeticion(ahora)!!.dueDate)
        assertEquals(fecha(2028, 1, 1), tarea(vieja, Repeticion.ANUAL).siguienteRepeticion(ahora)!!.dueDate)
        val remota = Limites.FECHAS.first + 86_400_000L
        assertTrue(Repeticion.DIARIA.siguiente(remota, ahora) > ahora)
    }

    @Test
    fun `hecha antes de tiempo pasa a la de despues de la que tocaba`() {
        val vence = fecha(2027, 6, 20)
        assertEquals(fecha(2027, 6, 27), tarea(vence, Repeticion.SEMANAL).siguienteRepeticion(fecha(2027, 6, 1))!!.dueDate)
    }

    @Test
    fun `sin repeticion o fuera de las fechas admitidas no hay siguiente`() {
        assertNull(tarea(fecha(2027, 1, 1), Repeticion.NINGUNA).siguienteRepeticion(0))
        assertNull(tarea(Limites.FECHAS.last, Repeticion.ANUAL).siguienteRepeticion(0))
    }

    @Test
    fun `manana es a las nueve del dia siguiente`() {
        assertEquals(fecha(2027, 1, 2), Plazo.MANANA.hasta(fecha(2027, 1, 1, 0, 5)))
        assertEquals(fecha(2027, 1, 2), Plazo.MANANA.hasta(fecha(2027, 1, 1, 23, 59)))
        // La noche de 25 horas sigue cabiendo en el tope.
        val tarde = fecha(2027, 10, 31, 0, 1)
        assertTrue(Plazo.MANANA.hasta(tarde) - tarde <= Plazo.MANANA.tope)
        assertEquals(tarde + 900_000, Plazo.CUARTO.hasta(tarde))
    }

    @Test
    fun `del texto compartido sale un titulo y el resto va a la descripcion`() {
        assertEquals("Leche" to "", borradorCompartido(null, " Leche ").let { it.titulo to it.descripcion })
        assertEquals("Uno" to "Uno\nDos", borradorCompartido("", "Uno\nDos").let { it.titulo to it.descripcion })
        assertEquals("Web" to "https://x.es", borradorCompartido("Web", "https://x.es").let { it.titulo to it.descripcion })
        assertEquals("" to "", borradorCompartido(null, null).let { it.titulo to it.descripcion })
    }

    @Test
    fun `un texto enorme se recorta sin partir un emoji`() {
        val enorme = "a".repeat(Limites.TITULO - 1) + "😀".repeat(10_000)
        val borrador = borradorCompartido(null, enorme)
        assertEquals(Limites.TITULO - 1, borrador.titulo.length)
        assertTrue(borrador.descripcion.length <= Limites.DESCRIPCION)
        assertTrue(!borrador.descripcion.last().isHighSurrogate())
    }

    private fun leer(json: String) = CopiaJson.leer(json.byteInputStream())

    @Test
    fun `la repeticion viaja en la copia y las copias antiguas siguen valiendo`() {
        val repetida = tarea(fecha(2027, 2, 28), Repeticion.MENSUAL, ancla = fecha(2027, 1, 31))
        assertEquals(listOf(repetida), leer(CopiaJson.escribir(listOf(repetida))))
        val suelta = repetida.copy(repeticion = 0, ancla = 0)
        assertTrue("repeat" !in CopiaJson.escribir(listOf(suelta)))
        val rara = leer("""[{"title":"T","dueDate":1,"repeat":"hourly","anchor":5}]""").single()
        assertEquals(0 to 0L, rara.repeticion to rara.ancla)
        assertEquals(0L, leer("""[{"title":"T","dueDate":1,"repeat":"daily","anchor":9e18}]""").single().ancla)
    }

    private class Carpeta(vararg iniciales: String) : CarpetaCopias {
        val ficheros = iniciales.associateWith { ByteArray(0) }.toMutableMap()
        override fun nombres() = ficheros.keys.toList()
        override fun leer(nombre: String) = ficheros.getValue(nombre)
        override fun escribir(nombre: String, contenido: ByteArray) {
            ficheros[nombre] = contenido
        }
        override fun borrar(nombre: String) {
            ficheros.remove(nombre)
        }
    }

    @Test
    fun `se guardan siete dias y no se toca nada que no sea una copia automatica`() {
        val ajenos = arrayOf("tareas_backup.json", "stickytask-notas.txt", "stickytask-2020-01-01 (1).json", "foto.jpg")
        val carpeta = Carpeta(*ajenos)
        for (dia in 1..10) CopiaAutomatica.guardar(carpeta, byteArrayOf(dia.toByte()), fecha(2027, 1, dia))
        CopiaAutomatica.guardar(carpeta, byteArrayOf(99), fecha(2027, 1, 10, 18))
        val propias = (4..10).map { "stickytask-2027-01-%02d.json".format(it) }
        assertEquals((propias + ajenos).toSet(), carpeta.ficheros.keys)
        assertEquals(99.toByte(), carpeta.ficheros.getValue(propias.last()).single())
    }

    @Test
    fun `con el reloj atrasado la copia de hoy no se borra`() {
        val carpeta = Carpeta()
        for (dia in 1..7) CopiaAutomatica.guardar(carpeta, ByteArray(0), fecha(2027, 5, dia))
        CopiaAutomatica.guardar(carpeta, ByteArray(0), fecha(2026, 1, 1))
        assertTrue("stickytask-2026-01-01.json" in carpeta.ficheros)
        assertEquals(8, carpeta.ficheros.size)
        // Y las del futuro no quitan sitio a las de verdad.
        for (dia in 2..7) CopiaAutomatica.guardar(carpeta, ByteArray(0), fecha(2026, 1, dia))
        assertEquals(14, carpeta.ficheros.size)
    }

    @Test
    fun `al estrenar carpeta la copia de hoy que habia se conserva`() {
        val hoy = CopiaAutomatica.nombre(fecha(2027, 3, 1))
        val carpeta = Carpeta()
        carpeta.ficheros[hoy] = byteArrayOf(1)
        CopiaAutomatica.guardar(carpeta, byteArrayOf(2), fecha(2027, 3, 1), estreno = true)
        assertEquals(2.toByte(), carpeta.ficheros.getValue(hoy).single())
        val apartada = carpeta.ficheros.keys.single { "anterior" in it }
        assertEquals(1.toByte(), carpeta.ficheros.getValue(apartada).single())
        assertTrue(CopiaAutomatica.TEMPORAL !in carpeta.ficheros)
        CopiaAutomatica.guardar(carpeta, byteArrayOf(3), fecha(2027, 3, 1, 10), estreno = true)
        assertEquals(1, carpeta.ficheros.keys.count { "anterior" in it })
    }

    @Test
    fun `si se corta la escritura queda la copia nueva entera`() {
        val carpeta = object : CarpetaCopias {
            val ficheros = mutableMapOf<String, ByteArray>()
            override fun nombres() = ficheros.keys.toList()
            override fun leer(nombre: String) = ficheros.getValue(nombre)
            override fun escribir(nombre: String, contenido: ByteArray) {
                if (nombre != CopiaAutomatica.TEMPORAL) throw java.io.IOException("sin espacio")
                ficheros[nombre] = contenido
            }
            override fun borrar(nombre: String) {
                ficheros.remove(nombre)
            }
        }
        runCatching { CopiaAutomatica.guardar(carpeta, byteArrayOf(5), fecha(2027, 3, 1)) }
        assertEquals(5.toByte(), carpeta.ficheros.getValue(CopiaAutomatica.TEMPORAL).single())
    }

    @Test
    fun `una serie que ya ha avanzado no se importa otra vez, ni se confunde con la suelta`() {
        val vieja = tarea(fecha(2027, 1, 1), Repeticion.SEMANAL, ancla = fecha(2027, 1, 1))
        val avanzada = vieja.copy(dueDate = fecha(2027, 1, 8))
        assertTrue(sonIdenticas(vieja, avanzada))
        assertTrue(!sonIdenticas(vieja, vieja.copy(repeticion = 0, ancla = 0)))
    }

    @Test
    fun `el preaviso tiene que ser menor que la repeticion`() {
        val dia = 86_400_000L
        assertTrue(Repeticion.DIARIA.admitePreaviso(dia - 1))
        assertTrue(!Repeticion.DIARIA.admitePreaviso(dia))
        assertTrue(Repeticion.NINGUNA.admitePreaviso(Limites.PREAVISO))
    }
}
