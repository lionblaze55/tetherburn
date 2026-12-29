/*
 * Pods and pilots as JSON, for saves, backups and rooms. The names match the ones Tetherburn has
 * always used, so old backups still load. Reading never fails: anything missing or wrong is left at
 * its usual setting.
 */
package io.github.lionblaze55.tetherburn.core.save

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Dial
import io.github.lionblaze55.tetherburn.core.data.Look
import io.github.lionblaze55.tetherburn.core.data.Paint
import io.github.lionblaze55.tetherburn.core.data.Pilot
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.Species
import io.github.lionblaze55.tetherburn.core.util.Colour
import io.github.lionblaze55.tetherburn.core.util.clamp
import io.github.lionblaze55.tetherburn.core.util.roundInt
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.put

// --- reading JSON that may be missing or of the wrong kind ---
val JsonElement?.obj get() = this as? JsonObject
val JsonElement?.list get() = this as? JsonArray ?: JsonArray(emptyList())
val JsonElement?.text get() = (this as? JsonPrimitive)?.takeIf { it.isString }?.content
val JsonElement?.num get() = (this as? JsonPrimitive)?.takeIf { !it.isString }?.doubleOrNull?.takeIf { it.isFinite() }
val JsonElement?.int get() = num?.let { roundInt(it) }
val JsonElement?.flag get() = (this as? JsonPrimitive)?.takeIf { !it.isString }?.booleanOrNull
private val JsonElement?.colour get() = text?.let { Colour.parse(it) }

fun Build.toJson() = buildJsonObject {
    val b = this@toJson
    put("name", b.name); put("number", b.number)
    for (s in Slot.entries) put(s.key, b[s])
    for (l in Look.entries) put(l.key, b[l])
    for (d in Dial.entries) put(d.key, b[d])
    for (p in Paint.entries) put(p.key, Colour.hex(b[p]))
    put("kSep", b.splitPaint); put("kPattern", b.cockpitPattern); put("under", b.underglow)
}

fun buildFrom(e: JsonElement?): Build {
    val o = e.obj ?: return Build()
    return Build(
        name = (o["name"].text ?: "First Pod").take(20), number = (o["number"].int ?: 7).coerceIn(0, 99),
        parts = Slot.entries.associateWith { s -> s.part(o[s.key].text).id },
        looks = Look.entries.associateWith { l -> o[l.key].text?.takeIf { l.has(it) } ?: l.usual },
        paints = Paint.entries.associateWith { p -> o[p.key].colour ?: p.usual },
        dials = Dial.entries.associateWith { d -> clamp(o[d.key].num ?: d.usual, d.lo, d.hi) },
        splitPaint = o["kSep"].flag ?: false, cockpitPattern = o["kPattern"].text?.takeIf { Look.PATTERN.has(it) } ?: "solid", underglow = o["under"].flag ?: false,
    )
}

fun Pilot.toJson() = buildJsonObject {
    put("name", name); put("species", species); put("skin", Colour.hex(skin)); put("eyes", Colour.hex(eyes)); put("hair", Colour.hex(hair))
    put("suit", Colour.hex(suit)); put("accent", Colour.hex(trim)); put("helmet", headgear); put("feature", feature); put("build", build)
}

fun pilotFrom(e: JsonElement?): Pilot {
    val o = e.obj ?: return Pilot(); val usual = Pilot(); val species = o["species"].text?.takeIf { id -> Species.ALL.any { it.id == id } } ?: usual.species
    return Pilot(
        name = o["name"].text?.take(16)?.ifEmpty { null } ?: usual.name, species = species,
        skin = o["skin"].colour ?: usual.skin, eyes = o["eyes"].colour ?: usual.eyes, hair = o["hair"].colour ?: Species.of(species).hair[0],
        suit = o["suit"].colour ?: usual.suit, trim = o["accent"].colour ?: usual.trim,
        headgear = o["helmet"].text?.takeIf { id -> Pilot.HEADGEAR.any { it.first == id } } ?: usual.headgear,
        feature = clamp(o["feature"].num ?: usual.feature, 0.0, 1.0), build = clamp(o["build"].num ?: usual.build, 0.0, 1.0),
    )
}
