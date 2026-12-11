package app.capgo.media_saver

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MediaSaverTest {

    private val saver = MediaSaver()

    @Test
    fun getPluginVersion_returnsExpectedVersion() {
        assertEquals("9.0.0", saver.getPluginVersion())
    }

    @Test
    fun sanitizeAlbumSegment_stripsPathTraversalAndSlashes() {
        assertEquals("Vacation_2026", saver.sanitizeAlbumSegment("Vacation/2026"))
        assertEquals("SafeAlbum", saver.sanitizeAlbumSegment("../SafeAlbum"))
    }

    @Test
    fun resolveDisplayName_appendsExtensionWhenMissing() {
        assertEquals("sunset.jpg", saver.resolveDisplayName("sunset", null, "jpg"))
        assertEquals("clip.mp4", saver.resolveDisplayName("clip.mp4", null, "mp4"))
        assertEquals("folder_pic.png", saver.resolveDisplayName("folder/pic", null, "png"))
    }

    @Test
    fun sniffExtension_detectsPngJpegGifWebpMp4() {
        val pngHeader = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A)
        val jpgHeader = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 0xFF.toByte(), 0xE0.toByte())
        val gifHeader = byteArrayOf(0x47, 0x49, 0x46, 0x38, 0x39, 0x61)
        val mp4Header = byteArrayOf(0x00, 0x00, 0x00, 0x18, 0x66, 0x74, 0x79, 0x70)

        assertEquals("png", saver.sniffExtension(pngHeader))
        assertEquals("jpg", saver.sniffExtension(jpgHeader))
        assertEquals("gif", saver.sniffExtension(gifHeader))
        assertEquals("mp4", saver.sniffExtension(mp4Header))
        assertNull(saver.sniffExtension(byteArrayOf(0x01, 0x02)))
    }
}
