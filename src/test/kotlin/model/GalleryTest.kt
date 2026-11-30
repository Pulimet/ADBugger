package model

import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.io.path.createTempDirectory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class GalleryTest {
    private fun png(file: File, w: Int = 100, h: Int = 50) {
        ImageIO.write(BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).apply {
            for (x in 0 until w) for (y in 0 until h) setRGB(x, y, 0xFFFFFFFF.toInt())
        }, "png", file)
    }

    @Test
    fun `names are safe and annotated copies do not stack suffixes`() {
        assertEquals("snap_192.168.1.5_5555_7.png", Gallery.fileName("192.168.1.5:5555", 7))
        assertEquals("snap_x_1_edit9.png", Gallery.annotatedName(File("snap_x_1_edit5.png"), 9))
    }

    @Test
    fun `list returns only png files, newest first`() {
        val dir = createTempDirectory().toFile()
        val old = File(dir, "a.png").also { png(it); it.setLastModified(1000) }
        val new = File(dir, "b.PNG").also { png(it); it.setLastModified(5000) }
        File(dir, "c.txt").writeText("x")
        assertEquals(listOf(new, old), Gallery.list(dir))
        assertEquals(emptyList(), Gallery.list(File(dir, "missing")))
    }

    @Test
    fun `thumbnail keeps the aspect ratio and never enlarges`() {
        val file = File(createTempDirectory().toFile(), "a.png").also { png(it, 400, 200) }
        val thumb = Gallery.thumbnail(file, 100)!!
        assertEquals(100 to 50, thumb.width to thumb.height)
        assertEquals(400, Gallery.thumbnail(file, 1000)!!.width)
        assertNull(Gallery.thumbnail(File("missing.png"), 100))
    }

    @Test
    fun `annotating writes a copy with marks and keeps the original`() {
        val file = File(createTempDirectory().toFile(), "a.png").also { png(it) }
        val copy = Annotator.saveCopy(file, listOf(Annotation.Rectangle(0.1f, 0.1f, 0.9f, 0.9f), Annotation.Arrow(0f, 0f, 1f, 1f)), 3)!!
        assertEquals("a_edit3.png", copy.name)
        assertEquals(0xFFFFFFFF.toInt(), ImageIO.read(file).getRGB(10, 5))
        assertNotEquals(0xFFFFFFFF.toInt(), ImageIO.read(copy).getRGB(10, 5))
        assertNull(Annotator.saveCopy(File("missing.png"), emptyList()))
    }
}
