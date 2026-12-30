// Sticky Task · Autor: TheWolf1724
package com.thewolf1724.stickytask.atajos

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import com.thewolf1724.stickytask.MainActivity

/** Botón «Nueva tarea» del panel de ajustes rápidos. */
class BotonRapidoService : TileService() {

    override fun onStartListening() {
        qsTile?.apply {
            state = Tile.STATE_INACTIVE
            updateTile()
        }
    }

    override fun onClick() {
        // Con el móvil bloqueado, primero se desbloquea.
        if (isLocked) unlockAndRun(::abrir) else abrir()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated") // La variante con Intent es la única antes de Android 14.
    @Suppress("DEPRECATION")
    private fun abrir() {
        val intent = MainActivity.nueva(this, Borrador())
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent, PendingIntent.FLAG_IMMUTABLE))
        } else {
            startActivityAndCollapse(intent)
        }
    }
}
