// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalizadorReleaseTest {

    private val instalada = Version(1, 0, 0)
    private val assets = "https://api.github.com/repos/TheWolf1724/StickyTask/releases/assets/"
    private val huella = "ab".repeat(32)

    private fun adjunto(
        nombre: String = "StickyTask.apk",
        digest: String? = "\"sha256:$huella\"",
        tamano: Long = 1000,
        estado: String = "uploaded",
        id: Long = 7,
    ) = """{"id":$id,"name":"$nombre","size":$tamano,"state":"$estado","digest":$digest,
        "url":"https://otro.sitio/malo.apk"}"""

    private fun release(tag: String, notas: String = "\"Novedades\"", adjuntos: String = adjunto(), extra: String = "") =
        """{"tag_name":"$tag","body":$notas,"assets":[$adjuntos]$extra}"""

    private fun interpretar(cuerpo: String) = AnalizadorRelease.interpretar(cuerpo, instalada, assets)

    private fun fallo(error: ErrorActualizacion) = ResultadoActualizacion.Fallo(error)

    @Test
    fun `detecta version nueva y compone la direccion en su propio repositorio`() {
        assertEquals(
            ResultadoActualizacion.HayNueva(Version(1, 1, 0), "Novedades", ApkPublicado(assets + "7", 1000, huella)),
            interpretar(release("v1.1.0")),
        )
    }

    @Test
    fun `igual o anterior esta al dia aunque no traiga apk`() {
        assertEquals(ResultadoActualizacion.AlDia, interpretar(release("v1.0.0", adjuntos = "")))
        assertEquals(ResultadoActualizacion.AlDia, interpretar(release("v0.9.0")))
    }

    @Test
    fun `borradores y preversiones se ignoran`() {
        assertEquals(ResultadoActualizacion.AlDia, interpretar(release("v2.0.0", extra = ""","draft":true""")))
        assertEquals(ResultadoActualizacion.AlDia, interpretar(release("v2.0.0", extra = ""","prerelease":true""")))
    }

    @Test
    fun `respuestas no validas fallan`() {
        for (malo in listOf("", "no es json", "{}", """{"tag_name":"latest"}""", """{"tag_name":null}""")) {
            assertEquals(malo, fallo(ErrorActualizacion.RESPUESTA), interpretar(malo))
        }
    }

    @Test
    fun `sin un apk comprobable no se ofrece`() {
        val malos = listOf(
            "",
            "null",
            adjunto(nombre = "notas.txt"),
            adjunto(digest = null),
            adjunto(digest = "\"sha256:1234\""),
            adjunto(digest = "\"md5:$huella\""),
            adjunto(tamano = 0),
            adjunto(tamano = 300L * 1024 * 1024),
            adjunto(estado = "starter"),
            adjunto(id = 0),
        )
        for (malo in malos) {
            assertEquals(malo, fallo(ErrorActualizacion.SIN_APK), interpretar(release("v1.1.0", adjuntos = malo)))
        }
        assertEquals(fallo(ErrorActualizacion.SIN_APK), interpretar("""{"tag_name":"v1.1.0"}"""))
    }

    @Test
    fun `salta los adjuntos que no valen`() {
        val r = interpretar(release("v1.1.0", adjuntos = adjunto(nombre = "a.txt", id = 1) + "," + adjunto(id = 2)))
        assertEquals(assets + "2", (r as ResultadoActualizacion.HayNueva).apk.url)
    }

    @Test
    fun `las notas se acotan y pueden faltar`() {
        val largas = "\"" + (1..40).joinToString("\\n") { "linea $it" } + "\""
        assertEquals(12, (interpretar(release("v1.1.0", largas)) as ResultadoActualizacion.HayNueva).notas.lines().size)
        val seguida = "\"" + "x".repeat(5000) + "\""
        assertTrue((interpretar(release("v1.1.0", seguida)) as ResultadoActualizacion.HayNueva).notas.length <= 901)
        assertEquals("", (interpretar(release("v1.1.0", "null")) as ResultadoActualizacion.HayNueva).notas)
    }
}
