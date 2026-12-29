// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

/** Comprueba si hay una versión nueva en el repositorio de publicaciones. */
class Actualizador(
    private val versionInstalada: Version,
    private val cliente: ClienteGitHub?,
) {
    /** Bloquea mientras consulta la red: se llama fuera del hilo principal. */
    fun buscar(): ResultadoActualizacion {
        val cliente = cliente ?: return ResultadoActualizacion.SinToken
        return try {
            AnalizadorRelease.interpretar(cliente.obtener("$API/latest"), versionInstalada, "$API/assets/")
        } catch (e: FalloActualizacion) {
            ResultadoActualizacion.Fallo(e.error)
        }
    }

    companion object {
        // Repositorio público: se consulta sin token. Si se compila con uno, se usa.
        const val REPO = "TheWolf1724/StickyTask"
        const val API = "https://api.github.com/repos/$REPO/releases"

        fun cliente(): ClienteGitHub = ClienteGitHub(if (FuenteToken.disponible) FuenteToken.token() else "")
    }
}
