// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.ui.FilterType
import com.thewolf1724.stickytask.ui.filtrar
import org.junit.Assert.assertEquals
import org.junit.Test

class FiltroTest {

    @Test
    fun `filtra por hechas y por vencimiento`() {
        val atrasada = Task(1, "a", null, 10, 0)
        val futura = Task(2, "b", null, 30, 0)
        val hecha = Task(3, "c", null, 10, 0, done = true)
        val todas = listOf(atrasada, futura, hecha)
        assertEquals(listOf(atrasada, futura), filtrar(todas, false, FilterType.ALL, 20))
        assertEquals(todas, filtrar(todas, true, FilterType.ALL, 20))
        assertEquals(listOf(futura), filtrar(todas, true, FilterType.PENDING, 20))
        assertEquals(listOf(atrasada, hecha), filtrar(todas, true, FilterType.OVERDUE, 20))
        // La misma lista cambia de grupo cuando pasa la hora.
        assertEquals(listOf(atrasada, futura), filtrar(todas, false, FilterType.OVERDUE, 31))
    }
}
