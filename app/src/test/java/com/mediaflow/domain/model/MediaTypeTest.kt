package com.mediaflow.domain.model

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class MediaTypeTest {

    @Test
    fun `fromMimeType retorna VIDEO para video mp4`() {
        assertThat(MediaType.fromMimeType("video/mp4")).isEqualTo(MediaType.VIDEO)
    }

    @Test
    fun `fromMimeType retorna VIDEO para video mkv`() {
        assertThat(MediaType.fromMimeType("video/x-matroska")).isEqualTo(MediaType.VIDEO)
    }

    @Test
    fun `fromMimeType retorna AUDIO para audio mpeg`() {
        assertThat(MediaType.fromMimeType("audio/mpeg")).isEqualTo(MediaType.AUDIO)
    }

    @Test
    fun `fromMimeType retorna AUDIO para tipo desconocido`() {
        assertThat(MediaType.fromMimeType("application/octet-stream")).isEqualTo(MediaType.AUDIO)
    }

    @Test
    fun `fromMimeType retorna AUDIO para string vacio`() {
        assertThat(MediaType.fromMimeType("")).isEqualTo(MediaType.AUDIO)
    }
}
