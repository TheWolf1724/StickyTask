// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import com.thewolf1724.stickytask.ui.desglosarPreaviso
import com.thewolf1724.stickytask.ui.preavisoEnMs
import com.thewolf1724.stickytask.ui.textoAviso
import com.thewolf1724.stickytask.ui.textoRestante
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextosTest {

    private val minuto = 60_000L
    private val hora = 60 * minuto

    @Test
    fun `textos de tiempo como en el original`() {
        assertEquals("24 h 5 m restantes", textoRestante(24 * hora + 5 * minuto))
        assertEquals("48 h 0 m restantes", textoRestante(48 * hora))
        assertEquals("2 días restantes", textoRestante(48 * hora + 1))
        assertEquals("Atrasada: 1 h 1 m", textoRestante(-61 * minuto))
        assertEquals("Atrasada: 3 días", textoRestante(-73 * hora))
        assertEquals("Aviso en 0 h 1 m", textoAviso(minuto))
        assertEquals("Aviso enviado", textoAviso(-1))
    }

    @Test
    fun `preaviso con campos vacios o desmesurados`() {
        assertEquals(0L, preavisoEnMs("", "", ""))
        assertEquals(24 * hora + 2 * hora + 3 * minuto, preavisoEnMs("1", "2", "3"))
        assertTrue(preavisoEnMs("9999999999999", "9".repeat(18), "9".repeat(40)) > 0)
        assertEquals(Triple(1L, 2L, 3L), desglosarPreaviso(preavisoEnMs("1", "2", "3")))
    }
}
