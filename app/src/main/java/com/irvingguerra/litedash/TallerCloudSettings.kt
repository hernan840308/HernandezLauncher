package com.irvingguerra.litedash

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irvingguerra.litedash.core.ui.Button
import com.irvingguerra.litedash.core.ui.Label
import com.irvingguerra.litedash.core.ui.LocalColors
import com.irvingguerra.litedash.core.ui.SwitchRow
import com.irvingguerra.litedash.core.ui.TextInput
import com.irvingguerra.litedash.core.ui.Typography

/**
 * Ajustes → Taller → AI Taller: guarda cada lectura en la radio y la envía al
 * servidor cuando hay conexión. La cola no se pierde al apagar la pantalla.
 */
@Composable
internal fun TallerCloudSettings(d: Dependencies) {
    val c = LocalColors.current
    val context = LocalContext.current
    val taller = d.taller
    LaunchedEffect(Unit) { taller.refresh(); taller.logs.refresh() }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        SettingsCard(
            title = stringResource(R.string.ai_taller_title),
            help = stringResource(R.string.ai_taller_help),
        ) {
            SwitchRow(
                stringResource(R.string.ai_taller_enabled),
                taller.enabled,
                { taller.enable(it) },
                stringResource(R.string.ai_taller_enabled_help),
            )
            Label(stringResource(R.string.ai_taller_server), Typography.label, c.textMuted)
            TextInput(
                value = taller.endpoint,
                onChange = { taller.updateEndpoint(it) },
                hint = stringResource(R.string.ai_taller_server_hint),
                onDone = { taller.refresh() },
            )
            Label(stringResource(R.string.ai_taller_token), Typography.label, c.textMuted)
            TextInput(
                value = taller.token,
                onChange = { taller.updateToken(it) },
                hint = stringResource(R.string.ai_taller_token_hint),
            )
            if (taller.token.isBlank()) {
                Label(stringResource(R.string.ai_taller_token_missing), Typography.small, c.warning)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    name = stringResource(R.string.ai_taller_pending),
                    value = taller.pending.toString(),
                    valueColor = if (taller.pending > 0) c.warning else c.good,
                    modifier = Modifier.weight(1f),
                    detail = if (taller.syncing) stringResource(R.string.ai_taller_sending) else null,
                )
                StatTile(
                    name = stringResource(R.string.ai_taller_snapshots),
                    value = taller.snapshots.toString(),
                    modifier = Modifier.weight(1f),
                    detail = DateUtils.getRelativeTimeSpanString(
                        taller.lastSnapshotAt.takeIf { it > 0 } ?: 0L,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS,
                    ).toString().takeIf { taller.lastSnapshotAt > 0 },
                )
                StatTile(
                    name = stringResource(R.string.ai_taller_last_sync),
                    value = if (taller.lastSync > 0) DateUtils.getRelativeTimeSpanString(
                        taller.lastSync,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS,
                    ).toString() else stringResource(R.string.ai_taller_never),
                    modifier = Modifier.weight(1f),
                )
            }
            taller.lastError?.let { error ->
                Label(stringResource(R.string.ai_taller_error, error), Typography.small, c.danger)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    stringResource(R.string.ai_taller_send_now),
                    { taller.flushNow() },
                    primary = true,
                    enabled = !taller.syncing,
                )
                Button(
                    stringResource(R.string.ai_taller_open_panel),
                    {
                        val url = taller.endpoint.trim().ifBlank { "http://192.168.88.216" }
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                )
            }
            Label(stringResource(R.string.ai_taller_note), Typography.small, c.textMuted)
        }

        SettingsCard(
            title = stringResource(R.string.app_log_title),
            help = stringResource(R.string.app_log_help),
        ) {
            SwitchRow(
                stringResource(R.string.app_log_enabled),
                taller.logs.enabled,
                { taller.logs.enable(it) },
                stringResource(R.string.app_log_enabled_help),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatTile(
                    name = stringResource(R.string.app_log_lines),
                    value = taller.logs.lines.toString(),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    name = stringResource(R.string.app_log_size),
                    value = Formatter.formatShortFileSize(context, taller.logs.bytes),
                    modifier = Modifier.weight(1f),
                )
                StatTile(
                    name = stringResource(R.string.app_log_last_sent),
                    value = if (taller.logs.lastSentAt > 0) DateUtils.getRelativeTimeSpanString(
                        taller.logs.lastSentAt,
                        System.currentTimeMillis(),
                        DateUtils.MINUTE_IN_MILLIS,
                    ).toString() else stringResource(R.string.ai_taller_never),
                    modifier = Modifier.weight(1f),
                )
            }
            taller.logs.lastError?.let { error ->
                Label(stringResource(R.string.ai_taller_error, error), Typography.small, c.danger)
            }
            if (taller.token.isBlank()) {
                Label(stringResource(R.string.app_log_token_missing), Typography.small, c.warning)
            } else if (taller.logs.lastLogId.isNotBlank()) {
                Label(stringResource(R.string.app_log_received, taller.logs.lastLogId), Typography.small, c.good)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    if (taller.logs.sending) stringResource(R.string.app_log_sending) else stringResource(R.string.app_log_send),
                    { taller.sendLog() },
                    primary = true,
                    enabled = !taller.logs.sending && taller.token.isNotBlank(),
                )
                Button(stringResource(R.string.app_log_clear), { taller.logs.clear() })
                Button(stringResource(R.string.app_log_refresh), { taller.logs.refresh() })
            }
            Label(stringResource(R.string.app_log_note), Typography.small, c.textMuted)
        }

        SettingsCard(title = stringResource(R.string.ai_taller_status_title)) {
            Label(
                stringResource(R.string.ai_taller_interval, taller.intervalSeconds),
                Typography.small,
                c.textMuted,
            )
            Label(
                stringResource(R.string.ai_taller_device, taller.deviceId.take(8)),
                Typography.small,
                c.textMuted,
            )
            Label(stringResource(R.string.ai_taller_queue_note), Typography.small, c.textMuted)
        }
    }
}
