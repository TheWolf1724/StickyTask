// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import com.thewolf1724.stickytask.ui.guia.PaginaGuia
import com.thewolf1724.stickytask.ui.guia.PaginaGuia.ALARMAS
import com.thewolf1724.stickytask.ui.guia.PaginaGuia.BATERIA
import com.thewolf1724.stickytask.ui.guia.PaginaGuia.INSTALAR
import com.thewolf1724.stickytask.ui.guia.PaginaGuia.NOTIFICACIONES
import com.thewolf1724.stickytask.ui.guia.paginasGuia
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class PaginasGuiaTest {

    private fun permisos(sdk: Int, faltanAlarmas: Boolean, actualizador: Boolean) =
        paginasGuia(sdk, faltanAlarmas, actualizador).filter { it.permiso }

    @Test
    fun `cada android ve solo los permisos que le tocan`() {
        assertEquals(listOf(NOTIFICACIONES, BATERIA), permisos(24, false, true))
        assertEquals(listOf(NOTIFICACIONES, BATERIA, INSTALAR), permisos(26, false, true))
        assertEquals(listOf(NOTIFICACIONES, ALARMAS, BATERIA, INSTALAR), permisos(31, true, true))
        assertEquals(listOf(NOTIFICACIONES, BATERIA, INSTALAR), permisos(31, false, true))
        assertEquals(listOf(NOTIFICACIONES, BATERIA), permisos(35, false, false))
    }

    @Test
    fun `empieza por la bienvenida, sigue con permisos y acaba con el recorrido`() {
        val paginas = paginasGuia(31, true, true)
        assertEquals(PaginaGuia.entries, paginas)
        assertEquals(PaginaGuia.BIENVENIDA, paginas.first())
        assertFalse(paginas.dropWhile { !it.permiso }.dropWhile { it.permiso }.any { it.permiso })
    }
}
