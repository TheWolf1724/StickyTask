// Sticky Task · Autor: TheWolf1724
@file:Suppress("DEPRECATION") // ScheduledAlarm.operation, de Robolectric.

package com.thewolf1724.stickytask

import android.app.AlarmManager
import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import android.content.pm.PackageManager
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import android.os.Looper
import android.widget.FrameLayout
import android.widget.TextView
import androidx.room.Room
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.thewolf1724.stickytask.PantallaSimulada.esperar
import com.thewolf1724.stickytask.atajos.Borrador
import com.thewolf1724.stickytask.atajos.CompartirActivity
import com.thewolf1724.stickytask.atajos.aplicarComponente
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.datos.CopiaAutomatica
import com.thewolf1724.stickytask.datos.Completado
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Repeticion
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.TaskDatabase
import com.thewolf1724.stickytask.widget.WidgetTareas
import java.time.Duration
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Lo nuevo de la 1.4.0 sobre el Android simulado, encendido y apagado. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-rES-w393dp-h852dp-xhdpi")
class FuncionesTest {

    @get:Rule
    val base = BaseLimpia()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dao by lazy { TaskDatabase.dao(app) }
    private val marcas = MarcasLocales(app)
    private val hora = 3_600_000L

    @Before
    fun preparar() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        marcas.buscarSolo = false
        marcas.guiaVista = true
    }

    private fun aviso(id: Long): Notification? = app.getSystemService(NotificationManager::class.java)
        .activeNotifications.find { it.tag == "tarea" && it.id == id.toInt() }?.notification
    private fun botones(id: Long) = aviso(id)?.actions.orEmpty().map { it.title.toString() }
    private fun tarea(id: Long) = runBlocking { dao.porId(id) }!!
    private fun alarma(id: Long) = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        .filter { shadowOf(it.operation).savedIntent.run { action == null && getLongExtra(GestorAvisos.EXTRA_TASK_ID, 0) == id } }
        .map { it.triggerAtMs }.singleOrNull()

    private fun avisada(cada: Repeticion = Repeticion.NINGUNA): Long {
        val vence = (System.currentTimeMillis() - 2 * hora) / 1000 * 1000
        val id = runBlocking {
            dao.insertar(
                Task(title = "Regar", description = null, dueDate = vence, notifyBefore = 0, repeticion = cada.valor),
            )
        }
        runBlocking { GestorAvisos.revisar(app, id, Motivo.ALARMA) }
        return id
    }

    private fun pulsar(id: Long, titulo: String) {
        aviso(id)!!.actions.single { it.title == titulo }.actionIntent.send()
    }

    private fun confirmarHecha(id: Long) {
        pulsar(id, "Hecha")
        esperar { "Confirmar" in botones(id) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        pulsar(id, "Confirmar")
    }

    @Test
    fun `hecha desde la notificacion pasa una repetitiva a su siguiente fecha`() {
        val id = avisada(Repeticion.DIARIA)
        val vence = tarea(id).dueDate
        confirmarHecha(id)
        esperar { aviso(id) == null && alarma(id) != null }
        val despues = tarea(id)
        assertFalse(despues.done)
        assertEquals(vence, despues.ancla)
        assertTrue(despues.dueDate > System.currentTimeMillis())
        assertEquals(despues.dueDate, alarma(id))
    }

    @Test
    fun `con las repetitivas apagadas hecha termina la tarea sin perder el dato`() {
        marcas.cambiar(Funcion.REPETIR, false)
        val id = avisada(Repeticion.DIARIA)
        confirmarHecha(id)
        esperar { aviso(id) == null }
        assertTrue(tarea(id).done)
        assertEquals(Repeticion.DIARIA.valor, tarea(id).repeticion)
    }

    @Test
    fun `dos pulsaciones sobre la misma fecha solo avanzan una`() = runBlocking {
        val id = avisada(Repeticion.SEMANAL)
        val vence = tarea(id).dueDate
        val ahora = System.currentTimeMillis()
        assertTrue(dao.completar(id, vence, true, ahora) is Completado.Repetida)
        val siguiente = tarea(id).dueDate
        assertEquals(Completado.Nada, dao.completar(id, vence, true, ahora))
        assertEquals(siguiente, tarea(id).dueDate)
    }

    @Test
    fun `posponer ofrece tres plazos y elegir ya confirma`() {
        val id = avisada()
        pulsar(id, "Posponer")
        esperar { botones(id) == listOf("15 min", "1 hora", "Mañana") }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        val antes = System.currentTimeMillis()
        pulsar(id, "15 min")
        esperar { aviso(id) == null && alarma(id) != null }
        val pospuesta = marcas.pospuestas().getValue(id)
        assertTrue(pospuesta.hasta - antes in hora / 4..hora / 4 + 60_000)
        assertEquals(hora / 4, pospuesta.tope)
    }

    @Test
    fun `lo pospuesto a manana no se recorta a una hora`() {
        val id = avisada()
        pulsar(id, "Posponer")
        esperar { "Mañana" in botones(id) }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(1))
        pulsar(id, "Mañana")
        esperar { aviso(id) == null && alarma(id) != null }
        val hasta = alarma(id)
        runBlocking { GestorAvisos.revisarTodas(app, Motivo.REINICIO) }
        assertEquals(hasta, alarma(id))
    }

    private fun textos(): List<String> {
        val vista = WidgetTareas.vista(app, runBlocking { dao.pendientes() }).apply(app, FrameLayout(app))
        val ids = listOf(R.id.widget_mensaje, R.id.fila1, R.id.fila2, R.id.fila3, R.id.fila4, R.id.fila5)
        return ids.map { vista.findViewById<TextView>(it) }
            .filter { it.visibility == android.view.View.VISIBLE }.map { it.text.toString() }
    }

    @Test
    fun `el widget ensena cinco pendientes y apagado no ensena ninguna`() {
        assertEquals(listOf("Sin tareas pendientes"), textos())
        repeat(7) {
            runBlocking { dao.insertar(Task(title = "T$it", description = null, dueDate = it * hora, notifyBefore = 0)) }
        }
        assertEquals(listOf("T0", "T1", "T2", "T3", "T4"), textos().map { it.substringAfter("  ") })
        marcas.cambiar(Funcion.WIDGET, false)
        assertEquals(listOf("Widget desactivado"), textos())
    }

    private fun compartir(texto: String): Intent? {
        val intent = Intent(app, CompartirActivity::class.java).setAction(Intent.ACTION_SEND)
            .setType("text/plain").putExtra(Intent.EXTRA_TEXT, texto)
        ActivityScenario.launch<CompartirActivity>(intent).close()
        return shadowOf(app).nextStartedActivity
    }

    @Test
    fun `compartir abre el formulario sin guardar nada`() {
        val abierto = compartir("Llamar al seguro")!!
        assertEquals(MainActivity::class.java.name, abierto.component!!.className)
        assertEquals(Uri.parse("stickytask://nueva"), abierto.data)
        assertEquals("Llamar al seguro", abierto.getStringExtra("titulo"))
        assertTrue(runBlocking { dao.todas() }.isEmpty())
    }

    @Test
    fun `apagado, compartir no abre nada y desaparece de Android`() {
        marcas.cambiar(Funcion.COMPARTIR, false)
        assertNull(compartir("algo"))
        aplicarComponente(app, Funcion.COMPARTIR, false)
        val estado = app.packageManager
            .getComponentEnabledSetting(ComponentName(app, CompartirActivity::class.java))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, estado)
    }

    @Test
    fun `una peticion de tarea nueva llega al modelo de la pantalla`() {
        ActivityScenario.launch<MainActivity>(MainActivity.nueva(app, Borrador("Hola", ""))).use {
            shadowOf(Looper.getMainLooper()).idle()
            it.onActivity { actividad -> assertNotNull(actividad.intent.data) }
        }
    }

    @Test
    fun `la copia apagada o sin carpeta no hace nada y una carpeta inaccesible se anota`() = runBlocking {
        assertTrue(CopiaAutomatica.tras(app))
        marcas.cambiar(Funcion.COPIA, true)
        assertTrue(CopiaAutomatica.tras(app))
        marcas.carpetaCopia = "content://no.existe/tree/x"
        // Sin tareas no se escribe nada: una lista vacía no sustituye a una copia buena.
        assertTrue(CopiaAutomatica.tras(app))
        dao.insertar(Task(title = "T", description = null, dueDate = hora, notifyBefore = 0))
        assertFalse(CopiaAutomatica.tras(app))
        assertTrue(marcas.ultimaCopiaFallo)
        marcas.cambiar(Funcion.COPIA, false)
        assertTrue(CopiaAutomatica.tras(app))
    }

    @Test
    fun `la base de la 1_3_0 se migra sin perder ninguna tarea`() = runBlocking {
        val fichero = app.getDatabasePath("migracion_db").apply { parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(fichero, null).use {
            // El esquema de la versión 1 (app/schemas/.../1.json).
            it.execSQL(
                "CREATE TABLE tasks (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, " +
                    "`description` TEXT, `dueDate` INTEGER NOT NULL, `notifyBefore` INTEGER NOT NULL, `done` INTEGER NOT NULL)",
            )
            it.execSQL("INSERT INTO tasks VALUES (7, 'Antigua', NULL, 1000, 60000, 0), (9, 'Hecha', 'd', 2000, 0, 1)")
            it.version = 1
        }
        val migrada = Room.databaseBuilder(app, TaskDatabase::class.java, "migracion_db")
            .addMigrations(TaskDatabase.MIGRACION_1_2, TaskDatabase.MIGRACION_2_3).build()
        try {
            assertEquals(
                listOf(
                    Task(id = 7, title = "Antigua", description = null, dueDate = 1000, notifyBefore = 60000),
                    Task(id = 9, title = "Hecha", description = "d", dueDate = 2000, notifyBefore = 0, done = true),
                ),
                migrada.taskDao().todas(),
            )
        } finally {
            migrada.close()
        }
    }
}
