// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.app.AlertDialog
import android.app.Application
import android.content.ComponentName
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.input.TextFieldValue
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.thewolf1724.stickytask.PantallaSimulada.avanzar
import com.thewolf1724.stickytask.PantallaSimulada.abriendo
import com.thewolf1724.stickytask.PantallaSimulada.pulsar
import com.thewolf1724.stickytask.actualizacion.ApkPublicado
import com.thewolf1724.stickytask.actualizacion.ErrorActualizacion
import com.thewolf1724.stickytask.actualizacion.Fase
import com.thewolf1724.stickytask.actualizacion.ResultadoActualizacion
import com.thewolf1724.stickytask.actualizacion.Version
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.ui.DialogoAvisosBloqueados
import com.thewolf1724.stickytask.ui.DialogoBorrar
import com.thewolf1724.stickytask.ui.DialogoTarea
import com.thewolf1724.stickytask.ui.DialogosActualizacion
import com.thewolf1724.stickytask.ui.Formulario
import com.thewolf1724.stickytask.ui.guia.PaginaGuia
import com.thewolf1724.stickytask.ui.guia.PantallaGuia
import com.thewolf1724.stickytask.ui.tema.AppTareasTheme
import java.io.File
import org.junit.Assume.assumeNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog

/** Dibuja las pantallas reales con datos ficticios en docs/capturas. Solo con -Pcapturas. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "es-rES-w393dp-h852dp-xhdpi")
class CapturasTest {

    private val carpeta: String? = System.getProperty("capturas")

    /** Dibuja [contenido] en claro y en oscuro; [actuar] pulsa lo que haga falta antes de la captura. */
    private fun capturar(nombre: String, actuar: () -> Unit = {}, contenido: @Composable () -> Unit) {
        assumeNotNull(carpeta)
        val app: Application = ApplicationProvider.getApplicationContext()
        // Una actividad vacía, que no está en el manifiesto de la aplicación ni debe estarlo.
        shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        for (oscuro in listOf(false, true)) {
            abriendo { ActivityScenario.launch(ComponentActivity::class.java) }.use { escenario ->
                escenario.onActivity { it.setContent { AppTareasTheme(oscuro) { contenido() } } }
                avanzar()
                actuar()
                avanzar()
                captureScreenRoboImage(File(carpeta, "${nombre}_${if (oscuro) "oscuro" else "claro"}.png").path)
                ShadowDialog.getShownDialogs().filter { it is AlertDialog && it.isShowing }.forEach { it.dismiss() }
            }
        }
    }

    private fun formulario(id: Long? = null) = Formulario().apply {
        abierto = true
        editandoId = id
        vencimiento = ahora + 24 * hora
        if (id != null) {
            titulo = TextFieldValue("Cumpleaños de Ana")
            descripcion = TextFieldValue("Encargar la tarta y comprar el regalo")
            dias = "1"
            horas = "2"
            minutos = "30"
        }
    }

    @Test
    fun principal() {
        capturar("10_lista_vacia") { Principal(lista = emptyList()) }
        capturar("11_lista_con_tareas") { Principal() }
        capturar("12_lista_con_hechas") { Principal(lista = tareas + hecha, conHechas = true) }
        capturar("13_avisos_desactivados") {
            Principal(avisosActivos = false)
            DialogoAvisosBloqueados({}, {})
        }
        capturar("14_tarjetas_con_avisos_desactivados") { Principal(avisosActivos = false) }
        capturar("20_nueva_tarea") {
            Principal()
            DialogoTarea(formulario(), formato) {}
        }
        capturar("21_editar_tarea") {
            Principal()
            DialogoTarea(formulario(3), formato) {}
        }
        capturar("22_elegir_fecha", actuar = { pulsar("Seleccionar fecha") }) {
            Principal()
            DialogoTarea(formulario(), formato) {}
        }
        capturar("23_elegir_hora", actuar = {
            pulsar("Seleccionar fecha")
            (ShadowDialog.getLatestDialog() as AlertDialog).getButton(AlertDialog.BUTTON_POSITIVE).performClick()
        }) {
            Principal()
            DialogoTarea(formulario(), formato) {}
        }
        capturar("15_sin_alarmas_exactas") { Principal(alarmasExactas = false) }
        capturar("24_confirmar_borrado") {
            Principal()
            DialogoBorrar({}, {})
        }
    }

    @Test
    @Config(qualifiers = "es-rES-w393dp-h852dp-xhdpi", fontScale = 2f)
    fun letraGrande() {
        capturar("93_letra_grande_lista") { Principal(lista = tareas + hecha, conHechas = true) }
        capturar("94_letra_grande_guia") { PaginaDeGuia(8) }
        capturar("95_letra_grande_tarea") {
            Principal()
            DialogoTarea(formulario(3), formato) {}
        }
    }

    @Test
    fun guia() {
        val paginas = PaginaGuia.entries
        paginas.forEachIndexed { indice, pagina ->
            val estados = if (pagina.permiso) listOf("_pendiente" to false, "_concedido" to true) else listOf("" to false)
            for ((sufijo, concedido) in estados) {
                val nombre = "%02d_guia_%s%s".format(40 + indice, pagina.name.lowercase(), sufijo)
                capturar(nombre) {
                    PantallaGuia(
                        paginas = paginas,
                        pager = rememberPagerState(initialPage = indice) { paginas.size },
                        concedidos = if (concedido) setOf(pagina) else emptySet(),
                        notificacionesEnAjustes = false,
                        onConceder = {}, onIrA = {}, onTerminar = {},
                    )
                }
            }
        }
    }

    @Test
    fun actualizador() {
        val nueva = ResultadoActualizacion.HayNueva(
            Version(1, 1, 0),
            "Novedades de ejemplo:\n- Primera mejora\n- Segunda mejora",
            ApkPublicado("", 1_560_000, ""),
        )
        val fases = mapOf(
            "60_actualizacion_disponible" to Fase.Disponible(nueva),
            "62_actualizacion_falta_permiso" to Fase.FaltaPermiso(nueva),
            "63_actualizacion_descargando" to Fase.Descargando(nueva, bytes = 620_000),
            "64_actualizacion_instalando" to Fase.Instalando(nueva.version),
            "65_actualizacion_confirmar" to Fase.Instalando(nueva.version, confirmacion = Intent()),
        ) + ErrorActualizacion.entries.mapIndexed { i, error ->
            "%d_actualizacion_error_%s".format(70 + i, error.name.lowercase()) to Fase.Error(error)
        }
        for ((nombre, fase) in fases) {
            capturar(nombre) {
                Principal()
                DialogosActualizacion(fase, redDePago = false)
            }
        }
        capturar("61_actualizacion_red_de_pago") {
            Principal()
            DialogosActualizacion(Fase.Disponible(nueva), redDePago = true)
        }
    }

    @Test
    @Config(qualifiers = "es-rES-w320dp-h533dp-xhdpi")
    fun pequena() {
        capturar("90_pequena_lista") { Principal(lista = listOf(tareas[0], hecha), conHechas = true) }
        capturar("91_pequena_guia") {
            PaginaDeGuia(8)
        }
        capturar("92_pequena_nueva_tarea") {
            Principal()
            DialogoTarea(formulario(), formato) {}
        }
    }

    @Composable
    private fun PaginaDeGuia(indice: Int) = PantallaGuia(
        PaginaGuia.entries, rememberPagerState(initialPage = indice) { PaginaGuia.entries.size },
        emptySet(), false, {}, {}, {},
    )
}
