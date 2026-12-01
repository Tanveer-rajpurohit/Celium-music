package app.celium.music.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.celium.music.player.NowPlaying
import app.celium.music.player.PlaybackStatus
import app.celium.music.sources.ytmusic.TitleCleaner

/** Home-screen widget (F116): title, artist, previous / play-pause / next. Tap opens the app. */
class NowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext as CeliumApp
        render(context, app.container.playback.nowPlaying.value)
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val playback = (context.applicationContext as CeliumApp).container.playback
        when (intent.action) {
            ACTION_TOGGLE -> playback.togglePause()
            ACTION_NEXT -> playback.next()
            ACTION_PREVIOUS -> playback.previous()
        }
    }

    companion object {
        private const val ACTION_TOGGLE = "app.celium.music.widget.TOGGLE"
        private const val ACTION_NEXT = "app.celium.music.widget.NEXT"
        private const val ACTION_PREVIOUS = "app.celium.music.widget.PREVIOUS"

        /** Redraws every placed widget for [np] (null = nothing playing). */
        fun render(context: Context, np: NowPlaying?) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, NowPlayingWidget::class.java))
            if (ids.isEmpty()) return
            val views = RemoteViews(context.packageName, R.layout.widget_now_playing).apply {
                setTextViewText(R.id.widget_title, np?.song?.let { TitleCleaner.clean(it.title) } ?: context.getString(R.string.widget_idle))
                setTextViewText(R.id.widget_artist, np?.song?.artistLine ?: context.getString(R.string.widget_hint))
                val playing = np?.player?.status == PlaybackStatus.Playing
                setImageViewResource(R.id.widget_play, if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)
                setOnClickPendingIntent(R.id.widget_play, action(context, ACTION_TOGGLE, 1))
                setOnClickPendingIntent(R.id.widget_next, action(context, ACTION_NEXT, 2))
                setOnClickPendingIntent(R.id.widget_prev, action(context, ACTION_PREVIOUS, 3))
                setOnClickPendingIntent(
                    R.id.widget_root,
                    PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
                )
            }
            manager.updateAppWidget(ids, views)
        }

        private fun action(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(
            context, code, Intent(context, NowPlayingWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
