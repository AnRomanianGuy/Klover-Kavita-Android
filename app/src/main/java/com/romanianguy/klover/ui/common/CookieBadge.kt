package com.romanianguy.klover.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp

// an icon on a cookie-shaped tile, the app's mark for a notice or a section
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CookieBadge(icon: ImageVector, container: Color, content: Color, size: Int = 48) {
    Box(Modifier.size(size.dp), contentAlignment = Alignment.Center) {
        Box(Modifier.size(size.dp).clip(MaterialShapes.Cookie9Sided.toShape()).background(container))
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size((size / 2).dp))
    }
}
