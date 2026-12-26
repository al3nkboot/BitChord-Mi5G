package com.music.bitchord.playback

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.widget.ImageButton
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.music.bitchord.R
import com.music.bitchord.data.settings.AppSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * The lock-screen player: a small overlay drawn over the keyguard with the
 * current track and the three controls a locked phone is for — previous,
 * play/pause, next — plus a way to dismiss it.
 *
 * Opt-in twice over, deliberately. The settings switch turns it on, and the
 * switch is also what asks for the overlay permission, by sending the
 * listener to the system's grant screen; nothing here ever prompts at
 * launch or at install. With the switch off, or the permission ungranted,
 * this object holds no controller, registers no receiver and draws nothing.
 *
 * Classic Views rather than Compose: a window the WindowManager owns has
 * no composition host, and standing one up for five views is machinery out
 * of all proportion to what they draw.
 *
 * Everything runs on the main thread: the broadcast receiver, the
 * controller's listener (bound to the main executor) and the settings flow
 * are all collected or delivered there, which is where window add/remove
 * has to happen anyway.
 */
object LockScreenOverlay {

    private var appContext: Context? = null
    private var installed = false
    private var enabled = false

    private var controller: MediaController? = null
    private var controllerFuture: com.google.common.util.concurrent.ListenableFuture<MediaController>? = null

    private var root: LinearLayout? = null
    private var titleView: TextView? = null
    private var artistView: TextView? = null
    private var playPauseButton: ImageButton? = null

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = refresh()
        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) = refresh()
        override fun onPlaybackStateChanged(playbackState: Int) = refresh()
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                // Unlocked: the overlay's whole reason to exist is gone.
                Intent.ACTION_USER_PRESENT -> hide()
                Intent.ACTION_SCREEN_OFF, Intent.ACTION_SCREEN_ON -> refresh()
            }
        }
    }
    private var receiverRegistered = false

    /** Called once from the Application, after [AppSettings] is loaded. */
    fun install(context: Context) {
        if (installed) return
        installed = true
        appContext = context.applicationContext
        CoroutineScope(Dispatchers.Main).launch {
            AppSettings.lockScreenPlayer.collectLatest { on ->
                enabled = on
                if (on) start() else stop()
            }
        }
    }

    private fun start() {
        val context = appContext ?: return
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_USER_PRESENT)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
            ContextCompat.registerReceiver(context, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
            receiverRegistered = true
        }
        if (controller == null && controllerFuture == null) {
            val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
            val future = MediaController.Builder(context, token).buildAsync()
            controllerFuture = future
            future.addListener(
                {
                    controllerFuture = null
                    val connected = runCatching { future.get() }.getOrNull()
                    if (connected == null || !enabled) {
                        connected?.let { MediaController.releaseFuture(future) }
                        return@addListener
                    }
                    controller = connected
                    connected.addListener(playerListener)
                    refresh()
                },
                ContextCompat.getMainExecutor(context),
            )
        }
        refresh()
    }

    private fun stop() {
        hide()
        controller?.removeListener(playerListener)
        controller = null
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        val context = appContext ?: return
        if (receiverRegistered) {
            runCatching { context.unregisterReceiver(screenReceiver) }
            receiverRegistered = false
        }
    }

    /** Show or hide to match the world: switch, permission, keyguard, queue. */
    private fun refresh() {
        val context = appContext ?: return
        val player = controller
        val shouldShow = enabled &&
            Settings.canDrawOverlays(context) &&
            player != null &&
            player.currentMediaItem != null &&
            (context.getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager)
                ?.isKeyguardLocked == true
        if (shouldShow) {
            if (root == null) show(context) else updateContent()
        } else {
            hide()
        }
    }

    private fun show(context: Context) {
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val view = buildView(context)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.BOTTOM
            y = context.dp(12)
        }
        runCatching { wm.addView(view, params) }
            .onSuccess {
                root = view
                updateContent()
            }
    }

    private fun hide() {
        val context = appContext ?: return
        val view = root ?: return
        root = null
        titleView = null
        artistView = null
        playPauseButton = null
        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        runCatching { wm.removeView(view) }
    }

    private fun updateContent() {
        val player = controller ?: return
        val metadata = player.currentMediaItem?.mediaMetadata
        titleView?.text = metadata?.title?.toString().orEmpty()
        artistView?.text = metadata?.artist?.toString().orEmpty()
        playPauseButton?.setImageResource(
            if (player.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play,
        )
    }

    private fun buildView(context: Context): LinearLayout {
        val title = TextView(context).apply {
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 17f)
            typeface = android.graphics.Typeface.DEFAULT_BOLD
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        val artist = TextView(context).apply {
            setTextColor(Color.rgb(176, 176, 184))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
        }
        titleView = title
        artistView = artist

        fun control(icon: Int, action: () -> Unit): ImageButton = ImageButton(context).apply {
            setImageResource(icon)
            setColorFilter(Color.WHITE)
            background = null
            setPadding(context.dp(10), context.dp(10), context.dp(10), context.dp(10))
            layoutParams = LinearLayout.LayoutParams(context.dp(52), context.dp(52))
            setOnClickListener { action() }
        }

        val playPause = control(R.drawable.ic_widget_play) {
            controller?.let { if (it.isPlaying) it.pause() else it.play() }
        }
        playPauseButton = playPause

        val controls = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(control(R.drawable.ic_widget_previous) { controller?.seekToPrevious() })
            addView(playPause)
            addView(control(R.drawable.ic_widget_next) { controller?.seekToNext() })
            addView(control(android.R.drawable.ic_menu_close_clear_cancel) { hide() })
        }

        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            addView(title)
            addView(artist)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }

        return LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                setColor(Color.argb(242, 24, 24, 28))
                cornerRadius = context.dp(24).toFloat()
            }
            setPadding(context.dp(18), context.dp(14), context.dp(8), context.dp(14))
            addView(texts)
            addView(controls)
        }
    }

    private fun Context.dp(value: Int): Int =
        (value * resources.displayMetrics.density).toInt()
}
