package dz.kherja.app.v2

import androidx.sqlite.db.SupportSQLiteDatabase
import dz.kherja.app.data.local.ALL_MIGRATIONS
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.lang.reflect.Proxy
import java.sql.Connection
import java.sql.DriverManager

/**
 * Owner safeguard: the v1.1 upgrade must keep local data. Runs EVERY Room migration (1→2→3) with real SQLite
 * (sqlite-jdbc, JVM — no emulator here) on a version-1 database holding a pending sync record, then checks
 * that (a) the row survived and (b) every table now has exactly the columns Room expects for the current
 * version (app/schemas/…/3.json, exported by the Room compiler).
 * Version-1 tables are the four v1 entities (rides, parcels, notifications, sync records), whose definitions
 * did not change in 2 or 3 (MIGRATION_1_2 / 2_3 only ADD tables) — so their v1 DDL = their current DDL.
 */
class RoomMigrationTest {
    private val schemaDir = File(System.getProperty("bubu.roomSchemaDir") ?: "schemas")

    private fun schema(version: Int): JsonObject {
        val f = schemaDir.walkTopDown().first { it.name == "$version.json" }
        return Json.parseToJsonElement(f.readText()).jsonObject["database"]!!.jsonObject
    }

    private fun entities(db: JsonObject): Map<String, String> = (db["entities"] as JsonArray).associate { e ->
        val o = e.jsonObject
        val name = o["tableName"]!!.jsonPrimitive.content
        name to o["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", name)
    }

    private fun Connection.columns(table: String): List<String> =
        createStatement().executeQuery("PRAGMA table_info(`$table`)").use { rs -> buildList { while (rs.next()) add("${rs.getString("name")}:${rs.getString("type")}:${rs.getInt("notnull")}:${rs.getInt("pk")}") } }

    private fun Connection.asSupport(): SupportSQLiteDatabase = Proxy.newProxyInstance(
        SupportSQLiteDatabase::class.java.classLoader, arrayOf(SupportSQLiteDatabase::class.java)
    ) { _, m, args ->
        when (m.name) {
            "execSQL" -> { createStatement().use { it.execute(args!![0] as String) }; null }
            "getVersion" -> 0
            else -> throw UnsupportedOperationException("RoomMigrationTest proxy: ${m.name}")
        }
    } as SupportSQLiteDatabase

    @Test fun v1DatabaseMigratesToCurrentWithoutDataLoss() {
        val current = schema(3)
        val expected = entities(current)
        val v1Tables = listOf("stored_rides", "stored_parcels", "stored_notifications", "stored_sync_records")
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            v1Tables.forEach { t -> c.createStatement().use { it.execute(expected.getValue(t)) } }
            // one pending sync record with dummy values for every NOT NULL column
            val cols = c.columns("stored_sync_records").map { it.split(":") }
            val names = cols.joinToString(",") { "`${it[0]}`" }
            val values = cols.joinToString(",") { if (it[1] == "INTEGER" || it[1] == "REAL") "0" else "'v1-${it[0]}'" }
            c.createStatement().use { it.execute("INSERT INTO stored_sync_records ($names) VALUES ($values)") }

            ALL_MIGRATIONS.sortedBy { it.startVersion }.forEach { it.migrate(c.asSupport()) }
            assertEquals(3, ALL_MIGRATIONS.maxOf { it.endVersion })

            // (a) data kept
            c.createStatement().executeQuery("SELECT COUNT(*) FROM stored_sync_records").use { rs -> rs.next(); assertEquals(1, rs.getInt(1)) }
            // (b) schema equals a fresh current-version database
            DriverManager.getConnection("jdbc:sqlite::memory:").use { fresh ->
                expected.values.forEach { ddl -> fresh.createStatement().use { it.execute(ddl) } }
                expected.keys.forEach { t -> assertEquals("table $t", fresh.columns(t), c.columns(t)) }
            }
            assertTrue(c.columns("stored_pin_confirmations").any { it.startsWith("pinCipher:") })
        }
    }

    @Test fun migrationsFormAnUnbrokenChain() {
        val sorted = ALL_MIGRATIONS.sortedBy { it.startVersion }
        sorted.zipWithNext().forEach { (a, b) -> assertEquals(a.endVersion, b.startVersion) }
        assertEquals(1, sorted.first().startVersion)
        assertEquals(schema(3)["version"]!!.jsonPrimitive.content.toInt(), sorted.last().endVersion)
    }
}
