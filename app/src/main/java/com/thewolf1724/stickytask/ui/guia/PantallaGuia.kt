// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui.guia

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.thewolf1724.stickytask.R
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.ThemePreference
import com.thewolf1724.stickytask.ui.BotonConIcono
import com.thewolf1724.stickytask.ui.BotonNuevaTarea
import com.thewolf1724.stickytask.ui.Desplegable
import com.thewolf1724.stickytask.ui.FilterType
import com.thewolf1724.stickytask.ui.TarjetaTarea
import java.text.SimpleDateFormat
import java.util.Locale

/** Aspecto de la guía, sin lógica de permisos. */
@Composable
fun PantallaGuia(
    paginas: List<PaginaGuia>,
    pager: PagerState,
    concedidos: Set<PaginaGuia>,
    notificacionesEnAjustes: Boolean,
    onConceder: (PaginaGuia) -> Unit,
    onIrA: (Int) -> Unit,
    onTerminar: () -> Unit,
) {
    val actual = pager.currentPage
    val ultima = actual == paginas.lastIndex
    Scaffold { margen ->
        Column(modifier = Modifier.padding(margen).fillMaxSize()) {
            Box(modifier = Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 8.dp)) {
                if (!ultima) {
                    TextButton(onClick = onTerminar, modifier = Modifier.align(Alignment.CenterEnd)) { Text("Saltar") }
                }
            }
            HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { indice ->
                val pagina = paginas[indice]
                Pagina(
                    pagina = pagina,
                    concedido = pagina in concedidos,
                    // La batería se concede en un diálogo del sistema; el resto, en su pantalla de Ajustes.
                    enAjustes = when (pagina) {
                        PaginaGuia.NOTIFICACIONES -> notificacionesEnAjustes
                        PaginaGuia.BATERIA -> false
                        else -> true
                    },
                    onConceder = { onConceder(pagina) },
                )
            }
            Indicador(actual, paginas.size)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (actual > 0) TextButton(onClick = { onIrA(actual - 1) }) { Text("Anterior") } else Spacer(Modifier)
                Button(onClick = { if (ultima) onTerminar() else onIrA(actual + 1) }) {
                    Text(if (ultima) "Empezar" else "Siguiente")
                }
            }
        }
    }
}

@Composable
private fun Pagina(pagina: PaginaGuia, concedido: Boolean, enAjustes: Boolean, onConceder: () -> Unit) {
    // Centrado cuando cabe; con letra grande o apaisado, se desplaza.
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val alto = constraints.maxHeight
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            TextoPrimeroSiNoCabe(
                alto = alto,
                ilustracion = { Ilustracion(pagina) },
                texto = { Texto(pagina, concedido, enAjustes, onConceder) },
            )
        }
    }
}

/** La ilustración va encima del texto, salvo que así no quepa todo en [alto]: entonces pasa debajo. */
@Composable
private fun TextoPrimeroSiNoCabe(alto: Int, ilustracion: @Composable () -> Unit, texto: @Composable () -> Unit) =
    Layout(contents = listOf(ilustracion, texto), modifier = Modifier.fillMaxWidth()) { (arriba, abajo), limites ->
        val sueltos = limites.copy(minWidth = 0, minHeight = 0)
        val dibujo = arriba.map { it.measure(sueltos) }
        val textos = abajo.map { it.measure(sueltos) }
        val total = (dibujo + textos).sumOf { it.height }
        layout(limites.maxWidth, total) {
            var y = 0
            for (pieza in if (total <= alto) dibujo + textos else textos + dibujo) {
                pieza.place((limites.maxWidth - pieza.width) / 2, y)
                y += pieza.height
            }
        }
    }

@Composable
private fun Texto(pagina: PaginaGuia, concedido: Boolean, enAjustes: Boolean, onConceder: () -> Unit) {
    Text(
        pagina.titulo,
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().semantics { heading() },
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.headlineMedium,
    )
    Text(
        pagina.texto,
        modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(top = 16.dp, bottom = 24.dp),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.bodyLarge,
    )
    if (pagina.permiso) TarjetaPermiso(concedido, enAjustes, onConceder)
}

@Composable
private fun TarjetaPermiso(concedido: Boolean, enAjustes: Boolean, onConceder: () -> Unit) {
    val colores = MaterialTheme.colorScheme
    Card(modifier = Modifier.widthIn(max = 480.dp).fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (concedido) "Concedido" else "Pendiente",
                color = if (concedido) colores.primary else colores.error,
                style = MaterialTheme.typography.titleMedium,
            )
            if (!concedido) {
                Button(onClick = onConceder) { Text(if (enAjustes) "Abrir ajustes" else "Conceder") }
            }
        }
    }
}

@Composable
private fun Indicador(actual: Int, total: Int) {
    val colores = MaterialTheme.colorScheme
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
            .clearAndSetSemantics { contentDescription = "Página ${actual + 1} de $total" },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        repeat(total) {
            Box(
                modifier = Modifier.size(8.dp).clip(CircleShape)
                    .background(if (it == actual) colores.primary else colores.outlineVariant),
            )
        }
    }
}

/** Las piezas de verdad de la aplicación, de muestra: ni se pulsan ni las lee TalkBack. */
@Composable
private fun Ilustracion(pagina: PaginaGuia) = when (pagina) {
    PaginaGuia.BIENVENIDA -> Muestra {
        Image(
            painterResource(R.mipmap.apptaskicon_foreground),
            contentDescription = null,
            modifier = Modifier.size(144.dp).clip(RoundedCornerShape(32.dp))
                .background(colorResource(R.color.apptaskicon_background)),
        )
    }
    PaginaGuia.CREAR -> Muestra { BotonNuevaTarea(onClick = {}) }
    PaginaGuia.AVISO -> Muestra { TarjetaDeMuestra(hecha = false) }
    PaginaGuia.GESTIONAR -> Muestra {
        Column {
            TarjetaDeMuestra(hecha = false)
            TarjetaDeMuestra(hecha = true)
        }
    }
    PaginaGuia.MENU -> Muestra {
        Column {
            Desplegable("Filtrar por", FilterType.ALL.description, FilterType.entries, { it.description }, onElegir = {})
            Desplegable("Selecciona un tema", ThemePreference.SYSTEM.label, ThemePreference.entries, { it.label }, onElegir = {})
        }
    }
    PaginaGuia.COPIA -> Muestra {
        Column {
            BotonConIcono("Importar", R.drawable.importar) {}
            BotonConIcono("Exportar", R.drawable.exportar) {}
        }
    }
    else -> Unit
}

@Composable
private fun Muestra(contenido: @Composable BoxScope.() -> Unit) = Box(
    modifier = Modifier.widthIn(max = 480.dp).padding(bottom = 32.dp)
        .focusProperties { canFocus = false }
        .clearAndSetSemantics { },
) {
    contenido()
    Box(modifier = Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
}

@Composable
private fun TarjetaDeMuestra(hecha: Boolean) {
    val ahora = remember { System.currentTimeMillis() }
    val formato = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault()) }
    val hora = 60 * 60 * 1000L
    TarjetaTarea(
        tarea = if (hecha) {
            Task(2, "Comprar pan", null, ahora - 3 * hora, 0, done = true)
        } else {
            Task(1, "Pedir cita médica", "Llamar al centro de salud", ahora + 2 * hora, 3 * hora)
        },
        ahora = ahora,
        avisosActivos = true,
        formato = formato,
        onEliminar = {},
        onEditar = {},
        onMarcar = {},
    )
}
