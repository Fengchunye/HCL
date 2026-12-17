package top.haicube.hcl.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import top.haicube.hcl.data.ModrinthSearchFilters
import top.haicube.hcl.data.ProjectSource

private val sortOptions = listOf(
    "relevance" to "相关度",
    "downloads" to "下载量",
    "updated" to "最近更新",
    "newest" to "最新发布",
)

private fun loadersFor(projectType: String): List<Pair<String, String>> = when (projectType) {
    "mod", "modpack" -> listOf(
        "fabric" to "Fabric",
        "forge" to "Forge",
        "neoforge" to "NeoForge",
        "quilt" to "Quilt",
    )
    "shader" -> listOf(
        "iris" to "Iris",
        "optifine" to "OptiFine",
    )
    else -> emptyList()
}

@Composable
internal fun ModrinthFilterDialog(
    projectType: String,
    categoryLabel: String,
    filters: ModrinthSearchFilters,
    categories: List<String>,
    source: ProjectSource = ProjectSource.MODRINTH,
    onDismiss: () -> Unit,
    onApply: (ModrinthSearchFilters) -> Unit,
) {
    var sort by remember(filters) { mutableStateOf(filters.sort) }
    var gameVersion by remember(filters) { mutableStateOf(filters.gameVersion) }
    var loader by remember(filters) { mutableStateOf(filters.loader) }
    var category by remember(filters) { mutableStateOf(filters.category) }
    var categoryMenuExpanded by remember { mutableStateOf(false) }
    val loaders = remember(projectType) { loadersFor(projectType) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
                Spacer(Modifier.size(8.dp))
                Text("筛选${categoryLabel}")
            }
        },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                if (source == ProjectSource.MODRINTH) {
                    FilterSectionTitle("排序")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        sortOptions.forEach { (value, label) ->
                            FilterChip(
                                selected = sort == value,
                                onClick = { sort = value },
                                label = { Text(label) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }

                FilterSectionTitle("游戏版本")
                OutlinedTextField(
                    value = gameVersion,
                    onValueChange = { gameVersion = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text("游戏版本（可选）") },
                    placeholder = { Text("例如 1.20.1 或 26.4") },
                    shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                )

                if (loaders.isNotEmpty()) {
                    Spacer(Modifier.height(10.dp))
                    FilterSectionTitle("加载器")
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = loader.isBlank(),
                            onClick = { loader = "" },
                            label = { Text("全部") },
                        )
                        loaders.forEach { (value, label) ->
                            FilterChip(
                                selected = loader == value,
                                onClick = { loader = value },
                                label = { Text(label) },
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                if (source == ProjectSource.MODRINTH) {
                    FilterSectionTitle("分类")
                    Box {
                        OutlinedButton(
                            onClick = { categoryMenuExpanded = true },
                            modifier = Modifier.fillMaxWidth(),
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
                        ) {
                            Text(
                                text = category.ifBlank { "全部" },
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Icon(
                                imageVector = Icons.Filled.ArrowDropDown,
                                contentDescription = "选择分类",
                            )
                        }
                        DropdownMenu(
                            expanded = categoryMenuExpanded,
                            onDismissRequest = { categoryMenuExpanded = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("全部") },
                                onClick = {
                                    category = ""
                                    categoryMenuExpanded = false
                                },
                            )
                            if (categories.isEmpty()) {
                                DropdownMenuItem(
                                    text = { Text("分类标签加载中…") },
                                    onClick = {},
                                    enabled = false,
                                )
                            } else {
                                categories.forEach { option ->
                                    DropdownMenuItem(
                                        text = { Text(option) },
                                        onClick = {
                                            category = option
                                            categoryMenuExpanded = false
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (categories.isEmpty()) {
                        Text(
                            text = "可选分类正在加载，其他筛选条件仍可使用。",
                            modifier = Modifier.padding(top = 4.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(
                        text = "CurseForge 支持按游戏版本和加载器筛选。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    onApply(
                        filters.copy(
                            gameVersion = gameVersion.trim(),
                            loader = loader,
                            category = if (source == ProjectSource.MODRINTH) category else "",
                            sort = if (source == ProjectSource.MODRINTH) sort else "relevance",
                        ),
                    )
                },
            ) {
                Text("应用筛选")
            }
        },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        sort = "relevance"
                        gameVersion = ""
                        loader = ""
                        category = ""
                    },
                ) {
                    Text("重置")
                }
                TextButton(onClick = onDismiss) {
                    Text("取消")
                }
            }
        },
    )
}

@Composable
private fun FilterSectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        fontWeight = FontWeight.Bold,
    )
}
