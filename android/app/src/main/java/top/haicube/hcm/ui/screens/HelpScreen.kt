package top.haicube.hcm.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material.icons.filled.QuestionAnswer
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import top.haicube.hcm.BuildConfig
import top.haicube.hcm.ui.components.HcmCard
import top.haicube.hcm.ui.components.HcmLogo
import top.haicube.hcm.ui.components.ScreenHeading
import top.haicube.hcm.ui.components.SectionTitle
import top.haicube.hcm.ui.components.TagChip
import top.haicube.hcm.util.copyToClipboard

private const val HELP_QQ_GROUP = "365828945"
private const val INDEX_CONNECT = 3
private const val INDEX_SUBSERVERS = 4
private const val INDEX_HCM_GUIDE = 5
private const val INDEX_FEATURES = 6
private const val INDEX_FAQ = 7

private data class HelpChapter(
    val label: String,
    val targetIndex: Int,
    val icon: ImageVector,
)

private val HELP_CHAPTERS = listOf(
    HelpChapter("连接", INDEX_CONNECT, Icons.Filled.Lan),
    HelpChapter("子服", INDEX_SUBSERVERS, Icons.Filled.Dns),
    HelpChapter("HCM", INDEX_HCM_GUIDE, Icons.Filled.PhoneAndroid),
    HelpChapter("功能", INDEX_FEATURES, Icons.Filled.Extension),
    HelpChapter("问答", INDEX_FAQ, Icons.Filled.QuestionAnswer),
)

private data class HelpRoute(
    val label: String,
    val address: String,
    val note: String? = null,
)

private val HELP_ROUTES = listOf(
    HelpRoute("默认线路", "mc.haicube.top", "等同于线路 1"),
    HelpRoute("线路 1 · 腾讯云 广州", "mc1.haicube.top"),
    HelpRoute("线路 2 · 阿里云 深圳", "mc2.haicube.top"),
    HelpRoute("线路 3 · 腾讯云 新加坡", "mc3.haicube.top"),
    HelpRoute("IPv6 线路", "mcv6.haicube.top", "需要连接校园网并使用 IPv6"),
)

private data class HelpSubserver(
    val name: String,
    val version: String,
    val description: String,
    val command: String,
    val address: String? = null,
)

private val HELP_SUBSERVERS = listOf(
    HelpSubserver(
        name = "生存服",
        version = "Paper 26.4",
        description = "长期生存的主服务器，保留原版玩法。",
        command = "/server 生存服",
        address = "survival.haicube.top",
    ),
    HelpSubserver(
        name = "创造服",
        version = "Paper 26.4",
        description = "自由建造，支持 WorldEdit / Axiom。",
        command = "/server 创造服",
        address = "creative.haicube.top",
    ),
    HelpSubserver(
        name = "小游戏合集",
        version = "Fabric 26.2",
        description = "小游戏合集服务器，和朋友一起开一局。",
        command = "/server 小游戏合集",
    ),
    HelpSubserver(
        name = "登录大厅",
        version = "Leaf 1.21.4",
        description = "进服后的公共大厅，可从其他子服返回。",
        command = "/server 大厅",
    ),
    HelpSubserver(
        name = "还原服",
        version = "Paper 26.3",
        description = "海大还原项目专用；需要先加入还原项目才能进入。",
        command = "/server 还原服",
        address = "restore.haicube.top",
    ),
)

@Composable
fun HelpScreen(onNotify: (String) -> Unit) {
    val context = LocalContext.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val copyAddress: (String) -> Unit = { value ->
        val copied = copyToClipboard(context, "服务器地址", value)
        onNotify(if (copied) "已复制服务器地址" else "复制失败，请稍后再试")
    }
    val copyQqGroup: () -> Unit = {
        val copied = copyToClipboard(context, "QQ 群", HELP_QQ_GROUP)
        onNotify(if (copied) "已复制 QQ 群号" else "复制失败，请稍后再试")
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding(),
        state = listState,
        contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = 28.dp),
    ) {
        item {
            ScreenHeading(
                eyebrow = "HNU Minecraft Association",
                title = "帮助中心",
                subtitle = "内置离线内容 · 无需跳转外部网页",
            )
        }
        item { HelpHero() }
        item {
            HelpChapterBar(
                onOpen = { index ->
                    scope.launch { listState.animateScrollToItem(index) }
                },
            )
        }
        item { ConnectHelpCard(onCopy = copyAddress) }
        item { SubserverHelpCard() }
        item { HcmUsageHelpCard() }
        item { FeaturesHelpCard() }
        item { FaqHelpCard() }
        item { AboutHelpCard(onCopyQqGroup = copyQqGroup) }
    }
}

@Composable
private fun HelpHero() {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.primary.copy(alpha = 0.20f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f),
                            MaterialTheme.colorScheme.surfaceContainerLow,
                        ),
                    ),
                )
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "海立方 Minecraft 社",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "新成员入服指南 · HCM 使用手册",
                    modifier = Modifier.padding(top = 5.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    modifier = Modifier.padding(top = 10.dp),
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.13f),
                ) {
                    Text(
                        text = "内置离线 · 与 HCM 一体",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        color = MaterialTheme.colorScheme.primary,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            HcmLogo(92.dp)
        }
    }
}

@Composable
private fun HelpChapterBar(onOpen: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 4.dp),
    ) {
        HELP_CHAPTERS.forEachIndexed { index, chapter ->
            if (index > 0) Spacer(Modifier.width(8.dp))
            Surface(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .clickable { onOpen(chapter.targetIndex) },
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(
                    1.dp,
                    MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                ),
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = chapter.icon,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(15.dp),
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = chapter.label,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
private fun ConnectHelpCard(onCopy: (String) -> Unit) {
    HcmCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp)) {
        SectionTitle(
            icon = Icons.Filled.Lan,
            title = "连接服务器",
            subtitle = "地址、版本与线路",
        )
        Row(
            modifier = Modifier.padding(top = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TagChip("Java 1.9.x – 26.4")
            Spacer(Modifier.width(6.dp))
            TagChip("基岩 26.40 – 26.70")
        }
        Text(
            text = "推荐使用 Java 1.21 及以上版本；IPv6 线路需要连接校园网并启用 IPv6。",
            modifier = Modifier.padding(top = 8.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        HELP_ROUTES.forEach { route ->
            CopyAddressRow(
                route = route,
                onCopy = onCopy,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Text(
            text = "游戏内输入 /line 或 /线路 可以切换线路。",
            modifier = Modifier.padding(top = 9.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun CopyAddressRow(
    route: HelpRoute,
    onCopy: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable { onCopy(route.address) },
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
        border = BorderStroke(
            1.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = route.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = route.address,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (route.note != null) {
                    Text(
                        text = route.note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Icon(
                imageVector = Icons.Filled.ContentCopy,
                contentDescription = "复制服务器地址",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(17.dp),
            )
        }
    }
}

@Composable
private fun SubserverHelpCard() {
    HcmCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp)) {
        SectionTitle(
            icon = Icons.Filled.Dns,
            title = "线路与子服",
            subtitle = "一个大厅入口，多个玩法分区",
        )
        HELP_SUBSERVERS.forEachIndexed { index, subserver ->
            Column(modifier = Modifier.padding(top = if (index == 0) 12.dp else 14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = subserver.name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                    )
                    TagChip(subserver.version)
                }
                Text(
                    text = subserver.description,
                    modifier = Modifier.padding(top = 3.dp),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = buildString {
                        append("跳转：")
                        append(subserver.command)
                        if (subserver.address != null) {
                            append("  ·  直连：")
                            append(subserver.address)
                        }
                    },
                    modifier = Modifier.padding(top = 4.dp),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.5.sp,
                    lineHeight = 17.sp,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun HcmUsageHelpCard() {
    HcmCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp)) {
        SectionTitle(
            icon = Icons.Filled.PhoneAndroid,
            title = "HCM 使用",
            subtitle = "状态、聊天、帮助与更新",
        )
        HelpBullet(
            title = "内置服务器",
            body = "已默认连接 ${BuildConfig.DEFAULT_SERVER_URL}，首次安装无需填写；也可以在“设置 → HCM 服务”里修改。",
            modifier = Modifier.padding(top = 12.dp),
        )
        HelpBullet(
            title = "状态",
            body = "首屏显示分组在线情况和玩家数；点击服务器地址可复制，点击右上角按钮可手动刷新。",
        )
        HelpBullet(
            title = "聊天",
            body = "进入“聊天”页并在首次发言前设置游戏 ID。断线后会自动重连；服务端处于 demo 模式时会显示模拟消息。",
        )
        HelpBullet(
            title = "帮助",
            body = "这里的内容随应用内置，离线可读，也不会跳出应用打开浏览器。",
        )
        HelpBullet(
            title = "更新",
            body = "在“设置 → 更新与通知”中检查新版本；下载后会校验 SHA-256，并调起系统安装器。后台检查约每 6 小时一次。",
        )
    }
}

@Composable
private fun HelpBullet(
    title: String,
    body: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier = modifier.padding(top = 10.dp)) {
        Text(
            text = "•",
            color = MaterialTheme.colorScheme.primary,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
        )
        Column(modifier = Modifier.padding(start = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                text = body,
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun FeaturesHelpCard() {
    HcmCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp)) {
        SectionTitle(
            icon = Icons.Filled.Extension,
            title = "常用功能",
            subtitle = "服务器插件与玩法速览",
        )
        FeatureGroup(
            title = "生存与建造",
            items = "EasyLand 领地保护 · BlockLocker 容器上锁 · CoreProtect 日志记录与回滚 · Gsit 坐下/躺下 · ImageFrame 地图画",
            first = true,
        )
        FeatureGroup(
            title = "移动与探索",
            items = "AdvancedTeleport（TPA、家传送、公共传送点）· ChainVein 连锁采集 · DirectionHUD 坐标方向 · EnderSpectate 观察模式",
        )
        FeatureGroup(
            title = "社交与语音",
            items = "ProxyChat 跨服聊天和 @玩家 公屏 · AstrBotAdapter 群服互通及服务器内 AI · PlasmoVoice 游戏内语音",
        )
        FeatureGroup(
            title = "便捷工具",
            items = "ZMenu 容器菜单 · InvActions 背包快捷操作 · SkinsRestorer 皮肤同步 · Dummy 假人系统",
        )
    }
}

@Composable
private fun FeatureGroup(
    title: String,
    items: String,
    first: Boolean = false,
) {
    Column(modifier = Modifier.padding(top = if (first) 12.dp else 10.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = items,
            modifier = Modifier.padding(top = 2.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun FaqHelpCard() {
    HcmCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp)) {
        SectionTitle(
            icon = Icons.Filled.QuestionAnswer,
            title = "常见问题",
            subtitle = "连不上、发不出去、更新失败时先看这里",
        )
        HelpQuestion(
            question = "进服时连接超时或进不去？",
            answer = "先确认游戏版本在支持范围内，再在游戏内用 /line 或 /线路 换一条线路。IPv6 线路必须连接校园网并启用 IPv6。",
            first = true,
        )
        HelpQuestion(
            question = "聊天发送失败？",
            answer = "确认游戏 ID 已设置，并观察聊天页顶部的连接状态。等待聊天桥恢复或稍后重试；服务端重启后会自动重连。",
        )
        HelpQuestion(
            question = "下载更新后无法安装？",
            answer = "按系统提示允许 HCM 安装未知应用。安装包下载后会校验 SHA-256；如果签名不一致，需要先卸载旧版本再安装，这会清空本地设置。",
        )
        HelpQuestion(
            question = "帮助页面会不会跳到浏览器？",
            answer = "不会。本页内容随 APK 内置，离线也能查看；设置里的“帮助中心”入口也会直接切换到这一页。",
        )
    }
}

@Composable
private fun HelpQuestion(
    question: String,
    answer: String,
    first: Boolean = false,
) {
    Column(modifier = Modifier.padding(top = if (first) 12.dp else 12.dp)) {
        Text(
            text = "Q  $question",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = answer,
            modifier = Modifier.padding(top = 3.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun AboutHelpCard(onCopyQqGroup: () -> Unit) {
    HcmCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 7.dp)) {
        SectionTitle(
            icon = Icons.Filled.Info,
            title = "关于海立方",
            subtitle = "HNU Minecraft Association",
        )
        Text(
            text = "海南大学海立方 Minecraft 社的移动端助手，用来查看服务器状态、同步跨服聊天和接收版本更新。",
            modifier = Modifier.padding(top = 12.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 10.dp)
                .clip(RoundedCornerShape(14.dp))
                .clickable(onClick = onCopyQqGroup),
            shape = RoundedCornerShape(14.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.82f),
            border = BorderStroke(
                1.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
            ),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "QQ 群",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = HELP_QQ_GROUP,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Icon(
                    imageVector = Icons.Filled.ContentCopy,
                    contentDescription = "复制 QQ 群号",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(17.dp),
                )
            }
        }
        Text(
            text = "帮助内容根据海立方服务器文档（2026.11）整理，随应用内置，可离线阅读。",
            modifier = Modifier.padding(top = 11.dp),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
