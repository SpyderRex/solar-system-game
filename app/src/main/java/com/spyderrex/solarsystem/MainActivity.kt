package com.spyderrex.solarsystem

import android.opengl.GLSurfaceView
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.spyderrex.solarsystem.ui.GameVM
import com.spyderrex.solarsystem.ui.Screen
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10

class MainActivity : ComponentActivity() {
    private val vm: GameVM by viewModels(); private var view: GLSurfaceView? = null
    override fun onCreate(b: Bundle?) { super.onCreate(b); window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); WindowCompat.setDecorFitsSystemWindows(window, false); hide(); setContent { Screen(vm) { c -> GLSurfaceView(c).apply { setEGLContextClientVersion(3); setEGLConfigChooser(8, 8, 8, 0, 24, 0); preserveEGLContextOnPause = true; setRenderer(Painter(vm)); view = this; val g = this; fun fit(k: Float) { val m = c.resources.displayMetrics; val w = maxOf(m.widthPixels, m.heightPixels); val h = minOf(m.widthPixels, m.heightPixels); val s = k * minOf(1f, 1080f / h); if (s < .99f) g.holder.setFixedSize((w * s).toInt(), (h * s).toInt()) }; fit(vm.share); vm.resize = { k -> g.post { fit(k) } } } } } }
    private fun hide() { WindowInsetsControllerCompat(window, window.decorView).apply { hide(WindowInsetsCompat.Type.systemBars()); systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE } }
    override fun onWindowFocusChanged(f: Boolean) { super.onWindowFocusChanged(f); if (f) hide() }
    override fun onNewIntent(i: android.content.Intent) { super.onNewIntent(i); val w = vm.w
        i.getStringExtra("go")?.let { vm.go(w.byId[it]!!) }; i.getStringExtra("pick")?.let { vm.aim(w.byId[it]!!) }; i.getStringExtra("ride")?.let { vm.ride(w.byId[it]!!, 299792.458) }; i.getStringExtra("page")?.let { vm.page = com.spyderrex.solarsystem.ui.Page.valueOf(it) }; android.util.Log.i("SolTest", "fps ${vm.hud.fps} ${vm.hud.mode} near ${vm.hud.near} tgt ${vm.hud.target} clean ${vm.clean} v ${vm.hud.speed}") }
    override fun onResume() { super.onResume(); view?.onResume(); vm.sound.play() }
    override fun onPause() { super.onPause(); view?.onPause(); vm.sound.pause() }
}

private class Painter(val vm: GameVM) : GLSurfaceView.Renderer {
    private var last = 0L; private var bad = 0
    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) { try { vm.r.created() } catch (e: Throwable) { vm.failed = "This phone's graphics chip couldn't start the game. ${e.message}" } }
    override fun onSurfaceChanged(g: GL10?, w: Int, h: Int) = vm.r.size(w, h)
    override fun onDrawFrame(g: GL10?) { val n = System.nanoTime(); val dt = if (last == 0L) .016 else ((n - last) / 1e9).coerceIn(.001, .1); last = n; try { vm.r.draw(dt); vm.after(dt) } catch (e: Exception) { if (bad++ == 5) vm.failed = e.stackTraceToString().take(700) } }
}
