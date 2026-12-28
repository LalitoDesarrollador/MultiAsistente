package com.oficial.gemini.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.CancellationSignal
import android.os.Handler
import android.os.Looper

/** El motivo ya está escrito para el usuario. */
class PowerampException(override val message: String) : Exception(message)

/** Read-only, on-demand queries of Poweramp's own index. No file access or background scanning. */
object PowerampCatalog {
    const val PACKAGE = "com.maxmpz.audioplayer"
    const val RECEIVER = "com.maxmpz.audioplayer.player.PowerampAPIReceiver"
    private val root = Uri.parse("content://com.maxmpz.audioplayer.data/playlists")

    fun load(context: Context): List<PowerampPlaylist> {
        val cancellation = CancellationSignal()
        val handler = Handler(Looper.getMainLooper())
        val timeout = Runnable { cancellation.cancel() }
        handler.postDelayed(timeout, 1800)
        try {
            val uri = root.buildUpon().appendQueryParameter("lim", "1001").build()
            return context.contentResolver.query(uri,
                arrayOf("playlists._id", "playlists.playlist", "playlists.playlist_path", "playlists.num_files"),
                null, null, null, cancellation)?.use { cursor ->
                buildList {
                    while (cursor.moveToNext()) {
                        if (size >= 1000) throw PowerampException("Hay más de 1000 playlists; reduce el catálogo de Poweramp.")
                        val id = cursor.getLong(0)
                        val name = (cursor.getString(1) ?: "").replace(Regex("\\.(m3u8?|pls|wpl)$", RegexOption.IGNORE_CASE), "")
                        if (id > 0 && name.isNotBlank()) add(PowerampPlaylist(id, name, cursor.getString(2) ?: "", cursor.getInt(3)))
                    }
                }.sortedBy { playlistKey(it.name) }
            } ?: throw PowerampException("Poweramp no devolvió su catálogo. Abre Poweramp y vuelve a actualizar.")
        } finally { handler.removeCallbacks(timeout) }
    }

    fun commandIntent(command: String): Intent = Intent("com.maxmpz.audioplayer.API_COMMAND")
        .setClassName(PACKAGE, RECEIVER).putExtra("cmd", command).putExtra("pak", "com.oficial.gemini")

    fun playlistIntent(playlist: PowerampPlaylist): Intent = commandIntent("OPEN_TO_PLAY")
        .setData(root.buildUpon().appendPath(playlist.id.toString()).appendPath("files").build())
}
