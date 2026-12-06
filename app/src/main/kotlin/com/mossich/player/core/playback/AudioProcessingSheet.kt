package com.mossich.player.feature.playback.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.mossich.player.R
import com.mossich.player.core.designsystem.theme.MossichTheme
import com.mossich.player.core.playback.AudioProcessingEngine

/**
 * Temporary audio-processing test sheet (provisional UI).
 *
 * Lets the user exercise tempo / pitch / vinyl mode and switch between the
 * scaletempo2 and Rubber Band R3 engines directly from Now Playing, so the
 * audio-processing pipeline can be validated on device without logcat. The
 * status line shows the Rubber Band availability probe result.
 *
 * All changes are written to the persisted preferences; the playback service
 * forwards them to the engine. This composable never touches mpv.
 *
 * Obtains its ViewModel with [viewModel] (not hiltViewModel) because the
 * project resolves @HiltViewModel through the @AndroidEntryPoint activity
 * factory, matching MainScreen. The final settings UI will replace this sheet.
 */
@Composable
fun AudioProcessingSheet(
    viewModel: AudioProcessingViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val titleColor = MossichTheme.colors.text.primary
    val subtitleColor = MossichTheme.colors.text.secondary

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .padding(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = stringResource(R.string.audio_processing_title),
            style = MaterialTheme.typography.titleMedium,
            color = titleColor
        )

        // Probe result: makes the Rubber Band test conclusive without logcat.
        Text(
            text = stringResource(
                when (state.rubberBandAvailable) {
                    true -> R.string.audio_processing_rb_available
                    false -> R.string.audio_processing_rb_unavailable
                    null -> R.string.audio_processing_rb_unknown
                }
            ),
            style = MaterialTheme.typography.bodySmall,
            color = subtitleColor
        )

        // Tempo
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.audio_processing_tempo),
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor
            )
            Text(
                text = stringResource(R.string.audio_processing_tempo_value, state.tempo),
                style = MaterialTheme.typography.bodyMedium,
                color = subtitleColor
            )
        }
        Slider(
            value = state.tempo.toFloat(),
            onValueChange = { viewModel.setTempo(it.toDouble()) },
            valueRange = 0.5f..2.0f,
            steps = 149
        )

        // Pitch (locked while vinyl mode is on)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.audio_processing_pitch),
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor
            )
            Text(
                text = stringResource(R.string.audio_processing_pitch_value, state.pitchSemitones),
                style = MaterialTheme.typography.bodyMedium,
                color = subtitleColor
            )
        }
        Slider(
            value = state.pitchSemitones.toFloat(),
            onValueChange = { viewModel.setPitchSemitones(it.toDouble()) },
            valueRange = -12f..12f,
            steps = 23,
            enabled = !state.vinylMode
        )

        // Vinyl mode
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.audio_processing_vinyl),
                style = MaterialTheme.typography.bodyLarge,
                color = titleColor
            )
            Switch(
                checked = state.vinylMode,
                onCheckedChange = { viewModel.setVinylMode(it) }
            )
        }

        // Engine selector
        Text(
            text = stringResource(R.string.audio_processing_engine),
            style = MaterialTheme.typography.bodyLarge,
            color = titleColor
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            EngineOptionButton(
                label = stringResource(R.string.audio_processing_engine_scaletempo2),
                selected = state.engine == AudioProcessingEngine.SCALETEMPO2,
                onClick = { viewModel.setEngine(AudioProcessingEngine.SCALETEMPO2) },
                modifier = Modifier.weight(1f)
            )
            EngineOptionButton(
                label = stringResource(R.string.audio_processing_engine_rubberband),
                selected = state.engine == AudioProcessingEngine.RUBBERBAND_R3,
                onClick = { viewModel.setEngine(AudioProcessingEngine.RUBBERBAND_R3) },
                modifier = Modifier.weight(1f)
            )
        }

        TextButton(onClick = { viewModel.resetTempoAndPitch() }) {
            Text(stringResource(R.string.audio_processing_reset))
        }
    }
}

@Composable
private fun EngineOptionButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (selected) {
        Button(onClick = onClick, modifier = modifier) { Text(label) }
    } else {
        OutlinedButton(onClick = onClick, modifier = modifier) { Text(label) }
    }
}