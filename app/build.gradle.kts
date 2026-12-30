// Sticky Task · Autor: TheWolf1724
import java.util.Properties
import kotlin.random.Random

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.thewolf1724.stickytask"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.thewolf1724.stickytask"
        minSdk = 24
        targetSdk = 35
        versionCode = 12
        versionName = "1.7.0"
    }

    // La clave de firma vive fuera del repositorio, en ~/.stickytask/. Sin ella, el release no se compila
    // (salvo con -PsinToken, y entonces va sin firmar).
    val firmaLocal = File(System.getProperty("user.home"), ".stickytask/keystore.properties")
    if (firmaLocal.isFile) {
        val props = Properties().apply { firmaLocal.inputStream().use { load(it) } }
        signingConfigs {
            create("release") {
                storeFile = file(props.getProperty("storeFile"))
                storePassword = props.getProperty("storePassword")
                keyAlias = props.getProperty("keyAlias")
                keyPassword = props.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
        }
        release {
            signingConfigs.findByName("release")?.let { signingConfig = it }
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.maxHeapSize = "2g"
            // Un proceso por clase: AndroidX guarda la aplicación en objetos únicos y, si no, una prueba
            // acabaría trabajando con la aplicación simulada de la anterior.
            it.setForkEvery(1)
            // Las capturas de docs/capturas solo se regeneran con -Pcapturas (o en otra carpeta, con -Pcapturas=ruta).
            providers.gradleProperty("capturas").orNull?.let { carpeta ->
                it.systemProperty("capturas", rootProject.file(carpeta.ifBlank { "docs/capturas" }).path)
                it.systemProperty("roborazzi.test.record", "true")
                it.outputs.upToDateWhen { false }
            }
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

// --- Token del actualizador, ofuscado dentro del APK (el usuario asume que puede extraerse). ---
// Se lee de secretos.properties (fuera de Git). La tarea genera FuenteToken.kt con el token troceado,
// transformado y rodeado de senuelos; nunca el literal en claro, ni en BuildConfig ni en logs.
// Mismo formato y algoritmo que com.thewolf1724.stickytask.actualizacion.OfuscadorToken.
abstract class GenerarFuenteToken : DefaultTask() {

    // InputFiles (no InputFile): tolera que el fichero no exista y vuelve a generar tanto si cambia
    // su contenido como si aparece o desaparece. PathSensitivity.NONE: solo importa el contenido.
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val secretos: ConfigurableFileCollection

    /** -PsinToken: se compila sin token aunque exista secretos.properties, y sin exigir nada. */
    @get:Input
    abstract val sinToken: Property<Boolean>

    @get:Input
    abstract val esRelease: Property<Boolean>

    @get:Input
    abstract val hayFirma: Property<Boolean>

    @get:OutputDirectory
    abstract val salidaDir: DirectoryProperty

    @TaskAction
    fun generar() {
        val fichero = secretos.files.firstOrNull()?.takeIf { it.isFile }
        val token = fichero?.let {
            Properties().apply { it.inputStream().use { entrada -> load(entrada) } }
                .getProperty("github.token").orEmpty().trim()
        }.orEmpty().takeUnless { sinToken.get() || it == "TU_TOKEN_AQUI" }.orEmpty()
        if (esRelease.get() && !sinToken.get()) {
            if (!hayFirma.get()) {
                throw GradleException(
                    "Para compilar el release falta la clave de firma (~/.stickytask/keystore.properties). " +
                        "Con -PsinToken se compila sin firmar.",
                )
            }
        }
        val salida = salidaDir.get().file("com/thewolf1724/stickytask/actualizacion/FuenteToken.kt").asFile
        salida.parentFile.mkdirs()
        salida.writeText(
            if (token.isEmpty()) fuenteSinToken() else conToken(token),
        )
    }

    private fun fuenteSinToken(): String = """
// Sticky Task . Autor: TheWolf1724 - GENERADO: sin token (sin secretos.properties o con -PsinToken).
package com.thewolf1724.stickytask.actualizacion

object FuenteToken {
    val disponible = false
    fun token(): String = ""
}
""".trimIndent() + "\n"

    // Mismo algoritmo que OfuscadorToken.ofuscar (replicado aquí porque el build no ve el código de la app).
    private fun conToken(token: String): String {
        val tam = 8
        val senuelos = 6
        val semilla = Random.nextLong() and 0xFFFFFFFFFFFFL
        val crudo = token.toByteArray(Charsets.UTF_8)
        val realLen = crudo.size
        val nReales = (realLen + tam - 1) / tam
        val total = nReales + senuelos
        val claveLarga = clave(semilla, nReales * tam)
        val buffer = ByteArray(nReales * tam) { i ->
            if (i < realLen) (crudo[i].toInt() xor claveLarga[i].toInt()).toByte() else claveLarga[i]
        }
        val datos = arrayOfNulls<ByteArray>(total)
        val posiciones = posicionesReales(semilla, total, nReales)
        for (k in 0 until nReales) datos[posiciones[k]] = buffer.copyOfRange(k * tam, k * tam + tam)
        var j = 0
        for (i in 0 until total) if (datos[i] == null) datos[i] = senuelo(semilla, j++, tam)
        val sal = intArrayOf(
            ((semilla ushr 32) and 0xFFFF).toInt(), nReales,
            ((semilla ushr 16) and 0xFFFF).toInt(), realLen,
            (semilla and 0xFFFF).toInt(), total, tam,
        )
        val datosKt = datos.joinToString(",\n        ") { t ->
            "byteArrayOf(" + t!!.joinToString(", ") { it.toString() } + ")"
        }
        return """
// Sticky Task . Autor: TheWolf1724 - GENERADO automaticamente. No editar ni subir a Git.
package com.thewolf1724.stickytask.actualizacion

object FuenteToken {
    val disponible = true
    private val datos = arrayOf(
        $datosKt,
    )
    private val sal = intArrayOf(${sal.joinToString(", ")})
    fun token(): String = OfuscadorToken.desofuscar(datos.toList(), sal)
}
""".trimIndent() + "\n"
    }

    private fun clave(semilla: Long, longitud: Int): ByteArray {
        var estado = semilla and 0xFFFFFFFFFFFFL
        return ByteArray(longitud) {
            estado = (estado * 0x5DEECE66DL + 0xB) and 0xFFFFFFFFFFFFL
            (estado ushr 16).toByte()
        }
    }

    private fun posicionesReales(semilla: Long, total: Int, nReales: Int): IntArray {
        var estado = (semilla xor 0x5DEECE66DL) and 0xFFFFFFFFFFFFL
        val libres = (0 until total).toMutableList()
        return IntArray(nReales) {
            estado = (estado * 0x5DEECE66DL + 0xB) and 0xFFFFFFFFFFFFL
            libres.removeAt(((estado ushr 16) % libres.size).toInt())
        }
    }

    private fun senuelo(semilla: Long, indice: Int, tam: Int): ByteArray {
        val falso = ("github_pat_11A" + "BCDEFGH0123456789_abcdefghijklmnopqrstuvwxyz").toByteArray(Charsets.UTF_8)
        val clave = clave((semilla + 0x100L * (indice + 1)) and 0xFFFFFFFFFFFFL, tam)
        return ByteArray(tam) { (falso[(it + indice) % falso.size].toInt() xor clave[it].toInt()).toByte() }
    }
}

val claveDeFirma = File(System.getProperty("user.home"), ".stickytask/keystore.properties").isFile
val compilarSinToken = providers.gradleProperty("sinToken").isPresent

androidComponents {
    onVariants { variant ->
        val tarea = tasks.register("generarFuenteToken${variant.name.replaceFirstChar { it.uppercase() }}", GenerarFuenteToken::class) {
            secretos.from(rootProject.layout.projectDirectory.file("secretos.properties"))
            sinToken.set(compilarSinToken)
            esRelease.set(variant.buildType == "release")
            hayFirma.set(claveDeFirma)
        }
        variant.sources.java?.addGeneratedSourceDirectory(tarea, GenerarFuenteToken::salidaDir)
    }
}

dependencies {
    // Mismas versiones de Compose que el APK original, para que la interfaz se vea igual.
    implementation("androidx.compose.ui:ui:1.7.8")
    implementation("androidx.compose.foundation:foundation:1.7.8")
    implementation("androidx.compose.material3:material3:1.3.2")
    implementation("androidx.compose.material:material-icons-core:1.7.8")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.datastore:datastore-preferences:1.1.7")
    implementation("androidx.room:room-runtime:2.8.5")
    implementation("androidx.room:room-ktx:2.8.5")
    implementation("com.google.code.gson:gson:2.13.1")
    ksp("androidx.room:room-compiler:2.8.5")

    testImplementation("junit:junit:4.13.2")
    // org.json de Android es un esqueleto en pruebas JVM: se usa la implementación real.
    testImplementation("org.json:json:20250517")
    // Pruebas con el Android simulado de Robolectric y capturas de pantalla. Nada de esto va en el APK.
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("androidx.compose.ui:ui-test-junit4:1.7.8")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.84.0")
}
