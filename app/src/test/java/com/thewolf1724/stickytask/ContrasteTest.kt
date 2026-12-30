// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import com.thewolf1724.stickytask.ui.PaletaClara
import com.thewolf1724.stickytask.ui.PaletaOscura
import com.thewolf1724.stickytask.ui.tema.ColoresPropios
import com.thewolf1724.stickytask.ui.tema.PropiosClaros
import com.thewolf1724.stickytask.ui.tema.PropiosOscuros
import org.junit.Assert.assertTrue
import org.junit.Test

/** Los colores propios se leen con la paleta básica de Material (con colores dinámicos varía algo). */
class ContrasteTest {

    private fun contraste(a: Color, b: Color): Float {
        val (claro, oscuro) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (claro + 0.05f) / (oscuro + 0.05f)
    }

    private fun minimo(que: String, texto: Color, fondo: Color, valor: Float = 4.5f) {
        val real = contraste(texto, fondo)
        assertTrue("$que: $real", real >= valor)
    }

    private fun comprobar(modo: String, propios: ColoresPropios, colores: ColorScheme, tituloMinimo: Float) {
        val etiqueta = Color.Red.copy(alpha = 0.1f).compositeOver(colores.surfaceContainerHighest)
        minimo("$modo, atrasada", propios.atrasada, etiqueta)
        minimo("$modo, borrar", propios.borrarTexto, colores.surfaceContainerHigh)
        minimo("$modo, título de borrar", propios.borrarTitulo, colores.surfaceContainerHigh, tituloMinimo)
        minimo("$modo, deshacer", colores.onPrimary, propios.deshacer)
    }

    @Test
    fun `los puntos de categoria se distinguen del fondo de la tarjeta`() {
        PaletaClara.forEach { minimo("claro, categoria $it", it, lightColorScheme().surfaceContainerHighest, 3f) }
        PaletaOscura.forEach { minimo("oscuro, categoria $it", it, darkColorScheme().surfaceContainerHighest, 3f) }
    }

    @Test
    fun `los colores propios se leen en claro y en oscuro`() {
        // El título en claro es el de siempre: solo se ha ajustado el oscuro.
        comprobar("claro", PropiosClaros, lightColorScheme(), tituloMinimo = 4f)
        comprobar("oscuro", PropiosOscuros, darkColorScheme(), tituloMinimo = 4.5f)
    }
}
