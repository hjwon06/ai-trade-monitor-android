package io.github.hjwon06.stockchart.core.ledger

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

class RuleChangesTest {
    private fun item(date: String, kind: String = "change", session: String = "am") =
        """{"date":"$date","session":"$session","kind":"$kind","title":"t $date","detail":["d"],"ref":"abc"}"""

    private fun json(vararg items: String) =
        """{"as_of":"X","book":"ai","source":"s","items":[${items.joinToString(",")}]}"""

    private val good = arrayOf(
        item("2026-10-01", "start"),
        item("2026-10-06", session = "pm"),
        item("2026-10-08"),
        item("2026-10-29"),
        item("2026-11-27"),
    )

    private fun message(text: String): String =
        assertThrows(IllegalArgumentException::class.java) { RuleChanges.parse(text) }.message!!

    @Test
    fun realAssetParses() {
        val log = RuleChanges.parse(File("../app/src/main/assets/ledger/rule_changes.json").readText())
        assertEquals(listOf("start", "change", "change", "change", "change"), log.items.map { it.kind })
        assertEquals(
            listOf("2026-10-01", "2026-10-06", "2026-10-08", "2026-10-29", "2026-11-27"),
            log.items.map { it.date },
        )
        assertEquals("pm", log.items[1].session)
        assertEquals("ai", log.book)
    }

    @Test
    fun unknownKindNamesFileAndField() {
        val msg = message(json(*good.copyOf().also { it[2] = item("2026-10-08", kind = "fix") }))
        assertTrue("rule_changes.json" in msg && "items[2].kind" in msg, msg)
    }

    @Test
    fun unknownSessionNamesField() {
        val msg = message(json(*good.copyOf().also { it[1] = item("2026-10-06", session = "noon") }))
        assertTrue("items[1].session" in msg, msg)
    }

    @Test
    fun badDateShapeNamesField() {
        for (bad in listOf("2026-10-8", "20261008", "2026-13-08")) {
            val msg = message(json(*good.copyOf().also { it[2] = item(bad) }))
            assertTrue("rule_changes.json" in msg && "items[2].date" in msg, "$bad: $msg")
        }
    }

    @Test
    fun reversedOrderNamesField() {
        val msg = message(json(*good.copyOf().also { it[3] = item("2026-10-07") }))
        assertTrue("items[3].date" in msg && "오래된 순" in msg, msg)
    }

    @Test
    fun wrongCountOrStartCountIsRejected() {
        assertTrue("rule_changes.json.items" in message(json(*good.copyOfRange(0, 4))))
        val twoStarts = good.copyOf().also { it[4] = item("2026-11-27", kind = "start") }
        assertTrue("kind" in message(json(*twoStarts)))
    }

    @Test
    fun missingFieldNamesFileAndIndex() {
        val msg = message(json(*good).replace(""""ref":"abc"""", """"x":1""").replaceFirst(""""x":1""", """"ref":"abc""""))
        assertTrue("rule_changes.json" in msg && "ref" in msg, msg)
    }
}
