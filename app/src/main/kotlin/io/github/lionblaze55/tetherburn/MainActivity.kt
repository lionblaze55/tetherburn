/*
 * The one activity. Two layers fill the screen: the game view (OpenGL, drawn by the engine on its own
 * thread), and over it the Compose UI (menus, HUD and touch controls).
 */
package io.github.lionblaze55.tetherburn

import android.opengl.GLSurfaceView
import android.os.Build
import android.os.Bundle
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.lionblaze55.tetherburn.core.input.Hands
import io.github.lionblaze55.tetherburn.game.Engine
import io.github.lionblaze55.tetherburn.store.SaveStore
import io.github.lionblaze55.tetherburn.ui.AppModel
import io.github.lionblaze55.tetherburn.ui.Nav
import io.github.lionblaze55.tetherburn.ui.Phase
import io.github.lionblaze55.tetherburn.ui.TetherburnUi
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.max

class MainActivity : ComponentActivity() {
    private lateinit var app: AppModel; private lateinit var surface: GLSurfaceView; private lateinit var tilt: Tilt; private lateinit var audio: AudioOut
    private val hands = Hands()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) window.attributes = window.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        WindowInsetsControllerCompat(window, window.decorView).apply { hide(WindowInsetsCompat.Type.systemBars()); systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }

        val platform = AndroidPlatform(this); audio = AudioOut(this); tilt = Tilt(this, hands); val engine = Engine(platform, audio, hands); app = AppModel(platform, SaveStore(filesDir), engine, audio, hands); app.begin()
        surface = GLSurfaceView(this).apply {
            setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 0, 0, 0); preserveEGLContextOnPause = true
            setRenderer(object : GLSurfaceView.Renderer {
                override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) = engine.start(AndroidGl())
                override fun onSurfaceChanged(gl: GL10?, width: Int, height: Int) = engine.resize(width, height, resources.displayMetrics.density)
                override fun onDrawFrame(gl: GL10?) = engine.frame()
            })
        }
        setContentView(FrameLayout(this).apply { addView(surface); addView(ComposeView(context).apply { setContent { TetherburnUi(app) } }) })
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) { override fun handleOnBackPressed() { if (!app.back()) finish() } })
        // one stuck at 60 Hz looks rough on a faster screen, and Android leaves games there unless they ask
        val screen = @Suppress("DEPRECATION") windowManager.defaultDisplay; val now = screen.mode
        screen.supportedModes.filter { it.physicalWidth == now.physicalWidth && it.physicalHeight == now.physicalHeight }.maxByOrNull { it.refreshRate }?.let { window.attributes = window.attributes.apply { preferredDisplayModeId = it.modeId } }
    }

    // the game view, sound and tilt sensor run only while the app is in front
    override fun onResume() { super.onResume(); surface.onResume(); audio.start(); tilt.start(); app.away(false) }
    override fun onPause() { super.onPause(); app.away(true); surface.onPause(); audio.pause(); tilt.stop() }
    override fun onDestroy() { super.onDestroy(); app.close(); audio.stop() }

    private val racing get() = app.phase == Phase.RACING && !app.paused
    private val held = HashSet<Int>()

    /**
     * Keyboard and controller buttons drive during a race. In the menus Android moves the highlight with the
     * D-pad and presses with A by itself; this only says that keys are in use, so the highlight shows (Focus.kt).
     */
    override fun dispatchKeyEvent(e: KeyEvent): Boolean {
        val k = e.keyCode; val down = e.action == KeyEvent.ACTION_DOWN; if (k == KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(e)
        if (k == KeyEvent.KEYCODE_BUTTON_START || k == KeyEvent.KEYCODE_ESCAPE) { if (down && e.repeatCount == 0) app.back(); return true }
        if (!racing && k !in held) { Nav.byKeys = true; if (k == KeyEvent.KEYCODE_BUTTON_B) { if (down && e.repeatCount == 0) app.back(); return true }; return super.dispatchKeyEvent(e) }
        hands.using = if (e.isFromSource(InputDevice.SOURCE_GAMEPAD)) Hands.Using.PAD else Hands.Using.KEYS
        if (k in ITEM) { if (down && e.repeatCount == 0) hands.useItem(); return true }
        if (k !in LEFT + RIGHT + BOOST + DRIFT) return super.dispatchKeyEvent(e)
        if (down) held += k else held -= k
        fun on(l: Set<Int>) = held.any { it in l }
        hands.keys.steer = (if (on(RIGHT)) 1.0 else 0.0) - (if (on(LEFT)) 1.0 else 0.0); hands.keys.boost = on(BOOST); hands.keys.drift = on(DRIFT); return true
    }

    /** A touch puts the highlight away again. */
    override fun dispatchTouchEvent(e: MotionEvent): Boolean { Nav.byKeys = false; hands.using = Hands.Using.TOUCH; return super.dispatchTouchEvent(e) }

    /** A controller's stick, and its triggers, which come as one of two axes depending on the controller. In the menus Android turns the stick into D-pad presses. */
    override fun dispatchGenericMotionEvent(e: MotionEvent): Boolean {
        if (!racing || !e.isFromSource(InputDevice.SOURCE_JOYSTICK) || e.action != MotionEvent.ACTION_MOVE) return super.dispatchGenericMotionEvent(e)
        hands.using = Hands.Using.PAD; fun axis(a: Int) = e.getAxisValue(a)
        val hat = axis(MotionEvent.AXIS_HAT_X).toDouble()
        hands.pad.steer = if (hat != 0.0) hat else Hands.stick(axis(MotionEvent.AXIS_X).toDouble()); hands.pad.boost = max(axis(MotionEvent.AXIS_RTRIGGER), axis(MotionEvent.AXIS_GAS)) > 0.3f; hands.pad.drift = max(axis(MotionEvent.AXIS_LTRIGGER), axis(MotionEvent.AXIS_BRAKE)) > 0.3f; return true
    }

    private companion object {
        val LEFT = setOf(KeyEvent.KEYCODE_A, KeyEvent.KEYCODE_DPAD_LEFT); val RIGHT = setOf(KeyEvent.KEYCODE_D, KeyEvent.KEYCODE_DPAD_RIGHT)
        val BOOST = setOf(KeyEvent.KEYCODE_SPACE, KeyEvent.KEYCODE_W, KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A)
        val DRIFT = setOf(KeyEvent.KEYCODE_SHIFT_LEFT, KeyEvent.KEYCODE_SHIFT_RIGHT, KeyEvent.KEYCODE_S, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_R1)
        val ITEM = setOf(KeyEvent.KEYCODE_E, KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_L1)
    }
}
