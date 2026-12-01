package app.celium.music.android

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import androidx.core.graphics.ColorUtils
import app.celium.music.player.NowPlaying
import app.celium.music.player.PlaybackStatus
import app.celium.music.sources.ytmusic.TitleCleaner
import app.celium.music.ui.components.Thumbnails
import app.celium.music.ui.theme.AccentChoice
import app.celium.music.ui.theme.ThemeMode
import io.ktor.client.request.get
import io.ktor.client.statement.readRawBytes
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Home-screen widget (F116), drawn to match the app: light card with a soft glow from the cover
 * (or a blurred, dimmed cover in dark mode), the accent colour on the play button and progress
 * strip. Compact at one row; cover, like and full controls from two rows up. Tap opens the app.
 */
class NowPlayingWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = refresh(context)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) = refresh(context)

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val container = (context.applicationContext as CeliumApp).container
        val playback = container.playback
        when (intent.action) {
            ACTION_TOGGLE -> playback.togglePause()
            ACTION_NEXT -> playback.next()
            ACTION_PREVIOUS -> playback.previous()
            ACTION_LIKE -> playback.nowPlaying.value?.song?.let { song ->
                MainScope().launch { container.library.setLiked(song, song.videoId !in likedIds) }
            }
        }
    }

    /** What a render needs; a new value redraws every placed widget. */
    private data class Look(val np: NowPlaying?, val dark: Boolean, val accent: Int, val dynamic: Boolean, val liked: Boolean)

    companion object {
        private const val ACTION_TOGGLE = "app.celium.music.widget.TOGGLE"
        private const val ACTION_NEXT = "app.celium.music.widget.NEXT"
        private const val ACTION_PREVIOUS = "app.celium.music.widget.PREVIOUS"
        private const val ACTION_LIKE = "app.celium.music.widget.LIKE"
        private const val LARGE_MIN_HEIGHT_DP = 110

        @Volatile private var likedIds: Set<String> = emptySet()
        private var art: Pair<String, Bitmap?>? = null
        private var last: Look? = null
        private var lastKey: Look? = null
        private var lastDrawAt = 0L

        /**
         * Keeps widgets in step with playback, likes and the theme. While playing, the progress
         * strip moves every 15 s; nothing is drawn when no widget is placed.
         */
        fun start(app: CeliumApp) {
            val c = app.container
            val tick = flow { while (true) { emit(Unit); delay(15_000) } }
            MainScope().launch {
                combine(c.playback.nowPlaying, c.appearance.state, c.library.liked.map { l -> l.map { it.videoId }.toSet() }, tick) { np, look, liked, _ ->
                    likedIds = liked
                    val dark = when (look.theme) {
                        ThemeMode.Light -> false
                        ThemeMode.Dark, ThemeMode.Black -> true
                        ThemeMode.System -> app.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
                    }
                    val accent = if (dark && look.accent == AccentChoice.Ink) 0xFFF2F5F7.toInt() else look.accent.argb.toInt()
                    Look(np, dark, accent, look.dynamicAccent, np?.song?.videoId in liked)
                }
                    .collect { look ->
                        // Redraw on any real change; while playing, position alone redraws at most every 15 s.
                        val key = look.copy(np = look.np?.let { it.copy(player = it.player.copy(positionMs = 0)) })
                        val now = System.currentTimeMillis()
                        if (key == lastKey && now - lastDrawAt < 14_000) return@collect
                        if (key == lastKey && look.np?.player?.status != PlaybackStatus.Playing) return@collect
                        lastKey = key; lastDrawAt = now
                        withContext(Dispatchers.Default) { draw(app, look) }
                    }
            }
        }

        private fun refresh(context: Context) {
            val l = last ?: return
            MainScope().launch(Dispatchers.Default) { draw(context.applicationContext as CeliumApp, l) }
        }

        private suspend fun draw(app: CeliumApp, look: Look) {
            last = look
            val manager = AppWidgetManager.getInstance(app)
            val ids = manager.getAppWidgetIds(ComponentName(app, NowPlayingWidget::class.java))
            if (ids.isEmpty()) return
            val song = look.np?.song
            val cover = song?.let { coverFor(app, it.videoId, it.thumbnailUrl) }
            val accent = (if (look.dynamic) cover?.let(::vibrant) else null) ?: look.accent
            val onAccent = if (ColorUtils.calculateLuminance(accent) > 0.5) 0xFF0A0A0B.toInt() else Color.WHITE
            val text = if (look.dark) 0xFFF4F4F5.toInt() else 0xFF111413.toInt()
            val sub = if (look.dark) 0xB3F4F4F5.toInt() else 0xFF6B7270.toInt()
            val density = app.resources.displayMetrics.density
            val p = look.np?.player
            val progress = if (p != null && p.durationMs > 0) (p.positionMs.toFloat() / p.durationMs).coerceIn(0f, 1f) else 0f
            val playing = p?.status == PlaybackStatus.Playing

            for (id in ids) {
                val o = manager.getAppWidgetOptions(id)
                val wDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 300
                val hDp = o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 80
                val large = hDp >= LARGE_MIN_HEIGHT_DP
                val views = RemoteViews(app.packageName, if (large) R.layout.widget_now_playing_large else R.layout.widget_now_playing)
                views.setImageViewBitmap(R.id.widget_bg, card((wDp * density).toInt(), (hDp * density).toInt(), density, look.dark, cover, accent, progress.takeIf { song != null }))
                val artDp = if (large) 84 else 48
                views.setImageViewBitmap(R.id.widget_art, rounded(cover ?: BitmapFactory.decodeResource(app.resources, R.drawable.widget_cassette), (artDp * density).toInt(), (if (large) 18 else 12) * density))
                views.setTextViewText(R.id.widget_title, song?.let { TitleCleaner.clean(it.title) } ?: app.getString(R.string.widget_idle))
                views.setTextViewText(R.id.widget_artist, song?.artistLine ?: app.getString(R.string.widget_hint))
                views.setTextColor(R.id.widget_title, text)
                views.setTextColor(R.id.widget_artist, sub)
                views.setImageViewBitmap(R.id.widget_play, playButton(app, (52 * density).toInt(), accent, onAccent, playing))
                views.setImageViewBitmap(R.id.widget_next, icon(app, R.drawable.ic_widget_next, text, density))
                views.setOnClickPendingIntent(R.id.widget_play, action(app, ACTION_TOGGLE, 1))
                views.setOnClickPendingIntent(R.id.widget_next, action(app, ACTION_NEXT, 2))
                val open = PendingIntent.getActivity(app, 0, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                views.setOnClickPendingIntent(R.id.widget_root, open)
                if (large) {
                    views.setTextColor(R.id.widget_label, accent.takeIf { ColorUtils.calculateContrast(it or 0xFF000000.toInt(), if (look.dark) Color.BLACK else Color.WHITE) > 2.2 } ?: sub)
                    views.setImageViewBitmap(R.id.widget_prev, icon(app, R.drawable.ic_widget_prev, text, density))
                    views.setImageViewBitmap(R.id.widget_like, icon(app, if (look.liked) R.drawable.ic_widget_heart_filled else R.drawable.ic_widget_heart, if (look.liked) accent else text, density))
                    views.setImageViewBitmap(R.id.widget_open, icon(app, R.drawable.ic_widget_open, sub, density))
                    views.setOnClickPendingIntent(R.id.widget_prev, action(app, ACTION_PREVIOUS, 3))
                    views.setOnClickPendingIntent(R.id.widget_like, action(app, ACTION_LIKE, 4))
                    views.setOnClickPendingIntent(R.id.widget_open, open)
                }
                manager.updateAppWidget(id, views)
            }
        }

        /** Cover for the current song, downloaded once per song (guest image request, no account). */
        private suspend fun coverFor(app: CeliumApp, videoId: String, url: String?): Bitmap? {
            art?.takeIf { it.first == videoId }?.let { return it.second }
            val bmp = url?.let {
                try {
                    val bytes = app.container.imageHttp.get(Thumbnails.sized(it, 400)).readRawBytes()
                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    null // offline: the cassette placeholder is drawn instead
                }
            }
            art = videoId to bmp
            return bmp
        }

        /** The card: rounded, themed, with a glow (light) or blurred cover (dark) and a progress strip. */
        private fun card(w: Int, h: Int, d: Float, dark: Boolean, cover: Bitmap?, accent: Int, progress: Float?): Bitmap {
            val out = Bitmap.createBitmap(w.coerceIn(100, 1400), h.coerceIn(60, 1000), Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val r = 26 * d
            val rect = RectF(0f, 0f, out.width.toFloat(), out.height.toFloat())
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            c.save()
            c.clipPath(android.graphics.Path().apply { addRoundRect(rect, r, r, android.graphics.Path.Direction.CW) })
            val glowColor = cover?.let(::vibrant) ?: accent
            if (dark) {
                c.drawColor(0xFF0A0A0B.toInt())
                cover?.let { // cheap blur: shrink to a few pixels, then stretch with filtering
                    val tiny = Bitmap.createScaledBitmap(it, 12, 12, true)
                    val src = Rect(0, 0, 12, 12)
                    paint.isFilterBitmap = true
                    c.drawBitmap(tiny, src, centerCrop(out.width, out.height), paint)
                    c.drawColor(0x9E0A0A0B.toInt())
                }
            } else {
                c.drawColor(0xFFF7F8F7.toInt())
            }
            // Soft glow in the cover's colour, like the app's background.
            paint.shader = RadialGradient(out.width * 0.85f, out.height * 0.1f, out.width * 0.75f,
                ColorUtils.setAlphaComponent(glowColor, if (dark) 70 else 90), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawRect(rect, paint)
            paint.shader = RadialGradient(out.width * 0.05f, out.height * 1.0f, out.width * 0.6f,
                ColorUtils.setAlphaComponent(accent, if (dark) 40 else 45), Color.TRANSPARENT, Shader.TileMode.CLAMP)
            c.drawRect(rect, paint)
            paint.shader = null
            progress?.let { f -> // progress strip along the bottom edge
                val inset = 22 * d; val y = out.height - 7 * d; val th = 3 * d
                paint.color = if (dark) 0x26FFFFFF else 0x14000000
                c.drawRoundRect(RectF(inset, y, out.width - inset, y + th), th, th, paint)
                paint.shader = LinearGradient(inset, 0f, out.width - inset, 0f, ColorUtils.setAlphaComponent(accent, 200), accent, Shader.TileMode.CLAMP)
                c.drawRoundRect(RectF(inset, y, inset + (out.width - 2 * inset) * f, y + th), th, th, paint)
                paint.shader = null
            }
            c.restore()
            paint.style = Paint.Style.STROKE; paint.strokeWidth = d; paint.color = if (dark) 0x1FFFFFFF else 0x10000000
            c.drawRoundRect(RectF(d / 2, d / 2, out.width - d / 2, out.height - d / 2), r, r, paint)
            return out
        }

        private fun centerCrop(w: Int, h: Int): RectF {
            val side = maxOf(w, h).toFloat()
            return RectF((w - side) / 2, (h - side) / 2, (w + side) / 2, (h + side) / 2)
        }

        private fun rounded(src: Bitmap, size: Int, radius: Float): Bitmap {
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
            val side = minOf(src.width, src.height)
            val crop = Rect((src.width - side) / 2, (src.height - side) / 2, (src.width + side) / 2, (src.height + side) / 2)
            c.drawRoundRect(RectF(0f, 0f, size.toFloat(), size.toFloat()), radius, radius, paint)
            paint.xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.SRC_IN)
            c.drawBitmap(src, crop, Rect(0, 0, size, size), paint)
            return out
        }

        private fun playButton(context: Context, size: Int, accent: Int, onAccent: Int, playing: Boolean): Bitmap {
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val c = Canvas(out)
            c.drawCircle(size / 2f, size / 2f, size / 2f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = accent })
            ContextCompat.getDrawable(context, if (playing) R.drawable.ic_widget_pause else R.drawable.ic_widget_play)!!.mutate().apply {
                setTint(onAccent)
                val pad = size / 4
                setBounds(pad, pad, size - pad, size - pad)
                draw(c)
            }
            return out
        }

        private fun icon(context: Context, res: Int, color: Int, density: Float): Bitmap {
            val size = (24 * density).toInt()
            val out = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            ContextCompat.getDrawable(context, res)!!.mutate().apply { setTint(color); setBounds(0, 0, size, size); draw(Canvas(out)) }
            return out
        }

        /** The most colourful average in the cover, or null for grey covers. */
        private fun vibrant(bmp: Bitmap): Int? {
            val s = Bitmap.createScaledBitmap(bmp, 16, 16, true)
            var r = 0L; var g = 0L; var b = 0L; var n = 0
            val hsl = FloatArray(3)
            for (x in 0 until 16) for (y in 0 until 16) {
                val px = s.getPixel(x, y)
                ColorUtils.colorToHSL(px, hsl)
                if (hsl[1] > 0.3f && hsl[2] in 0.2f..0.8f) { r += Color.red(px); g += Color.green(px); b += Color.blue(px); n++ }
            }
            return if (n < 6) null else Color.rgb((r / n).toInt(), (g / n).toInt(), (b / n).toInt())
        }

        private fun action(context: Context, action: String, code: Int) = PendingIntent.getBroadcast(
            context, code, Intent(context, NowPlayingWidget::class.java).setAction(action),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
