package top.haicube.hcl.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import javax.swing.JFileChooser
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.game.MinecraftInstallation
import top.haicube.hcl.desktop.game.MinecraftProfile

fun chooseMinecraftDirectory(startDirectory: File?): File? {
    val initial = startDirectory?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.home"))
    val chooser = JFileChooser(initial).apply {
        dialogTitle = "选择 .minecraft、versions 或包含 .minecraft 的文件夹"
        fileSelectionMode = JFileChooser.DIRECTORIES_ONLY
        isAcceptAllFileFilterUsed = false
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFile
    } else {
        null
    }
}

@Composable
fun MinecraftImportDialog(
    controller: LauncherController,
    installation: MinecraftInstallation,
    onDismiss: () -> Unit,
    onChooseOther: () -> Unit,
) {
    val profiles = installation.profiles
    var selected by remember(installation.gameDir.absolutePath, profiles) {
        mutableStateOf(profiles.map { it.versionId }.toSet())
    }
    val allSelected = profiles.isNotEmpty() && selected.size == profiles.size
    fun toggle(versionId: String) {
        selected = if (versionId in selected) selected - versionId else selected + versionId
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入实例", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(Modifier.width(540.dp)) {
                Text(
                    text = "检测到 Minecraft 目录",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = installation.gameDir.absolutePath,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = allSelected,
                        onCheckedChange = { checked ->
                            selected = if (checked) {
                                profiles.map { it.versionId }.toSet()
                            } else {
                                emptySet()
                            }
                        },
                    )
                    Text("全选", fontWeight = FontWeight.Medium)
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "已选 ${selected.size} / ${profiles.size}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(6.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(profiles, key = { it.versionId }) { profile ->
                        MinecraftProfileRow(
                            profile = profile,
                            checked = profile.versionId in selected,
                            onToggle = { toggle(profile.versionId) },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "导入后会出现在实例列表中，并直接使用现有游戏文件，不会复制整个 .minecraft 文件夹。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(onClick = onChooseOther) { Text("选择其他文件夹…") }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = selected.isNotEmpty(),
                onClick = {
                    controller.importMinecraftProfiles(
                        installation,
                        profiles.filter { it.versionId in selected },
                    )
                    onDismiss()
                },
            ) {
                Text(if (selected.isEmpty()) "导入" else "导入 ${selected.size} 项")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun MinecraftProfileRow(
    profile: MinecraftProfile,
    checked: Boolean,
    onToggle: () -> Unit,
) {
    Surface(
        onClick = onToggle,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(checked = checked, onCheckedChange = null)
            Spacer(Modifier.width(4.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = profile.versionId,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "Minecraft ${profile.minecraftVersion} · ${profile.loaderLabel}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
