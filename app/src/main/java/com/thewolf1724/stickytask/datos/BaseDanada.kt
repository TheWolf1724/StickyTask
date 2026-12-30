// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.datos

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import java.io.File

/**
 * Ante una base dañada, Android la borra y empieza de cero sin decir nada. Antes de eso se guarda una copia
 * junto a ella y se anota, para avisar al usuario y no pisar la copia automática con una lista vacía.
 */
class GuardarSiSeDana(private val context: Context) : SupportSQLiteOpenHelper.Factory {

    override fun create(configuration: SupportSQLiteOpenHelper.Configuration): SupportSQLiteOpenHelper {
        val original = configuration.callback
        val vigilada = object : SupportSQLiteOpenHelper.Callback(original.version) {
            override fun onConfigure(db: SupportSQLiteDatabase) = original.onConfigure(db)
            override fun onCreate(db: SupportSQLiteDatabase) = original.onCreate(db)
            override fun onOpen(db: SupportSQLiteDatabase) = original.onOpen(db)
            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
                original.onUpgrade(db, oldVersion, newVersion)
            override fun onDowngrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) =
                original.onDowngrade(db, oldVersion, newVersion)
            override fun onCorruption(db: SupportSQLiteDatabase) {
                apartar(db.path)
                original.onCorruption(db)
            }
        }
        return FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(configuration.context)
                .name(configuration.name)
                .callback(vigilada)
                .noBackupDirectory(configuration.useNoBackupDirectory)
                .allowDataLossOnRecovery(configuration.allowDataLossOnRecovery)
                .build(),
        )
    }

    private fun apartar(ruta: String?) {
        try {
            val marcas = MarcasLocales(context)
            marcas.baseDanada = true
            marcas.copiaAparte = true
            if (ruta == null) return
            // Una segunda vez no puede pisar lo apartado la primera.
            val destino = "$ruta.danada".let { if (File(it).exists()) "$it-${System.currentTimeMillis()}" else it }
            for (sufijo in listOf("", "-wal", "-shm")) {
                val fichero = File(ruta + sufijo)
                if (fichero.exists()) fichero.copyTo(File(destino + sufijo), overwrite = true)
            }
        } catch (e: Exception) {
            Registro.error("No se ha podido apartar la base dañada", e)
        }
    }
}
