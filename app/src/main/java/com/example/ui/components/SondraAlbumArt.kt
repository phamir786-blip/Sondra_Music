package com.example.ui.components

import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.R
import com.example.data.model.CoverArtStyle

@Composable
fun SondraAlbumArt(
    artUri: Uri?,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    coverStyle: CoverArtStyle = CoverArtStyle.ROUNDED_STUDIO,
    targetSizePx: Int = 300,
    contentDescription: String? = null,
) {
    val shape = when (coverStyle) {
        CoverArtStyle.ROUNDED_STUDIO -> RoundedCornerShape(cornerRadius)
        CoverArtStyle.VINYL_DISC -> CircleShape
        CoverArtStyle.FULL_BLEED -> RectangleShape
    }
    val desc = contentDescription ?: stringResource(R.string.cd_album_art)
    val context = LocalContext.current

    Box(
        modifier = modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
    ) {
        Image(
            painter = painterResource(id = R.drawable.img_vinyl_placeholder),
            contentDescription = desc,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        if (artUri != null) {
            AsyncImage(
                model = ImageRequest.Builder(context)
                    .data(artUri)
                    .size(targetSizePx)
                    .crossfade(true)
                    .build(),
                contentDescription = desc,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
    }
}
