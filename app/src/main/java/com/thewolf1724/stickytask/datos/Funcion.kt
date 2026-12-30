// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

/** Lo que se puede apagar desde el menú. [clave] es su nombre en los ajustes guardados. */
enum class Funcion(val clave: String, val titulo: String, val detalle: String, val deFabrica: Boolean = true) {
    REPETIR("f_repetir", "Tareas repetitivas", "Cada tarea puede volver cada día, semana, mes o año"),
    ELEGIR_POSPONER("f_posponer", "Elegir cuánto posponer", "15 minutos, 1 hora o mañana a las 9:00"),
    COMPARTIR("f_compartir", "Crear desde «Compartir»", "La aplicación sale en el menú Compartir de otras"),
    BOTON_RAPIDO("f_boton", "Botón en ajustes rápidos", "Hay que añadirlo una vez desde el panel del móvil"),
    COPIA("f_copia", "Copia automática", "Guarda tus tareas en una carpeta tras cada cambio", deFabrica = false),
    WIDGET("f_widget", "Widget", "Las próximas tareas en la pantalla de inicio"),
    SELECTORES_OSCUROS("f_selectores", "Selectores en tema oscuro", "Fecha y hora siguen el tema de la aplicación"),
}
