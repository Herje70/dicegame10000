package com.example.dicegame10000

import kotlin.random.Random

/**
 * Ergebnis der Auswertung eines Würfelwurfs in 10.000.
 */
data class DiceEvaluation(
    val score: Int,
    val scoringDiceCount: Int,
    val scoringIndices: Set<Int>,
    val description: String,
    val isFarkle: Boolean,
    val isHotDice: Boolean
)

object DiceRules {

    /**
     * Würfelt [count] W6-Würfel (Werte von 1 bis 6).
     */
    fun rollDice(count: Int): List<Int> {
        require(count in 1..6) { "Würfelanzahl muss zwischen 1 und 6 liegen" }
        return List(count) { Random.nextInt(1, 7) }
    }

    /**
     * Wertet eine Liste von Würfelergebnissen nach den Regeln von 10.000 aus.
     */
    fun evaluateRoll(dice: List<Int>): DiceEvaluation {
        if (dice.isEmpty()) {
            return DiceEvaluation(
                score = 0,
                scoringDiceCount = 0,
                scoringIndices = emptySet(),
                description = "Keine Würfel",
                isFarkle = true,
                isHotDice = false
            )
        }

        // Große Straße: 1, 2, 3, 4, 5, 6
        if (dice.size == 6 && dice.sorted() == listOf(1, 2, 3, 4, 5, 6)) {
            return DiceEvaluation(
                score = 5000,
                scoringDiceCount = 6,
                scoringIndices = dice.indices.toSet(),
                description = "Straße (1-6) - 5.000 Pkt",
                isFarkle = false,
                isHotDice = true
            )
        }

        val counts = IntArray(7)
        for (d in dice) {
            if (d in 1..6) counts[d]++
        }

        var totalScore = 0
        val scoringIndices = mutableSetOf<Int>()
        val parts = mutableListOf<String>()

        // 1. Mehrlinge (Drillinge, Vierlinge, Fünflinge, Sechslinge)
        for (v in 1..6) {
            val count = counts[v]
            if (count >= 3) {
                val base = if (v == 1) 1000 else v * 100
                val multiplier = count - 2 // 3x -> 1, 4x -> 2, 5x -> 3, 6x -> 4
                val tripletScore = base * multiplier
                totalScore += tripletScore

                // Alle Würfel mit diesem Wert als zählend markieren
                dice.forEachIndexed { index, dieValue ->
                    if (dieValue == v) scoringIndices.add(index)
                }

                val prefix = when (count) {
                    3 -> "Drilling"
                    4 -> "Vierling"
                    5 -> "Fünfling"
                    6 -> "Sechsling"
                    else -> "${count}er"
                }
                parts.add("$prefix ${v}er ($tripletScore Pkt)")
            }
        }

        // 2. Einzelne 1er (100 Pkt), falls kein Mehrling
        if (counts[1] in 1..2) {
            val singleOneScore = counts[1] * 100
            totalScore += singleOneScore
            dice.forEachIndexed { index, dieValue ->
                if (dieValue == 1) scoringIndices.add(index)
            }
            parts.add("${counts[1]}x Eins ($singleOneScore Pkt)")
        }

        // 3. Einzelne 5er (50 Pkt), falls kein Mehrling
        if (counts[5] in 1..2) {
            val singleFiveScore = counts[5] * 50
            totalScore += singleFiveScore
            dice.forEachIndexed { index, dieValue ->
                if (dieValue == 5) scoringIndices.add(index)
            }
            parts.add("${counts[5]}x Fünf ($singleFiveScore Pkt)")
        }

        val isFarkle = totalScore == 0
        val scoringCount = scoringIndices.size
        val isHotDice = !isFarkle && scoringCount == dice.size

        val description = when {
            isFarkle -> "Nullrunde (Keine Punkte)"
            else -> parts.joinToString(", ")
        }

        return DiceEvaluation(
            score = totalScore,
            scoringDiceCount = scoringCount,
            scoringIndices = scoringIndices,
            description = description,
            isFarkle = isFarkle,
            isHotDice = isHotDice
        )
    }

    /**
     * KI-Entscheidung: Soll der virtuelle Spieler sichern (Bank) oder weiter würfeln?
     */
    fun shouldBank(
        currentScore: Int,
        turnTotal: Int,
        remainingDice: Int,
        targetScore: Int
    ): Boolean {
        // 1. Wenn die Runde zum Gesamtsieg reicht, sofort sichern!
        if (currentScore + turnTotal >= targetScore) return true

        // 2. "Frei gewürfelt" (Hot Dice): Alle 6 Würfel wieder verfügbar -> weiterwürfeln außer ab 1.500 Pkt
        if (remainingDice == 0 || remainingDice == 6) {
            return turnTotal >= 1500
        }

        // 3. Risikobewertung: Menschliches, vernünftiges Absichern
        return when (remainingDice) {
            1 -> turnTotal >= 200  // 67% Nullrunden-Risiko
            2 -> turnTotal >= 300  // 44% Nullrunden-Risiko
            3 -> turnTotal >= 350  // 28% Nullrunden-Risiko
            4 -> turnTotal >= 400  // 16% Nullrunden-Risiko
            else -> turnTotal >= 500
        }
    }
}
