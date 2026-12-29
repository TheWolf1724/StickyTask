// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {

    @Test
    fun `analiza etiquetas con v y sufijos`() {
        assertEquals(Version(1, 2, 3), Version.analizar("v1.2.3"))
        assertEquals(Version(1, 2, 3), Version.analizar("1.2.3"))
        assertEquals(Version(1, 2, 3), Version.analizar("v1.2.3-beta.1"))
        assertEquals(Version(1, 2, 3), Version.analizar("1.2.3+45"))
    }

    @Test
    fun `rechaza formatos raros`() {
        for (malo in listOf(null, "", "1.2", "1.2.3.4", "uno.dos.tres", "v1..3", "latest", "abc")) {
            assertNull(malo, Version.analizar(malo))
        }
    }

    @Test
    fun `compara numero a numero`() {
        assertTrue(Version.analizar("1.10.0")!! > Version.analizar("1.9.9")!!)
        assertTrue(Version.analizar("2.0.0")!! > Version.analizar("1.99.99")!!)
        assertEquals(0, Version.analizar("1.0.0")!!.compareTo(Version(1, 0, 0)))
    }
}
