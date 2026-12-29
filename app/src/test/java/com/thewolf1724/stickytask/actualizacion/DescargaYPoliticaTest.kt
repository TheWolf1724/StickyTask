// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import java.io.ByteArrayInputStream
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class DescargaYPoliticaTest {

    @get:Rule
    val temporal = TemporaryFolder()

    private val datos = "contenido del apk".toByteArray()
    private lateinit var carpeta: File
    private lateinit var apk: ApkPublicado
    private var peticiones = 0

    @Before
    fun preparar() {
        carpeta = File(temporal.root, "actualizacion")
        val muestra = temporal.newFile().apply { writeBytes(datos) }
        apk = ApkPublicado("https://api.github.com/x", datos.size.toLong(), GestorDescarga.sha256(muestra))
    }

    private fun gestor(cuerpo: ByteArray = datos, espacio: Long = Long.MAX_VALUE) = GestorDescarga(
        carpeta,
        ClienteGitHub("t") {
            peticiones++
            object : HttpURLConnection(URL(it)) {
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
                override fun getResponseCode() = 200
                override fun getHeaderField(nombre: String): String? = null
                override fun getInputStream() = ByteArrayInputStream(cuerpo)
            }
        },
    ) { espacio }

    private fun errorAl(accion: () -> Unit) = assertThrows(FalloActualizacion::class.java) { accion() }.error

    @Test
    fun `huella conocida`() {
        val vacio = temporal.newFile()
        assertEquals("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855", GestorDescarga.sha256(vacio))
    }

    @Test
    fun `descarga, comprueba y no repite lo ya descargado`() {
        val fichero = gestor().descargar(apk, {}, {})
        assertArrayEquals(datos, fichero.readBytes())
        assertEquals(fichero, gestor().descargar(apk, {}, {}))
        assertEquals(1, peticiones)
        assertEquals(listOf(fichero), carpeta.listFiles()!!.toList())
    }

    @Test
    fun `un fichero ya descargado pero alterado se vuelve a bajar`() {
        gestor().descargar(apk, {}, {}).writeBytes("contenido del APK".toByteArray())
        assertArrayEquals(datos, gestor().descargar(apk, {}, {}).readBytes())
        assertEquals(2, peticiones)
    }

    @Test
    fun `con otra huella se borra`() {
        val malos = "contenido del APK".toByteArray()
        assertEquals(ErrorActualizacion.VERIFICACION, errorAl { gestor(malos).descargar(apk, {}, {}) })
        assertTrue(carpeta.listFiles()!!.isEmpty())
    }

    @Test
    fun `sin espacio no se empieza y se limpia lo de otras versiones`() {
        carpeta.mkdirs()
        File(carpeta, "vieja.apk").writeText("x")
        assertEquals(ErrorActualizacion.ESPACIO, errorAl { gestor(espacio = 100).descargar(apk, {}, {}) })
        assertEquals(0, peticiones)
        assertTrue(carpeta.listFiles()!!.isEmpty())
    }

    @Test
    fun `solo se acepta el mismo paquete, la misma firma y una version mayor`() {
        val instalada = IdentidadApk("a.b", 5, setOf("f1"))
        assertNull(compararApk(instalada, instalada.copy(versionCode = 6)))
        assertEquals(ErrorActualizacion.PAQUETE, compararApk(instalada, null))
        assertEquals(ErrorActualizacion.PAQUETE, compararApk(instalada, IdentidadApk("a.c", 6, setOf("f1"))))
        assertEquals(ErrorActualizacion.FIRMA, compararApk(instalada, IdentidadApk("a.b", 6, setOf("f2"))))
        assertEquals(ErrorActualizacion.FIRMA, compararApk(instalada, IdentidadApk("a.b", 6, emptySet())))
        assertEquals(ErrorActualizacion.VERSION, compararApk(instalada, instalada))
    }

    @Test
    fun `se busca cada 24 horas y a las 2 si fallo`() {
        val hora = 3_600_000L
        val ahora = 100 * hora
        assertTrue(tocaBuscar(ahora, 0, false))
        assertFalse(tocaBuscar(ahora, ahora - 24 * hora + 1, false))
        assertTrue(tocaBuscar(ahora, ahora - 24 * hora, false))
        assertFalse(tocaBuscar(ahora, ahora - 2 * hora + 1, true))
        assertTrue(tocaBuscar(ahora, ahora - 2 * hora, true))
        assertTrue("reloj atrasado", tocaBuscar(ahora, ahora + 1, false))
    }

    @Test
    fun `omitir calla solo esa version durante un dia`() {
        val dia = 24 * 3_600_000L
        val v = Version(1, 1, 0)
        assertTrue(estaOmitida(v, "1.1.0", 10, 10 + dia - 1))
        assertFalse(estaOmitida(v, "1.1.0", 10, 10 + dia))
        assertFalse(estaOmitida(Version(1, 1, 1), "1.1.0", 10, 11))
        assertFalse(estaOmitida(v, null, 0, 11))
    }
}
