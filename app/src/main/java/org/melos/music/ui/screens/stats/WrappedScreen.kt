package org.melos.music.ui.screens.stats

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import org.melos.music.core.model.WrappedRepeatLevel
import org.melos.music.core.model.WrappedSummary
import org.melos.music.core.stats.ListeningStatsRepository
import org.melos.music.ui.components.EmptyStateView
import org.melos.music.ui.theme.MelosPurpleWave
import org.melos.music.ui.theme.MelosPurpleAcc
import java.io.File
import java.io.FileOutputStream
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WrappedScreen(
    year: Int,
    statsRepository: ListeningStatsRepository,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val months by statsRepository.observeMonthlyStats().collectAsState(initial = emptyList())
    val summary = remember(months, year) {
        ListeningStatsRepository.buildWrappedSummary(months, year)
    }

    var currentCard by remember { mutableIntStateOf(0) }
    val totalCards = 7

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Melos Wrapped $year") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (!summary.isEmpty) {
                        IconButton(onClick = { shareWrappedCard(context, summary) }) {
                            Icon(Icons.Default.Share, contentDescription = "Share Wrapped Card")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        }
    ) { padding ->
        if (summary.isEmpty) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                EmptyStateView(
                    icon = Icons.Default.AutoAwesome,
                    title = "Not Enough Data for $year",
                    message = "Listen to songs throughout the year to unlock your personalized Melos Wrapped story."
                )
            }
            return@Scaffold
        }

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Story progress segments (48dp accessible hit height around visual 4dp bars)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                repeat(totalCards) { idx ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clickable(
                                role = Role.Tab,
                                onClickLabel = "Go to story card ${idx + 1}",
                                onClick = { currentCard = idx }
                            )
                            .semantics {
                                contentDescription = "Story slide ${idx + 1} of $totalCards"
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(4.dp)
                                .clip(RoundedCornerShape(4.dp))
                                .background(
                                    if (idx <= currentCard) MelosPurpleWave else MaterialTheme.colorScheme.surfaceVariant
                                )
                        )
                    }
                }
            }

            AnimatedContent(
                targetState = currentCard,
                label = "wrapped_card",
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .pointerInput(totalCards) {
                        detectTapGestures { offset ->
                            if (offset.x < size.width * 0.35f) {
                                if (currentCard > 0) currentCard--
                            } else {
                                if (currentCard < totalCards - 1) currentCard++
                            }
                        }
                    }
            ) { index ->
                WrappedStoryCard(
                    cardIndex = index,
                    summary = summary,
                    onShareClick = { shareWrappedCard(context, summary) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = { if (currentCard > 0) currentCard-- },
                    enabled = currentCard > 0,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Previous")
                }
                Button(
                    onClick = {
                        if (currentCard < totalCards - 1) currentCard++ else shareWrappedCard(context, summary)
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(if (currentCard < totalCards - 1) "Next" else "Share Recap")
                    Spacer(Modifier.width(6.dp))
                    Icon(
                        imageVector = if (currentCard < totalCards - 1) {
                            Icons.AutoMirrored.Filled.ArrowForward
                        } else {
                            Icons.Default.Share
                        },
                        contentDescription = null
                    )
                }
            }
        }
    }
}

@Composable
private fun WrappedStoryCard(
    cardIndex: Int,
    summary: WrappedSummary,
    onShareClick: () -> Unit
) {
    val gradientColors = when (cardIndex) {
        0 -> listOf(Color(0xFF0B0714), Color(0xFF28124D))
        1 -> listOf(Color(0xFF10131F), Color(0xFF281845))
        2 -> listOf(Color(0xFF0D0B1C), Color(0xFF241642))
        3 -> listOf(Color(0xFF14111D), Color(0xFF311B47))
        4 -> listOf(Color(0xFF0B1524), Color(0xFF1A3A5F))
        5 -> listOf(Color(0xFF16131A), Color(0xFF3E2232))
        else -> listOf(Color(0xFF07050E), Color(0xFF2E1459))
    }

    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(gradientColors), RoundedCornerShape(24.dp))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center
        ) {
            when (cardIndex) {
                0 -> {
                    Text("MELOS WRAPPED", style = MaterialTheme.typography.labelLarge, color = MelosPurpleWave)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "${summary.year}",
                        fontSize = 64.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "Your soundtrack across the year — offline, lossless, and streamed.",
                        style = MaterialTheme.typography.titleMedium,
                        color = Color.White.copy(alpha = 0.82f)
                    )
                }

                1 -> {
                    Text("TOTAL LISTENING TIME", style = MaterialTheme.typography.labelLarge, color = MelosPurpleWave)
                    Spacer(Modifier.height(14.dp))
                    Text(
                        text = "${summary.totalMinutes}",
                        fontSize = 56.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Text(
                        text = "minutes played",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MelosPurpleWave
                    )
                    Spacer(Modifier.height(14.dp))
                    val hours = summary.totalMinutes / 60
                    Text(
                        text = "That's $hours+ hours immersed in music.",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }

                2 -> {
                    val top = summary.topSongs.firstOrNull()
                    Text("YOUR #1 TRACK", style = MaterialTheme.typography.labelLarge, color = MelosPurpleWave)
                    Spacer(Modifier.height(16.dp))
                    if (top != null) {
                        Text(
                            text = top.title,
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = top.artist,
                            style = MaterialTheme.typography.titleMedium,
                            color = MelosPurpleWave
                        )
                        Spacer(Modifier.height(18.dp))
                        val repeatNote = when (summary.repeatLevel) {
                            WrappedRepeatLevel.TAKEOVER -> "An undeniable obsession: more than 2x your #2 track."
                            WrappedRepeatLevel.CLEAR_FAVORITE -> "Stood firmly above every other song in your rotation."
                            WrappedRepeatLevel.NECK_AND_NECK -> "Tied for the crown right down to the wire."
                            WrappedRepeatLevel.SOLO_FAVORITE -> "A standalone favorite on repeat."
                        }
                        Text(
                            text = "${top.playCount} ${if (top.playCount == 1) "play" else "plays"} • Top song in ${summary.topSongMonthCount} month(s).\n$repeatNote",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }

                3 -> {
                    Text("TOP 5 SONGS", style = MaterialTheme.typography.labelLarge, color = MelosPurpleWave)
                    Spacer(Modifier.height(16.dp))
                    summary.topSongs.take(5).forEachIndexed { i, song ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${i + 1}",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (i == 0) MelosPurpleWave else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.width(34.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = song.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${song.artist} • ${song.playCount} ${if (song.playCount == 1) "play" else "plays"}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }

                4 -> {
                    Text("TOP 5 ARTISTS", style = MaterialTheme.typography.labelLarge, color = MelosPurpleWave)
                    Spacer(Modifier.height(16.dp))
                    summary.topArtists.take(5).forEachIndexed { i, artist ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${i + 1}",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (i == 0) MelosPurpleAcc else Color.White.copy(alpha = 0.7f),
                                modifier = Modifier.width(34.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = artist.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${artist.playCount} ${if (artist.playCount == 1) "play" else "plays"} • ${(artist.totalSeconds / 60L)} min",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }
                }

                5 -> {
                    Text("PEAK LISTENING MONTH", style = MaterialTheme.typography.labelLarge, color = MelosPurpleWave)
                    Spacer(Modifier.height(14.dp))
                    val peakMonthNum = summary.topMonth ?: 1
                    val monthName = Month.of(peakMonthNum).getDisplayName(TextStyle.FULL, Locale.getDefault())
                    Text(
                        text = monthName,
                        fontSize = 44.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(12.dp))
                    val peakTrack = summary.topSongByMonth[peakMonthNum]
                    if (peakTrack != null) {
                        Text(
                            text = "Anthem of the month: ${peakTrack.title} by ${peakTrack.artist}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MelosPurpleWave
                        )
                    }
                }

                else -> {
                    Text("SUMMARY CARD", style = MaterialTheme.typography.labelLarge, color = MelosPurpleWave)
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = "${summary.year} in Review",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "• ${summary.totalMinutes} minutes listened\n" +
                            "• Top Song: ${summary.topSongs.firstOrNull()?.title ?: "—"}\n" +
                            "• Top Artist: ${summary.topArtists.firstOrNull()?.name ?: "—"}",
                        style = MaterialTheme.typography.bodyLarge,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                    Spacer(Modifier.height(20.dp))
                    Button(
                        onClick = onShareClick,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text("Export & Share PNG Card")
                    }
                }
            }
        }
    }
}

private fun shareWrappedCard(context: Context, summary: WrappedSummary) {
    val width = 1080
    val height = 1350
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)

    val bgPaint = Paint().apply {
        shader = LinearGradient(
            0f, 0f, width.toFloat(), height.toFloat(),
            intArrayOf(0xFF06040A.toInt(), 0xFF160B2E.toInt(), 0xFF28124D.toInt()),
            null,
            Shader.TileMode.CLAMP
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)

    val brandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFAC71FB.toInt()
        textSize = 42f
        isFakeBoldText = true
    }
    val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.WHITE
        textSize = 96f
        isFakeBoldText = true
    }
    val headingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFAC71FB.toInt()
        textSize = 36f
        isFakeBoldText = true
    }
    val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFE6EDF3.toInt()
        textSize = 38f
    }
    val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFF9FB0C3.toInt()
        textSize = 30f
    }

    var y = 120f
    canvas.drawText("MELOS WRAPPED", 80f, y, brandPaint)
    y += 105f
    canvas.drawText("${summary.year}", 80f, y, titlePaint)
    y += 70f
    canvas.drawText("${summary.totalMinutes} minutes listened", 80f, y, bodyPaint)
    y += 90f

    canvas.drawText("TOP SONGS", 80f, y, headingPaint)
    y += 52f
    summary.topSongs.take(5).forEachIndexed { index, song ->
        val label = "${index + 1}. ${song.title.take(34)} — ${song.artist.take(22)}"
        canvas.drawText(label, 80f, y, bodyPaint)
        y += 52f
    }

    y += 45f
    canvas.drawText("TOP ARTISTS", 80f, y, headingPaint)
    y += 52f
    summary.topArtists.take(5).forEachIndexed { index, artist ->
        val label = "${index + 1}. ${artist.name.take(34)} (${artist.playCount} ${if (artist.playCount == 1) "play" else "plays"})"
        canvas.drawText(label, 80f, y, bodyPaint)
        y += 52f
    }

    canvas.drawText("Generated on device with Melos • Apache-2.0", 80f, height - 70f, mutedPaint)

    val shareFile = File(context.cacheDir, "melos_wrapped_${summary.year}.png")
    FileOutputStream(shareFile).use { out ->
        bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
    }

    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", shareFile)
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = "image/png"
        putExtra(Intent.EXTRA_STREAM, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    context.startActivity(Intent.createChooser(intent, "Share Melos Wrapped ${summary.year}"))
}
