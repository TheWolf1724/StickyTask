// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfuscadorTokenTest {

    private val token = "github_pat_11AAA_ejemplo_de_token_con_ñ_y_símbolos_0123456789"

    @Test
    fun `desofuscar deshace ofuscar`() {
        val p = OfuscadorToken.ofuscar(token, semilla = 123456789L)
        assertEquals(token, OfuscadorToken.desofuscar(p.datos, p.sal))
    }

    @Test
    fun `roundtrip con muchas longitudes y semillas`() {
        for (semilla in listOf(0L, 1L, 42L, 0xFFFFFFFFFFFFL, 777_777_777L)) {
            for (n in 1..40) {
                val t = "github_pat_" + "x".repeat(n)
                val p = OfuscadorToken.ofuscar(t, semilla)
                assertEquals(t, OfuscadorToken.desofuscar(p.datos, p.sal))
            }
        }
    }

    @Test
    fun `todas las piezas miden lo mismo`() {
        val p = OfuscadorToken.ofuscar(token, semilla = 42L)
        assertTrue(p.datos.all { it.size == p.sal[6] })
    }

    @Test
    fun `hay senuelos y el token no aparece en claro en los bytes`() {
        val p = OfuscadorToken.ofuscar(token, semilla = 42L, senuelos = 6)
        // total - reales = señuelos
        assertEquals(6, p.datos.size - p.sal[1])
        val todo = p.datos.flatMap { it.asList() }.toByteArray().decodeToString()
        assertFalse(todo.contains("github_pat"))
    }

    @Test
    fun `no se guarda ninguna lista literal de indices reales`() {
        // sal solo contiene metadatos escalares; las posiciones reales se recalculan de la semilla.
        val p = OfuscadorToken.ofuscar(token, semilla = 42L)
        val posiciones = OfuscadorToken.posicionesReales(
            semilla = (p.sal[0].toLong() shl 32) or (p.sal[2].toLong() shl 16) or p.sal[4].toLong(),
            total = p.sal[5],
            nReales = p.sal[1],
        )
        // Esa misma lista de posiciones NO está almacenada tal cual en sal.
        assertFalse(p.sal.toList().windowed(posiciones.size).any { it == posiciones.toList() })
    }

    @Test
    fun `semillas distintas dan bytes distintos`() {
        val a = OfuscadorToken.ofuscar(token, 1L).datos.flatMap { it.asList() }
        val b = OfuscadorToken.ofuscar(token, 2L).datos.flatMap { it.asList() }
        assertNotEquals(a, b)
    }

    // Copia fiel del algoritmo del generador de build.gradle.kts, para detectar divergencias:
    // si este espejo deja de descifrarse con la app, es que build.gradle.kts también lo hará.
    private fun generarComoBuild(token: String, semilla: Long): OfuscadorToken.Piezas {
        val tam = 8
        val senuelos = 6
        val crudo = token.toByteArray(Charsets.UTF_8)
        val realLen = crudo.size
        val nReales = (realLen + tam - 1) / tam
        val total = nReales + senuelos
        val claveLarga = claveEspejo(semilla, nReales * tam)
        val buffer = ByteArray(nReales * tam) { i ->
            if (i < realLen) (crudo[i].toInt() xor claveLarga[i].toInt()).toByte() else claveLarga[i]
        }
        val datos = arrayOfNulls<ByteArray>(total)
        val posiciones = posicionesEspejo(semilla, total, nReales)
        for (k in 0 until nReales) datos[posiciones[k]] = buffer.copyOfRange(k * tam, k * tam + tam)
        var j = 0
        for (i in 0 until total) if (datos[i] == null) datos[i] = senueloEspejo(semilla, j++, tam)
        val sal = intArrayOf(
            ((semilla ushr 32) and 0xFFFF).toInt(), nReales,
            ((semilla ushr 16) and 0xFFFF).toInt(), realLen,
            (semilla and 0xFFFF).toInt(), total, tam,
        )
        return OfuscadorToken.Piezas(datos.map { it!! }, sal)
    }

    private fun claveEspejo(semilla: Long, longitud: Int): ByteArray {
        var estado = semilla and 0xFFFFFFFFFFFFL
        return ByteArray(longitud) {
            estado = (estado * 0x5DEECE66DL + 0xB) and 0xFFFFFFFFFFFFL
            (estado ushr 16).toByte()
        }
    }

    private fun posicionesEspejo(semilla: Long, total: Int, nReales: Int): IntArray {
        var estado = (semilla xor 0x5DEECE66DL) and 0xFFFFFFFFFFFFL
        val libres = (0 until total).toMutableList()
        return IntArray(nReales) {
            estado = (estado * 0x5DEECE66DL + 0xB) and 0xFFFFFFFFFFFFL
            libres.removeAt(((estado ushr 16) % libres.size).toInt())
        }
    }

    private fun senueloEspejo(semilla: Long, indice: Int, tam: Int): ByteArray {
        val falso = ("github_pat_11A" + "BCDEFGH0123456789_abcdefghijklmnopqrstuvwxyz").toByteArray(Charsets.UTF_8)
        val clave = claveEspejo((semilla + 0x100L * (indice + 1)) and 0xFFFFFFFFFFFFL, tam)
        return ByteArray(tam) { (falso[(it + indice) % falso.size].toInt() xor clave[it].toInt()).toByte() }
    }

    @Test
    fun `el generador de build se descifra con la app`() {
        val p = generarComoBuild(token, semilla = 987654321L)
        assertEquals(token, OfuscadorToken.desofuscar(p.datos, p.sal))
        // y produce exactamente lo mismo que ofuscar de la app
        assertEquals(OfuscadorToken.ofuscar(token, 987654321L), p)
    }
}
