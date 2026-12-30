// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui.guia

import android.os.Build

/** Páginas del primer arranque: presentación, permisos (con [permiso] = true) y recorrido. */
enum class PaginaGuia(val titulo: String, val texto: String, val permiso: Boolean = false) {
    BIENVENIDA(
        "Sticky Task",
        "Tareas con avisos que no se pierden de vista.\n\n" +
            "En unos pasos verás para qué sirve cada permiso y cómo se usa la aplicación.",
    ),
    NOTIFICACIONES(
        "Notificaciones",
        "Cada aviso es una notificación. Sin este permiso tus tareas se guardan igual, pero la aplicación " +
            "no puede avisarte.",
        permiso = true,
    ),
    ALARMAS(
        "Alarmas exactas",
        "Sirven para que el aviso llegue a su hora. Sin este permiso, Android puede retrasarlo.",
        permiso = true,
    ),
    BATERIA(
        "Uso de la batería",
        "Para ahorrar batería, Android puede frenar las aplicaciones que no usas y retrasar sus avisos. " +
            "Con este permiso, Sticky Task queda fuera de ese ahorro.",
        permiso = true,
    ),
    INSTALAR(
        "Instalar actualizaciones",
        "Las versiones nuevas se descargan desde la propia aplicación, y Android exige este permiso para " +
            "instalarlas. No se instala nada sin que tú lo pidas y lo confirmes.",
        permiso = true,
    ),
    FABRICANTE(
        "Inicio automático",
        "Algunos móviles (Xiaomi, Redmi, Huawei, Honor, Oppo, Realme, Vivo, OnePlus, Samsung…) pueden cerrar por " +
            "su cuenta las aplicaciones, y entonces los avisos no llegan.\n\nSi el tuyo es de estos, busca en sus Ajustes " +
            "«Inicio automático», «Inicio de aplicaciones» o «Batería» y deja que Sticky Task se inicie sola y " +
            "funcione en segundo plano, sin restricciones.",
    ),
    CREAR(
        "Crear una tarea",
        "Pulsa el botón de añadir. Escribe un título, una descripción si quieres, y elige fecha y hora.\n\n" +
            "En «Tiempo de Pre-aviso» indicas con cuánta antelación quieres el aviso, y en «Repetición», si vuelve " +
            "cada día, semana, mes o año.\n\n" +
            "También puedes dejarla sin fecha y ponerle una categoría con color.",
    ),
    AVISO(
        "El aviso se queda fijo",
        "A su hora aparece una notificación que sigue ahí mientras la tarea esté pendiente.\n\n" +
            "Algunas versiones de Android permiten borrarla; en ese caso vuelve a aparecer, sin sonar.\n\n" +
            "Al desplegarla puedes marcarla como hecha o posponerla; siempre te pide que lo confirmes.",
    ),
    GESTIONAR(
        "Terminar, editar o eliminar",
        "«Hecha» retira el aviso y guarda la tarea. Marca la casilla «Hechas», arriba, para verla otra vez; " +
            "con «Deshacer» vuelve a estar pendiente.\n\n«Eliminar» la manda a la papelera del menú, donde " +
            "dura 30 días.",
    ),
    MENU(
        "Filtros y tema",
        "En el menú eliges qué tareas ver: todas, las que están sin atrasar o las atrasadas. " +
            "También el tema: claro, oscuro o el del sistema.\n\nEn «Funciones» enciendes o apagas lo que " +
            "quieras usar: repeticiones, copia automática en una carpeta, widget, buscador, categorías, papelera…",
    ),
    COPIA(
        "Exportar e importar",
        "«Exportar» guarda todas tus tareas en un fichero e «Importar» las recupera, sin duplicar las que ya " +
            "tengas. Así puedes traer las de la aplicación antigua: expórtalas allí e impórtalas aquí.\n\n" +
            "Puedes volver a esta guía cuando quieras desde el menú, en «Ver guía».",
    ),
}

/**
 * Páginas que tocan en este móvil. Las alarmas exactas solo se pueden conceder a mano en Android 12;
 * en las demás versiones ya vienen dadas. El permiso de instalar por aplicación existe desde Android 8.
 */
fun paginasGuia(sdk: Int, faltanAlarmasExactas: Boolean, conActualizador: Boolean): List<PaginaGuia> =
    PaginaGuia.entries.filter {
        when (it) {
            PaginaGuia.ALARMAS -> sdk >= Build.VERSION_CODES.S && faltanAlarmasExactas
            PaginaGuia.INSTALAR -> sdk >= Build.VERSION_CODES.O && conActualizador
            else -> true
        }
    }
