// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.content.Context
import android.content.Intent
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.thewolf1724.stickytask.actualizacion.ControlActualizacion
import com.thewolf1724.stickytask.atajos.Borrador
import com.thewolf1724.stickytask.atajos.acotado
import com.thewolf1724.stickytask.datos.MarcasLocales
import com.thewolf1724.stickytask.datos.Preferencias
import com.thewolf1724.stickytask.datos.ThemePreference
import com.thewolf1724.stickytask.ui.MainScreen
import com.thewolf1724.stickytask.ui.TaskViewModel
import com.thewolf1724.stickytask.ui.guia.GuiaScreen
import com.thewolf1724.stickytask.ui.tema.AppTareasTheme
import com.thewolf1724.stickytask.ui.tema.BarrasDelSistema
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking

class MainActivity : ComponentActivity() {

    private val viewModel: TaskViewModel by viewModels()
    private val marcas by lazy { MarcasLocales(this) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Al recrearse (o al volver desde recientes) el mismo intent no debe abrir otra vez el formulario.
        if (savedInstanceState == null && intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            atender(intent)
        }
        // Lectura mínima y a propósito bloqueante: sin ella la pantalla parpadearía con otro tema.
        val temaInicial = runBlocking { Preferencias.tema(this@MainActivity).first() }
        igualarFondo(temaInicial.esOscuro(this))
        setContent {
            val tema by Preferencias.tema(this).collectAsStateWithLifecycle(temaInicial)
            val oscuro = tema.esOscuro(this)
            var enGuia by rememberSaveable { mutableStateOf(!marcas.guiaVista) }
            AppTareasTheme(oscuro) {
                BarrasDelSistema(oscuro)
                if (enGuia) {
                    GuiaScreen(
                        repetida = marcas.guiaVista,
                        onNotificaciones = viewModel::revisarAvisos,
                        onTerminar = {
                            marcas.guiaVista = true
                            enGuia = false
                            ControlActualizacion.comprobarAlAbrir(this)
                        },
                    )
                } else {
                    MainScreen(tema, viewModel, onVerGuia = { enGuia = true })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        atender(intent)
    }

    private fun atender(intent: Intent) {
        if (!intent.getBooleanExtra(EXTRA_NUEVA, false)) return
        viewModel.pedirNueva(
            Borrador(
                intent.getStringExtra(EXTRA_TITULO).orEmpty(),
                intent.getStringExtra(EXTRA_DESCRIPCION).orEmpty(),
            ).acotado(),
        )
    }

    override fun onStart() {
        super.onStart()
        ControlActualizacion.pantallaMostrada()
        viewModel.revisarAvisos()
        if (marcas.guiaVista) ControlActualizacion.comprobarAlAbrir(this)
    }

    override fun onStop() {
        ControlActualizacion.pantallaOculta()
        super.onStop()
    }

    /** Si el sistema está en claro y la aplicación en oscuro, o al revés, el arranque destellaría. */
    private fun igualarFondo(oscuro: Boolean) {
        if (oscuro == ThemePreference.SYSTEM.esOscuro(this)) return
        window.setBackgroundDrawable(ColorDrawable(if (oscuro) FONDO_OSCURO else FONDO_CLARO))
    }

    companion object {
        private const val EXTRA_NUEVA = "nueva"
        private const val EXTRA_TITULO = "titulo"
        private const val EXTRA_DESCRIPCION = "descripcion"

        private const val FONDO_OSCURO = 0xFF141218.toInt() // El de values-night.
        private const val FONDO_CLARO = 0xFFFAFAFA.toInt() // El de Theme.Material.Light.

        /**
         * El mismo intent con el que abre el lanzador: si la aplicación ya está abierta, Android la trae
         * delante como estuviera, sin recrear la pantalla ni perder lo que se estuviera escribiendo.
         */
        fun abrir(context: Context): Intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClass(context, MainActivity::class.java)
            .setFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /**
         * Abre el formulario de una tarea nueva. El dato lo distingue del intent del lanzador: sin él, Android
         * solo traería la aplicación delante y no entregaría la petición.
         */
        fun nueva(context: Context, borrador: Borrador): Intent = abrir(context)
            .setData(Uri.parse("stickytask://nueva"))
            // Aunque haya otra pantalla encima (el selector de ficheros), no se abre una segunda.
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            .putExtra(EXTRA_NUEVA, true)
            .putExtra(EXTRA_TITULO, borrador.titulo)
            .putExtra(EXTRA_DESCRIPCION, borrador.descripcion)
    }
}
