// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.thewolf1724.stickytask.datos.Categoria
import com.thewolf1724.stickytask.datos.Limites

/** Una por cada [Categoria.color], con un tono para cada tema. */
internal val PaletaClara = listOf(
    Color(0xFF1565C0), Color(0xFF2E7D32), Color(0xFFC62828), Color(0xFF6A1B9A),
    Color(0xFF9A5200), Color(0xFF00695C), Color(0xFFAD1457), Color(0xFF546E7A),
)
internal val PaletaOscura = listOf(
    Color(0xFF90CAF9), Color(0xFFA5D6A7), Color(0xFFEF9A9A), Color(0xFFCE93D8),
    Color(0xFFFFB74D), Color(0xFF80CBC4), Color(0xFFF48FB1), Color(0xFFB0BEC5),
)

private val NOMBRES_DE_COLOR =
    listOf("Azul", "Verde", "Rojo", "Morado", "Naranja", "Turquesa", "Rosa", "Gris")

@Composable
internal fun colorDeCategoria(color: Int): Color {
    val paleta = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) PaletaOscura else PaletaClara
    return paleta[color.coerceIn(0, paleta.lastIndex)]
}

/** Punto de color y nombre. */
@Composable
internal fun MarcaDeCategoria(categoria: Categoria, modifier: Modifier = Modifier) =
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(10.dp).background(colorDeCategoria(categoria.color), CircleShape))
        Spacer(modifier = Modifier.width(6.dp))
        Text(categoria.nombre, style = MaterialTheme.typography.bodySmall)
    }

/** Crear, cambiar y borrar categorías. [onGuardar] y [onBorrar] deciden si se puede. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DialogoCategorias(
    categorias: List<Categoria>,
    onGuardar: (Categoria) -> Unit,
    onBorrar: (Categoria) -> Unit,
    onCerrar: () -> Unit,
) {
    // 0 es una nueva.
    var editando by rememberSaveable { mutableLongStateOf(0) }
    var nombre by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableIntStateOf(2) }
    var enviada by remember { mutableStateOf<Categoria?>(null) }
    var porBorrar by rememberSaveable { mutableStateOf<Long?>(null) }
    val limpiar = {
        editando = 0
        nombre = ""
        enviada = null
    }
    // Se vacía cuando aparece guardada: si se rechaza, lo escrito sigue ahí.
    LaunchedEffect(categorias, enviada) {
        val pedida = enviada ?: return@LaunchedEffect
        if (categorias.any { it.nombre == pedida.nombre && it.color == pedida.color }) limpiar()
    }
    AlertDialog(
        onDismissRequest = onCerrar,
        confirmButton = { TextButton(onClick = onCerrar) { Text("Cerrar") } },
        title = { Text("Categorías") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                for (categoria in categorias) {
                    FlowRow(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        MarcaDeCategoria(categoria, Modifier.align(Alignment.CenterVertically).padding(vertical = 12.dp))
                        if (!categoria.fija) {
                            Row {
                                TextButton(
                                    onClick = {
                                        editando = categoria.id
                                        nombre = categoria.nombre
                                        color = categoria.color
                                    },
                                    modifier = Modifier.diceSobre("Cambiar", categoria.nombre),
                                ) { Text("Cambiar") }
                                TextButton(
                                    onClick = { porBorrar = categoria.id },
                                    modifier = Modifier.diceSobre("Borrar", categoria.nombre),
                                ) { Text("Borrar") }
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = nombre,
                    onValueChange = { nombre = it.take(Limites.NOMBRE_CATEGORIA) },
                    modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                    label = { Text(if (editando == 0L) "Nueva categoría" else "Nombre") },
                    singleLine = true,
                )
                FlowRow(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), maxItemsInEachRow = 4) {
                    PaletaClara.indices.forEach { i ->
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .selectable(selected = color == i, role = Role.RadioButton) { color = i }
                                .semantics { contentDescription = NOMBRES_DE_COLOR[i] },
                            contentAlignment = Alignment.Center,
                        ) {
                            val anillo = if (color == i) MaterialTheme.colorScheme.onSurface else Color.Transparent
                            Box(
                                modifier = Modifier
                                    .size(32.dp)
                                    .border(2.dp, anillo, CircleShape)
                                    .padding(5.dp)
                                    .background(colorDeCategoria(i), CircleShape),
                            )
                        }
                    }
                }
                Row(modifier = Modifier.align(Alignment.End)) {
                    if (editando != 0L) TextButton(onClick = limpiar) { Text("Descartar") }
                    TextButton(
                        onClick = {
                            val pedida = Categoria(editando, nombre.trim(), color)
                            enviada = pedida
                            onGuardar(pedida)
                        },
                        enabled = nombre.isNotBlank(),
                    ) { Text(if (editando == 0L) "Añadir" else "Guardar") }
                }
            }
        },
    )
    categorias.find { it.id == porBorrar }?.let { categoria ->
        DialogoBorrar(
            onConfirmar = {
                onBorrar(categoria)
                if (editando == categoria.id) limpiar()
                porBorrar = null
            },
            onCancelar = { porBorrar = null },
            pregunta = "¿Borrar la categoría «${categoria.nombre}»? Sus tareas se quedarán sin categoría.",
        )
    }
}
