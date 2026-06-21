package com.example.treel_tpms.ui.dashboard.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.treel_tpms.R
import java.io.File

@Composable
fun CarDiagramZone(
    modifier: Modifier = Modifier,
    carPhotoPath: String? = null
) {
    // Decode the user-chosen photo if one exists; else fall back to the default drawable.
    val userBitmap = remember(carPhotoPath) {
        carPhotoPath
            ?.let { File(it) }
            ?.takeIf { it.exists() }
            ?.let { runCatching { BitmapFactory.decodeFile(it.absolutePath) }.getOrNull() }
    }

    Box(
        modifier = modifier.padding(8.dp),
        contentAlignment = Alignment.Center
    ) {
        if (userBitmap != null) {
            Image(
                bitmap = userBitmap.asImageBitmap(),
                contentDescription = "Vehicle photo",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        } else {
            Image(
                painter = painterResource(id = R.drawable.ic_car_topdown),
                contentDescription = "Vehicle diagram",
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )
        }
    }
}
