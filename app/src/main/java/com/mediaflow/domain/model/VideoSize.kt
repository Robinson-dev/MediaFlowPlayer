package com.mediaflow.domain.model

data class VideoSize(val width: Int, val height: Int) {
    val aspectRatio: Float get() = if (height == 0) 16f / 9f else width.toFloat() / height
    val isLandscape: Boolean get() = width > height
}
