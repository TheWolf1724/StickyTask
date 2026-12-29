// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

/** Versión MAYOR.MENOR.PARCHE. Un formato que no encaje no cuenta como versión nueva. */
data class Version(val mayor: Int, val menor: Int, val parche: Int) : Comparable<Version> {

    override fun compareTo(other: Version): Int =
        compareValuesBy(this, other, Version::mayor, Version::menor, Version::parche)

    override fun toString() = "$mayor.$menor.$parche"

    companion object {
        private val FORMATO = Regex("""(\d{1,6})\.(\d{1,6})\.(\d{1,6})""")

        /** Quita una posible "v" y los sufijos tras guion o signo +; null si no es válida. */
        fun analizar(texto: String?): Version? {
            val limpio = texto?.trim()?.removePrefix("v")?.removePrefix("V") ?: return null
            val nucleo = limpio.substringBefore('-').substringBefore('+')
            val m = FORMATO.matchEntire(nucleo) ?: return null
            return Version(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt())
        }
    }
}

/** APK adjunto a una publicación. [url] es la de la API, la única que sirve en un repositorio privado. */
data class ApkPublicado(val url: String, val tamano: Long, val sha256: String)

/** Resultado de comparar la última publicación con la versión instalada. */
sealed interface ResultadoActualizacion {
    data class HayNueva(val version: Version, val notas: String, val apk: ApkPublicado) : ResultadoActualizacion
    data object AlDia : ResultadoActualizacion
    data class Fallo(val error: ErrorActualizacion) : ResultadoActualizacion
    data object SinToken : ResultadoActualizacion
}

/** Un mensaje por causa. Ninguno incluye nunca el token ni la dirección consultada. */
enum class ErrorActualizacion(val mensaje: String) {
    RED("Sin conexión o GitHub no responde"),
    TOKEN("El acceso a las actualizaciones ha caducado o no es válido (401)"),
    LIMITE("GitHub ha denegado el acceso o se ha superado el límite de consultas; prueba más tarde"),
    NO_ENCONTRADA("No hay ninguna versión publicada o no se tiene acceso (404)"),
    RESPUESTA("GitHub ha dado una respuesta no válida"),
    SIN_APK("La versión publicada no trae un APK que se pueda comprobar"),
    ESPACIO("No hay espacio suficiente para la actualización"),
    VERIFICACION("La descarga está dañada y se ha borrado; vuelve a intentarlo"),
    PAQUETE("El fichero descargado no es de esta aplicación"),
    FIRMA("La actualización está firmada con otra clave y no se puede instalar"),
    VERSION("El fichero descargado no es más nuevo que lo instalado"),
    INSTALACION("Android no ha podido instalar la actualización"),
    TIEMPO("Android ha cortado la descarga por su límite de tiempo en segundo plano; reinténtalo con la aplicación abierta"),
}

class FalloActualizacion(val error: ErrorActualizacion) : Exception(error.name)
