// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask

import android.app.Application
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.material3.DrawerValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.captureScreenRoboImage
import com.thewolf1724.stickytask.ui.tema.AppTareasTheme
import java.io.File
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Capturas del menú. Van aparte porque sus listas desplegables solo se dibujan con la regla de Compose. */
@OptIn(ExperimentalRoborazziApi::class)
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], application = Application::class, qualifiers = "es-rES-w393dp-h852dp-xhdpi")
class CapturasMenuTest(private val nombre: String, private val desplegar: String?, private val oscuro: Boolean) {

    private val pantalla = createAndroidComposeRule<ComponentActivity>()

    @get:Rule
    val reglas: RuleChain = RuleChain.outerRule(object : ExternalResource() {
        override fun before() {
            // Una actividad vacía, que no está en el manifiesto de la aplicación ni debe estarlo.
            val app: Application = ApplicationProvider.getApplicationContext()
            shadowOf(app.packageManager).addActivityIfNotPresent(ComponentName(app, ComponentActivity::class.java))
        }
    }).around(pantalla)

    @Test
    fun capturar() {
        val carpeta: String? = System.getProperty("capturas")
        assumeNotNull(carpeta)
        pantalla.setContent { AppTareasTheme(oscuro) { Principal(menu = DrawerValue.Open) } }
        desplegar?.let { pantalla.onNodeWithText(it).performClick() }
        pantalla.waitForIdle()
        captureScreenRoboImage(File(carpeta, "${nombre}_${if (oscuro) "oscuro" else "claro"}.png").path)
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0} oscuro={2}")
        fun casos() = listOf("30_menu" to null, "31_menu_tema" to "Selecciona un tema", "32_menu_filtros" to "Filtrar por")
            .flatMap { (nombre, desplegar) -> listOf(false, true).map { arrayOf<Any?>(nombre, desplegar, it) } }
    }
}
