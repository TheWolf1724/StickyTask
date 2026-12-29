// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints

/** La letra es tan grande para este ancho de pantalla que lo que va en columnas ya no cabe. */
@Composable
@ReadOnlyComposable
fun letraGrande(): Boolean = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 300

/** Barras del sistema y recorte de la cámara. Sin el teclado (safeDrawing), que solo sale sobre los diálogos. */
val zonaSegura: WindowInsets
    @Composable get() = WindowInsets.systemBars.union(WindowInsets.displayCutout)

/** Título de la barra: si no cabe entero en dos líneas sin partir palabras, se encoge lo justo. */
@Composable
fun TituloDeBarra(texto: String) = BoxWithConstraints {
    val medidor = rememberTextMeasurer()
    val normal = LocalTextStyle.current
    val estilo = remember(texto, normal, constraints, LocalDensity.current) {
        val hueco = Constraints(maxWidth = constraints.maxWidth)
        generateSequence(1f) { it - 0.05f }.takeWhile { it > 0.4f }
            .map { normal.copy(fontSize = normal.fontSize * it, lineHeight = normal.lineHeight * it) }
            .run {
                firstOrNull { medidor.measure(texto, it, constraints = hueco).cabe(texto, constraints.maxHeight) }
                    ?: last()
            }
    }
    Text(texto, style = estilo)
}

private fun TextLayoutResult.cabe(texto: String, alto: Int): Boolean = size.height <= alto &&
    (0 until lineCount - 1).all { texto[getLineEnd(it) - 1] == ' ' }
