package com.codewithrish.pdfreader.ui.screen.gallery

import com.codewithrish.pdfreader.ui.screen.gallery.player.videoTime
import com.codewithrish.pdfreader.ui.screen.home.DocumentType
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class VideoMediaTest {
    @Test
    fun commonVideoExtensionsAndProviderMimeIdentifyVideo() {
        assertThat(DocumentType.from("film.MP4", null)).isEqualTo(DocumentType.VIDEO)
        assertThat(DocumentType.from("film.mkv", "application/octet-stream")).isEqualTo(DocumentType.VIDEO)
        assertThat(DocumentType.from("untitled", "video/custom")).isEqualTo(DocumentType.VIDEO)
        assertThat(DocumentType.from("picture.webp", "image/webp")).isEqualTo(DocumentType.IMAGE)
    }

    @Test
    fun timeLabelsHandleHoursAndUnknownDuration() {
        assertThat(videoTime(3_661_200)).isEqualTo("1:01:01")
        assertThat(videoTime(70_000)).isEqualTo("1:10")
        assertThat(videoTime(-1)).isEqualTo("0:00")
    }
}
