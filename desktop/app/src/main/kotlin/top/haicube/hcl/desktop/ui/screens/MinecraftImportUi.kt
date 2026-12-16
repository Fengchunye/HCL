package top.haicube.hcl.desktop.ui.screens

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
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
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
import top.haicube.hcl.desktop.ui.Badge

fun chooseMinecraftDirectory(startDirectory: File?): File? {
    val initial = startDirectory?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.home"))
    val chooser = JFileChooser(initial).apply {
        dialogTitle = "选择 .minecraft 文件夹或包含 .minecraft 的文件夹"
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
    val instances by controller.instances.collectAsState()
    val gameDir = installation.gameDir.absolutePath
    val importedIds = instances
        .filter { it.imported && it.gameDir.equals(gameDir, ignoreCase = true) }
        .mapTo(HashSet()) { it.launchVersionId }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("导入 .minecraft 实例", fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(Modifier.width(540.dp)) {
                Text(
                    text = "检测到 Minecraft 目录",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = gameDir,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "选择一个版本即可导入（点击版本行）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(installation.profiles, key = { it.versionId }) { profile ->
                        MinecraftProfileRow(
                            profile = profile,
                            imported = profile.versionId in importedIds,
                            onClick = {
                                if (controller.importMinecraftProfile(installation, profile)) {
                                    onDismiss()
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    text = "HCL 会直接使用这个 .minecraft 文件夹，不会复制游戏文件；移除导入实例也不会删除原文件夹。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(onClick = onChooseOther) { Text("选择其他文件夹…") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消") }
        },
    )
}

@Composable
private fun MinecraftProfileRow(
    profile: MinecraftProfile,
    imported: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = !imported,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f),
        ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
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
            if (imported) {
                Spacer(Modifier.width(8.dp))
                Badge("已导入")
            }
        }
    }
}
