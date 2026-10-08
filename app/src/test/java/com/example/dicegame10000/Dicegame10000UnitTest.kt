package com.example.dicegame10000

import org.junit.Assert.*
import org.junit.Test

class Dicegame10000UnitTest {

    @Test
    fun testTargetScoreIs10000() {
        assertEquals(10000, TARGET_SCORE)
    }

    @Test
    fun testPlayerScoreAccumulation() {
        val player = Player(name = "Alice", score = 0)
        assertEquals(0, player.score)

        player.score += 350
        assertEquals(350, player.score)

        player.score += 9700
        assertEquals(10050, player.score)
        assertTrue(player.score >= TARGET_SCORE)
    }

    @Test
    fun testPlayerRankingAndSorting() {
        val players = listOf(
            Player("Bob", score = 4500),
            Player("Alice", score = 10200),
            Player("Charlie", score = 7800)
        )

        val sorted = players.sortedByDescending { it.score }
        val results = sorted.mapIndexed { index, player ->
            PlayerResult(player.name, player.score, index + 1)
        }

        assertEquals("Alice", results[0].name)
        assertEquals(1, results[0].rank)
        assertEquals(10200, results[0].score)

        assertEquals("Charlie", results[1].name)
        assertEquals(2, results[1].rank)

        assertEquals("Bob", results[2].name)
        assertEquals(3, results[2].rank)
    }

    @Test
    fun testHistoryRecordSerializationFormat() {
        val record = GameRecord(
            id = "test-id-123",
            timestamp = 1700000000000L,
            playerResults = listOf(
                PlayerResult("Alice", 10000, 1),
                PlayerResult("Bob", 8500, 2)
            )
        )

        val resStr = record.playerResults.joinToString("###") { "${it.name},${it.score},${it.rank}" }
        val rawRecordStr = "${record.id};;;${record.timestamp};;;$resStr"

        assertEquals("test-id-123;;;1700000000000;;;Alice,10000,1###Bob,8500,2", rawRecordStr)

        // Verify deserialization parsing logic
        val parts = rawRecordStr.split(";;;")
        assertEquals("test-id-123", parts[0])
        assertEquals(1700000000000L, parts[1].toLong())

        val parsedResults = parts[2].split("###").map { res ->
            val rParts = res.split(",")
            PlayerResult(rParts[0], rParts[1].toInt(), rParts[2].toInt())
        }

        assertEquals(2, parsedResults.size)
        assertEquals("Alice", parsedResults[0].name)
        assertEquals(10000, parsedResults[0].score)
        assertEquals(1, parsedResults[0].rank)
    }

    @Test
    fun testHistoryPruningOlderThanOneYear() {
        val now = System.currentTimeMillis()
        val oneYearAgo = now - (365L * 24 * 60 * 60 * 1000)

        val recentRecord = GameRecord(timestamp = now, playerResults = emptyList())
        val oldRecord = GameRecord(timestamp = now - (400L * 24 * 60 * 60 * 1000), playerResults = emptyList())

        val history = listOf(recentRecord, oldRecord)
        val pruned = history.filter { it.timestamp >= oneYearAgo }

        assertEquals(1, pruned.size)
        assertEquals(recentRecord.id, pruned[0].id)
    }
}
