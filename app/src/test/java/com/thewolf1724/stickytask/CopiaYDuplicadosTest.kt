// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import com.thewolf1724.stickytask.datos.CopiaJson
import com.thewolf1724.stickytask.datos.CopiaRechazada
import com.thewolf1724.stickytask.datos.Limites
import com.thewolf1724.stickytask.datos.Task
import com.thewolf1724.stickytask.datos.sonIdenticas
import com.thewolf1724.stickytask.datos.tareasNuevas
import com.thewolf1724.stickytask.ui.preavisoEnMs
import java.io.IOException
import java.io.InputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CopiaYDuplicadosTest {

    private val tarea = Task(7, "Comprar \"pan\" ñ", "línea 1\nlínea 2", 1_700_000_000_000, 3_600_000, true)

    private fun leer(texto: String) = CopiaJson.leer(texto.byteInputStream())
    private fun causa(texto: String) = assertThrows(CopiaRechazada::class.java) { leer(texto) }.causa

    @Test
    fun `lo exportado se lee igual`() {
        val tareas = listOf(tarea, Task(8, "Sin descripción", null, 5, 0))
        assertEquals(tareas, leer(CopiaJson.escribir(tareas)))
        assertEquals(emptyList<Task>(), leer(CopiaJson.escribir(emptyList())))
    }

    @Test
    fun `lee el formato de la aplicacion antigua`() {
        val texto = """
            [
              {
                "id": 3,
                "title": "Médico",
                "description": "",
                "dueDate": 1700000000000,
                "notifyBefore": 60000,
                "done": false
              }
            ]
        """.trimIndent()
        val leida = listOf(Task(3, "Médico", "", 1_700_000_000_000, 60_000))
        assertEquals(leida, leer(texto))
        assertEquals(leida, leer("\uFEFF" + texto))
        assertEquals(texto, CopiaJson.escribir(leida))
    }

    @Test
    fun `un fichero no valido no importa nada`() {
        val malos = listOf(
            "", "hola", "{}", "null", "[1]", "[null]", "[",
            """[{"title":null,"dueDate":1}]""",
            """[{"title":"a"}]""",
            """[{"title":"a","dueDate":"mañana"}]""",
            """[{"title":"buena","dueDate":1},{"dueDate":1}]""",
            """[{"title":["a"],"dueDate":1}]""", """[{"title":"a","dueDate":1}] sobra""",
            """[{"title":"a","dueDate":1}""", "[".repeat(100_000),
        )
        for (malo in malos) assertEquals(malo.take(50), "el fichero no es una copia de tareas", causa(malo))
    }

    @Test
    fun `los campos opcionales nulos o ausentes toman su valor por defecto`() {
        val texto = """[{"title":"a","dueDate":5,"description":null,"notifyBefore":-3}]"""
        assertEquals(listOf(Task(0, "a", null, 5, 0)), leer(texto))
    }

    @Test
    fun `los repetidos dentro del fichero entran una sola vez y sin id`() {
        assertEquals(listOf(tarea.copy(id = 0)), tareasNuevas(emptyList(), listOf(tarea, tarea.copy(id = 9))))
    }

    @Test
    fun `lo que ya existe no se importa y lo distinto si aunque comparta id`() {
        val otra = tarea.copy(title = "Otra")
        assertEquals(listOf(otra.copy(id = 0)), tareasNuevas(listOf(tarea), listOf(tarea, otra)))
    }

    @Test
    fun `se compara el vencimiento por minutos`() {
        val base = Task(1, "a", null, 120_000, 0)
        assertTrue(sonIdenticas(base, base.copy(id = 2, description = "", dueDate = 179_999)))
        assertFalse(sonIdenticas(base, base.copy(dueDate = 180_000)))
        assertFalse(sonIdenticas(base, base.copy(notifyBefore = 60_000)))
    }

    @Test
    fun `lo que pasa de los limites se rechaza diciendo por que`() {
        fun con(cambio: Task.() -> Task) = CopiaJson.escribir(listOf(tarea.cambio()))
        assertTrue("caracteres de título" in causa(con { copy(title = "a".repeat(501)) }))
        assertTrue("caracteres de descripción" in causa(con { copy(description = "a".repeat(10_001)) }))
        assertTrue("fecha fuera" in causa(con { copy(dueDate = Long.MAX_VALUE - 1) }))
        assertTrue("fecha fuera" in causa("""[{"title":"a","dueDate":${Long.MAX_VALUE}}]"""))
        assertTrue("fecha fuera" in causa(con { copy(dueDate = Long.MIN_VALUE) }))
        assertTrue("fecha fuera" in causa("""[{"title":"a","dueDate":1e999999999}]"""))
        assertTrue("preaviso fuera" in causa(con { copy(notifyBefore = Limites.PREAVISO + 1) }))
        assertTrue("más de 5000 tareas" in causa(CopiaJson.escribir(List(5_001) { tarea })))
        // El tamaño corta la lectura: ni siquiera hace falta que sea una copia.
        assertTrue("5 MB" in causa("[" + " ".repeat(Limites.BYTES)))
        assertTrue("5 MB" in causa("""[{"otro":"${"a".repeat(Limites.BYTES)}"}]"""))
    }

    @Test
    fun `un fallo de lectura no se confunde con un fichero que no vale`() {
        val rota = object : InputStream() {
            override fun read(): Int = throw IOException("sin conexión")
        }
        assertEquals("sin conexión", assertThrows(IOException::class.java) { CopiaJson.leer(rota) }.message)
    }

    @Test
    fun `justo en el limite entra, tambien lo que da de si el formulario`() {
        val alLimite = Task(
            1, "a".repeat(500), "ñ".repeat(10_000), Limites.FECHAS.last,
            preavisoEnMs("9".repeat(20), "9".repeat(20), "9".repeat(20)),
        )
        assertEquals(listOf(alLimite), leer(CopiaJson.escribir(listOf(alLimite))))
        assertEquals(5_000, leer(CopiaJson.escribir(List(5_000) { tarea })).size)
        assertEquals(1_700_000_000_000, leer("""[{"title":"a","dueDate":1.7e12,"otro":{"x":[1]}}]""").single().dueDate)
    }

    @Test
    fun `al exportar se sabe si la copia no se podra importar`() {
        assertNull(CopiaJson.impedimento(listOf(tarea), 1_000))
        assertTrue("título" in CopiaJson.impedimento(listOf(tarea.copy(title = "a".repeat(501))), 1_000)!!)
        assertTrue("5 MB" in CopiaJson.impedimento(listOf(tarea), Limites.BYTES + 1)!!)
    }

    @Test
    fun `un texto que ya era demasiado largo se puede acortar pero no alargar`() {
        assertTrue(Limites.cabe("a".repeat(500), "", 500))
        assertFalse(Limites.cabe("a".repeat(501), "a".repeat(500), 500))
        assertTrue(Limites.cabe("a".repeat(600), "a".repeat(601), 500))
    }

    @Test
    fun `una pendiente no se pierde por tener otra igual hecha`() {
        val pendiente = tarea.copy(done = false)
        assertEquals(listOf(pendiente.copy(id = 0)), tareasNuevas(listOf(tarea), listOf(pendiente)))
        assertEquals(emptyList<Task>(), tareasNuevas(listOf(pendiente), listOf(pendiente, tarea)))
        // Dentro del fichero, da igual en qué orden vengan.
        assertEquals(listOf(pendiente.copy(id = 0)), tareasNuevas(emptyList(), listOf(tarea, pendiente)))
        assertEquals(listOf(pendiente.copy(id = 0)), tareasNuevas(emptyList(), listOf(pendiente, tarea)))
    }
}
