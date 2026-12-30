// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.app.AlarmManager
import android.app.Application
import android.database.sqlite.SQLiteFullException
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.thewolf1724.stickytask.avisos.BootReceiver
import com.thewolf1724.stickytask.avisos.reintentar
import com.thewolf1724.stickytask.datos.GuardarSiSeDana
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Registro
import com.thewolf1724.stickytask.datos.TaskDatabase
import com.thewolf1724.stickytask.ui.causaDe
import com.thewolf1724.stickytask.widget.WidgetTareas
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class Version17Test {

    private val app = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `el registro apunta donde y que ha fallado pero no el mensaje`() {
        Registro.iniciar(app)
        Registro.borrar()
        Registro.error("Al guardar", IllegalStateException("Comprar pan"))
        val texto = Registro.leer()
        assertTrue("Al guardar" in texto)
        assertTrue("java.lang.IllegalStateException" in texto)
        repeat(3) { Registro.error("Al leer", IllegalStateException()) }
        assertEquals(1, Registro.leer().split("Al leer").size - 1)
        assertFalse("Comprar pan" in texto)
        Registro.borrar()
        assertEquals("", Registro.leer())
    }

    @Test
    fun `una base danada se aparta y se anota`() = runBlocking {
        val fichero = app.getDatabasePath("rota")
        fichero.parentFile!!.mkdirs()
        fichero.writeText("esto no es una base de datos ".repeat(200))
        val base = Room.databaseBuilder(app, TaskDatabase::class.java, "rota")
            .openHelperFactory(GuardarSiSeDana(app)).build()
        runCatching { base.taskDao().todas() }
        base.close()
        assertTrue(MarcasLocales(app).baseDanada)
        assertTrue(File(fichero.path + ".danada").readText().startsWith("esto no es"))
        // La próxima copia aparta la que haya, aunque el aviso ya se haya cerrado.
        assertTrue(MarcasLocales(app).copiaAparte)
    }

    @Test
    fun `tras un fallo se reintenta tres veces y no mas`() {
        val alarmas = shadowOf(app.getSystemService(AlarmManager::class.java))
        reintentar(app, 4)
        assertNull(alarmas.peekNextScheduledAlarm())
        reintentar(app, 1)
        val pedido = shadowOf(alarmas.peekNextScheduledAlarm()!!.operation).savedIntent
        assertEquals(BootReceiver.REINTENTAR, pedido.action)
        assertEquals(1, pedido.getIntExtra(BootReceiver.EXTRA_INTENTO, 0))
    }

    @Test
    fun `el widget solo pinta las filas que caben`() {
        assertEquals(5, WidgetTareas.filasQueCaben(0, true))
        assertEquals(1, WidgetTareas.filasQueCaben(110, true))
        assertEquals(2, WidgetTareas.filasQueCaben(180, true))
        assertEquals(5, WidgetTareas.filasQueCaben(400, true))
        assertEquals(4, WidgetTareas.filasQueCaben(180, false))
    }

    @Test
    fun `la causa de un fallo se explica si se puede hacer algo`() {
        assertEquals("No queda espacio en el móvil", causaDe(SQLiteFullException()))
        assertEquals("Android no ha dado permiso", causaDe(SecurityException()))
        assertNull(causaDe(IllegalStateException()))
    }
}
