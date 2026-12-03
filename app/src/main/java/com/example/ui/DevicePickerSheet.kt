package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AudioInputDevice
import com.example.domain.AudioInputType
import com.example.domain.AudioOutputDevice
import com.example.domain.AudioOutputType
import com.example.domain.RoutingSnapshot
import com.example.ui.components.NintendoPixelIcons
import com.example.ui.components.PixelSprite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DevicePickerSheet(
    kind: DevicePickerKind,
    routing: RoutingSnapshot,
    onSelectInput: (AudioInputDevice) -> Unit,
    onSelectOutput: (AudioOutputDevice) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 14.dp, bottom = 6.dp)
                    .size(width = 36.dp, height = 4.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.outlineVariant),
            )
        },
    ) {
        DevicePickerSheetContent(
            kind = kind,
            routing = routing,
            onSelectInput = onSelectInput,
            onSelectOutput = onSelectOutput,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun DevicePickerSheetContent(
    kind: DevicePickerKind,
    routing: RoutingSnapshot,
    onSelectInput: (AudioInputDevice) -> Unit,
    onSelectOutput: (AudioOutputDevice) -> Unit,
    onDismiss: () -> Unit,
) {
    val title = when (kind) {
        DevicePickerKind.MIC -> stringResource(R.string.picker_mic_title)
        DevicePickerKind.SPEAKER -> stringResource(R.string.picker_speaker_title)
    }
    val closeCd = stringResource(R.string.picker_close_cd)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 6.dp, bottom = 24.dp)
            .testTag("device_picker_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary),
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }

            Surface(
                onClick = onDismiss,
                shape = CircleShape,
                color = Color.Transparent,
                modifier = Modifier
                    .size(36.dp)
                    .semantics {
                        role = Role.Button
                        contentDescription = closeCd
                    }
                    .testTag("picker_close_button"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    PixelSprite(
                        grid = NintendoPixelIcons.Close,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        size = 15.dp,
                    )
                }
            }
        }

        when (kind) {
            DevicePickerKind.MIC -> {
                val activeInput = routing.effectiveInput
                val inputs = routing.deviceSnapshot.availableInputs.ifEmpty {
                    listOf(AudioInputDevice(id = -1, name = "Phone", type = AudioInputType.BUILTIN_MIC))
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    inputs.forEach { device ->
                        val isSelected = if (device.id >= 0 && activeInput.id >= 0) {
                            device.id == activeInput.id && device.type == activeInput.type
                        } else {
                            device.type == activeInput.type
                        }
                        val label = formatInputShortLabel(device)
                        MatteDeviceOptionRow(
                            sprite = inputPixelSprite(device.type, isSelected),
                            label = label,
                            isSelected = isSelected,
                            testTag = "picker_mic_${device.type.name.lowercase()}",
                            onClick = { onSelectInput(device) },
                        )
                    }
                }
            }

            DevicePickerKind.SPEAKER -> {
                val activeOutput = routing.effectiveOutput
                val outputs = routing.deviceSnapshot.availableOutputs.ifEmpty {
                    listOf(
                        AudioOutputDevice(id = -1, name = "Speaker", type = AudioOutputType.SPEAKER),
                        AudioOutputDevice(id = -2, name = "Earpiece", type = AudioOutputType.EARPIECE),
                    )
                }
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    outputs.forEach { device ->
                        val isSelected = if (device.id >= 0 && activeOutput.id >= 0) {
                            device.id == activeOutput.id && device.type == activeOutput.type
                        } else {
                            device.type == activeOutput.type && device.name == activeOutput.name
                        }
                        val label = formatOutputShortLabel(device)
                        MatteDeviceOptionRow(
                            sprite = outputPixelSprite(device.type),
                            label = label,
                            isSelected = isSelected,
                            testTag = "picker_out_${device.type.name.lowercase()}",
                            onClick = { onSelectOutput(device) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MatteDeviceOptionRow(
    sprite: List<String>,
    label: String,
    isSelected: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val containerColor = if (isSelected) {
        MaterialTheme.colorScheme.surfaceContainerHigh
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary.copy(alpha = 0.52f)
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    }
    val iconColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        selected = isSelected,
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics {
                role = Role.RadioButton
                selected = isSelected
            }
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            PixelSprite(
                grid = sprite,
                tint = iconColor,
                size = 18.dp,
            )

            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )

            if (isSelected) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    PixelSprite(
                        grid = NintendoPixelIcons.Check,
                        tint = MaterialTheme.colorScheme.primary,
                        size = 12.dp,
                    )
                }
            }
        }
    }
}

@Composable
internal fun formatInputShortLabel(device: AudioInputDevice): String {
    val trimmed = device.name.trim()
    return when (device.type) {
        AudioInputType.BUILTIN_MIC -> stringResource(R.string.route_input_phone_mic)
        AudioInputType.WIRED_HEADSET_MIC -> stringResource(R.string.route_input_headset_mic)
        AudioInputType.USB_MIC -> {
            if (trimmed.isNotEmpty() && !trimmed.equals("USB Mic", ignoreCase = true) && !trimmed.equals("USB", ignoreCase = true)) {
                trimmed.uppercase()
            } else {
                stringResource(R.string.route_input_usb_mic)
            }
        }
        AudioInputType.BLUETOOTH_MIC -> {
            if (trimmed.isNotEmpty() && !trimmed.equals("BT Mic", ignoreCase = true) && !trimmed.equals("Bluetooth", ignoreCase = true)) {
                trimmed.uppercase()
            } else {
                stringResource(R.string.route_input_bt_mic)
            }
        }
    }
}

internal fun inputPixelSprite(type: AudioInputType, filled: Boolean): List<String> = when (type) {
    AudioInputType.BUILTIN_MIC -> if (filled) NintendoPixelIcons.MicFilled else NintendoPixelIcons.MicOutline
    AudioInputType.WIRED_HEADSET_MIC -> NintendoPixelIcons.Headphones
    AudioInputType.USB_MIC -> NintendoPixelIcons.Usb
    AudioInputType.BLUETOOTH_MIC -> NintendoPixelIcons.Bluetooth
}
