// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

/**
 * Trocea y transforma el token para que no aparezca en claro en el APK.
 * No es seguridad real (un token embebido siempre se puede extraer): solo evita el literal
 * y rodea las piezas reales de señuelos indistinguibles. Mismo algoritmo que la tarea Gradle.
 *
 * Decisiones para que los señuelos no se distingan de lo real:
 * - Todas las piezas (reales y señuelo) miden [tam] bytes.
 * - No hay lista literal de índices: las posiciones de las piezas reales se recalculan a partir
 *   de la semilla con [posicionesReales], igual al compilar y al ejecutar.
 * - La semilla va repartida en [sal] junto con el resto de metadatos, no como una constante suelta.
 * - Cada señuelo es un token "github_pat_..." falso cifrado por la misma rutina XOR, así que tiene
 *   la misma pinta estadística que una pieza real.
 */
object OfuscadorToken {

    private const val TAM = 8
    private const val SENUELOS = 6

    /** Flujo pseudoaleatorio determinista a partir de la semilla (LCG de 48 bits), para el XOR. */
    private fun clave(semilla: Long, longitud: Int): ByteArray {
        var estado = semilla and 0xFFFFFFFFFFFFL
        return ByteArray(longitud) {
            estado = (estado * 0x5DEECE66DL + 0xB) and 0xFFFFFFFFFFFFL
            (estado ushr 16).toByte()
        }
    }

    /** Posiciones (y orden) de las piezas reales dentro del array total, derivadas de la semilla. */
    fun posicionesReales(semilla: Long, total: Int, nReales: Int): IntArray {
        var estado = (semilla xor 0x5DEECE66DL) and 0xFFFFFFFFFFFFL
        val libres = (0 until total).toMutableList()
        return IntArray(nReales) {
            estado = (estado * 0x5DEECE66DL + 0xB) and 0xFFFFFFFFFFFFL
            libres.removeAt(((estado ushr 16) % libres.size).toInt())
        }
    }

    /** Un señuelo: fragmento de un github_pat_ falso cifrado con la misma rutina. */
    fun senuelo(semilla: Long, indice: Int, tam: Int): ByteArray {
        val falso = ("github_pat_11A" + "BCDEFGH0123456789_abcdefghijklmnopqrstuvwxyz").encodeToByteArray()
        val clave = clave((semilla + 0x100L * (indice + 1)) and 0xFFFFFFFFFFFFL, tam)
        return ByteArray(tam) { (falso[(it + indice) % falso.size].toInt() xor clave[it].toInt()).toByte() }
    }

    data class Piezas(val datos: List<ByteArray>, val sal: IntArray) {
        override fun equals(other: Any?) =
            other is Piezas && sal.contentEquals(other.sal) &&
                datos.size == other.datos.size && datos.indices.all { datos[it].contentEquals(other.datos[it]) }

        override fun hashCode() = sal.contentHashCode()
    }

    /** Produce las piezas (reales repartidas entre señuelos) y la [sal] con los metadatos. */
    fun ofuscar(token: String, semilla: Long, tam: Int = TAM, senuelos: Int = SENUELOS): Piezas {
        val crudo = token.encodeToByteArray()
        val realLen = crudo.size
        val nReales = (realLen + tam - 1) / tam
        val total = nReales + senuelos
        // Relleno con la continuación del keystream: los bytes sobrantes parecen datos cifrados.
        val claveLarga = clave(semilla, nReales * tam)
        val buffer = ByteArray(nReales * tam) { i ->
            if (i < realLen) (crudo[i].toInt() xor claveLarga[i].toInt()).toByte() else claveLarga[i]
        }
        val datos = arrayOfNulls<ByteArray>(total)
        val posiciones = posicionesReales(semilla, total, nReales)
        for (k in 0 until nReales) datos[posiciones[k]] = buffer.copyOfRange(k * tam, k * tam + tam)
        var j = 0
        for (i in 0 until total) if (datos[i] == null) datos[i] = senuelo(semilla, j++, tam)
        return Piezas(datos.map { it!! }, empaquetarSal(semilla, nReales, realLen, total, tam))
    }

    /** Recompone el token: localiza las piezas reales por la semilla, descifra y recorta. */
    fun desofuscar(datos: List<ByteArray>, sal: IntArray): String {
        val semilla = (sal[0].toLong() shl 32) or (sal[2].toLong() shl 16) or sal[4].toLong()
        val nReales = sal[1]
        val realLen = sal[3]
        val total = sal[5]
        val tam = sal[6]
        val posiciones = posicionesReales(semilla, total, nReales)
        val buffer = ByteArray(nReales * tam)
        for (k in 0 until nReales) System.arraycopy(datos[posiciones[k]], 0, buffer, k * tam, tam)
        val clave = clave(semilla, realLen)
        return ByteArray(realLen) { (buffer[it].toInt() xor clave[it].toInt()).toByte() }.decodeToString()
    }

    /** Semilla (48 bits) repartida en tres huecos de 16 bits, intercalada con el resto de metadatos. */
    private fun empaquetarSal(semilla: Long, nReales: Int, realLen: Int, total: Int, tam: Int) = intArrayOf(
        ((semilla ushr 32) and 0xFFFF).toInt(),
        nReales,
        ((semilla ushr 16) and 0xFFFF).toInt(),
        realLen,
        (semilla and 0xFFFF).toInt(),
        total,
        tam,
    )
}
