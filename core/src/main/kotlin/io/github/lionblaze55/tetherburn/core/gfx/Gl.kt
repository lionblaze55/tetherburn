/*
 * The OpenGL ES 3.0 calls the renderer uses, as an interface.
 *
 * The renderer (this package) is plain Kotlin and never calls Android directly. On a phone the
 * app passes an implementation backed by android.opengl.GLES30 (app/.../gl/AndroidGl.kt); the
 * desktop preview passes one backed by LWJGL (desktop/.../LwjglGl.kt). The calls mirror the C
 * API one for one, with object names as plain Ints, so the GL documentation applies as is:
 * https://registry.khronos.org/OpenGL-Refpages/es3.0/
 */
package io.github.lionblaze55.tetherburn.core.gfx

import java.nio.Buffer

/** OpenGL ES 3.0, the parts Tetherburn uses. See the file comment. */
interface Gl {
    // state
    fun viewport(x: Int, y: Int, w: Int, h: Int)
    fun clearColor(r: Float, g: Float, b: Float, a: Float)
    fun clear(mask: Int)
    fun enable(cap: Int)
    fun disable(cap: Int)
    fun blendFunc(src: Int, dst: Int)
    fun depthMask(on: Boolean)
    fun depthFunc(func: Int)
    /** Pushes depth back a little, so shadows don't speckle the surface that casts them. */
    fun polygonOffset(factor: Float, units: Float)
    fun getString(name: Int): String?

    // shaders and programs
    fun createShader(type: Int): Int
    fun shaderSource(shader: Int, src: String)
    fun compileShader(shader: Int)
    fun getShaderCompiled(shader: Int): Boolean
    fun getShaderInfoLog(shader: Int): String
    fun deleteShader(shader: Int)
    fun createProgram(): Int
    fun attachShader(program: Int, shader: Int)
    fun linkProgram(program: Int)
    fun getProgramLinked(program: Int): Boolean
    fun getProgramInfoLog(program: Int): String
    fun useProgram(program: Int)
    fun getUniformLocation(program: Int, name: String): Int
    fun uniform1i(loc: Int, v: Int)
    fun uniform1f(loc: Int, v: Float)
    fun uniform3f(loc: Int, a: Float, b: Float, c: Float)
    fun uniform4f(loc: Int, a: Float, b: Float, c: Float, d: Float)
    fun uniformMatrix4fv(loc: Int, m: FloatArray)
    fun uniform4fv(loc: Int, count: Int, v: FloatArray)
    fun uniform2f(loc: Int, a: Float, b: Float)

    // buffers and vertex arrays
    fun genBuffer(): Int
    fun bindBuffer(target: Int, buffer: Int)
    /** Uploads [size] bytes from [data] (positioned at 0). */
    fun bufferData(target: Int, size: Int, data: Buffer?, usage: Int)
    fun bufferSubData(target: Int, offset: Int, size: Int, data: Buffer)
    fun deleteBuffer(buffer: Int)
    fun genVertexArray(): Int
    fun bindVertexArray(vao: Int)
    fun deleteVertexArray(vao: Int)
    fun enableVertexAttribArray(index: Int)
    fun vertexAttribPointer(index: Int, size: Int, type: Int, normalized: Boolean, stride: Int, offset: Int)

    // drawing
    fun drawArrays(mode: Int, first: Int, count: Int)

    // textures
    fun genTexture(): Int
    fun bindTexture(target: Int, tex: Int)
    fun activeTexture(unit: Int)
    fun texImage2D(target: Int, level: Int, internalFormat: Int, w: Int, h: Int, format: Int, type: Int, data: Buffer?)
    /** Room for a texture that is drawn into. */
    fun texStorage2D(target: Int, levels: Int, internalFormat: Int, w: Int, h: Int)
    fun texParameteri(target: Int, pname: Int, value: Int)
    fun generateMipmap(target: Int)
    fun deleteTexture(tex: Int)

    // framebuffers
    fun genFramebuffer(): Int
    fun bindFramebuffer(target: Int, fb: Int)
    fun framebufferTexture2D(target: Int, attachment: Int, texTarget: Int, tex: Int, level: Int)
    fun drawBuffers(vararg buffers: Int)
    fun deleteFramebuffer(fb: Int)
    fun readPixels(x: Int, y: Int, w: Int, h: Int, format: Int, type: Int, out: Buffer)

    companion object {
        // the GL constants used, with their standard values
        const val DEPTH_BUFFER_BIT = 0x0100
        const val COLOR_BUFFER_BIT = 0x4000
        const val TRIANGLES = 0x0004
        const val ONE = 1
        const val ONE_MINUS_SRC_ALPHA = 0x0303
        const val DEPTH_TEST = 0x0B71
        const val BLEND = 0x0BE2
        const val LESS = 0x0201
        const val LEQUAL = 0x0203
        const val TEXTURE_2D = 0x0DE1
        const val POLYGON_OFFSET_FILL = 0x8037
        const val BYTE = 0x1400
        const val UNSIGNED_BYTE = 0x1401
        const val FLOAT = 0x1406
        const val RGBA = 0x1908
        const val RGBA8 = 0x8058
        const val RENDERER = 0x1F01
        const val VERSION = 0x1F02
        const val NEAREST = 0x2600
        const val LINEAR = 0x2601
        const val LINEAR_MIPMAP_LINEAR = 0x2703
        const val TEXTURE_MAG_FILTER = 0x2800
        const val TEXTURE_MIN_FILTER = 0x2801
        const val TEXTURE_WRAP_S = 0x2802
        const val TEXTURE_WRAP_T = 0x2803
        const val CLAMP_TO_EDGE = 0x812F
        const val TEXTURE0 = 0x84C0
        const val ARRAY_BUFFER = 0x8892
        const val STATIC_DRAW = 0x88E4
        const val DYNAMIC_DRAW = 0x88E8
        const val FRAGMENT_SHADER = 0x8B30
        const val VERTEX_SHADER = 0x8B31
        const val FRAMEBUFFER = 0x8D40
        const val COLOR_ATTACHMENT0 = 0x8CE0
        const val COLOR_ATTACHMENT1 = 0x8CE1
        const val DEPTH_ATTACHMENT = 0x8D00
        const val DEPTH_COMPONENT24 = 0x81A6
        const val NONE = 0
        const val TEXTURE_COMPARE_MODE = 0x884C
        const val TEXTURE_COMPARE_FUNC = 0x884D
        const val COMPARE_REF_TO_TEXTURE = 0x884E
    }
}
