package com.audiofy.app.data.local

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * The hand-written 3→4 migration must create exactly what Room expects for v4, or upgrading
 * users would crash on launch (Room validates the schema). Compared against the exported 4.json.
 */
class MigrationSchemaTest {

    @Test
    fun `migration 3 to 4 matches the exported v4 schema`() {
        val schema = File("schemas/com.audiofy.app.data.local.AudiofyDatabase/4.json")
        val root = Json.parseToJsonElement(schema.readText()).jsonObject
        val entity = root["database"]!!.jsonObject["entities"]!!.jsonArray
            .map { it.jsonObject }
            .first { it["tableName"]!!.jsonPrimitive.content == "listen_events" }
        val expected = buildList {
            add(entity.sql("createSql"))
            (entity["indices"] as? JsonArray)?.forEach { add(it.jsonObject.sql("createSql")) }
        }
        assertEquals(expected, AudiofyDatabase.MIGRATION_3_4_SQL)
    }

    private fun JsonObject.sql(key: String) =
        this[key]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", "listen_events")
}
