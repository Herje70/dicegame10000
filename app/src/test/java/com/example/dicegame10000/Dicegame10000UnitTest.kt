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

    @Test
    fun testVirtualPlayerCreationAndDefaults() {
        val human = Player(name = "Max")
        assertFalse(human.isVirtual)

        val bot = Player(name = "Fritz 🤖", isVirtual = true)
        assertTrue(bot.isVirtual)
        assertEquals("Fritz 🤖", bot.name)
        assertEquals(0, bot.score)
    }

    @Test
    fun testGenerateBotName() {
        val emptyList = emptyList<Player>()
        assertEquals("Fritz 🤖", generateBotName(emptyList))

        val oneBotList = listOf(Player("Fritz 🤖", isVirtual = true))
        assertEquals("Fritz 2 🤖", generateBotName(oneBotList))

        val twoBotsList = listOf(
            Player("Fritz 🤖", isVirtual = true),
            Player("Fritz 2 🤖", isVirtual = true)
        )
        assertEquals("Fritz 3 🤖", generateBotName(twoBotsList))
    }

    @Test
    fun testDiceRulesRollDice() {
        val dice = DiceRules.rollDice(6)
        assertEquals(6, dice.size)
        assertTrue(dice.all { it in 1..6 })

        val twoDice = DiceRules.rollDice(2)
        assertEquals(2, twoDice.size)
        assertTrue(twoDice.all { it in 1..6 })
    }

    @Test
    fun testDiceRulesEvaluateRollStraight() {
        val straight = listOf(1, 2, 3, 4, 5, 6)
        val eval = DiceRules.evaluateRoll(straight)
        assertEquals(5000, eval.score)
        assertEquals(6, eval.scoringDiceCount)
        assertTrue(eval.isHotDice)
        assertFalse(eval.isFarkle)
    }

    @Test
    fun testDiceRulesEvaluateRollTripletsAndSingles() {
        // 3x 1 (1000) + 1x 5 (50) + 2x unscoring (2, 3)
        val roll1 = listOf(1, 1, 1, 5, 2, 3)
        val eval1 = DiceRules.evaluateRoll(roll1)
        assertEquals(1050, eval1.score)
        assertEquals(4, eval1.scoringDiceCount)
        assertFalse(eval1.isFarkle)
        assertFalse(eval1.isHotDice)

        // 4x 1 = 2000 Pkt
        val roll2 = listOf(1, 1, 1, 1, 2, 3)
        val eval2 = DiceRules.evaluateRoll(roll2)
        assertEquals(2000, eval2.score)
        assertEquals(4, eval2.scoringDiceCount)

        // 3x 6 = 600 Pkt
        val roll3 = listOf(6, 6, 6, 2, 3, 4)
        val eval3 = DiceRules.evaluateRoll(roll3)
        assertEquals(600, eval3.score)
        assertEquals(3, eval3.scoringDiceCount)

        // Single 1 + Single 5 (keine Straße, da 2 doppelt)
        val roll4 = listOf(1, 5, 2, 2, 4, 6)
        val eval4 = DiceRules.evaluateRoll(roll4)
        assertEquals(150, eval4.score)
        assertEquals(2, eval4.scoringDiceCount)
    }

    @Test
    fun testDiceRulesEvaluateRollFarkle() {
        val farkleRoll = listOf(2, 2, 3, 4, 6, 6)
        val eval = DiceRules.evaluateRoll(farkleRoll)
        assertEquals(0, eval.score)
        assertEquals(0, eval.scoringDiceCount)
        assertTrue(eval.isFarkle)
        assertFalse(eval.isHotDice)
    }

    @Test
    fun testDiceRulesEvaluateRollHotDice() {
        // 3x 1 (1000) + 3x 5 (500) = 1500 Pkt with all 6 dice
        val hotRoll = listOf(1, 1, 1, 5, 5, 5)
        val eval = DiceRules.evaluateRoll(hotRoll)
        assertEquals(1500, eval.score)
        assertEquals(6, eval.scoringDiceCount)
        assertTrue(eval.isHotDice)
        assertFalse(eval.isFarkle)
    }

    @Test
    fun testDiceRulesShouldBankDecisions() {
        // Immediate win
        assertTrue(DiceRules.shouldBank(currentScore = 9500, turnTotal = 600, remainingDice = 3, targetScore = 10000))

        // Hot dice (0 remaining) -> should keep rolling unless absurdly high
        assertFalse(DiceRules.shouldBank(currentScore = 2000, turnTotal = 500, remainingDice = 0, targetScore = 10000))

        // 1 die remaining with 300 pts -> bank! (high risk)
        assertTrue(DiceRules.shouldBank(currentScore = 2000, turnTotal = 300, remainingDice = 1, targetScore = 10000))

        // 3 dice remaining with only 200 pts -> continue
        assertFalse(DiceRules.shouldBank(currentScore = 2000, turnTotal = 200, remainingDice = 3, targetScore = 10000))
    }
}
