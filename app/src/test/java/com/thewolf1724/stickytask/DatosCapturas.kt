// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import androidx.compose.material3.DrawerValue
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.ThemePreference
import com.thewolf1724.stickytask.ui.FilterType
import com.thewolf1724.stickytask.ui.MenuOpciones
import com.thewolf1724.stickytask.ui.PantallaPrincipal
import java.text.SimpleDateFormat
import java.util.Locale

// Datos ficticios y pantalla principal que comparten las capturas.

internal val hora = 3_600_000L
internal val ahora = 1_798_884_000_000L
internal val formato = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.forLanguageTag("es-ES"))
internal val tareas = listOf(
    Task(1, "Renovar el seguro del coche", "Comparar precios antes de llamar", ahora - 27 * hora, 0),
    Task(2, "Pedir cita médica", "Llamar al centro de salud", ahora + 2 * hora, 3 * hora),
    Task(3, "Cumpleaños de Ana", "Encargar la tarta y comprar el regalo", ahora + 120 * hora, 24 * hora),
)
internal val hecha = Task(4, "Comprar pan", null, ahora - 5 * hora, 0, done = true)

@Composable
internal fun Principal(
    lista: List<Task> = tareas,
    conHechas: Boolean = false,
    avisosActivos: Boolean = true,
    alarmasExactas: Boolean = true,
    menu: DrawerValue = DrawerValue.Closed,
) = PantallaPrincipal(
    menu = rememberDrawerState(menu), tareas = lista, ahora = ahora, formato = formato,
    avisosActivos = avisosActivos, conHechas = conHechas, onConHechas = {}, onAbrirMenu = {}, onNueva = {},
    onEliminar = {}, onEditar = {}, onMarcar = {}, alarmasExactas = alarmasExactas,
) {
    MenuOpciones(
        tema = ThemePreference.SYSTEM, filtro = FilterType.ALL, onCerrar = {}, onImportar = {}, onExportar = {},
        onBuscarActualizacion = {}, buscarSolo = true, onBuscarSolo = {}, pedirDesbloqueo = true, onPedirDesbloqueo = {}, onVerGuia = {}, onTema = {}, onFiltro = {},
    )
}
