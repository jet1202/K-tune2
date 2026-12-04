package com.ktune.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ktune.shared.model.AccountInfo
import com.ktune.shared.player.EndAction

/** 「アカウントの管理」画面。 */
@Composable
fun AccountScreen(
    isLoggedIn: Boolean,
    account: AccountInfo?,
    onAddAccount: () -> Unit,
    onLogout: () -> Unit,
    contentPadding: PaddingValues,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        if (isLoggedIn) {
            item {
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Artwork(account?.photoUrl, 56.dp, shape = CircleShape)
                    Spacer(Modifier.width(16.dp))
                    Column(Modifier.weight(1f)) {
                        Text(account?.name ?: "ログイン中", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        account?.email?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Text("使用中", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                }
                HorizontalDivider()
            }
        }
        item { SettingsRow("アカウントを追加", icon = { Icon(Icons.Default.PersonAdd, null) }, onClick = onAddAccount) }
        if (isLoggedIn) {
            item { SettingsRow("ログアウト", icon = { Icon(Icons.AutoMirrored.Filled.Logout, null) }, onClick = onLogout) }
        }
    }
}

/** 設定画面。 */
@Composable
fun SettingsScreen(
    endAction: EndAction,
    onEndActionChange: (EndAction) -> Unit,
    appVersion: String,
    contentPadding: PaddingValues,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { SettingsHeader("再生") }
        item {
            Text(
                "キューの最後の曲が終わったら",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp),
            )
        }
        EndAction.entries.forEach { action ->
            item {
                Row(
                    Modifier.fillMaxWidth().clickable { onEndActionChange(action) }.padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = action == endAction, onClick = { onEndActionChange(action) })
                    Text(action.label)
                }
            }
        }
        item { SettingsHeader("情報") }
        item { SettingsRow("バージョン", summary = appVersion) }
        item { SettingsRow("ソースコード", summary = "github.com/jet1202/K-tune2（GPL-3.0）") }
    }
}

@Composable
fun SettingsHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
fun SettingsRow(
    title: String,
    summary: String? = null,
    icon: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            icon()
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        trailing?.invoke()
    }
}
