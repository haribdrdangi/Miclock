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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PermissionSnapshot
import com.example.domain.ShizukuStatus
import com.example.ui.components.NintendoPixelIcons
import com.example.ui.components.PixelSprite

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SetupBottomSheet(
    shizukuStatus: ShizukuStatus,
    permissions: PermissionSnapshot,
    onAuthorizeShizuku: () -> Unit,
    onReconnectShizuku: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onRequestNotificationsPermission: () -> Unit,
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
        SetupSheetContent(
            shizukuStatus = shizukuStatus,
            permissions = permissions,
            onAuthorizeShizuku = onAuthorizeShizuku,
            onReconnectShizuku = onReconnectShizuku,
            onRequestMicPermission = onRequestMicPermission,
            onRequestBluetoothPermission = onRequestBluetoothPermission,
            onRequestNotificationsPermission = onRequestNotificationsPermission,
            onDismiss = onDismiss,
        )
    }
}

@Composable
internal fun SetupSheetContent(
    shizukuStatus: ShizukuStatus,
    permissions: PermissionSnapshot,
    onAuthorizeShizuku: () -> Unit,
    onReconnectShizuku: () -> Unit,
    onRequestMicPermission: () -> Unit,
    onRequestBluetoothPermission: () -> Unit,
    onRequestNotificationsPermission: () -> Unit,
    onDismiss: () -> Unit,
) {
    val closeCd = stringResource(R.string.setup_close_cd)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 6.dp, bottom = 24.dp)
            .testTag("setup_bottom_sheet"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Minimal Header: ENGINE + Pixel X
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
                    text = stringResource(R.string.setup_sheet_title),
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
                    .testTag("setup_close_button"),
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

        // Shizuku Engine Block
        ShizukuEngineRow(
            status = shizukuStatus,
            onAuthorize = onAuthorizeShizuku,
            onReconnect = onReconnectShizuku,
        )

        // Permissions Section Header
        Text(
            text = stringResource(R.string.setup_permissions_title),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, top = 2.dp),
        )

        // Hairline-separated 3-row matte rounded permissions block
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                PixelPermissionRow(
                    sprite = NintendoPixelIcons.MicFilled,
                    title = stringResource(R.string.setup_perm_mic_title),
                    granted = permissions.hasRecordAudio,
                    actionTestTag = "grant_mic_permission_button",
                    onGrantClick = onRequestMicPermission,
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                PixelPermissionRow(
                    sprite = NintendoPixelIcons.Bluetooth,
                    title = stringResource(R.string.setup_perm_bt_title),
                    granted = permissions.hasBluetoothConnect,
                    actionTestTag = "grant_bt_permission_button",
                    onGrantClick = onRequestBluetoothPermission,
                )
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
                PixelPermissionRow(
                    sprite = NintendoPixelIcons.Bell,
                    title = stringResource(R.string.setup_perm_notif_title),
                    granted = permissions.hasPostNotifications,
                    actionTestTag = "grant_notif_permission_button",
                    onGrantClick = onRequestNotificationsPermission,
                )
            }
        }
    }
}

@Composable
private fun ShizukuEngineRow(
    status: ShizukuStatus,
    onAuthorize: () -> Unit,
    onReconnect: () -> Unit,
) {
    val statusText = when (status) {
        ShizukuStatus.READY -> stringResource(R.string.setup_shizuku_ready)
        ShizukuStatus.PERMISSION_REQUIRED -> stringResource(R.string.setup_shizuku_permission)
        ShizukuStatus.NOT_RUNNING -> stringResource(R.string.setup_shizuku_not_running)
        ShizukuStatus.NOT_INSTALLED -> stringResource(R.string.setup_shizuku_not_installed)
        ShizukuStatus.BINDING -> stringResource(R.string.setup_shizuku_binding)
        ShizukuStatus.BINDER_DEAD -> stringResource(R.string.setup_shizuku_dead)
    }

    val isReady = status == ShizukuStatus.READY
    val accentColor = when {
        isReady -> MaterialTheme.colorScheme.primary
        status == ShizukuStatus.PERMISSION_REQUIRED || status == ShizukuStatus.BINDER_DEAD ->
            MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        shape = RoundedCornerShape(22.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        border = BorderStroke(
            width = 1.dp,
            color = if (isReady) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)
            },
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PixelSprite(
                grid = NintendoPixelIcons.Bolt,
                tint = accentColor,
                size = 20.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(R.string.setup_shizuku_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = accentColor,
                )
            }

            when (status) {
                ShizukuStatus.READY -> {
                    PixelGrantedChip()
                }
                ShizukuStatus.PERMISSION_REQUIRED -> {
                    PixelActionPill(
                        label = stringResource(R.string.setup_action_authorize),
                        isPrimary = true,
                        testTag = "shizuku_authorize_button",
                        onClick = onAuthorize,
                    )
                }
                ShizukuStatus.BINDER_DEAD, ShizukuStatus.NOT_RUNNING -> {
                    PixelActionPill(
                        label = stringResource(R.string.setup_action_reconnect),
                        isPrimary = false,
                        testTag = "shizuku_reconnect_button",
                        onClick = onReconnect,
                    )
                }
                else -> Unit
            }
        }
    }
}

@Composable
private fun PixelPermissionRow(
    sprite: List<String>,
    title: String,
    granted: Boolean,
    actionTestTag: String,
    onGrantClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PixelSprite(
            grid = sprite,
            tint = if (granted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            },
            size = 18.dp,
        )

        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )

        if (granted) {
            PixelGrantedChip()
        } else {
            PixelActionPill(
                label = stringResource(R.string.setup_action_grant),
                isPrimary = true,
                testTag = actionTestTag,
                onClick = onGrantClick,
            )
        }
    }
}

@Composable
private fun PixelActionPill(
    label: String,
    isPrimary: Boolean,
    testTag: String,
    onClick: () -> Unit,
) {
    val bgColor = if (isPrimary) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceContainerHighest
    }
    val fgColor = if (isPrimary) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurface
    }

    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = bgColor,
        border = if (isPrimary) {
            null
        } else {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.6f))
        },
        modifier = Modifier
            .semantics { role = Role.Button }
            .testTag(testTag),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = fgColor,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun PixelGrantedChip() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        PixelSprite(
            grid = NintendoPixelIcons.Check,
            tint = MaterialTheme.colorScheme.primary,
            size = 13.dp,
        )
        Text(
            text = stringResource(R.string.setup_status_granted),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.primary,
        )
    }
}
