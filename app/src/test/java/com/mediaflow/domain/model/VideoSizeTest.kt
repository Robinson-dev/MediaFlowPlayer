package com.mediaflow.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VideoSizeTest {

    @Test
    fun `aspectRatio calcula correctamente para 1920x1080`() {
        assertThat(VideoSize(1920, 1080).aspectRatio).isWithin(0.001f).of(16f / 9f)
    }

    @Test
    fun `aspectRatio calcula correctamente para 1280x720`() {
        assertThat(VideoSize(1280, 720).aspectRatio).isWithin(0.001f).of(16f / 9f)
    }

    @Test
    fun `aspectRatio retorna 16-9 cuando height es cero`() {
        assertThat(VideoSize(100, 0).aspectRatio).isWithin(0.001f).of(16f / 9f)
    }

    @Test
    fun `isLandscape retorna true cuando width mayor a height`() {
        assertThat(VideoSize(1920, 1080).isLandscape).isTrue()
    }

    @Test
    fun `isLandscape retorna false cuando height mayor a width`() {
        assertThat(VideoSize(1080, 1920).isLandscape).isFalse()
    }

    @Test
    fun `isLandscape retorna false cuando width igual a height`() {
        assertThat(VideoSize(1080, 1080).isLandscape).isFalse()
    }
}
