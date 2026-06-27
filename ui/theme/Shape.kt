package com.mediaflow.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.ui.unit.dp

val Shapes = Shapes(
    extraSmall = RoundedCornerShape(4.dp),
    small = RoundedCornerShape(8.dp), // Un poco más redondeado para elementos pequeños
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(24.dp), // Para tarjetas más grandes o botones
    extraLarge = RoundedCornerShape(32.dp)
)
