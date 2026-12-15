package top.haicube.hcl.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import top.haicube.hcl.data.AccountSkins
import top.haicube.hcl.data.SkinVariant

/** Square avatar shape shared by every account face. */
val AccountAvatarShape = RectangleShape

/**
 * Renders a Minecraft skin head face (base face + outer/hat layer) for an account. Custom
 * skins come from app-private PNG files; accounts without one use the default Steve/Alex
 * texture. The account's initial is shown only if the face cannot be produced.
 */
@Composable
fun AccountFaceAvatar(
    skinFile: String?,
    variant: SkinVariant,
    fallbackText: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    contentColor: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    fallbackTextStyle: TextStyle = MaterialTheme.typography.titleLarge,
) {
    val context = LocalContext.current
    val face by produceState<ImageBitmap?>(
        initialValue = AccountSkins.peekFace(skinFile, variant)?.asImageBitmap(),
        key1 = skinFile,
        key2 = variant,
    ) {
        value = withContext(Dispatchers.IO) {
            AccountSkins.loadFace(context.applicationContext, skinFile, variant)?.asImageBitmap()
        }
    }
    val hasFace = face != null
    Surface(
        shape = AccountAvatarShape,
        color = if (hasFace) Color.Transparent else containerColor,
        contentColor = contentColor,
        modifier = modifier,
    ) {
        val currentFace = face
        if (currentFace != null) {
            Image(
                bitmap = currentFace,
                contentDescription = contentDescription,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = fallbackText,
                    style = fallbackTextStyle,
                    fontWeight = FontWeight.ExtraBold,
                    color = contentColor,
                    maxLines = 1,
                )
            }
        }
    }
}
