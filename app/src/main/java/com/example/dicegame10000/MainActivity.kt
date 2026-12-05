package com.example.dicegame10000

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.edit
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
import com.example.dicegame10000.ui.theme.Dicegame10000Theme
import java.text.SimpleDateFormat
import java.util.*
import kotlinx.coroutines.delay

const val TARGET_SCORE = 1000

// Datenmodell für die Spieler
data class Player(val name: String, var score: Int = 0, val isVirtual: Boolean = false)

// Datenmodell für den Spielverlauf
data class GameRecord(
    val id: String = UUID.randomUUID().toString(),
    val timestamp: Long,
    val playerResults: List<PlayerResult>,
)

data class PlayerResult(val name: String, val score: Int, val rank: Int)

// Screens für die Navigation
enum class Screen { Setup, Game, GameOver, History }

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Dicegame10000Theme {
                Surface(
                    modifier = Modifier.fillMaxSize().systemBarsPadding(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    GameApp()
                }
            }
        }
    }
}

// Manager für die Speicherung des Spielverlaufs
class HistoryManager(context: Context) {
    private val prefs = context.getSharedPreferences("game_history", Context.MODE_PRIVATE)

    fun saveGame(players: List<Player>) {
        val sorted = players.sortedByDescending { it.score }
        val results = sorted.mapIndexed { index, player ->
            PlayerResult(player.name, player.score, index + 1)
        }
        val record = GameRecord(timestamp = System.currentTimeMillis(), playerResults = results)
        
        val history = getHistory().toMutableList()
        history.add(0, record)
        
        // Pruning: Nur Einträge der letzten 365 Tage behalten
        val oneYearAgo = System.currentTimeMillis() - (365L * 24 * 60 * 60 * 1000)
        val prunedHistory = history.filter { it.timestamp >= oneYearAgo }
        
        saveHistoryList(prunedHistory)
    }

    fun getHistory(): List<GameRecord> {
        val raw = prefs.getString("records", "") ?: ""
        if (raw.isEmpty()) return emptyList()
        
        // Einfaches Parsing (da wir kein GSON/Kotlinx nutzen wollen um Abhängigkeiten zu minimieren)
        return try {
            raw.split("|||").asSequence().filter { it.isNotBlank() }.map { recordStr ->
                val parts = recordStr.split(";;;")
                val timestamp = parts[1].toLong()
                val results = parts[2].split("###").map { resStr ->
                    val rParts = resStr.split(",")
                    PlayerResult(rParts[0], rParts[1].toInt(), rParts[2].toInt())
                }
                GameRecord(parts[0], timestamp, results)
            }.toList()
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun saveHistoryList(list: List<GameRecord>) {
        val raw = list.joinToString("|||") { record ->
            val resStr = record.playerResults.joinToString("###") { "${it.name},${it.score},${it.rank}" }
            "${record.id};;;${record.timestamp};;;$resStr"
        }
        prefs.edit(commit = false) {
            putString("records", raw)
        }
    }
    
    fun deleteHistory() {
        prefs.edit { clear() }
    }
}

fun generateBotName(existing: List<Player>): String {
    val base = "Fritz"
    if (existing.none { it.name == "$base 🤖" || it.name == base }) {
        return "$base 🤖"
    }
    var i = 2
    while (existing.any { it.name == "$base $i 🤖" || it.name == "$base $i" }) {
        i++
    }
    return "$base $i 🤖"
}

@Composable
fun GameApp() {
    val context = LocalContext.current
    val historyManager = remember { HistoryManager(context) }
    var currentScreen by remember { mutableStateOf(Screen.Setup) }
    val players = remember { mutableStateListOf<Player>() }
    val setupPlayers = remember { mutableStateListOf<Player>() }
    var targetScore by remember { mutableIntStateOf(1000) }
    var winningPlayer by remember { mutableStateOf<Player?>(null) }

    when (currentScreen) {
        Screen.Setup -> SetupScreen(
            players = setupPlayers,
            targetScore = targetScore,
            onTargetScoreChange = { targetScore = it },
            onStartGame = { selectedPlayers ->
                players.clear()
                players.addAll(selectedPlayers.map { it.copy(score = 0) })
                currentScreen = Screen.Game
            }
        ) { currentScreen = Screen.History }
        Screen.Game -> GameScreen(
            players = players,
            targetScore = targetScore,
            onGameOver = { winner ->
                winningPlayer = winner
                historyManager.saveGame(players)
                currentScreen = Screen.GameOver
            }
        ) { currentScreen = Screen.Setup }
        Screen.GameOver -> GameOverScreen(
            winner = winningPlayer,
            onRestartNew = {
                setupPlayers.clear()
                currentScreen = Screen.Setup
            },
            onRestartSame = {
                players.forEach { it.score = 0 }
                currentScreen = Screen.Game
            }
        )
        Screen.History -> HistoryScreen(
            historyManager = historyManager,
            onBack = { currentScreen = Screen.Setup }
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupScreen(
    players: MutableList<Player>,
    targetScore: Int,
    onTargetScoreChange: (Int) -> Unit,
    onStartGame: (List<Player>) -> Unit,
    onViewHistory: () -> Unit
) {
    var newName by remember { mutableStateOf("") }

    val trimmedName = newName.trim()
    val canAddHuman = trimmedName.isNotBlank() && players.size < 5 && players.none { it.name.equals(trimmedName, ignoreCase = true) }
    val canAddVirtual = players.size < 5 && (trimmedName.isBlank() || players.none { it.name.equals(trimmedName, ignoreCase = true) })

    fun addHumanPlayer() {
        if (canAddHuman) {
            players.add(Player(name = trimmedName, score = 0, isVirtual = false))
            newName = ""
        }
    }

    fun addVirtualPlayer() {
        if (canAddVirtual) {
            val botName = if (trimmedName.isNotBlank()) trimmedName else generateBotName(players)
            players.add(Player(name = botName, score = 0, isVirtual = true))
            newName = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = stringResource(id = R.string.app_name),
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 24.dp, bottom = 24.dp)
        )

        OutlinedTextField(
            value = newName,
            onValueChange = { newName = it },
            label = { Text("Spielername") },
            placeholder = { Text("Z. B. Max oder leer für Fritz") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { addHumanPlayer() })
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = { addHumanPlayer() },
                modifier = Modifier.weight(1f),
                enabled = canAddHuman
            ) {
                Icon(Icons.Default.PersonAdd, contentDescription = "Spieler hinzufügen")
                Spacer(modifier = Modifier.width(6.dp))
                Text("Spieler")
            }

            FilledTonalButton(
                onClick = { addVirtualPlayer() },
                modifier = Modifier.weight(1f),
                enabled = canAddVirtual
            ) {
                Icon(Icons.Default.SmartToy, contentDescription = "Virtueller Gegner")
                Spacer(modifier = Modifier.width(6.dp))
                Text("+ Fritz 🤖")
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Zielpunkte:",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf(1000, 5000, 10000).forEach { score ->
                    val labelText = when (score) {
                        10000 -> "10K"
                        5000 -> "5K"
                        else -> "1K"
                    }
                    FilterChip(
                        selected = (targetScore == score),
                        onClick = { onTargetScoreChange(score) },
                        label = { Text(labelText, maxLines = 1, fontSize = 13.sp) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "Spielerliste (${players.size}/5):",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.Start)
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            items(players) { player ->
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (player.isVirtual) {
                                Icon(
                                    Icons.Default.SmartToy,
                                    contentDescription = "Virtueller Gegner",
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(end = 12.dp)
                                )
                            } else {
                                Icon(
                                    Icons.Default.Person,
                                    contentDescription = "Spieler",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(end = 12.dp)
                                )
                            }
                            Column {
                                Text(
                                    text = player.name,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = FontWeight.Medium
                                )
                                if (player.isVirtual) {
                                    Text(
                                        text = "Virtueller Gegner",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        IconButton(onClick = { players.remove(player) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Löschen", tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }

        Row(modifier = Modifier.fillMaxWidth()) {
            OutlinedButton(
                onClick = onViewHistory,
                modifier = Modifier.weight(1f).padding(end = 4.dp)
            ) {
                Icon(Icons.Default.History, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Verlauf")
            }
            Button(
                onClick = { onStartGame(players) },
                modifier = Modifier.weight(1f).padding(start = 4.dp),
                enabled = players.isNotEmpty()
            ) {
                Text("Start")
            }
        }
    }
}

@Composable
fun GameScreen(
    players: List<Player>,
    targetScore: Int = TARGET_SCORE,
    onGameOver: (Player) -> Unit,
    onCancel: () -> Unit
) {
    var activePlayerIndex by remember { mutableIntStateOf(0) }
    val activePlayer = players[activePlayerIndex]

    var currentTurnScoreInput by remember { mutableStateOf("") }
    var turnTotalScore by remember { mutableIntStateOf(0) }
    
    // Status für virtuellen Spieler
    var botDice by remember { mutableStateOf<List<Int>>(emptyList()) }
    var botDiceEval by remember { mutableStateOf<DiceEvaluation?>(null) }
    var botStatus by remember { mutableStateOf("") }
    var botIsPlaying by remember { mutableStateOf(false) }

    // Statusvariablen
    var showCorrectionDialog by remember { mutableStateOf(value = false) }
    var scoreToCorrect by remember { mutableStateOf("0") }

    fun getCurrentTurnScore() = currentTurnScoreInput.toIntOrNull() ?: 0
    fun getPotentialTurnTotal() = turnTotalScore + getCurrentTurnScore()
    val currentTurnScore = getCurrentTurnScore()
    val potentialTurnTotal = getPotentialTurnTotal()

    fun nextTurn() {
        turnTotalScore = 0
        currentTurnScoreInput = ""
        botDice = emptyList()
        botDiceEval = null
        botStatus = ""
        botIsPlaying = false
        activePlayerIndex = (activePlayerIndex + 1) % players.size
    }

    fun executeWeiterWuerfeln() {
        turnTotalScore += getCurrentTurnScore()
        currentTurnScoreInput = ""
    }

    fun executeSichern() {
        val scoreToBank = getPotentialTurnTotal()
        activePlayer.score += scoreToBank
        if (activePlayer.score >= targetScore) {
            onGameOver(activePlayer)
        } else {
            nextTurn()
        }
    }

    fun executeNullrunde() {
        nextTurn()
    }

    fun finishBotTurnInstantly() {
        if (!activePlayer.isVirtual) return
        var rem = if (botDice.isEmpty()) 6 else (if (botDiceEval?.isHotDice == true) 6 else maxOf(1, 6 - (botDiceEval?.scoringDiceCount ?: 0)))
        var curTurn = getPotentialTurnTotal()
        while (true) {
            val roll = DiceRules.rollDice(rem)
            val eval = DiceRules.evaluateRoll(roll)
            if (eval.isFarkle) {
                executeNullrunde()
                return
            }
            curTurn += eval.score
            val nextRem = if (eval.isHotDice) 6 else (rem - eval.scoringDiceCount)
            val willWin = (activePlayer.score + curTurn >= targetScore)
            val shouldBank = willWin || DiceRules.shouldBank(activePlayer.score, curTurn, nextRem, targetScore)
            if (shouldBank) {
                activePlayer.score += curTurn
                if (activePlayer.score >= targetScore) {
                    onGameOver(activePlayer)
                } else {
                    nextTurn()
                }
                return
            }
            rem = nextRem
        }
    }

    // Automatischer Zug für den virtuellen Spieler
    LaunchedEffect(activePlayerIndex) {
        if (!activePlayer.isVirtual) return@LaunchedEffect

        botIsPlaying = true
        var remainingDice = 6

        while (activePlayer.isVirtual) {
            botStatus = "Würfelt mit $remainingDice Würfeln..."
            delay(1000)

            val roll = DiceRules.rollDice(remainingDice)
            botDice = roll
            val eval = DiceRules.evaluateRoll(roll)
            botDiceEval = eval

            if (eval.isFarkle) {
                currentTurnScoreInput = "0"
                botStatus = "Nullrunde! 💥 Keine Punkte"
                delay(1400)
                executeNullrunde()
                break
            }

            currentTurnScoreInput = eval.score.toString()
            val nextRem = if (eval.isHotDice) 6 else (remainingDice - eval.scoringDiceCount)
            remainingDice = nextRem

            delay(1200)

            val currentTotal = turnTotalScore + eval.score
            val willWin = (activePlayer.score + currentTotal >= targetScore)
            val shouldBank = willWin || DiceRules.shouldBank(
                currentScore = activePlayer.score,
                turnTotal = currentTotal,
                remainingDice = remainingDice,
                targetScore = targetScore
            )

            if (shouldBank) {
                botStatus = "Punkte sichern! 🎯"
                delay(1100)
                executeSichern()
                break
            } else {
                botStatus = "Weiter würfeln! 🎲"
                delay(1100)
                executeWeiterWuerfeln()
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onCancel) {
                Icon(Icons.Default.Close, contentDescription = "Abbrechen")
            }
            Text(
                text = "Ziel: $targetScore Pkt",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            IconButton(
                onClick = {
                    scoreToCorrect = activePlayer.score.toString()
                    showCorrectionDialog = true
                }
            ) {
                Icon(Icons.Default.Edit, contentDescription = "Punktestand korrigieren")
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 4.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                players.forEachIndexed { index, player ->
                    val isActive = index == activePlayerIndex
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier
                            .weight(1f)
                            .padding(2.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(
                                if (isActive) MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                else Color.Transparent
                            )
                            .padding(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (player.isVirtual) {
                                Text(
                                    text = "🤖",
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(end = 2.dp)
                                )
                            }
                            Text(
                                text = player.name,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                maxLines = 1,
                                textAlign = TextAlign.Center
                            )
                        }
                        Text(
                            text = player.score.toString(),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            color = if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        if (isActive) {
                            Text(
                                text = "🎲",
                                fontSize = 12.sp
                            )
                        } else {
                            Spacer(modifier = Modifier.height(14.dp))
                        }
                    }
                }
            }
        }

        Text(
            text = "${activePlayer.name} ist am Zug",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Text(
            text = "Bereits gesicherte Punkte: $turnTotalScore",
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(top = 2.dp)
        )
        
        Text(
            text = "Gesamt in dieser Runde: $potentialTurnTotal",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 4.dp)
        )

        // Würfelanzeige für den virtuellen Spieler
        if (activePlayer.isVirtual) {
            if (botDice.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    botDice.forEachIndexed { idx, dieVal ->
                        val isScoring = botDiceEval?.scoringIndices?.contains(idx) == true
                        DieView(
                            value = dieVal,
                            isScoring = isScoring,
                            modifier = Modifier.padding(horizontal = 4.dp)
                        )
                    }
                }
                Text(
                    text = botDiceEval?.description ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            if (botStatus.isNotBlank()) {
                Text(
                    text = botStatus,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(bottom = 6.dp)
                )
            }
        }

        // Anzeige der aktuellen Eingabe
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 4.dp),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier.padding(8.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = currentTurnScoreInput.ifEmpty { "0" },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = " Pkt",
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }

        // Custom Numeric Keypad
        Column(
            modifier = Modifier
                .padding(vertical = 2.dp)
                .fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            val keys = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("C", "0", "⌫")
            )

            keys.forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    row.forEach { key ->
                        KeypadButton(
                            text = key,
                            onClick = {
                                if (!activePlayer.isVirtual) {
                                    when (key) {
                                        "C" -> currentTurnScoreInput = ""
                                        "⌫" -> if (currentTurnScoreInput.isNotEmpty()) {
                                            currentTurnScoreInput = currentTurnScoreInput.dropLast(1)
                                        }
                                        else -> if (currentTurnScoreInput.length < 5) {
                                            currentTurnScoreInput += key
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(
                onClick = { executeWeiterWuerfeln() },
                enabled = currentTurnScore >= 30 && !botIsPlaying,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Text("Weiter würfeln")
            }

            Button(
                onClick = { executeSichern() },
                enabled = potentialTurnTotal >= 30 && !botIsPlaying,
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                modifier = Modifier.weight(1f).padding(start = 8.dp)
            ) {
                Text("Sichern")
            }
        }
        
        Button(
            onClick = { executeNullrunde() },
            enabled = !botIsPlaying,
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Nullrunde")
        }

        if (activePlayer.isVirtual) {
            OutlinedButton(
                onClick = { finishBotTurnInstantly() },
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp)
            ) {
                Icon(Icons.Default.FastForward, contentDescription = null)
                Spacer(modifier = Modifier.width(6.dp))
                Text("Zug sofort beenden")
            }
        }
    }

    if (showCorrectionDialog) {
        AlertDialog(
            onDismissRequest = { showCorrectionDialog = false },
            title = { Text("Punktestand korrigieren") },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Korrigiere den Punktestand für ${activePlayer.name}:")
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    Surface(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        shape = RoundedCornerShape(8.dp),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(
                            text = scoreToCorrect.ifEmpty { "0" } + " Pkt",
                            modifier = Modifier.padding(16.dp),
                            textAlign = TextAlign.Center,
                            style = MaterialTheme.typography.headlineSmall
                        )
                    }
                    
                    Spacer(modifier = Modifier.height(16.dp))
                    
                    // Mini Keypad für den Dialog
                    val dialogKeys = listOf(
                        listOf("1", "2", "3"),
                        listOf("4", "5", "6"),
                        listOf("7", "8", "9"),
                        listOf("C", "0", "⌫")
                    )
                    
                    dialogKeys.forEach { row ->
                        Row(horizontalArrangement = Arrangement.Center) {
                            row.forEach { key ->
                                KeypadButton(
                                    text = key,
                                    onClick = {
                                        when (key) {
                                            "C" -> scoreToCorrect = ""
                                            "⌫" -> if (scoreToCorrect.isNotEmpty()) scoreToCorrect = scoreToCorrect.dropLast(1)
                                            else -> if (scoreToCorrect.length < 5) scoreToCorrect += key
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    activePlayer.score = scoreToCorrect.toIntOrNull() ?: activePlayer.score
                    showCorrectionDialog = false
                }) {
                    Text("Speichern")
                }
            },
            dismissButton = {
                TextButton(onClick = { showCorrectionDialog = false }) {
                    Text("Abbrechen")
                }
            }
        )
    }
}



@Composable
fun HistoryScreen(historyManager: HistoryManager, onBack: () -> Unit) {
    val history = remember { historyManager.getHistory() }
    val sdf = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Zurück")
            }
            Text(text = "Spielverlauf", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        }
        
        Text(
            "Einträge älter als 1 Jahr werden automatisch gelöscht.",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(bottom = 16.dp, start = 8.dp)
        )

        if (history.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text("Noch keine Spiele gespeichert.")
            }
        } else {
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(history) { record ->
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = sdf.format(Date(record.timestamp)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            record.playerResults.forEach { res ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${res.rank}. ${res.name}",
                                        fontWeight = if (res.rank == 1) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Text(text = "${res.score} Pkt")
                                }
                            }
                        }
                    }
                }
            }
        }
        
        if (history.isNotEmpty()) {
            TextButton(
                onClick = { historyManager.deleteHistory(); onBack() },
                modifier = Modifier.align(Alignment.CenterHorizontally)
            ) {
                Text("Verlauf leeren", color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
fun DieView(
    value: Int,
    isScoring: Boolean,
    modifier: Modifier = Modifier
) {
    val pipChar = when (value) {
        1 -> "⚀"
        2 -> "⚁"
        3 -> "⚂"
        4 -> "⚃"
        5 -> "⚄"
        6 -> "⚅"
        else -> "$value"
    }

    Surface(
        modifier = modifier.size(46.dp),
        shape = RoundedCornerShape(10.dp),
        color = if (isScoring) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (isScoring) 2.dp else 1.dp,
            color = if (isScoring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
        ),
        tonalElevation = if (isScoring) 4.dp else 1.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = pipChar,
                fontSize = 26.sp,
                color = if (isScoring) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun GameOverScreen(winner: Player?, onRestartNew: () -> Unit, onRestartSame: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "🏆 Sieger! 🏆",
            style = MaterialTheme.typography.headlineLarge,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.primary
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.padding(vertical = 16.dp)
        ) {
            if (winner?.isVirtual == true) {
                Icon(
                    Icons.Default.SmartToy,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(36.dp).padding(end = 8.dp)
                )
            }
            Text(
                text = winner?.name ?: "Unbekannt",
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Black
            )
        }

        Text(
            text = "mit ${winner?.score ?: 0} Punkten!",
            style = MaterialTheme.typography.headlineSmall
        )

        Spacer(modifier = Modifier.height(48.dp))

        Button(
            onClick = onRestartSame,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Nochmal mit gleichen Spielern")
        }

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = onRestartNew,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Neues Spiel (andere Namen)")
        }
    }
}



@Composable
fun KeypadButton(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .padding(2.dp)
            .height(42.dp)
            .width(84.dp),
        shape = RoundedCornerShape(8.dp),
        color = when (text) {
            "C" -> MaterialTheme.colorScheme.errorContainer
            "⌫" -> MaterialTheme.colorScheme.secondaryContainer
            else -> MaterialTheme.colorScheme.surfaceVariant
        },
        tonalElevation = 2.dp
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = text,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
