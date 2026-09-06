package com.example.dicegame10000

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.content.edit
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import com.example.dicegame10000.ui.theme.Dicegame10000Theme
import java.text.SimpleDateFormat
import java.util.*

// Datenmodell für die Spieler
data class Player(val name: String, var score: Int = 0)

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

@Composable
fun GameApp() {
    val context = LocalContext.current
    val historyManager = remember { HistoryManager(context) }
    var currentScreen by remember { mutableStateOf(Screen.Setup) }
    val players = remember { mutableStateListOf<Player>() }
    val setupNames = remember { mutableStateListOf<String>() }
    var winningPlayer by remember { mutableStateOf<Player?>(null) }

    when (currentScreen) {
        Screen.Setup -> SetupScreen(
            names = setupNames,
            onStartGame = { names ->
                players.clear()
                players.addAll(names.map { Player(it) })
                currentScreen = Screen.Game
            }
        ) { currentScreen = Screen.History }
        Screen.Game -> GameScreen(
            players = players,
            onGameOver = { winner ->
                winningPlayer = winner
                historyManager.saveGame(players)
                currentScreen = Screen.GameOver
            }
        ) { currentScreen = Screen.Setup }
        Screen.GameOver -> GameOverScreen(
            winner = winningPlayer,
            onRestartNew = {
                setupNames.clear()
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
    names: MutableList<String>,
    onStartGame: (List<String>) -> Unit,
    onViewHistory: () -> Unit
) {
    var newName by remember { mutableStateOf("") }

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
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                if (newName.isNotBlank() && (names.size < 5)) {
                    names.add(newName.trim())
                    newName = ""
                }
            },
            modifier = Modifier.fillMaxWidth(),
            enabled = (newName.isNotBlank() && (names.size < 5))
        ) {
            Icon(Icons.Default.Add, contentDescription = "Hinzufügen")
            Spacer(modifier = Modifier.width(8.dp))
            Text("Spieler hinzufügen")
        }

        Spacer(modifier = Modifier.height(24.dp))

        Text(
            text = "Spielerliste (${names.size}/5):",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.align(Alignment.Start)
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            items(names) { name ->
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
                        Text(text = name, style = MaterialTheme.typography.bodyLarge)
                        IconButton(onClick = { names.remove(name) }) {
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
                onClick = { onStartGame(names) },
                modifier = Modifier.weight(1f).padding(start = 4.dp),
                enabled = names.isNotEmpty()
            ) {
                Text("Start")
            }
        }
    }
}

@Composable
fun GameScreen(players: List<Player>, onGameOver: (Player) -> Unit, onCancel: () -> Unit) {
    var activePlayerIndex by remember { mutableIntStateOf(0) }
    val activePlayer = players[activePlayerIndex]

    var currentTurnScoreInput by remember { mutableStateOf("") }
    var turnTotalScore by remember { mutableIntStateOf(0) }
    
    // Statusvariablen
    var showCorrectionDialog by remember { mutableStateOf(value = false) }
    var scoreToCorrect by remember { mutableStateOf("0") }

    val currentTurnScore = currentTurnScoreInput.toIntOrNull() ?: 0
    val potentialTurnTotal = turnTotalScore + currentTurnScore

    fun nextTurn() {
        turnTotalScore = 0
        currentTurnScoreInput = ""
        activePlayerIndex = (activePlayerIndex + 1) % players.size
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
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
                text = "Spiel läuft",
                style = MaterialTheme.typography.titleLarge,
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
                .padding(vertical = 12.dp),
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
                        Text(
                            text = player.name,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                            maxLines = 1,
                            textAlign = TextAlign.Center
                        )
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
            modifier = Modifier.padding(top = 8.dp)
        )
        
        Text(
            text = "Gesamt in dieser Runde: $potentialTurnTotal",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 16.dp)
        )

        // Anzeige der aktuellen Eingabe
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp, vertical = 8.dp),
            shape = RoundedCornerShape(8.dp),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            color = MaterialTheme.colorScheme.surface
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = currentTurnScoreInput.ifEmpty { "0" },
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = " Pkt",
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 4.dp)
                )
            }
        }

        // Custom Numeric Keypad
        Column(
            modifier = Modifier
                .padding(vertical = 8.dp)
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
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.weight(1f))

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 16.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            Button(
                onClick = {
                    turnTotalScore += currentTurnScore
                    currentTurnScoreInput = ""
                },
                enabled = currentTurnScore >= 30,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Text("Weiter würfeln")
            }

            Button(
                onClick = {
                    activePlayer.score += potentialTurnTotal
                    if (activePlayer.score >= 1000) {
                        onGameOver(activePlayer)
                    } else {
                        nextTurn()
                    }
                },
                enabled = potentialTurnTotal >= 300 || (activePlayer.score + potentialTurnTotal >= 1000),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.tertiary),
                modifier = Modifier.weight(1f).padding(start = 8.dp)
            ) {
                Text("Sichern")
            }
        }
        
        Button(
            onClick = { nextTurn() },
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
            modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp)
        ) {
            Text("Nullrunde / Farkle")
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

@Deprecated("Wird nicht mehr benötigt")
@Composable
fun DieInput(value: Int, onClick: () -> Unit) {
    Surface(
        modifier = Modifier
            .size(45.dp)
            .clickable { onClick() },
        shape = CircleShape,
        color = MaterialTheme.colorScheme.secondaryContainer,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(text = value.toString(), fontWeight = FontWeight.Bold)
        }
    }
}

@Deprecated("Wird nicht mehr benötigt")
@Composable
fun DieComponentSmall(value: Int, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .size(50.dp)
            .padding(4.dp)
            .clickable { onClick() },
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) {
            Text(text = value.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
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

        Text(
            text = winner?.name ?: "Unbekannt",
            style = MaterialTheme.typography.displayMedium,
            fontWeight = FontWeight.Black,
            modifier = Modifier.padding(vertical = 16.dp)
        )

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

// ... existing HistoryScreen and GameOverScreen ...

// Hilfsfunktion zur Punkteberechnung aus einer Liste von Würfeln
@Deprecated("Wird nicht mehr benötigt, da die Summe direkt eingegeben wird")
fun calculateTurnScore(dice: List<Int>): Int {
    if (dice.isEmpty()) return 0
    
    // Straße 1-6
    if (dice.size == 6 && dice.sorted() == listOf(1, 2, 3, 4, 5, 6)) return 5000
    
    val counts = IntArray(7)
    for (d in dice) counts[d]++
    
    var score = 0
    
    // Drillinge und mehr
    for (i in 1..6) {
        if (counts[i] >= 3) {
            val base = if (i == 1) 1000 else i * 100
            score += base * (counts[i] - 2)
            counts[i] = 0
        }
    }
    
    // Einzelne 1er und 5er
    score += counts[1] * 100
    score += counts[5] * 50
    
    return score
}

@Composable
fun KeypadButton(text: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .padding(4.dp)
            .size(width = 80.dp, height = 50.dp),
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
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
        }
    }
}
