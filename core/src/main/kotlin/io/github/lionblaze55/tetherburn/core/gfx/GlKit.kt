/*
 * Small helpers over [Gl]: shader programs, meshes and textures on the GPU.
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.util.V3
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Memory OpenGL can read. */
fun directBytes(n: Int): ByteBuffer = ByteBuffer.allocateDirect(n).order(ByteOrder.nativeOrder())
fun directBytes(a: FloatArray): ByteBuffer = directBytes(a.size * 4).also { it.asFloatBuffer().put(a) }

/** A compiled pair of shaders from resources/shaders. Setting a uniform the shader doesn't have does nothing. */
class Program(private val gl: Gl, vertex: String, fragment: String) {
    private val id = gl.createProgram()
    private val places = HashMap<String, Int>()

    init {
        val parts = listOf(Gl.VERTEX_SHADER to vertex, Gl.FRAGMENT_SHADER to fragment).map { (type, file) ->
            val s = gl.createShader(type); gl.shaderSource(s, source(file)); gl.compileShader(s)
            if (!gl.getShaderCompiled(s)) error("$file: ${gl.getShaderInfoLog(s)}")
            gl.attachShader(id, s); s
        }
        gl.linkProgram(id); if (!gl.getProgramLinked(id)) error("$vertex and $fragment: ${gl.getProgramInfoLog(id)}")
        parts.forEach(gl::deleteShader)
        use(); set("uDecal", 0); set("uC", 0); set("uN", 1); set("uD", 2); set("uSh", SHADOW_UNIT)
    }

    fun use() = gl.useProgram(id)
    private inline fun at(name: String, f: (Int) -> Unit) { val l = places.getOrPut(name) { gl.getUniformLocation(id, name) }; if (l >= 0) f(l) }
    fun set(name: String, v: Int) = at(name) { gl.uniform1i(it, v) }
    fun set(name: String, v: Double) = at(name) { gl.uniform1f(it, v.toFloat()) }
    fun set(name: String, x: Double, y: Double) = at(name) { gl.uniform2f(it, x.toFloat(), y.toFloat()) }
    fun set(name: String, v: V3) = at(name) { gl.uniform3f(it, v.x.toFloat(), v.y.toFloat(), v.z.toFloat()) }
    fun set(name: String, x: Double, y: Double, z: Double, w: Double) = at(name) { gl.uniform4f(it, x.toFloat(), y.toFloat(), z.toFloat(), w.toFloat()) }
    fun set(name: String, m: Mat4) = at(name) { gl.uniformMatrix4fv(it, m.m) }
    /** Fills an array of vec4. */
    fun setAll(name: String, v: FloatArray) = at(name) { gl.uniform4fv(it, v.size / 4, v) }

    companion object {
        /** The texture unit the shadow map stays on. */
        const val SHADOW_UNIT = 3
        private fun read(file: String) = Program::class.java.getResource("/shaders/$file")!!.readText()
        private fun source(file: String) = "#version 300 es\nprecision highp float;\nprecision highp int;\n" + read(file).replace("#include common", read("common.glsl"))
    }
}

/** One part of a vertex: [size] numbers of [type], [offset] bytes in. Bytes are read as fractions of 1. */
class Attribute(val place: Int, val size: Int, val type: Int, val offset: Int)

/** Triangles on the GPU, [count] corners of [stride] bytes. */
class GpuMesh(private val gl: Gl, val count: Int, private val stride: Int, layout: List<Attribute>, data: ByteBuffer?) {
    private val array = gl.genVertexArray()
    private val buffer = gl.genBuffer()

    init {
        gl.bindVertexArray(array); gl.bindBuffer(Gl.ARRAY_BUFFER, buffer); gl.bufferData(Gl.ARRAY_BUFFER, count * stride, data, if (data == null) Gl.DYNAMIC_DRAW else Gl.STATIC_DRAW)
        for (a in layout) { gl.enableVertexAttribArray(a.place); gl.vertexAttribPointer(a.place, a.size, a.type, a.type != Gl.FLOAT, stride, a.offset) }
        gl.bindVertexArray(0)
    }

    fun draw(n: Int = count) { gl.bindVertexArray(array); gl.drawArrays(Gl.TRIANGLES, 0, n); gl.bindVertexArray(0) }
    /** Replaces the first [n] corners. */
    fun update(data: ByteBuffer, n: Int) { gl.bindBuffer(Gl.ARRAY_BUFFER, buffer); gl.bufferSubData(Gl.ARRAY_BUFFER, 0, n * stride, data) }
    fun delete() { gl.deleteVertexArray(array); gl.deleteBuffer(buffer) }
}

/** Keeps the last [size] things made, by key, and throws the oldest away with [drop]. */
class Cache<K, V>(private val size: Int, private val drop: (V) -> Unit) {
    private val kept = LinkedHashMap<K, V>()
    fun get(key: K, make: () -> V): V = kept.getOrPut(key) {
        if (kept.size >= size) { val old = kept.keys.first(); drop(kept.remove(old)!!) }
        make()
    }
}
