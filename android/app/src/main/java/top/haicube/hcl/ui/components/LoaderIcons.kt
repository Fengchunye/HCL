package top.haicube.hcl.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.ui.graphics.vector.ImageVector

fun loaderIcon(loader: String): ImageVector = when (loader.lowercase()) {
    "fabric" -> Icons.Filled.Memory
    "forge" -> Icons.Filled.Build
    "neoforge" -> Icons.Filled.AutoAwesome
    else -> Icons.Filled.ViewInAr
}
