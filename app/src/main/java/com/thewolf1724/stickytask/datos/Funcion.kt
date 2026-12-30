// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

/** Lo que se puede apagar desde el menú. [clave] es su nombre en los ajustes guardados. */
enum class Funcion(
    val clave: String,
    val titulo: String,
    val detalle: String,
    val deFabrica: Boolean = true,
    /** El modo sencillo la oculta: añade botones o campos. */
    val avanzada: Boolean = false,
) {
    REPETIR("f_repetir", "Tareas repetitivas", "Cada tarea puede volver cada día, semana, mes o año"),
    ELEGIR_POSPONER("f_posponer", "Elegir cuánto posponer", "15 minutos, 1 hora o mañana a las 9:00", avanzada = true),
    COMPARTIR("f_compartir", "Crear desde «Compartir»", "La aplicación sale en el menú Compartir de otras"),
    BOTON_RAPIDO("f_boton", "Botón en ajustes rápidos", "Hay que añadirlo una vez desde el panel del móvil"),
    COPIA("f_copia", "Copia automática", "Guarda tus tareas en una carpeta tras cada cambio", deFabrica = false),
    WIDGET("f_widget", "Widget", "Las próximas tareas en la pantalla de inicio"),
    SELECTORES_OSCUROS("f_selectores", "Selectores en tema oscuro", "Fecha y hora siguen el tema de la aplicación"),
    WIDGET_HECHA("f_widget_hecha", "«Hecha» en el widget", "Completar desde el widget, con confirmación"),
    PAPELERA("f_papelera", "Papelera y deshacer", "Lo eliminado se puede recuperar durante 30 días"),
    BUSCADOR("f_buscador", "Buscador", "Buscar por título o descripción", avanzada = true),
    SIN_FECHA("f_sin_fecha", "Tareas sin fecha", "Apuntar algo sin vencimiento", avanzada = true),
    CATEGORIAS("f_categorias", "Categorías", "Separar las tareas por colores", avanzada = true),
    FLEXIBLE("f_flexible", "Repetición flexible", "Cada varios días, semanas o meses, o ciertos días", avanzada = true),
    HISTORIAL("f_historial", "Historial", "Apunta cada vez que haces una tarea repetitiva", avanzada = true),
    DESHACER("f_deshacer", "Deshacer «Hecha»", "Al momento, y durante 24 horas en las repetitivas"),
}
