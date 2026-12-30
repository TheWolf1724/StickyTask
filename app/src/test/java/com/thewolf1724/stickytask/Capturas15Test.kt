// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.test.core.app.ActivityScenario
import com.thewolf1724.stickytask.PantallaSimulada.abriendo
import com.thewolf1724.stickytask.PantallaSimulada.avanzar
import org.robolectric.shadows.ShadowDialog
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.thewolf1724.stickytask.datos.Categoria
import com.thewolf1724.stickytask.datos.Repeticion
import com.thewolf1724.stickytask.datos.SIN_FECHA
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.ui.DialogoCategorias
import com.thewolf1724.stickytask.ui.DialogoPapelera
import com.thewolf1724.stickytask.ui.DialogoTarea
import com.thewolf1724.stickytask.ui.Formulario
import com.thewolf1724.stickytask.ui.PantallaPrincipal
import com.thewolf1724.stickytask.ui.tema.AppTareasTheme
import java.io.File
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Capturas de lo que trae la 1.5.0. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "es-rES-w393dp-h852dp-xhdpi")
class Capturas15Test(private val nombre: String, private val oscuro: Boolean) {

    private val categorias = Categoria.FIJAS + Categoria(3, "Coche", 4)

    private val lista = listOf(
        Task(1, "Gimnasio", null, ahora + 3 * hora, 0, repeticion = Repeticion.SEMANAL.valor, diasSemana = 0b0001001, categoria = 1),
        Task(2, "Revisar el informe", "Enviar antes del viernes", ahora + 50 * hora, 0, categoria = 2),
        Task(3, "Presión de las ruedas", null, SIN_FECHA, 0, fija = true, categoria = 3),
    )

    private fun formulario(tarea: Task) = Formulario().apply { abrirEdicion(tarea) }

    @Composable
    private fun Contenido(gimnasio: Formulario, nota: Formulario) {
        when (nombre) {
            "40_lista", "41_busqueda" -> PantallaPrincipal(
                menu = rememberDrawerState(DrawerValue.Closed), tareas = lista, ahora = ahora, formato = formato,
                avisosActivos = true, conHechas = false, onConHechas = {}, onAbrirMenu = {}, onNueva = {},
                onEliminar = {}, onEditar = {}, onMarcar = {}, categorias = categorias, onHistorial = {},
                busqueda = if (nombre == "41_busqueda") "informe" else null, onBusqueda = {},
            ) {}
            "42_formulario" -> DialogoTarea(gimnasio, formato, categorias = categorias) {}
            "43_sin_fecha" -> DialogoTarea(nota, formato, categorias = categorias) {}
            "44_categorias" -> DialogoCategorias(categorias, {}, {}, {})
            else -> DialogoPapelera(lista.take(2), {}, {}, {}, {})
        }
    }

    @Test
    fun capturar() {
        val carpeta: String? = System.getProperty("capturas")
        assumeNotNull(carpeta)
        val app: Application = ApplicationProvider.getApplicationContext()
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        val gimnasio = formulario(lista[0].copy(cada = 2))
        val nota = formulario(lista[2])
        abriendo { ActivityScenario.launch(ComponentActivity::class.java) }.use { escenario ->
            escenario.onActivity { it.setContent { AppTareasTheme(oscuro) { Contenido(gimnasio, nota) } } }
            avanzar()
            captureScreenRoboImage(File(carpeta, "${nombre}_${if (oscuro) "oscuro" else "claro"}.png").path)
            ShadowDialog.getShownDialogs().filter { it.isShowing }.forEach { it.dismiss() }
        }
    }
    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} oscuro={1}")
        fun casos() = listOf("40_lista", "41_busqueda", "42_formulario", "43_sin_fecha", "44_categorias", "45_papelera")
            .flatMap { nombre -> listOf(false, true).map { arrayOf<Any>(nombre, it) } }
    }
}
