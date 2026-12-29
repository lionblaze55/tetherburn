/*
 * Draws a frame in the game's inked comic look, in five steps:
 *
 *   1. depth from the sun, for shadows ([shadows])
 *   2. pods, scenery and sky into a picture that also keeps each pixel's normal and object number
 *   3. flames, dust and sparks on top ([fx])
 *   4. ink lines wherever depth, normals or object numbers jump, and the speed streaks
 *   5. edge smoothing, on the way to the screen
 *
 * RaceView.kt and Paddock.kt decide what is in the picture. Pods and pilots are drawn by [pods].
 */
package io.github.lionblaze55.tetherburn.core.gfx

import io.github.lionblaze55.tetherburn.core.gfx.world.Liquid
import io.github.lionblaze55.tetherburn.core.gfx.world.Scenery
import io.github.lionblaze55.tetherburn.core.gfx.world.Thing
import io.github.lionblaze55.tetherburn.core.gfx.world.WorldMesh
import io.github.lionblaze55.tetherburn.core.gfx.world.buildWorld
import io.github.lionblaze55.tetherburn.core.gfx.world.things
import io.github.lionblaze55.tetherburn.core.sim.Track
import io.github.lionblaze55.tetherburn.core.util.V3
import io.github.lionblaze55.tetherburn.core.util.round
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.tan

/** What the last step adds to the picture, each from 0 to 1. */
class Finish { var speed = 0.0; var tetherburn = 0.0; var hurt = 0.0 }

/** A mesh with the ball around it, to tell whether it is in sight. */
class Placed3D(val mesh: GpuMesh, val centre: V3, val radius: Double)

/** A course on the GPU. */
class LoadedWorld(val track: Track, val scenery: Scenery, val chunks: List<Placed3D>, val road: List<Placed3D>, val things: Map<Thing, GpuMesh>, val liquid: GpuMesh?)

class Renderer(val gl: Gl) {
    private val world = Program(gl, "world.vert", "world.frag")
    private val road = Program(gl, "road.vert", "road.frag")
    private val liquid = Program(gl, "world.vert", "liquid.frag")
    private val sky = Program(gl, "screen.vert", "sky.frag")
    private val depthOnly = Program(gl, "shadow.vert", "shadow.frag")
    private val ink = Program(gl, "screen.vert", "ink.frag")
    private val smooth = Program(gl, "screen.vert", "smooth.frag")
    val pods = PodRenderer(this)
    val fx = Effects(this)
    val finish = Finish()

    /** Off for the lowest quality setting. */
    var shadows = true
    /** Seconds, for everything that moves on its own. */
    var time = 0.0
    var loaded: LoadedWorld? = null; private set
    /** True while drawing depth from the sun. */
    var inShadow = false; private set

    // --- the camera ---
    var eye = V3.ZERO; private set
    var right = V3.X; private set
    var up = V3.Y; private set
    var forward = V3.Z; private set
    val viewProjection = Mat4()
    private val view = Mat4(); private val projection = Mat4()
    private var spread = 1.0; private var shift = 0.0

    // --- the pictures drawn into ---
    /** Size of the picture, which may be smaller than the screen. */
    var width = 2; private set
    var height = 2; private set
    private var colour = 0; private var normals = 0; private var depth = 0; private var inked = 0; private var sceneTarget = 0; private var inkTarget = 0
    private val shadowMap = gl.genTexture(); private val shadowTarget = gl.genFramebuffer()
    private val sun = Mat4(); private var shadowCentre = V3.ZERO; private var shadowReach = 0.0
    private val fullScreen = gl.genVertexArray()

    init {
        gl.enable(Gl.DEPTH_TEST)
        gl.bindTexture(Gl.TEXTURE_2D, shadowMap); gl.texStorage2D(Gl.TEXTURE_2D, 1, Gl.DEPTH_COMPONENT24, SHADOW_SIZE, SHADOW_SIZE); textureLook(Gl.LINEAR)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_COMPARE_MODE, Gl.COMPARE_REF_TO_TEXTURE); gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_COMPARE_FUNC, Gl.LEQUAL)
        gl.bindFramebuffer(Gl.FRAMEBUFFER, shadowTarget); gl.framebufferTexture2D(Gl.FRAMEBUFFER, Gl.DEPTH_ATTACHMENT, Gl.TEXTURE_2D, shadowMap, 0); gl.drawBuffers(Gl.NONE)
    }

    private fun textureLook(filter: Int) {
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_MIN_FILTER, filter); gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_MAG_FILTER, filter)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_WRAP_S, Gl.CLAMP_TO_EDGE); gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_WRAP_T, Gl.CLAMP_TO_EDGE)
    }

    /** Sets the size of the picture. It is stretched over the screen at the end. */
    fun resize(w: Int, h: Int) {
        if (w == width && h == height && sceneTarget != 0) return
        width = max(2, w); height = max(2, h)
        if (sceneTarget != 0) { for (t in intArrayOf(colour, normals, depth, inked)) gl.deleteTexture(t); gl.deleteFramebuffer(sceneTarget); gl.deleteFramebuffer(inkTarget) }
        fun texture(format: Int, filter: Int): Int { val t = gl.genTexture(); gl.bindTexture(Gl.TEXTURE_2D, t); gl.texStorage2D(Gl.TEXTURE_2D, 1, format, width, height); textureLook(filter); return t }
        colour = texture(Gl.RGBA8, Gl.LINEAR); normals = texture(Gl.RGBA8, Gl.NEAREST); depth = texture(Gl.DEPTH_COMPONENT24, Gl.NEAREST); inked = texture(Gl.RGBA8, Gl.LINEAR)
        sceneTarget = gl.genFramebuffer(); gl.bindFramebuffer(Gl.FRAMEBUFFER, sceneTarget)
        for ((place, t) in listOf(Gl.COLOR_ATTACHMENT0 to colour, Gl.COLOR_ATTACHMENT1 to normals, Gl.DEPTH_ATTACHMENT to depth)) gl.framebufferTexture2D(Gl.FRAMEBUFFER, place, Gl.TEXTURE_2D, t, 0)
        gl.drawBuffers(Gl.COLOR_ATTACHMENT0, Gl.COLOR_ATTACHMENT1)
        inkTarget = gl.genFramebuffer(); gl.bindFramebuffer(Gl.FRAMEBUFFER, inkTarget); gl.framebufferTexture2D(Gl.FRAMEBUFFER, Gl.COLOR_ATTACHMENT0, Gl.TEXTURE_2D, inked, 0)
    }

    // --- loading ---

    fun upload(m: WorldMesh) = GpuMesh(gl, m.count, WorldMesh.STRIDE, WORLD_LAYOUT, m.data)

    fun loadWorld(track: Track, detail: Int) {
        freeWorld(); val w = buildWorld(track, detail)
        val sea = w.scenery.liquid?.let { WorldMesh().apply { val s = 5200.0; val y = w.liquidY; val p = listOf(V3(-s, y, -s), V3(-s, y, s), V3(s, y, s), V3(s, y, -s)); for (i in intArrayOf(0, 1, 2, 0, 2, 3)) vertex(p[i], V3.Y) } }
        loaded = LoadedWorld(
            track, w.scenery,
            w.chunks.map { val lo = V3(it.lo[0], it.lo[1], it.lo[2]); val hi = V3(it.hi[0], it.hi[1], it.hi[2]); Placed3D(upload(it), (lo + hi) * 0.5, (hi - lo).length / 2) },
            w.road.map { Placed3D(GpuMesh(gl, it.data.size / 10, 40, ROAD_LAYOUT, directBytes(it.data)), it.centre, it.radius) },
            things(w.scenery).mapValues { upload(it.value) }, sea?.let(::upload),
        )
    }

    fun freeWorld() { val w = loaded ?: return; for (p in w.chunks + w.road) p.mesh.delete(); w.things.values.forEach { it.delete() }; w.liquid?.delete(); loaded = null }

    // --- the camera ---

    /** [fov] is top to bottom, in radians. [shift] moves the picture sideways to make room for a menu. */
    fun camera(eye: V3, target: V3, up: V3, fov: Double, near: Double = 0.4, far: Double = 5200.0, shift: Double = 0.0, shiftY: Double = 0.0) {
        this.eye = eye; view.look(eye, target, up); projection.perspective(fov, width.toDouble() / height, near, far, shift); projection.m[9] = shiftY.toFloat(); viewProjection.product(projection, view)
        forward = (target - eye).norm(); right = (forward cross up).norm(); this.up = right cross forward; spread = tan(fov / 2); this.shift = shift
    }

    /** Where [p] is on the screen, from 0 to 1 across and down, or null if it is behind the camera. */
    fun project(p: V3): Pair<Double, Double>? { val w = viewProjection.depth(p); if (w <= 0.1) return null; val q = viewProjection.transform(p); return q.x / w * 0.5 + 0.5 to 0.5 - q.y / w * 0.5 }

    /** Whether any of a ball might be in sight. */
    fun visible(c: V3, r: Double): Boolean {
        val d = c - eye; val z = d dot forward; if (z < -r) return false
        val edge = z * spread + r * 1.3; return abs(d dot up) <= edge && abs(d dot right) <= edge * width / height * (1 + abs(shift)) + r
    }

    // --- step 1: shadows ---

    /** Draws depth for everything [draw] draws within [half] metres of [centre]. */
    fun shadows(s: Scenery, centre: V3, half: Double, draw: () -> Unit) {
        if (!shadows) return
        // move in whole texels, so shadow edges don't crawl
        val v = Mat4().look(centre.mad(s.sunDir, 320.0), centre, if (abs(s.sunDir.y) > 0.95) V3.Z else V3.Y); val texel = 2 * half / SHADOW_SIZE
        for (i in 12..13) v.m[i] = (round(v.m[i] / texel) * texel).toFloat()
        val flat = Mat4(); flat.m[0] = (1 / half).toFloat(); flat.m[5] = (1 / half).toFloat(); flat.m[10] = -2f / 680; flat.m[14] = -720f / 680; sun.product(flat, v)
        bind(Program.SHADOW_UNIT, 0); gl.bindFramebuffer(Gl.FRAMEBUFFER, shadowTarget); gl.viewport(0, 0, SHADOW_SIZE, SHADOW_SIZE); gl.clear(Gl.DEPTH_BUFFER_BIT)
        depthOnly.use(); depthOnly.set("uVP", sun); gl.enable(Gl.POLYGON_OFFSET_FILL); gl.polygonOffset(1.2f, 2f); inShadow = true; shadowCentre = centre; shadowReach = half * 1.5
        draw()
        inShadow = false; gl.disable(Gl.POLYGON_OFFSET_FILL)
    }

    /** The course's own shadows. */
    fun shadowWorld() { depthOnly.set("uM", STILL); val w = loaded!!; for (p in w.chunks + w.road) if (hypot(p.centre.x - shadowCentre.x, p.centre.z - shadowCentre.z) <= shadowReach + p.radius) p.mesh.draw() }
    fun shadowOf(mesh: GpuMesh, m: Mat4) { depthOnly.set("uM", m); mesh.draw() }

    // --- step 2: the scene ---

    fun begin(s: Scenery) {
        gl.bindFramebuffer(Gl.FRAMEBUFFER, sceneTarget); gl.viewport(0, 0, width, height)
        gl.clearColor(s.horizon.x.toFloat(), s.horizon.y.toFloat(), s.horizon.z.toFloat(), 1f); gl.clear(Gl.COLOR_BUFFER_BIT or Gl.DEPTH_BUFFER_BIT); bind(Program.SHADOW_UNIT, shadowMap)
    }
    private fun bind(unit: Int, texture: Int) { gl.activeTexture(Gl.TEXTURE0 + unit); gl.bindTexture(Gl.TEXTURE_2D, texture) }

    /** Starts [p] with the light and fog of [s]. */
    fun light(p: Program, s: Scenery) {
        p.use(); p.set("uVP", viewProjection); p.set("uCam", eye); p.set("uSun", s.sunDir); p.set("uSunC", s.sun); p.set("uShade", s.shade); p.set("uZen", s.zenith); p.set("uMid", s.middle); p.set("uHor", s.horizon)
        p.set("uInk", s.ink); p.set("uFog", s.fog); p.set("uTime", time); p.set("uShOn", if (shadows) 1.0 else 0.0); p.set("uSM", sun)
    }

    fun beginThings(s: Scenery) { light(world, s); world.set("uWall2", s.wall2); world.set("uGround2", s.ground2); world.set("uM", STILL); world.set("uTint", 0.0, 0.0, 0.0, 0.0); world.set("uIdOff", 0.0) }
    /** Draws one loose thing where [m] puts it. [number] sets it apart from its neighbours for the ink lines. */
    fun thing(mesh: GpuMesh, m: Mat4 = STILL, number: Int = 0) { if (inShadow) { shadowOf(mesh, m); return }; world.set("uM", m); world.set("uIdOff", number / 255.0); mesh.draw() }

    fun drawWorld() {
        val w = loaded!!; val s = w.scenery; beginThings(s)
        for (p in w.chunks) if ((p.centre - eye).length - p.radius <= 2.2 / s.fog && visible(p.centre, p.radius)) p.mesh.draw()
        light(road, s); road.set("uRoad", s.road); road.set("uRoad2", s.road2); road.set("uCurbA", s.curb[0]); road.set("uCurbB", s.curb[1]); road.set("uWall", if (s.floating) s.metal else s.wall)
        road.set("uLen", w.track.length); road.set("uKind", if (s.planks) 2 else if (s.floating) 1 else 0)
        for (p in w.road) if (visible(p.centre, p.radius)) p.mesh.draw()
        val l = s.liquid
        if (l != null && w.liquid != null) {
            light(liquid, s); liquid.set("uM", Mat4().translate(eye.x, 0.0, eye.z)); liquid.set("uLa", l.colour); liquid.set("uLb", l.colour2)
            liquid.set("uLK", when (l.kind) { Liquid.Kind.WATER -> 0; Liquid.Kind.LAVA -> 1; Liquid.Kind.CLOUD -> 2 }); w.liquid.draw()
        }
    }

    fun drawSky(s: Scenery) {
        light(sky, s); gl.depthMask(false); gl.depthFunc(Gl.LEQUAL); sky.set("uZ", 0.9999999); sky.set("uInv", viewProjection.inverse())
        sky.set("uCloud", s.clouds); sky.set("uStars", s.stars); sky.set("uAurora", s.aurora); sky.set("uSunR", s.sunSize); sky.set("uSunCol", s.sunColour); sky.set("uFar", s.skylineColour); sky.set("uFarK", s.skyline)
        val where = FloatArray(8); val look = FloatArray(8)
        s.planets.forEachIndexed { i, p -> val c = p.colour; floatArrayOf(p.turn.toFloat(), p.up.toFloat(), p.size.toFloat(), 0f).copyInto(where, i * 4); floatArrayOf(c.x.toFloat(), c.y.toFloat(), c.z.toFloat(), if (p.ringed) 1f else 0f).copyInto(look, i * 4) }
        sky.setAll("uPl", where); sky.setAll("uPlC", look); coverScreen(); gl.depthFunc(Gl.LESS); gl.depthMask(true)
    }
    private fun coverScreen() { gl.bindVertexArray(fullScreen); gl.drawArrays(Gl.TRIANGLES, 0, 3); gl.bindVertexArray(0) }

    // --- steps 4 and 5 ---

    /** Inks the picture and puts it on the screen: [target] is the framebuffer, then the place on it. */
    fun finish(s: Scenery, target: Int, x: Int, y: Int, w: Int, h: Int) {
        gl.bindFramebuffer(Gl.FRAMEBUFFER, inkTarget); gl.disable(Gl.DEPTH_TEST); gl.depthMask(false); ink.use(); bind(0, colour); bind(1, normals); bind(2, depth)
        ink.set("uZ", 0.0); ink.set("uPx", 1.0 / width, 1.0 / height); ink.set("uB", projection.m[10].toDouble(), projection.m[14].toDouble()); ink.set("uInk", s.ink); ink.set("uW", max(0.9, min(height.toDouble(), width * 0.62) / 760))
        ink.set("uSpeed", finish.speed); ink.set("uTB", finish.tetherburn); ink.set("uHurt", finish.hurt); ink.set("uTime", time); ink.set("uAsp", width.toDouble() / height); coverScreen()
        gl.bindFramebuffer(Gl.FRAMEBUFFER, target); gl.viewport(x, y, w, h); smooth.use(); bind(2, 0); bind(1, 0); bind(0, inked); smooth.set("uZ", 0.0); smooth.set("uPx", 1.0 / width, 1.0 / height); coverScreen()
        bind(0, 0); gl.enable(Gl.DEPTH_TEST); gl.depthMask(true)
    }

    companion object {
        private const val SHADOW_SIZE = 2048
        /** A matrix that leaves things where they are. */
        val STILL = Mat4()
        private val WORLD_LAYOUT = listOf(Attribute(0, 3, Gl.FLOAT, 0), Attribute(1, 4, Gl.BYTE, 12), Attribute(2, 4, Gl.UNSIGNED_BYTE, 16), Attribute(3, 4, Gl.UNSIGNED_BYTE, 20))
        private val ROAD_LAYOUT = listOf(Attribute(0, 3, Gl.FLOAT, 0), Attribute(1, 3, Gl.FLOAT, 12), Attribute(2, 4, Gl.FLOAT, 24))
    }
}
