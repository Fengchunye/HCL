package top.haicube.hcl.desktop.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.io.File
import javax.swing.JFileChooser
import javax.swing.filechooser.FileNameExtensionFilter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.haicube.hcl.desktop.LauncherController
import top.haicube.hcl.desktop.data.DesktopAccount
import top.haicube.hcl.desktop.data.DesktopAccountKind
import top.haicube.hcl.desktop.data.SkinVariant
import top.haicube.hcl.desktop.ui.Badge
import top.haicube.hcl.desktop.ui.HclCard
import top.haicube.hcl.desktop.ui.Skin3DRenderer
import top.haicube.hcl.desktop.ui.SkinImages

private const val SKIN_INITIAL_YAW = -24f
private const val SKIN_INITIAL_PITCH = 4f

private data class SkinPreviewKey(
    val accountId: String,
    val path: String,
    val modified: Long,
    val variant: SkinVariant,
    val revision: Long,
)

@Composable
fun AccountSkinPanel(
    controller: LauncherController,
    account: DesktopAccount,
    skinRevision: Long,
    modifier: Modifier = Modifier,
) {
    val skinFile = runCatching { controller.skinFileFor(account) }.getOrNull()
    val hasSkin = skinFile?.isFile == true
    val sourceLabel = when {
        account.kind == DesktopAccountKind.MICROSOFT && account.autoSkin && hasSkin ->
            "Microsoft 官方皮肤（自动同步）"
        hasSkin -> "自定义皮肤"
        else -> "默认皮肤：${account.skinVariant.label}"
    }
    val modified = runCatching {
        skinFile?.takeIf { it.isFile }?.lastModified() ?: 0L
    }.getOrDefault(0L)
    val modelState = produceState<Skin3DRenderer.Skin3DModel?>(
        initialValue = null,
        key1 = SkinPreviewKey(
            accountId = account.id,
            path = skinFile?.absolutePath.orEmpty(),
            modified = modified,
            variant = account.skinVariant,
            revision = skinRevision,
        ),
    ) {
        value = withContext(Dispatchers.Default) {
            val custom = skinFile
                ?.takeIf { it.isFile }
                ?.let { file -> runCatching { SkinImages.decodeSkin(file) }.getOrNull() }
            val selected = custom?.let { image ->
                runCatching { Skin3DRenderer.buildModel(image, account.skinVariant) }.getOrNull()
            }
            selected ?: SkinImages.defaultSkin(account.skinVariant)?.let { image ->
                runCatching { Skin3DRenderer.buildModel(image, account.skinVariant) }.getOrNull()
            }
        }
    }

    HclCard(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(20.dp),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "皮肤管理",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.ExtraBold,
                        )
                        Spacer(Modifier.width(8.dp))
                        Badge("3D")
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = "当前账号 · ${account.nick}，按住模型拖动即可旋转查看。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Skin3DPreview(
                    model = modelState.value,
                    accountId = account.id,
                    modifier = Modifier
                        .width(300.dp)
                        .height(390.dp),
                )
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .height(390.dp),
                ) {
                    Text(
                        text = sourceLabel,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.height(12.dp))
                    Text("手臂模型", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        SkinVariant.entries.forEach { variant ->
                            SkinModelChoice(
                                variant = variant,
                                selected = account.skinVariant == variant,
                                onClick = {
                                    controller.setAccountSkinModel(account.id, variant)
                                },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "纤细模型使用 3 像素宽手臂；没有自定义皮肤时也会切换默认外观。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(18.dp))
                    Button(
                        onClick = {
                            val chosen = chooseSkinFile(skinFile)
                            if (chosen != null) {
                                controller.importAccountSkin(account.id, chosen)
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("选择皮肤文件…")
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { controller.clearAccountSkin(account.id) },
                        enabled = hasSkin,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text("使用默认皮肤")
                    }
                    if (account.kind == DesktopAccountKind.MICROSOFT) {
                        Spacer(Modifier.height(4.dp))
                        TextButton(
                            onClick = { controller.restoreMicrosoftSkin(account.id) },
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("同步 Microsoft 官方皮肤")
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "本地皮肤只影响 HCL 内的头像与 3D 预览；同步官方皮肤会从 Microsoft 档案重新获取。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "支持 64×64、64×32 及 128/256 高清倍数的 PNG 皮肤。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SkinModelChoice(
    variant: SkinVariant,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(999.dp),
        color = if (selected) {
            MaterialTheme.colorScheme.primaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceContainer
        },
        border = if (selected) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
        } else {
            null
        },
        modifier = modifier,
    ) {
        Text(
            text = if (variant == SkinVariant.ALEX) "艾利克斯 · 纤细" else "史蒂夫 · 经典",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 9.dp),
        )
    }
}

@Composable
private fun Skin3DPreview(
    model: Skin3DRenderer.Skin3DModel?,
    accountId: String,
    modifier: Modifier = Modifier,
) {
    var yaw by remember(accountId) { mutableFloatStateOf(SKIN_INITIAL_YAW) }
    var pitch by remember(accountId) { mutableFloatStateOf(SKIN_INITIAL_PITCH) }
    var preview by remember(accountId) { mutableStateOf<ImageBitmap?>(null) }
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val widthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val heightPx = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
        val shape = RoundedCornerShape(26.dp)
        LaunchedEffect(model, yaw, pitch, widthPx, heightPx) {
            val current = model ?: return@LaunchedEffect
            preview = withContext(Dispatchers.Default) {
                Skin3DRenderer.render(current, widthPx, heightPx, yaw, pitch)
                    .toComposeImageBitmap()
            }
        }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clip(shape)
                .background(
                    Brush.radialGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.92f),
                            MaterialTheme.colorScheme.surfaceContainerHigh,
                        ),
                        center = Offset(widthPx * 0.5f, heightPx * 0.40f),
                        radius = heightPx * 0.82f,
                    ),
                )
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                    shape = shape,
                )
                .pointerInput(accountId) {
                    detectDragGestures { change, dragAmount ->
                        change.consume()
                        yaw += dragAmount.x * 0.55f
                        pitch = (pitch + dragAmount.y * 0.28f).coerceIn(-42f, 42f)
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            val bitmap = preview
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = "3D 皮肤预览，可按住拖动旋转",
                    modifier = Modifier.fillMaxSize(),
                    filterQuality = FilterQuality.Medium,
                )
            } else {
                CircularProgressIndicator(
                    modifier = Modifier.size(34.dp),
                    strokeWidth = 3.dp,
                )
            }
            Surface(
                onClick = {
                    yaw = SKIN_INITIAL_YAW
                    pitch = SKIN_INITIAL_PITCH
                },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.88f),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "重置视角",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(9.dp).size(18.dp),
                )
            }
            Surface(
                shape = RoundedCornerShape(999.dp),
                color = MaterialTheme.colorScheme.inverseSurface.copy(alpha = 0.82f),
                contentColor = MaterialTheme.colorScheme.inverseOnSurface,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 12.dp),
            ) {
                Text(
                    text = "拖动旋转",
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                )
            }
        }
    }
}

private fun chooseSkinFile(current: File?): File? {
    val start = current?.parentFile?.takeIf { it.isDirectory }
        ?: File(System.getProperty("user.home"))
    val chooser = JFileChooser(start).apply {
        dialogTitle = "选择 Minecraft 皮肤 PNG"
        fileSelectionMode = JFileChooser.FILES_ONLY
        isAcceptAllFileFilterUsed = false
        fileFilter = FileNameExtensionFilter("Minecraft 皮肤 PNG (*.png)", "png")
    }
    return if (chooser.showOpenDialog(null) == JFileChooser.APPROVE_OPTION) {
        chooser.selectedFile
    } else {
        null
    }
}
