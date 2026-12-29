// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.ui.tema

import androidx.activity.compose.LocalActivity
import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowInsetsControllerCompat

private val ColoresOscuros = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    secondary = Color(0xFFCCC2DC),
    tertiary = Color(0xFFEFB8C8),
)

private val ColoresClaros = lightColorScheme(
    primary = Color(0xFF6650A4),
    secondary = Color(0xFF625B71),
    tertiary = Color(0xFF7D5260),
)

private val Tipografia = Typography(
    bodyLarge = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.5.sp,
    ),
)

/** Rojos y azul propios de la aplicación, con el tono que se lee bien sobre cada fondo. */
class ColoresPropios(
    val atrasada: Color,
    val borrarTitulo: Color,
    val borrarTexto: Color,
    val deshacer: Color,
)

internal val PropiosClaros = ColoresPropios(
    atrasada = Color(0xFFB00000),
    borrarTitulo = Color(0xFFD32F2F),
    borrarTexto = Color(0xFFC62828),
    deshacer = Color(0xFF5F74AB),
)

internal val PropiosOscuros = ColoresPropios(
    atrasada = Color(0xFFFF8A80),
    borrarTitulo = Color(0xFFEF8080),
    borrarTexto = Color(0xFFEF9A9A),
    deshacer = Color(0xFF8FA3D6),
)

val coloresPropios: ColoresPropios
    @Composable @ReadOnlyComposable
    get() = if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) PropiosOscuros else PropiosClaros

@Composable
fun AppTareasTheme(oscuro: Boolean, content: @Composable () -> Unit) {
    val context = LocalContext.current
    val colores = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (oscuro) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        oscuro -> ColoresOscuros
        else -> ColoresClaros
    }
    MaterialTheme(colorScheme = colores, typography = Tipografia, content = content)
}

/** Los iconos de las barras siguen el tema elegido en la aplicación, no solo el del sistema. */
@Suppress("DEPRECATION")
@Composable
fun BarrasDelSistema(oscuro: Boolean) {
    val ventana = (LocalActivity.current ?: return).window
    SideEffect {
        ventana.navigationBarColor = if (oscuro) android.graphics.Color.BLACK else android.graphics.Color.WHITE
        WindowInsetsControllerCompat(ventana, ventana.decorView).apply {
            isAppearanceLightNavigationBars = !oscuro
            isAppearanceLightStatusBars = !oscuro
        }
    }
}
