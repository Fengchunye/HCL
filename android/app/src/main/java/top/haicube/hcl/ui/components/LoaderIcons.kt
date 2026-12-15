package top.haicube.hcl.ui.components

import androidx.annotation.DrawableRes
import top.haicube.hcl.R

@DrawableRes
fun loaderIconRes(loader: String): Int = when (loader.lowercase()) {
    "fabric" -> R.drawable.ic_loader_fabric
    "forge" -> R.drawable.ic_loader_forge
    "neoforge" -> R.drawable.ic_loader_neoforge
    else -> R.drawable.ic_game_grass
}
