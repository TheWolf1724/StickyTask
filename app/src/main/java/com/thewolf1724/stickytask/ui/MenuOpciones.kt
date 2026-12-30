// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui

import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.thewolf1724.stickytask.R
import com.thewolf1724.stickytask.datos.Categoria
import com.thewolf1724.stickytask.datos.Funcion
import com.thewolf1724.stickytask.datos.ThemePreference

@Suppress("DEPRECATION") // La flecha es la del original.
@Composable
fun MenuOpciones(
    tema: ThemePreference,
    filtro: FilterType,
    onCerrar: () -> Unit,
    onImportar: () -> Unit,
    onExportar: () -> Unit,
    onBuscarActualizacion: () -> Unit,
    buscarSolo: Boolean,
    onBuscarSolo: (Boolean) -> Unit,
    onVerGuia: () -> Unit,
    onTema: (ThemePreference) -> Unit,
    onFiltro: (FilterType) -> Unit,
    funciones: Set<Funcion> = Funcion.entries.filter { it.deFabrica }.toSet(),
    onFuncion: (Funcion, Boolean) -> Unit = { _, _ -> },
    estadoCopia: String = "Sin carpeta elegida",
    onCarpeta: () -> Unit = {},
    categorias: List<Categoria> = emptyList(),
    categoriaFiltrada: Long = 0,
    onCategoriaFiltrada: (Long) -> Unit = {},
    onCategorias: () -> Unit = {},
    onPapelera: () -> Unit = {},
    sencillo: Boolean = false,
    onSencillo: (Boolean) -> Unit = {},
    onRegistro: () -> Unit = {},
) {
    val colores = MaterialTheme.colorScheme
    Column(
        modifier = Modifier
            .fillMaxHeight()
            .background(colores.surface)
            // Los 24 dp de arriba son los del diseño original; con una barra de estado más alta, los que pida.
            .windowInsetsPadding(zonaSegura.union(WindowInsets(top = 24.dp)))
            .widthIn(max = 320.dp)
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onCerrar, modifier = Modifier.padding(bottom = 8.dp)) {
                Icon(Icons.Default.ArrowBack, contentDescription = "Cerrar menú", tint = colores.onSurface)
            }
            Text(
                "Opciones",
                modifier = Modifier.padding(bottom = 8.dp),
                color = colores.primary,
                style = MaterialTheme.typography.headlineSmall,
            )
        }
        HorizontalDivider(thickness = 1.dp, color = colores.outline)

        Seccion("Filtros")
        Desplegable("Filtrar por", filtro.description, FilterType.entries, { it.description }, onFiltro)
        if (Funcion.CATEGORIAS in funciones && categorias.isNotEmpty()) {
            Desplegable(
                "Categoría",
                categorias.find { it.id == categoriaFiltrada }?.nombre ?: "Todas las categorías",
                listOf<Categoria?>(null) + categorias,
                { it?.nombre ?: "Todas las categorías" },
                { onCategoriaFiltrada(it?.id ?: 0) },
            )
        }

        Separador()
        Seccion("Datos")
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            BotonConIcono("Importar", R.drawable.importar, onImportar)
            BotonConIcono("Exportar", R.drawable.exportar, onExportar)
            if (Funcion.CATEGORIAS in funciones) {
                Button(onClick = onCategorias, modifier = Modifier.width(200.dp).padding(vertical = 8.dp)) {
                    Text("Categorías")
                }
            }
            if (Funcion.PAPELERA in funciones) {
                Button(onClick = onPapelera, modifier = Modifier.width(200.dp).padding(vertical = 8.dp)) {
                    Text("Papelera")
                }
            }
        }

        Separador()
        Seccion("Aplicación")
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Button(onClick = onBuscarActualizacion, modifier = Modifier.width(200.dp).padding(vertical = 8.dp)) {
                Text("Buscar actualización")
            }
            Interruptor("Buscar al abrir la aplicación", buscarSolo, onBuscarSolo)
            Button(onClick = onVerGuia, modifier = Modifier.width(200.dp).padding(vertical = 8.dp)) {
                Text("Ver guía")
            }
            Button(onClick = onRegistro, modifier = Modifier.width(200.dp).padding(vertical = 8.dp)) {
                Text("Registro de errores")
            }
        }

        Separador()
        Seccion("Funciones")
        Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
            Interruptor("Modo sencillo", sencillo, onSencillo, "Oculta las funciones que añaden botones y campos")
            for (funcion in Funcion.entries) {
                Interruptor(
                    funcion.titulo,
                    funcion in funciones,
                    { onFuncion(funcion, it) },
                    funcion.detalle,
                    disponible = !(sencillo && funcion.avanzada),
                )
                if (funcion == Funcion.COPIA && funcion in funciones) {
                    Text(estadoCopia, color = colores.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    Button(onClick = onCarpeta, modifier = Modifier.width(200.dp).padding(vertical = 8.dp)) {
                        Text("Cambiar carpeta")
                    }
                }
            }
        }

        Separador()
        Seccion("Tema")
        Desplegable("Selecciona un tema", tema.label, ThemePreference.entries, { it.label }, onTema)
    }
}

@Composable
private fun Seccion(titulo: String) = Text(
    titulo,
    modifier = Modifier.padding(start = 28.dp, top = 16.dp, bottom = 8.dp).semantics { heading() },
    color = MaterialTheme.colorScheme.onSurface,
    style = MaterialTheme.typography.titleLarge,
)

@Composable
private fun Separador() = HorizontalDivider(
    modifier = Modifier.padding(start = 10.dp, top = 8.dp, end = 10.dp),
    thickness = 1.dp,
    color = MaterialTheme.colorScheme.outline.copy(alpha = 0.3f),
)

@Composable
internal fun BotonConIcono(texto: String, @DrawableRes icono: Int, onClick: () -> Unit) {
    Button(onClick = onClick, modifier = Modifier.width(200.dp).padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
            Icon(
                ImageVector.vectorResource(icono),
                contentDescription = null,
                modifier = Modifier.size(24.dp),
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(texto)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> Desplegable(
    etiqueta: String,
    seleccion: String,
    opciones: List<T>,
    nombre: (T) -> String,
    onElegir: (T) -> Unit,
    modifier: Modifier = Modifier.padding(horizontal = 30.dp, vertical = 8.dp),
    campo: Modifier = Modifier,
) {
    var abierto by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(
        expanded = abierto,
        onExpandedChange = { abierto = !abierto },
        modifier = modifier.fillMaxWidth(),
    ) {
        TextField(
            value = seleccion,
            onValueChange = {},
            modifier = campo.menuAnchor(MenuAnchorType.PrimaryNotEditable),
            readOnly = true,
            label = { Text(etiqueta) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = abierto) },
            colors = ExposedDropdownMenuDefaults.textFieldColors(),
        )
        ExposedDropdownMenu(expanded = abierto, onDismissRequest = { abierto = false }) {
            opciones.forEach { opcion ->
                DropdownMenuItem(
                    text = { Text(nombre(opcion)) },
                    onClick = {
                        onElegir(opcion)
                        abierto = false
                    },
                )
            }
        }
    }
}

@Composable
private fun Interruptor(
    texto: String,
    activo: Boolean,
    onCambio: (Boolean) -> Unit,
    detalle: String? = null,
    disponible: Boolean = true,
) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .toggleable(value = activo, enabled = disponible, role = Role.Switch, onValueChange = onCambio)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(texto, color = MaterialTheme.colorScheme.onSurface, style = MaterialTheme.typography.bodyMedium)
            if (detalle != null) {
                Text(
                    detalle,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        Switch(checked = activo, onCheckedChange = null, enabled = disponible)
    }
}
