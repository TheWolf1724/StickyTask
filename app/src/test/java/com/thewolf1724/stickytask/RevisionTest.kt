// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.app.AlarmManager
import android.app.Application
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.PackageInstaller
import android.provider.Settings
import android.content.pm.ServiceInfo
import com.thewolf1724.stickytask.actualizacion.ApkPublicado
import com.thewolf1724.stickytask.actualizacion.ErrorActualizacion
import com.thewolf1724.stickytask.actualizacion.FalloActualizacion
import com.thewolf1724.stickytask.actualizacion.InstaladorApk
import com.thewolf1724.stickytask.actualizacion.ResultadoActualizacion
import com.thewolf1724.stickytask.actualizacion.ServicioDescarga
import java.util.concurrent.CountDownLatch
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.robolectric.Robolectric
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.thewolf1724.stickytask.PantallaSimulada.abriendo
import com.thewolf1724.stickytask.PantallaSimulada.avanzar
import com.thewolf1724.stickytask.PantallaSimulada.pulsar
import com.thewolf1724.stickytask.actualizacion.ControlActualizacion
import com.thewolf1724.stickytask.actualizacion.Fase
import com.thewolf1724.stickytask.actualizacion.InstalacionReceiver
import com.thewolf1724.stickytask.actualizacion.Version
import com.thewolf1724.stickytask.avisos.GestorAvisos
import com.thewolf1724.stickytask.avisos.MAX_ALARMAS
import com.thewolf1724.stickytask.avisos.Motivo
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.TaskDatabase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Reproducciones de los hallazgos de la revisión. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "es-rES-w393dp-h852dp-xhdpi")
class RevisionTest {

    @get:Rule
    val base = BaseLimpia()

    private val app: Application = ApplicationProvider.getApplicationContext()
    private val dao by lazy { TaskDatabase.dao(app) }

    @Before
    fun preparar() {
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        MarcasLocales(app).buscarSolo = false
    }

    @Suppress("UNCHECKED_CAST")
    private fun ponerFase(fase: Fase) {
        val campo = ControlActualizacion::class.java.getDeclaredField("_fase").apply { isAccessible = true }
        (campo.get(ControlActualizacion) as MutableStateFlow<Fase>).value = fase
    }

    @Test
    fun `el resultado de una sesion antigua no borra la operacion actual`() {
        MarcasLocales(app).sesionInstalacion = 5
        val actual = Fase.Instalando(Version(1, 1, 0))
        ponerFase(actual)
        InstalacionReceiver().onReceive(
            app,
            Intent()
                .putExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE_ABORTED)
                .putExtra(InstaladorApk.EXTRA_SESION, 999),
        )
        assertEquals(actual, ControlActualizacion.fase.value)
    }

    @Test
    fun `solo se programan las alarmas mas proximas`() {
        val ahora = System.currentTimeMillis()
        val dia = 86_400_000L
        // La primera por vencimiento tiene el aviso más lejano: manda el momento del aviso, no el vencimiento.
        runBlocking {
            for (i in 1..455) {
                dao.insertar(Task(title = "T$i", description = null, dueDate = ahora + dia + i * 60_000L, notifyBefore = 0))
            }
            dao.insertar(Task(title = "con preaviso", description = null, dueDate = ahora + 30 * dia, notifyBefore = 30 * dia - 3_600_000L))
            GestorAvisos.revisarTodas(app, Motivo.APERTURA)
        }
        val alarmas = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
        assertEquals(MAX_ALARMAS, alarmas.size)
        assertEquals(true, alarmas.any { it.triggerAtMs < ahora + 2 * 3_600_000L })
    }

    @Test
    fun `con el permiso dado y los avisos bloqueados se abren los ajustes`() {
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationsEnabled(false)
        abriendo { ActivityScenario.launch(MainActivity::class.java) }.use {
            avanzar()
            pulsar("Siguiente")
            val boton = runCatching { pulsar("Abrir ajustes") }
            if (boton.isFailure) pulsar("Conceder")
            assertEquals(Settings.ACTION_APP_NOTIFICATION_SETTINGS, shadowOf(app).nextStartedActivity?.action)
        }
    }

    private val nueva = ResultadoActualizacion.HayNueva(Version(1, 1, 0), "", ApkPublicado("", 10, "0"))
    private val fase get() = ControlActualizacion.fase.value

    private fun responder(sesion: Int, estado: Int) = InstalacionReceiver().onReceive(
        app,
        Intent().putExtra(PackageInstaller.EXTRA_STATUS, estado).putExtra(InstaladorApk.EXTRA_SESION, sesion),
    )

    @Test
    fun `la sesion vigente si cambia la fase, y al abandonarla deja de contar`() {
        MarcasLocales(app).sesionInstalacion = 5
        ponerFase(Fase.Instalando(nueva.version))
        responder(5, PackageInstaller.STATUS_FAILURE_STORAGE)
        assertEquals(Fase.Error(ErrorActualizacion.ESPACIO), fase)

        MarcasLocales(app).sesionInstalacion = 6
        InstaladorApk.abandonarSesiones(app)
        ponerFase(Fase.Buscando(manual = true))
        responder(6, PackageInstaller.STATUS_FAILURE_ABORTED)
        assertEquals(Fase.Buscando(manual = true), fase)
    }

    @Test
    fun `la confirmacion se conserva y se puede repetir`() {
        assertFalse(ControlActualizacion.appVisible)
        ponerFase(Fase.Instalando(nueva.version))
        ControlActualizacion.pedirConfirmacion(app, Intent("prueba.CONFIRMAR"))
        assertEquals("prueba.CONFIRMAR", (fase as Fase.Instalando).confirmacion?.action)
        assertNull(shadowOf(app).nextStartedActivity)
        ControlActualizacion.ocultar()
        ControlActualizacion.buscarAhora(app)
        assertFalse((fase as Fase.Instalando).oculta)
        ControlActualizacion.confirmar(app)
        assertEquals("prueba.CONFIRMAR", shadowOf(app).nextStartedActivity?.action)
    }

    /** La red se queda parada, el usuario cancela y la lectura vence después. */
    private fun cancelarYFallar(inicial: Fase, despues: Fase, fallo: () -> Unit) = runBlocking {
        ponerFase(inicial)
        val dentro = CountDownLatch(1)
        val seguir = CountDownLatch(1)
        val trabajo = launch(Dispatchers.IO) {
            ServicioDescarga.atender(app, 7) {
                dentro.countDown()
                seguir.await()
                fallo()
            }
        }
        dentro.await()
        trabajo.cancel()
        ponerFase(despues)
        seguir.countDown()
        trabajo.join()
    }

    @Test
    fun `cancelar con la red parada no acaba en error`() {
        val descargando = Fase.Descargando(nueva, intento = 7)
        cancelarYFallar(descargando, Fase.Inactiva) { throw FalloActualizacion(ErrorActualizacion.RED) }
        assertEquals(Fase.Inactiva, fase)
    }

    @Test
    fun `cancelar antes de entregar el apk no deja la fase en instalando`() {
        val instalando = Fase.Instalando(nueva.version, intento = 7)
        cancelarYFallar(instalando, instalando) { throw CancellationException() }
        assertEquals(Fase.Inactiva, fase)
    }

    @Test
    fun `el fallo de una descarga anterior no toca la nueva`() = runBlocking {
        val otra = Fase.Descargando(nueva, intento = 8)
        ponerFase(otra)
        ServicioDescarga.atender(app, 7) { throw FalloActualizacion(ErrorActualizacion.RED) }
        assertEquals(otra, fase)
        ServicioDescarga.atender(app, 8) { throw FalloActualizacion(ErrorActualizacion.RED) }
        assertEquals(Fase.Error(ErrorActualizacion.RED), fase)
    }

    @Test
    @Config(sdk = [35])
    fun `el limite de tiempo de Android 15 tiene su mensaje`() {
        ponerFase(Fase.Descargando(nueva, intento = 7))
        val servicio = Robolectric.buildService(ServicioDescarga::class.java).create().get()
        servicio.onTimeout(1, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        assertEquals(Fase.Error(ErrorActualizacion.TIEMPO), fase)
    }

    @Test
    fun `una oferta sin contestar no cuenta como busqueda hecha`() {
        val marcas = MarcasLocales(app)
        marcas.anotarBusqueda(System.currentTimeMillis(), fallo = false)
        ponerFase(Fase.Buscando(manual = true))
        ControlActualizacion.aplicarResultado(app, nueva)
        assertEquals(Fase.Disponible(nueva), fase)
        assertEquals(0L, marcas.ultimaBusqueda)

        ControlActualizacion.cerrar(app)
        assertTrue(marcas.ultimaBusqueda > 0)

        ponerFase(Fase.Buscando(manual = false))
        marcas.anotarBusqueda(0, fallo = false)
        ControlActualizacion.aplicarResultado(app, ResultadoActualizacion.AlDia)
        assertTrue(marcas.ultimaBusqueda > 0)
    }

    @Test
    fun `la busqueda automatica avisa una sola vez si se repite la falta de acceso`() {
        fun buscar(error: ErrorActualizacion): Fase {
            ponerFase(Fase.Buscando(manual = false))
            ControlActualizacion.aplicarResultado(app, ResultadoActualizacion.Fallo(error))
            return fase
        }
        for (error in listOf(ErrorActualizacion.TOKEN, ErrorActualizacion.NO_ENCONTRADA)) {
            assertEquals(Fase.Inactiva, buscar(error))
            // Quedarse sin red por medio ni cuenta ni borra lo contado.
            assertEquals(Fase.Inactiva, buscar(ErrorActualizacion.RED))
            assertEquals(Fase.Inactiva, buscar(error))
            assertEquals(Fase.Error(error), buscar(error))
            repeat(3) { assertEquals(Fase.Inactiva, buscar(error)) }
            // Recuperado el acceso, se vuelve a contar desde cero.
            ponerFase(Fase.Buscando(manual = false))
            ControlActualizacion.aplicarResultado(app, ResultadoActualizacion.AlDia)
        }
    }

    @Test
    fun `sustituir una pantalla por otra no la da por oculta`() {
        ControlActualizacion.pantallaMostrada()
        ControlActualizacion.pantallaMostrada()
        ControlActualizacion.pantallaOculta()
        assertTrue(ControlActualizacion.appVisible)
        ControlActualizacion.pantallaOculta()
        assertFalse(ControlActualizacion.appVisible)
    }

    @Test
    fun `con el cupo lleno, terminar una tarea mete la siguiente`() {
        val ahora = System.currentTimeMillis()
        val alarmas = shadowOf(app.getSystemService(AlarmManager::class.java))
        fun momentos() = alarmas.scheduledAlarms.map { it.triggerAtMs }.toSet()
        fun momento(i: Int) = ahora + 86_400_000L + i * 60_000L
        runBlocking {
            val ids = (1..MAX_ALARMAS + 2).map {
                dao.insertar(Task(title = "T$it", description = null, dueDate = momento(it), notifyBefore = 0))
            }
            GestorAvisos.revisarTodas(app, Motivo.APERTURA)
            dao.marcar(ids[0], true)
            GestorAvisos.revisar(app, ids[0], Motivo.GUARDADA)
            assertEquals(MAX_ALARMAS, momentos().size)
            assertTrue(momento(MAX_ALARMAS + 1) in momentos())
            assertFalse(momento(1) in momentos())

            // Una más próxima que todas saca a la última del cupo.
            val urgente = dao.insertar(Task(title = "ya", description = null, dueDate = ahora + 3_600_000L, notifyBefore = 0))
            GestorAvisos.revisar(app, urgente, Motivo.GUARDADA)
            assertEquals(MAX_ALARMAS, momentos().size)
            assertFalse(momento(MAX_ALARMAS + 1) in momentos())
        }
    }

    @Test
    fun `al vencer dos tareas a la vez entra la que no cabia`() {
        val ahora = System.currentTimeMillis()
        val alarmas = shadowOf(app.getSystemService(AlarmManager::class.java))
        fun momento(i: Int) = ahora + 86_400_000L + i * 60_000L
        runBlocking {
            val ids = (1..MAX_ALARMAS + 1).map {
                dao.insertar(Task(title = "T$it", description = null, dueDate = momento(it), notifyBefore = 0))
            }
            GestorAvisos.revisarTodas(app, Motivo.APERTURA)
            // Se simula que las dos primeras acaban de vencer: su fecha queda en el pasado.
            ids.take(2).forEach {
                val vencida = dao.porId(it)!!.copy(dueDate = ahora - 60_000L)
                assertTrue(dao.actualizarSiEsUnica(vencida))
            }
            GestorAvisos.revisar(app, ids[0], Motivo.GUARDADA)
            assertTrue(alarmas.scheduledAlarms.any { it.triggerAtMs == momento(MAX_ALARMAS + 1) })
        }
    }
}
