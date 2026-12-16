package top.haicube.hcl.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import top.haicube.hcl.HclViewModel
import top.haicube.hcl.ui.BootstrapTaskState
import top.haicube.hcl.ui.BootstrapTaskStatus
import top.haicube.hcl.ui.BootstrapUiState
import top.haicube.hcl.ui.components.HclCard
import top.haicube.hcl.ui.components.HclLogo
import top.haicube.hcl.ui.components.IconTile
import top.haicube.hcl.ui.theme.hclExtraColors

@Composable
fun BootstrapScreen(
    viewModel: HclViewModel,
    state: BootstrapUiState,
) {
    val extra = hclExtraColors()
    val completed = state.tasks.count { it.status == BootstrapTaskStatus.DONE }
    val total = state.tasks.size.coerceAtLeast(1)
    val failed = state.tasks.any { it.status == BootstrapTaskStatus.FAILED }
    val scroll = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp, vertical = 18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            HclLogo(58.dp)
            Column(Modifier.padding(start = 14.dp)) {
                Text(
                    text = "HaiCubeLauncher",
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.8.sp,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "首次运行准备",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
            }
        }

        Spacer(Modifier.height(16.dp))
        HclCard(contentPadding = PaddingValues(18.dp)) {
            Text(
                text = "下载运行时组件",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(4.dp))
            Text(
            text = "这里只会下载运行游戏所需的运行时，不包含游戏资源。游戏客户端、资源文件和加载器仍会在创建实例时下载；首次准备约 170 MB，建议连接 Wi-Fi。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            LinearProgressIndicator(
                progress = { completed.toFloat() / total },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "$completed / ${state.tasks.size} 项已完成",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(12.dp))
        state.tasks.forEach { task ->
            BootstrapTaskCard(task)
            Spacer(Modifier.height(10.dp))
        }

        state.error?.let { message ->
            HclCard(
                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.72f),
                contentPadding = PaddingValues(14.dp),
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(
                        imageVector = Icons.Filled.Error,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                    Text(
                        text = message,
                        modifier = Modifier.padding(start = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
        }

        if (!state.running && (failed || state.error != null)) {
            Button(
                onClick = { viewModel.retryBootstrap() },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(14.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Download,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("重试下载")
            }
            TextButton(
                onClick = { viewModel.skipBootstrap() },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            ) {
                Text("暂时跳过，启动游戏时再下载")
            }
        }

        if (state.running) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = "请保持网络连接，首次准备完成后即可进入 HCL。",
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.success,
                )
            }
        }
        Spacer(Modifier.height(18.dp))
    }
}

@Composable
private fun BootstrapTaskCard(task: BootstrapTaskState) {
    val extra = hclExtraColors()
    val icon = bootstrapTaskIcon(task.id)
    val iconTint = when (task.status) {
        BootstrapTaskStatus.DONE -> extra.success
        BootstrapTaskStatus.FAILED -> MaterialTheme.colorScheme.error
        BootstrapTaskStatus.RUNNING -> MaterialTheme.colorScheme.primary
        BootstrapTaskStatus.PENDING -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val statusLabel = when (task.status) {
        BootstrapTaskStatus.PENDING -> "等待中"
        BootstrapTaskStatus.RUNNING -> task.detail ?: "下载中"
        BootstrapTaskStatus.DONE -> "已完成"
        BootstrapTaskStatus.FAILED -> "失败"
    }
    HclCard(contentPadding = PaddingValues(horizontal = 14.dp, vertical = 13.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconTile(
                icon = icon,
                modifier = Modifier.size(42.dp),
                tint = iconTint,
                background = iconTint.copy(alpha = 0.12f),
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp),
            ) {
                Text(
                    text = task.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = task.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (task.status != BootstrapTaskStatus.DONE && !task.detail.isNullOrBlank()) {
                    Text(
                        text = task.detail,
                        modifier = Modifier.padding(top = 2.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (task.status == BootstrapTaskStatus.FAILED) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            when (task.status) {
                BootstrapTaskStatus.RUNNING -> CircularProgressIndicator(
                    modifier = Modifier.size(22.dp),
                    strokeWidth = 2.5.dp,
                )
                BootstrapTaskStatus.DONE -> Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = "已完成",
                    tint = extra.success,
                    modifier = Modifier.size(23.dp),
                )
                BootstrapTaskStatus.FAILED -> Icon(
                    imageVector = Icons.Filled.Error,
                    contentDescription = "失败",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(23.dp),
                )
                BootstrapTaskStatus.PENDING -> Text(
                    text = statusLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (task.status == BootstrapTaskStatus.RUNNING) {
            Spacer(Modifier.height(10.dp))
            val progress = task.progress
            if (progress != null) {
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private fun bootstrapTaskIcon(id: String): ImageVector = when (id) {
    "manifest" -> Icons.Filled.Description
    "graphics" -> Icons.Filled.ViewInAr
    "java8", "java21", "java25" -> Icons.Filled.Coffee
    else -> Icons.Filled.Memory
}
