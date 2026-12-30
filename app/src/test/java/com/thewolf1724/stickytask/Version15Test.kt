// Sticky Task · Autor: TheWolf1724
@file:Suppress("DEPRECATION") // ScheduledAlarm.operation, de Robolectric.

package com.thewolf1724.stickytask

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.database.sqlite.SQLiteDatabase
import android.os.Looper
import android.widget.FrameLayout
import android.widget.TextView
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thewolf1724.stickytask.PantallaSimulada.esperar
import com.thewolf1724.stickytask.avisos.AccionesReceiver
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.datos.Categoria
import com.thewolf1724.stickytask.datos.CopiaJson
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.Hecho
import com.thewolf1724.stickytask.datos.Limites
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.PorConfirmar
import com.thewolf1724.stickytask.datos.Repeticion
import com.thewolf1724.stickytask.datos.SIN_FECHA
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.TaskDatabase
import com.thewolf1724.stickytask.ui.Extra
import com.thewolf1724.stickytask.ui.FilterType
import com.thewolf1724.stickytask.ui.filtrar
import com.thewolf1724.stickytask.ui.textoRepeticion
import com.thewolf1724.stickytask.widget.WidgetTareas
import java.time.Duration
import java.util.Calendar
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Lo nuevo de la 1.5.0. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-rES-w393dp-h852dp-xhdpi")
class Version15Test {

    @get:Rule
    val base = BaseLimpia()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dao by lazy { TaskDatabase.dao(app) }
    private val marcas = MarcasLocales(app)
    private val hora = 3_600_000L

    @Before
    fun preparar() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun insertar(tarea: Task) = runBlocking { dao.insertar(tarea) }
    private fun sinFecha(fija: Boolean, titulo: String = "Nota") =
        Task(title = titulo, description = null, dueDate = SIN_FECHA, notifyBefore = 0, fija = fija)

    private fun aviso(id: Long): Notification? = app.getSystemService(NotificationManager::class.java)
        .activeNotifications.find { it.tag == "tarea" && it.id == id.toInt() }?.notification
    private fun alarmas() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
    private fun revisarTodo() = runBlocking { GestorAvisos.revisarTodas(app, Motivo.APERTURA) }

    private fun fecha(anio: Int, mes: Int, dia: Int, horas: Int = 10): Long = Calendar.getInstance().run {
        clear()
        set(anio, mes - 1, dia, horas, 0)
        timeInMillis
    }

    @Test
    fun `sin fecha no hay alarma y solo la fija tiene notificacion`() {
        val suelta = insertar(sinFecha(fija = false))
        val fija = insertar(sinFecha(fija = true, titulo = "Fija"))
        revisarTodo()
        assertNull(aviso(suelta))
        assertEquals("Sin fecha", aviso(fija)!!.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertTrue(alarmas().isEmpty())
    }

    @Test
    fun `sin fecha va al final, no esta atrasada y no se repite`() {
        val conFecha = Task(1, "Antes", null, 5, 0)
        val nota = sinFecha(fija = false).copy(id = 2)
        assertEquals(listOf(nota), filtrar(listOf(nota), false, FilterType.PENDING, System.currentTimeMillis()))
        assertEquals(listOf(conFecha), filtrar(listOf(conFecha, nota), false, FilterType.OVERDUE, 10))
        insertar(nota)
        insertar(conFecha)
        assertEquals(listOf(1L, 2L), runBlocking { dao.pendientes() }.map { it.id })
    }

    @Test
    fun `el buscador ignora acentos y mira la descripcion, y la categoria filtra`() {
        val lista = listOf(
            Task(1, "Pedir cita médica", null, 5, 0, categoria = 1),
            Task(2, "Comprar", "Jamón y queso", 6, 0, categoria = 2),
        )
        fun buscar(texto: String, categoria: Long = 0) =
            filtrar(lista, false, FilterType.ALL, 0, categoria, texto).map { it.id }
        assertEquals(listOf(1L), buscar("MEDICA"))
        assertEquals(listOf(2L), buscar(" jamon "))
        assertEquals(listOf(1L, 2L), buscar(""))
        assertEquals(listOf(2L), buscar("", categoria = 2))
        assertEquals(emptyList<Long>(), buscar("medica", categoria = 2))
    }

    @Test
    fun `lo de la papelera no existe para nadie mas y caduca`() = runBlocking {
        val tarea = Task(title = "Borrada", description = null, dueDate = hora, notifyBefore = 0)
        val id = dao.insertar(tarea)
        dao.insertarHecho(Hecho(tarea = id, instante = 1))
        GestorAvisos.revisar(app, id, Motivo.ALARMA)
        dao.aPapelera(id, 1_000)
        GestorAvisos.revisar(app, id, Motivo.GUARDADA)
        assertNull(aviso(id))
        assertNull(dao.porId(id))
        assertTrue(dao.todas().isEmpty())
        assertTrue(dao.pendientes().isEmpty())
        // Se puede volver a crear una igual.
        val otra = dao.insertarSiEsUnica(tarea)!!
        dao.purgar(1_000)
        dao.restaurar(id)
        assertEquals(2, dao.todas().size)
        dao.aPapelera(id, 1_000)
        dao.purgar(1_001)
        assertEquals(0, dao.restaurar(id))
        assertEquals(listOf(otra), dao.todas().map { it.id })
        assertTrue(dao.historial(id).isEmpty())
    }

    @Test
    fun `repetir cada varios periodos`() {
        val ancla = fecha(2027, 1, 31)
        assertEquals(fecha(2027, 2, 3), Repeticion.DIARIA.siguiente(ancla, ancla, 3))
        assertEquals(fecha(2027, 3, 31), Repeticion.MENSUAL.siguiente(ancla, ancla, 2))
        // Atrasada mucho tiempo, sigue contando de tres en tres desde el ancla.
        val despues = Repeticion.DIARIA.siguiente(fecha(2027, 1, 1), fecha(2027, 1, 20, 11), 3)
        assertEquals(fecha(2027, 1, 22), despues)
    }

    @Test
    fun `repetir ciertos dias de la semana`() {
        // El 4 de enero de 2027 es lunes; lunes y jueves.
        val lunes = fecha(2027, 1, 4)
        val dias = 0b0001001
        assertEquals(fecha(2027, 1, 7), Repeticion.SEMANAL.siguiente(lunes, lunes, dias = dias))
        assertEquals(fecha(2027, 1, 11), Repeticion.SEMANAL.siguiente(lunes, fecha(2027, 1, 7), dias = dias))
        // Cada dos semanas se salta la del 11.
        assertEquals(fecha(2027, 1, 18), Repeticion.SEMANAL.siguiente(lunes, fecha(2027, 1, 7), 2, dias))
        // Con el cambio de hora por medio (28 de marzo) la hora no se mueve.
        val marzo = Repeticion.SEMANAL.siguiente(fecha(2027, 3, 25), fecha(2027, 3, 26), dias = dias)
        assertEquals(fecha(2027, 3, 29), marzo)
        // Al guardar, si el día elegido no es uno de ellos, se va al primero que lo sea.
        val extra = Extra(diasSemana = dias)
        assertEquals(fecha(2027, 1, 7), extra.vence(fecha(2027, 1, 5), Repeticion.SEMANAL.valor))
        assertEquals(lunes, extra.vence(lunes, Repeticion.SEMANAL.valor))
    }

    @Test
    fun `el preaviso tiene que caber en el hueco mas corto`() {
        val dia = 24 * hora
        assertTrue(Repeticion.DIARIA.admitePreaviso(2 * dia, intervalo = 3))
        assertFalse(Repeticion.SEMANAL.admitePreaviso(4 * dia, dias = 0b0001001))
        assertTrue(Repeticion.SEMANAL.admitePreaviso(2 * dia, dias = 0b0001001))
        assertTrue(Repeticion.SEMANAL.admitePreaviso(10 * dia, intervalo = 2))
    }

    @Test
    fun `la repeticion se explica en texto`() {
        assertNull(textoRepeticion(Repeticion.NINGUNA, 1, 0))
        assertEquals("Se repite cada día", textoRepeticion(Repeticion.DIARIA, 1, 0))
        assertEquals("Se repite cada 6 meses", textoRepeticion(Repeticion.MENSUAL, 6, 0))
        assertEquals("Se repite cada semana: lunes y jueves", textoRepeticion(Repeticion.SEMANAL, 1, 0b0001001))
    }

    @Test
    fun `hecha apunta el historial solo si esta encendido`() = runBlocking {
        val vence = System.currentTimeMillis() - hora
        val tarea = Task(
            title = "Regar", description = null, dueDate = vence, notifyBefore = 0,
            repeticion = Repeticion.DIARIA.valor,
        )
        val id = dao.insertar(tarea)
        GestorAvisos.completar(app, id, vence)
        assertEquals(1, dao.historial(id).size)
        marcas.cambiar(Funcion.HISTORIAL, false)
        GestorAvisos.completar(app, id, dao.porId(id)!!.dueDate)
        assertEquals(1, dao.historial(id).size)
        repeat(Limites.HISTORIAL + 5) { dao.insertarHecho(Hecho(tarea = id, instante = it.toLong())) }
        dao.recortarHistorial(id, Limites.HISTORIAL)
        assertEquals(Limites.HISTORIAL, dao.historial(id).size)
    }

    @Test
    fun `casa y trabajo vienen creadas y no se tocan`() = runBlocking {
        assertEquals(Categoria.FIJAS, dao.categorias())
        val casa = dao.categorias().first()
        assertFalse(dao.guardarCategoria(casa.copy(nombre = "Otra")))
        dao.borrarCategoria(casa)
        assertEquals(2, dao.categorias().size)
        assertFalse(dao.guardarCategoria(Categoria(nombre = "casa", color = 0)))
        assertTrue(dao.guardarCategoria(Categoria(nombre = "Coche", color = 3)))
        val coche = dao.categorias().last()
        val id = dao.insertar(Task(title = "ITV", description = null, dueDate = 1, notifyBefore = 0, categoria = coche.id))
        dao.borrarCategoria(coche)
        assertEquals(0L, dao.porId(id)!!.categoria)
    }

    @Test
    fun `la copia lleva categoria, sin fecha, repeticion flexible e historial`() = runBlocking {
        val coche = Categoria(5, "Coche", 3)
        val tareas = listOf(
            sinFecha(fija = true).copy(id = 1, categoria = 5),
            Task(
                2, "Gimnasio", null, fecha(2027, 1, 4), 0, repeticion = Repeticion.SEMANAL.valor,
                ancla = fecha(2027, 1, 4), categoria = 1, cada = 2, diasSemana = 0b0001001,
            ),
        )
        val json = CopiaJson.escribir(tareas, Categoria.FIJAS + coche, listOf(Hecho(tarea = 2, instante = 9)))
        val leidas = CopiaJson.leerCompleta(json.byteInputStream())
        assertEquals(listOf("Coche", "Casa"), leidas.map { it.categoria })
        assertEquals(2, dao.importar(leidas).size)
        val importadas = dao.todas().sortedBy { it.title }
        val nueva = dao.categorias().single { it.nombre == "Coche" }
        assertEquals(tareas[1].copy(id = importadas[0].id), importadas[0])
        assertEquals(tareas[0].copy(id = importadas[1].id, categoria = nueva.id), importadas[1])
        assertEquals(listOf(9L), dao.historial(importadas[0].id).map { it.instante })
        // Importar otra vez no duplica nada.
        assertTrue(dao.importar(leidas).isEmpty())
    }

    @Test
    fun `deshacer una hecha de una repetitiva recupera la fecha y quita el apunte`() = runBlocking {
        val vence = System.currentTimeMillis() - hora
        val id = dao.insertar(
            Task(title = "Regar", description = null, dueDate = vence, notifyBefore = 0, repeticion = Repeticion.DIARIA.valor),
        )
        GestorAvisos.completar(app, id, vence)
        val ultima = marcas.deshacibles().getValue(id)
        assertTrue(ultima.vigente(System.currentTimeMillis()))
        assertFalse(ultima.vigente(ultima.instante + 25 * hora))
        // Con la repetición cambiada desde entonces, no se toca.
        val avanzada = dao.porId(id)!!
        dao.actualizar(avanzada.copy(repeticion = Repeticion.SEMANAL.valor, ancla = avanzada.dueDate))
        assertFalse(dao.deshacerHecha(id, ultima.despues, ultima.antes, ultima.ancla, ultima.instante))
        dao.actualizar(avanzada)
        assertTrue(dao.deshacerHecha(id, ultima.despues, ultima.antes, ultima.ancla, ultima.instante))
        assertEquals(vence, dao.porId(id)!!.dueDate)
        assertTrue(dao.historial(id).isEmpty())
        // Ya deshecha, o con otra fecha, no se vuelve a tocar.
        assertFalse(dao.deshacerHecha(id, ultima.despues, ultima.antes, ultima.ancla, ultima.instante))
    }

    @Test
    fun `el modo sencillo oculta lo avanzado sin tocar los interruptores`() {
        marcas.cambiar(Funcion.BUSCADOR, false)
        marcas.sencillo = true
        assertFalse(marcas.activa(Funcion.CATEGORIAS))
        assertTrue(marcas.encendida(Funcion.CATEGORIAS))
        assertTrue(marcas.activa(Funcion.REPETIR))
        assertTrue(marcas.activa(Funcion.PAPELERA))
        marcas.sencillo = false
        assertTrue(marcas.activa(Funcion.CATEGORIAS))
        assertFalse(marcas.activa(Funcion.BUSCADOR))
    }

    @Test
    fun `la copia conserva las categorias sin tareas`() = runBlocking {
        val coche = Categoria(5, "Coche", 3)
        val tarea = Task(1, "Comprar", null, 5, 0)
        val json = CopiaJson.escribir(listOf(tarea, tarea.copy(id = 2, title = "Otra")), Categoria.FIJAS + coche)
        // La lista sigue siendo solo de tareas y «categories» va una vez.
        assertEquals(2, CopiaJson.leer(json.byteInputStream()).size)
        assertEquals(1, json.split("\"categories\"").size - 1)
        dao.importar(CopiaJson.leerCompleta(json.byteInputStream()))
        assertEquals(listOf("Casa", "Trabajo", "Coche"), dao.categorias().map { it.nombre })
        assertEquals(3, dao.categorias().last().color)
    }

    @Test
    fun `una categoria sin tareas no quita el sitio a la de una tarea`() = runBlocking {
        repeat(Limites.CATEGORIAS - 3) { dao.guardarCategoria(Categoria(nombre = "C$it", color = 0)) }
        val vacia = Categoria(50, "Vacia", 1)
        val usada = Categoria(51, "Usada", 2)
        val tarea = Task(1, "Comprar", null, 5, 0, categoria = 51)
        val json = CopiaJson.escribir(listOf(tarea), listOf(vacia, usada))
        dao.importar(CopiaJson.leerCompleta(json.byteInputStream()))
        val nombres = dao.categorias().map { it.nombre }
        assertTrue("Usada" in nombres)
        assertFalse("Vacia" in nombres)
    }

    private fun textoDelWidget(id: Int): String = WidgetTareas.vista(app, runBlocking { dao.pendientes() })
        .apply(app, FrameLayout(app)).findViewById<TextView>(id).text.toString()

    private fun pulsarWidget(id: Long, vence: Long) {
        app.sendBroadcast(
            Intent(app, AccionesReceiver::class.java).setAction(AccionesReceiver.WIDGET_HECHA)
                .putExtra(GestorAvisos.EXTRA_TASK_ID, id).putExtra(GestorAvisos.EXTRA_TOKEN, vence),
        )
    }

    @Test
    fun `hecha en el widget pide confirmar y solo entonces termina la tarea`() {
        val id = insertar(Task(title = "Regar", description = null, dueDate = hora, notifyBefore = 0))
        assertEquals("Hecha", textoDelWidget(R.id.hecha1))
        pulsarWidget(id, hora)
        esperar { marcas.porConfirmar?.id == id }
        assertEquals("Confirmar", textoDelWidget(R.id.hecha1))
        assertFalse(runBlocking { dao.porId(id) }!!.done)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        pulsarWidget(id, hora)
        esperar { runBlocking { dao.porId(id) }!!.done }
    }

    @Test
    fun `la confirmacion del widget caduca y un doble toque no vale por dos`() = runBlocking {
        val id = dao.insertar(Task(title = "Regar", description = null, dueDate = hora, notifyBefore = 0))
        assertFalse(GestorAvisos.hechaEnWidget(app, id, hora))
        assertFalse(GestorAvisos.hechaEnWidget(app, id, hora))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(11))
        assertFalse(GestorAvisos.hechaEnWidget(app, id, hora))
        assertFalse(dao.porId(id)!!.done)
        // Con otra fecha que la que enseñaba la fila, no se toca.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        assertFalse(GestorAvisos.hechaEnWidget(app, id, hora + 1))
        assertFalse(dao.porId(id)!!.done)
    }

    @Test
    fun `una confirmacion de antes de reiniciar no se ensena`() {
        insertar(Task(title = "Regar", description = null, dueDate = hora, notifyBefore = 0))
        marcas.porConfirmar = PorConfirmar(1, hasta = 500_000_000)
        assertEquals("Hecha", textoDelWidget(R.id.hecha1))
    }

    @Test
    fun `apagada, la hecha del widget no hace nada ni se ve`() = runBlocking {
        marcas.cambiar(Funcion.WIDGET_HECHA, false)
        val id = dao.insertar(Task(title = "Regar", description = null, dueDate = hora, notifyBefore = 0))
        assertFalse(GestorAvisos.hechaEnWidget(app, id, hora))
        assertNull(marcas.porConfirmar)
    }

    @Test
    fun `la base de la 1_4_0 se migra con sus tareas y estrena las categorias`() = runBlocking {
        val fichero = app.getDatabasePath("migracion23_db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(fichero, null).use {
            // El esquema de la versión 2 (app/schemas/.../2.json).
            it.execSQL(
                "CREATE TABLE tasks (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                    "`description` TEXT, `dueDate` INTEGER NOT NULL, `notifyBefore` INTEGER NOT NULL, " +
                    "`done` INTEGER NOT NULL, `repeticion` INTEGER NOT NULL DEFAULT 0, " +
                    "`ancla` INTEGER NOT NULL DEFAULT 0)",
            )
            it.execSQL("INSERT INTO tasks VALUES (7, 'Antigua', NULL, 1000, 60000, 0, 3, 1000)")
            it.version = 2
        }
        val migrada = Room.databaseBuilder(app, TaskDatabase::class.java, "migracion23_db")
            .addMigrations(TaskDatabase.MIGRACION_2_3).build()
        try {
            assertEquals(
                listOf(
                    Task(
                        id = 7, title = "Antigua", description = null, dueDate = 1000, notifyBefore = 60000,
                        repeticion = 3, ancla = 1000,
                    ),
                ),
                migrada.taskDao().todas(),
            )
            assertEquals(Categoria.FIJAS, migrada.taskDao().categorias())
        } finally {
            migrada.close()
        }
    }
}
