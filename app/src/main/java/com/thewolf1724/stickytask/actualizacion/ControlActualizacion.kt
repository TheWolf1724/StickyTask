// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.actualizacion

import kotlinx.coroutines.CoroutineExceptionHandler
import com.thewolf1724.stickytask.datos.Registro
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.ui.Avisador
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** En qué punto está la actualización. */
sealed interface Fase {
    data object Inactiva : Fase

    /** [manual]: la ha pedido el usuario, así que hay que contestarle siempre. */
    data class Buscando(val manual: Boolean) : Fase
    data class Disponible(val nueva: ResultadoActualizacion.HayNueva) : Fase

    /** Falta permitir a la aplicación que instale paquetes. */
    data class FaltaPermiso(val nueva: ResultadoActualizacion.HayNueva) : Fase

    /** [oculta]: sigue en segundo plano, sin diálogo. */
    data class Descargando(
        val nueva: ResultadoActualizacion.HayNueva,
        val bytes: Long = 0,
        val oculta: Boolean = false,
        val intento: Int = 0,
    ) : Fase

    /** [confirmacion]: la pantalla de Android que pide el visto bueno, en cuanto llega. */
    data class Instalando(
        val version: Version,
        val intento: Int = 0,
        val confirmacion: Intent? = null,
        val oculta: Boolean = false,
    ) : Fase
    data class Error(val error: ErrorActualizacion) : Fase
}

/**
 * Estado único de la actualización, compartido por la pantalla, el servicio y el receptor.
 * Vive con el proceso: girar el móvil o cerrar la pantalla no lo pierde.
 */
object ControlActualizacion {

    private val alcance = CoroutineScope(
        SupervisorJob() + Dispatchers.IO +
            CoroutineExceptionHandler { _, e -> Registro.error("Actualización", e) },
    )
    private val _fase = MutableStateFlow<Fase>(Fase.Inactiva)
    val fase = _fase.asStateFlow()

    // Cada descarga lleva su número: lo que llegue tarde de una anterior no toca la actual.
    private val intentos = AtomicInteger()

    /** Con la aplicación a la vista se usan diálogos; si no, notificaciones. */
    val appVisible: Boolean get() = pantallas.get() > 0

    // Se cuentan porque, al sustituir una pantalla por otra, la nueva se muestra antes de ocultarse la vieja.
    private val pantallas = AtomicInteger()

    fun pantallaMostrada() {
        pantallas.incrementAndGet()
    }

    fun pantallaOculta() {
        pantallas.decrementAndGet()
    }

    /** Búsqueda automática, callada salvo que haya algo que ofrecer o se repita la falta de acceso. */
    fun comprobarAlAbrir(context: Context) {
        val app = context.applicationContext
        if (_fase.value != Fase.Inactiva) return
        alcance.launch {
            val marcas = MarcasLocales(app)
            if (!marcas.buscarSolo) return@launch
            if (!tocaBuscar(System.currentTimeMillis(), marcas.ultimaBusqueda, marcas.ultimaBusquedaFallo)) return@launch
            if (!_fase.compareAndSet(Fase.Inactiva, Fase.Buscando(manual = false))) return@launch
            buscarSinRomper(app, abandonar = true)
        }
    }

    /** Búsqueda pedida por el usuario: no mira el intervalo ni lo omitido y siempre responde. */
    fun buscarAhora(context: Context) {
        val app = context.applicationContext
        val anterior = _fase.getAndUpdate {
            when (it) {
                is Fase.Descargando -> it.copy(oculta = false)
                is Fase.Instalando -> it.copy(oculta = false)
                is Fase.FaltaPermiso -> it
                else -> Fase.Buscando(manual = true)
            }
        }
        when (anterior) {
            is Fase.Descargando, is Fase.Instalando, is Fase.FaltaPermiso -> return
            else -> Avisador.mostrar(app, "Buscando actualización…")
        }
        if (anterior !is Fase.Buscando) alcance.launch { buscarSinRomper(app) }
    }

    /** Si el sistema niega la red o el instalador, cuenta como un fallo de red más. */
    private fun buscarSinRomper(app: Context, abandonar: Boolean = false) {
        try {
            if (abandonar) InstaladorApk.abandonarSesiones(app)
            buscar(app)
        } catch (e: RuntimeException) {
            Registro.error("No se pudo buscar la actualización", e)
            aplicarResultado(app, ResultadoActualizacion.Fallo(ErrorActualizacion.RED))
        }
    }

    private fun buscar(app: Context) {
        val instalada = Version.analizar(app.packageManager.getPackageInfo(app.packageName, 0).versionName)
        val resultado = if (instalada == null) {
            ResultadoActualizacion.Fallo(ErrorActualizacion.VERSION)
        } else {
            Actualizador(instalada, Actualizador.cliente()).buscar()
        }
        aplicarResultado(app, resultado)
    }

    /**
     * La búsqueda no cuenta como hecha mientras haya una oferta sin contestar: la oferta vive solo en
     * memoria, y Android 11 puede cerrar el proceso al conceder el permiso de instalar.
     */
    internal fun aplicarResultado(app: Context, resultado: ResultadoActualizacion) {
        val marcas = MarcasLocales(app)
        val ahora = System.currentTimeMillis()
        val fallos = fallosDeAcceso(marcas.fallosDeAcceso, resultado)
        marcas.fallosDeAcceso = fallos
        val anterior = _fase.getAndUpdate { siguiente(it, resultado, marcas, ahora) }
        val pendiente = siguiente(anterior, resultado, marcas, ahora) is Fase.Disponible
        marcas.anotarBusqueda(if (pendiente) 0 else ahora, fallo = resultado is ResultadoActualizacion.Fallo)
        if (anterior !is Fase.Buscando) return
        if (!anterior.manual) {
            if (resultado is ResultadoActualizacion.Fallo && tocaAvisarDelAcceso(fallos)) {
                fallo(app, resultado.error)
            }
            return
        }
        val mensaje = when (resultado) {
            is ResultadoActualizacion.HayNueva -> return
            ResultadoActualizacion.AlDia -> "Ya tienes la última versión"
            ResultadoActualizacion.SinToken -> "Actualizador desactivado: falta el token"
            is ResultadoActualizacion.Fallo -> resultado.error.mensaje
        }
        Avisador.mostrar(app, mensaje)
    }

    private fun siguiente(fase: Fase, resultado: ResultadoActualizacion, marcas: MarcasLocales, ahora: Long): Fase {
        if (fase !is Fase.Buscando) return fase
        if (resultado !is ResultadoActualizacion.HayNueva) return Fase.Inactiva
        val callar = !fase.manual &&
            estaOmitida(resultado.version, marcas.versionOmitida, marcas.omitidaDesde, ahora)
        return if (callar) Fase.Inactiva else Fase.Disponible(resultado)
    }

    fun omitir(context: Context) {
        val disponible = _fase.value as? Fase.Disponible ?: return
        MarcasLocales(context).omitir(disponible.nueva.version.toString(), System.currentTimeMillis())
        cerrar(context)
    }

    /** Lo pide el usuario: descargar, comprobar y pasar el APK al instalador de Android. */
    fun instalar(context: Context) {
        val nueva = (_fase.value as? Fase.Disponible)?.nueva ?: return
        if (!InstaladorApk.puedeInstalar(context)) {
            _fase.value = Fase.FaltaPermiso(nueva)
            return
        }
        AvisosActualizacion.retirar(context)
        MarcasLocales(context).anotarBusqueda(System.currentTimeMillis(), fallo = false)
        val intento = intentos.incrementAndGet()
        _fase.value = Fase.Descargando(nueva, intento = intento)
        try {
            ContextCompat.startForegroundService(context, Intent(context, ServicioDescarga::class.java))
        } catch (e: RuntimeException) {
            Registro.error("Android no deja iniciar la descarga", e)
            fallo(context, ErrorActualizacion.INSTALACION, intento)
        }
    }

    /** Tras pasar por Ajustes se vuelve a ofrecer la instalación. */
    fun volverAOfrecer() = _fase.update { if (it is Fase.FaltaPermiso) Fase.Disponible(it.nueva) else it }

    /** Quita el diálogo sin parar nada; «Buscar actualización» lo devuelve. */
    fun ocultar() = _fase.update {
        when (it) {
            is Fase.Descargando -> it.copy(oculta = true)
            is Fase.Instalando -> it.copy(oculta = true)
            else -> it
        }
    }

    fun progreso(intento: Int, bytes: Long) = _fase.update {
        if (it is Fase.Descargando && it.intento == intento) it.copy(bytes = bytes) else it
    }

    fun cancelar(context: Context) {
        descargaCancelada()
        context.startService(ServicioDescarga.cancelacion(context))
    }

    fun descargaCancelada() = _fase.update { if (it is Fase.Descargando) Fase.Inactiva else it }

    /** false si se canceló mientras tanto: entonces no hay que instalar nada. */
    fun pasarAInstalar(intento: Int): Boolean {
        val anterior = _fase.getAndUpdate {
            if (it is Fase.Descargando && it.intento == intento) Fase.Instalando(it.nueva.version, intento) else it
        }
        return anterior is Fase.Descargando && anterior.intento == intento
    }

    /** La descarga [intento] se ha cortado antes de entregar nada a Android. */
    fun abortada(intento: Int) = _fase.update { if (esDe(it, intento)) Fase.Inactiva else it }

    private fun esDe(fase: Fase, intento: Int) =
        fase is Fase.Descargando && fase.intento == intento || fase is Fase.Instalando && fase.intento == intento

    fun pedirConfirmacion(context: Context, confirmacion: Intent) {
        // Se guarda: si la notificación se borra o no puede salir, queda el botón del diálogo.
        _fase.update { if (it is Fase.Instalando) it.copy(confirmacion = confirmacion, oculta = false) else it }
        if (appVisible) abrirConfirmacion(context, confirmacion) else AvisosActualizacion.confirmar(context, confirmacion)
    }

    fun confirmar(context: Context) {
        val confirmacion = (_fase.value as? Fase.Instalando)?.confirmacion ?: return
        AvisosActualizacion.retirar(context)
        abrirConfirmacion(context, confirmacion)
    }

    private fun abrirConfirmacion(context: Context, confirmacion: Intent) {
        try {
            context.startActivity(Intent(confirmacion).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: RuntimeException) {
            Registro.error("No se pudo abrir la confirmación", e)
            fallo(context, ErrorActualizacion.INSTALACION)
        }
    }

    /** El usuario desiste con la instalación ya entregada a Android. */
    fun cancelarInstalacion(context: Context) {
        InstaladorApk.abandonarSesiones(context)
        AvisosActualizacion.retirar(context)
        fallo(context, null)
    }

    /** Lo que Android responde a la sesión vigente cuando no es un éxito. */
    fun instalacionFallida(context: Context, error: ErrorActualizacion?) {
        AvisosActualizacion.retirar(context)
        when (_fase.value) {
            Fase.Inactiva, is Fase.Instalando, is Fase.Error -> fallo(context, error)
            // Hay otra cosa en pantalla: se informa sin pisarla.
            else -> Avisador.mostrar(context, error?.mensaje ?: "Instalación cancelada")
        }
    }

    /**
     * [error] null: el usuario ha rechazado la instalación. Con [intento], solo cuenta si esa descarga
     * sigue siendo la actual.
     */
    fun fallo(context: Context, error: ErrorActualizacion?, intento: Int? = null) {
        val nueva = if (error == null) Fase.Inactiva else Fase.Error(error)
        val anterior = _fase.getAndUpdate { if (intento == null || esDe(it, intento)) nueva else it }
        if (intento != null && !esDe(anterior, intento)) return
        if (error == null) {
            Avisador.mostrar(context, "Instalación cancelada")
        } else if (!appVisible) {
            AvisosActualizacion.error(context, error)
        }
    }

    /** Cierra el diálogo. Cerrar una oferta es contestarla: no vuelve hasta la siguiente búsqueda. */
    fun cerrar(context: Context) {
        val anterior = _fase.getAndUpdate { Fase.Inactiva }
        if (anterior is Fase.Disponible || anterior is Fase.FaltaPermiso) {
            MarcasLocales(context).anotarBusqueda(System.currentTimeMillis(), fallo = false)
        }
    }
}
