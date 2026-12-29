/*
 * A headless OpenGL ES 3 context for the desktop preview, through EGL. Mesa's "surfaceless"
 * platform needs no window or display, so it works on servers and in CI with the software
 * renderer (llvmpipe). Frames are drawn into an off-screen framebuffer and read back as PNG.
 */
package io.github.lionblaze55.tetherburn.desktop

import io.github.lionblaze55.tetherburn.core.gfx.Gl
import org.lwjgl.egl.EGL
import org.lwjgl.egl.EGL10.*
import org.lwjgl.egl.EGL12.EGL_OPENGL_ES_API
import org.lwjgl.egl.EGL12.eglBindAPI
import org.lwjgl.opengles.GLES
import org.lwjgl.opengles.GLES30
import org.lwjgl.system.MemoryStack
import java.awt.image.BufferedImage
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.imageio.ImageIO

/** A current GL context with a [w] by [h] picture to draw into. */
class Headless(val w: Int, val h: Int) {
    val gl: Gl = LwjglGl()
    /** The framebuffer the renderer draws onto; plays the part of the screen. */
    val target: Int

    init {
        // Mesa reads EGL_PLATFORM=surfaceless (set by the Gradle run task) and gives a display that needs no window
        val display = eglGetDisplay(0L /* EGL_DEFAULT_DISPLAY */)
        check(display != EGL_NO_DISPLAY) { "no EGL display (is Mesa installed, and EGL_PLATFORM=surfaceless set?)" }
        MemoryStack.stackPush().use { st ->
            val maj = st.mallocInt(1); val min = st.mallocInt(1)
            check(eglInitialize(display, maj, min)) { "eglInitialize failed" }
            EGL.createDisplayCapabilities(display, maj[0], min[0])
            eglBindAPI(EGL_OPENGL_ES_API)
            val cfgs = st.mallocPointer(1); val n = st.mallocInt(1)
            val attrs = st.ints(0x3040 /* EGL_RENDERABLE_TYPE */, 0x40 /* EGL_OPENGL_ES3_BIT */, EGL_SURFACE_TYPE, EGL_PBUFFER_BIT,
                EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8, EGL_DEPTH_SIZE, 24, EGL_NONE)
            check(eglChooseConfig(display, attrs, cfgs, n) && n[0] > 0) { "no ES3 EGL config" }
            val ctx = eglCreateContext(display, cfgs[0], EGL_NO_CONTEXT, st.ints(0x3098 /* EGL_CONTEXT_CLIENT_VERSION */, 3, EGL_NONE))
            check(ctx != EGL_NO_CONTEXT) { "could not create an ES3 context" }
            check(eglMakeCurrent(display, EGL_NO_SURFACE, EGL_NO_SURFACE, ctx)) { "eglMakeCurrent failed" }
        }
        GLES.createCapabilities()
        val picture = GLES30.glGenTextures(); GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, picture); GLES30.glTexStorage2D(GLES30.GL_TEXTURE_2D, 1, GLES30.GL_RGBA8, w, h)
        target = GLES30.glGenFramebuffers(); GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target)
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, picture, 0)
    }

    /** Reads the frame back: four bytes a pixel (RGBA), bottom row first. */
    private fun read(): ByteBuffer {
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, target)
        val px = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        GLES30.glReadPixels(0, 0, w, h, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, px); return px
    }

    /** Writes the frame to [file] as a PNG. */
    fun save(file: File) {
        val px = read()
        val img = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until h) for (x in 0 until w) {
            val i = ((h - 1 - y) * w + x) * 4
            img.setRGB(x, y, ((px[i].toInt() and 255) shl 16) or ((px[i + 1].toInt() and 255) shl 8) or (px[i + 2].toInt() and 255))
        }
        file.absoluteFile.parentFile?.mkdirs()
        ImageIO.write(img, "png", file)
    }
}
