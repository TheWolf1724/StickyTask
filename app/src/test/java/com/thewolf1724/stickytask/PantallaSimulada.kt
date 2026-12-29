// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.view.inspector.WindowInspector
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import java.time.Duration
import org.junit.Assert.assertTrue
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowChoreographer

/**
 * Manejo de la pantalla en Robolectric sin la regla de pruebas de Compose: con ella, cualquier AlertDialog
 * que tenga un campo de texto no llega nunca al reposo si la pantalla mide más de 320 dp de ancho.
 */
object PantallaSimulada {

    /**
     * Hace [accion], que abre o recrea una actividad, y después fija un fotograma cada 16 ms: a ritmo libre,
     * que es como necesita arrancar, las animaciones no dejan avanzar el reloj.
     */
    fun <T> abriendo(accion: () -> T): T {
        ShadowChoreographer.setPaused(false)
        ShadowChoreographer.setFrameDelay(Duration.ofMillis(1))
        // El fotograma que hubiera pedido con el ritmo anterior.
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50))
        return accion().also {
            ShadowChoreographer.setPaused(true)
            ShadowChoreographer.setFrameDelay(Duration.ofMillis(16))
        }
    }

    /** Deja pasar [ms] del reloj simulado, con sus fotogramas. */
    fun avanzar(ms: Long = 1_000) = repeat((ms / 20).toInt()) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20))
    }

    /** Para lo que se hace en otros hilos, que van con el reloj de verdad. */
    fun esperar(condicion: () -> Boolean) {
        val limite = System.nanoTime() + 10_000_000_000
        while (true) {
            avanzar(20)
            if (condicion()) return
            assertTrue("No se ha cumplido a tiempo.", System.nanoTime() < limite)
            Thread.sleep(20)
        }
    }

    /** Pulsa lo que tenga ese texto o esa descripción. */
    fun pulsar(texto: String) {
        val nodo = checkNotNull(nodos().firstOrNull { it.tiene(texto) }) { "No está en pantalla: $texto" }
        check(nodo.config.getOrNull(SemanticsActions.OnClick)?.action?.invoke() == true) { "No responde: $texto" }
        avanzar()
    }

    private fun SemanticsNode.tiene(texto: String) =
        config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text == texto } ||
            config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().contains(texto)

    /** De la ventana de más arriba a la de más abajo. */
    private fun nodos(): List<SemanticsNode> = WindowInspector.getGlobalWindowViews().reversed()
        .flatMap(::raices)
        .flatMap { it.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true) }

    private fun raices(vista: View): List<RootForTest> = when {
        vista is RootForTest -> listOf(vista)
        vista is ViewGroup -> (0 until vista.childCount).flatMap { raices(vista.getChildAt(it)) }
        else -> emptyList()
    }
}
