/*
 * A pod's look as a line of text to send to a friend: paint, shape, decals and bolt-ons, but never parts.
 */
package io.github.lionblaze55.tetherburn.core.save

import io.github.lionblaze55.tetherburn.core.data.Build
import io.github.lionblaze55.tetherburn.core.data.Slot
import io.github.lionblaze55.tetherburn.core.data.TUNING
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import java.util.Base64

object ShareCode {
    private const val MARK = "TB2"
    /** Left out: the name, the parts, and how it is tuned. */
    private val PRIVATE = Slot.entries.map { it.key }.toSet() + TUNING.map { it.dial.key } + "name"

    fun of(b: Build) = MARK + Base64.getEncoder().encodeToString(JsonObject(b.toJson().filterKeys { it !in PRIVATE }).toString().toByteArray())

    /** [b] with the look in [code], or null if it isn't one. */
    fun apply(code: String, b: Build): Build? = runCatching {
        val s = code.filterNot { it.isWhitespace() }; require(s.startsWith(MARK) || s.startsWith("TB1"))
        val look = Json.parseToJsonElement(String(Base64.getDecoder().decode(s.drop(3)))).obj!!; buildFrom(JsonObject(b.toJson() + look.filterKeys { it !in PRIVATE }))
    }.getOrNull()
}
