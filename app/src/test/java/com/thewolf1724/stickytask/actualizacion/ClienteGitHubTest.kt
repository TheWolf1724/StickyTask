// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.CancellationException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ClienteGitHubTest {

    @Test
    fun `la autorizacion solo viaja a la api y por https`() {
        assertTrue(ClienteGitHub.llevaAutorizacion("https://api.github.com/repositories/9"))
        assertTrue(ClienteGitHub.llevaAutorizacion("https://API.github.com:443/x"))
        val malos = listOf(
            "http://api.github.com/x", "https://api.github.com:8443/x", "https://api.github.com.malo.es/x",
            "https://malo.es/api.github.com", "https://api.github.com@malo.es/x", "https://u@api.github.com/x",
            "https://github.com/x", "https://objects.githubusercontent.com/x", "no es una url",
        )
        for (malo in malos) assertFalse(malo, ClienteGitHub.llevaAutorizacion(malo))
    }

    @Test
    fun `si el repositorio cambia de nombre se conserva la autorizacion, y se pierde al salir de la api`() {
        fun salto(destino: String) = Respuesta(301, cabeceras = mapOf("Location" to destino))
        val servidor = Servidor(
            salto("https://api.github.com/repositories/9"), salto("https://objects.githubusercontent.com/x"),
            salto("https://api.github.com/vuelta"), Respuesta(200, datos),
        )
        ClienteGitHub("t", servidor::abrir).obtener(url)
        assertEquals(listOf("Bearer t", "Bearer t", null, null), servidor.peticiones.map { it.second["Authorization"] })
    }

    @Test
    fun `sin token no se envia autorizacion`() {
        val servidor = Servidor(Respuesta(200, datos))
        ClienteGitHub("", servidor::abrir).obtener(url)
        assertFalse(servidor.peticiones.single().second.containsKey("Authorization"))
    }

    @Test
    fun `una redireccion a https se resuelve`() {
        val base = "https://api.github.com/repos/u/r/releases/assets/9"
        assertEquals(
            "https://objects.githubusercontent.com/x",
            ClienteGitHub.resolverRedireccion(base, "https://objects.githubusercontent.com/x"),
        )
        // Relativa respecto a la base.
        assertEquals("https://api.github.com/otro", ClienteGitHub.resolverRedireccion(base, "/otro"))
    }

    @Test
    fun `una redireccion que no sea https se rechaza`() {
        val base = "https://api.github.com/x"
        for (malo in listOf(null, "", "http://inseguro/x", "ftp://x")) {
            assertNull(malo, ClienteGitHub.resolverRedireccion(base, malo))
        }
    }

    // --- Peticiones contra un servidor de mentira ---

    private class Respuesta(val codigo: Int, val cuerpo: ByteArray = ByteArray(0), val cabeceras: Map<String, String> = emptyMap())

    private class Servidor(vararg respuestas: Respuesta) {
        private val pendientes = ArrayDeque(respuestas.toList())
        val peticiones = mutableListOf<Pair<String, Map<String, String>>>()

        fun abrir(url: String): HttpURLConnection {
            val respuesta = pendientes.removeFirst()
            val enviadas = mutableMapOf<String, String>()
            peticiones += url to enviadas
            return object : HttpURLConnection(URL(url)) {
                override fun connect() = Unit
                override fun disconnect() = Unit
                override fun usingProxy() = false
                override fun setRequestProperty(clave: String, valor: String) { enviadas[clave] = valor }
                override fun getResponseCode() = respuesta.codigo
                override fun getHeaderField(nombre: String) = respuesta.cabeceras[nombre]
                // De uno en uno, como una red lenta: obliga a leer hasta el final.
                override fun getInputStream(): InputStream = object : ByteArrayInputStream(respuesta.cuerpo) {
                    override fun read(b: ByteArray, off: Int, len: Int) = super.read(b, off, minOf(len, 1))
                }
            }
        }
    }

    private val url = "https://api.github.com/repos/u/r/releases/assets/9"
    private val datos = "contenido del apk".toByteArray()

    private fun errorAl(accion: () -> Unit): ErrorActualizacion =
        assertThrows(FalloActualizacion::class.java) { accion() }.error

    private fun parte(contenido: ByteArray = ByteArray(0)) =
        File.createTempFile("descarga", ".part").apply { deleteOnExit(); writeBytes(contenido) }

    @Test
    fun `lee la respuesta entera aunque llegue a trozos`() {
        val servidor = Servidor(Respuesta(200, datos))
        assertEquals("contenido del apk", ClienteGitHub("t", servidor::abrir).obtener(url))
        assertEquals("Bearer t", servidor.peticiones.single().second["Authorization"])
    }

    @Test
    fun `una respuesta desmesurada se rechaza`() {
        val servidor = Servidor(Respuesta(200, ByteArray(256 * 1024 + 1)))
        assertEquals(ErrorActualizacion.RESPUESTA, errorAl { ClienteGitHub("t", servidor::abrir).obtener(url) })
    }

    @Test
    fun `cada codigo tiene su mensaje y ninguno lleva el token`() {
        val esperados = mapOf(
            401 to ErrorActualizacion.TOKEN, 403 to ErrorActualizacion.LIMITE, 429 to ErrorActualizacion.LIMITE,
            404 to ErrorActualizacion.NO_ENCONTRADA, 500 to ErrorActualizacion.RED,
        )
        for ((codigo, error) in esperados) {
            val fallo = assertThrows(FalloActualizacion::class.java) {
                ClienteGitHub("secreto", Servidor(Respuesta(codigo))::abrir).obtener(url)
            }
            assertEquals(error, fallo.error)
            assertFalse(fallo.stackTraceToString().contains("secreto"))
        }
    }

    @Test
    fun `sin red falla como red y un token imposible como token`() {
        assertEquals(ErrorActualizacion.RED, errorAl { ClienteGitHub("t") { throw IOException() }.obtener(url) })
        val conTokenRaro = ClienteGitHub("a\nb") { throw IllegalArgumentException("Bearer a b") }
        val fallo = assertThrows(FalloActualizacion::class.java) { conTokenRaro.obtener(url) }
        assertEquals(ErrorActualizacion.TOKEN, fallo.error)
        assertNull(fallo.cause)
    }

    @Test
    fun `descarga tras redirigir sin reenviar la autorizacion`() {
        val servidor = Servidor(
            Respuesta(302, cabeceras = mapOf("Location" to "https://objects.githubusercontent.com/x")),
            Respuesta(200, datos),
        )
        val parte = parte()
        ClienteGitHub("t", servidor::abrir).descargar(url, parte, datos.size.toLong(), {}, {})
        assertArrayEquals(datos, parte.readBytes())
        assertEquals("application/octet-stream", servidor.peticiones[0].second["Accept"])
        assertEquals("https://objects.githubusercontent.com/x", servidor.peticiones[1].first)
        assertFalse(servidor.peticiones[1].second.containsKey("Authorization"))
    }

    @Test
    fun `una redireccion insegura o sin fin se rechaza`() {
        val insegura = Servidor(Respuesta(302, cabeceras = mapOf("Location" to "http://x/y")))
        assertEquals(ErrorActualizacion.RESPUESTA, errorAl { ClienteGitHub("t", insegura::abrir).obtener(url) })
        val vueltas = Array(5) { Respuesta(302, cabeceras = mapOf("Location" to url)) }
        assertEquals(ErrorActualizacion.RESPUESTA, errorAl { ClienteGitHub("t", Servidor(*vueltas)::abrir).obtener(url) })
    }

    @Test
    fun `reanuda con 206 y empieza de cero con 200`() {
        val trozo = datos.copyOf(5)
        val conRango = Servidor(
            Respuesta(206, datos.copyOfRange(5, datos.size), mapOf("Content-Range" to "bytes 5-16/17")),
        )
        val a = parte(trozo)
        ClienteGitHub("t", conRango::abrir).descargar(url, a, datos.size.toLong(), {}, {})
        assertEquals("bytes=5-", conRango.peticiones.single().second["Range"])
        assertArrayEquals(datos, a.readBytes())

        val b = parte(trozo)
        ClienteGitHub("t", Servidor(Respuesta(200, datos))::abrir).descargar(url, b, datos.size.toLong(), {}, {})
        assertArrayEquals(datos, b.readBytes())
    }

    @Test
    fun `un rango que no es el pedido se descarta`() {
        val parte = parte(datos.copyOf(5))
        val servidor = Servidor(Respuesta(206, datos, mapOf("Content-Range" to "bytes 0-16/17")))
        assertEquals(
            ErrorActualizacion.RESPUESTA,
            errorAl { ClienteGitHub("t", servidor::abrir).descargar(url, parte, datos.size.toLong(), {}, {}) },
        )
        assertFalse(parte.exists())
    }

    @Test
    fun `un corte conserva lo descargado y un exceso lo borra`() {
        val corta = parte()
        assertEquals(
            ErrorActualizacion.RED,
            errorAl { ClienteGitHub("t", Servidor(Respuesta(200, datos))::abrir).descargar(url, corta, 100, {}, {}) },
        )
        assertEquals(datos.size.toLong(), corta.length())
        val larga = parte()
        assertEquals(
            ErrorActualizacion.VERIFICACION,
            errorAl { ClienteGitHub("t", Servidor(Respuesta(200, datos))::abrir).descargar(url, larga, 3, {}, {}) },
        )
        assertFalse(larga.exists())
    }

    @Test
    fun `cancelar corta la descarga sin avisar de mas progreso`() {
        val parte = parte()
        var ultimo = 0L
        val cliente = ClienteGitHub("t", Servidor(Respuesta(200, datos))::abrir)
        assertThrows(CancellationException::class.java) {
            cliente.descargar(url, parte, datos.size.toLong(), { if (ultimo == 4L) throw CancellationException() }) {
                ultimo = it
            }
        }
        assertEquals(4, ultimo)
        assertEquals(4, parte.length())
    }
}
