package model

import java.awt.BasicStroke
import java.awt.Color
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

/** Where screenshots are stored and how they are named and listed. */
object Gallery {
    /** Shell form of [dir], used in adb pull commands. */
    const val SHELL_DIR = "~/.adbugger/screenshots"

    fun dir(home: String = System.getProperty("user.home")) = File(home, ".adbugger/screenshots")

    fun fileName(serial: String, stamp: Long) = "snap_${BugReport.safeName(serial)}_$stamp.png"

    /** Name of the annotated copy of [file], so the original stays untouched. */
    fun annotatedName(file: File, stamp: Long) = "${file.nameWithoutExtension.substringBefore("_edit")}_edit$stamp.png"

    /** Pictures in [dir], newest first. */
    fun list(dir: File): List<File> =
        dir.listFiles { f -> f.isFile && f.extension.equals("png", ignoreCase = true) }
            ?.sortedWith(compareByDescending<File> { it.lastModified() }.thenByDescending { it.name })
            .orEmpty()

    fun thumbnail(file: File, maxSide: Int): BufferedImage? {
        val source = runCatching { ImageIO.read(file) }.getOrNull() ?: return null
        val scale = maxSide.toDouble() / max(source.width, source.height)
        if (scale >= 1.0) return source
        val w = max(1, (source.width * scale).toInt())
        val h = max(1, (source.height * scale).toInt())
        return BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB).also { out ->
            out.createGraphics().apply {
                setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR)
                drawImage(source, 0, 0, w, h, null)
                dispose()
            }
        }
    }
}

/** A mark drawn on a screenshot. Coordinates are fractions (0..1) of the image, so they survive any display size. */
sealed interface Annotation {
    val x1: Float
    val y1: Float
    val x2: Float
    val y2: Float

    data class Rectangle(override val x1: Float, override val y1: Float, override val x2: Float, override val y2: Float) : Annotation
    data class Arrow(override val x1: Float, override val y1: Float, override val x2: Float, override val y2: Float) : Annotation
}

object Annotator {
    private val MARK = Color(0xFF, 0x3B, 0x30)

    fun render(source: BufferedImage, marks: List<Annotation>): BufferedImage {
        val out = BufferedImage(source.width, source.height, BufferedImage.TYPE_INT_ARGB)
        val g = out.createGraphics()
        g.drawImage(source, 0, 0, null)
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        val stroke = max(3f, max(source.width, source.height) / 250f)
        g.stroke = BasicStroke(stroke, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g.color = MARK
        marks.forEach { mark ->
            val x1 = mark.x1 * source.width
            val y1 = mark.y1 * source.height
            val x2 = mark.x2 * source.width
            val y2 = mark.y2 * source.height
            when (mark) {
                is Annotation.Rectangle ->
                    g.drawRect(minOf(x1, x2).toInt(), minOf(y1, y2).toInt(), kotlin.math.abs(x2 - x1).toInt(), kotlin.math.abs(y2 - y1).toInt())
                is Annotation.Arrow -> {
                    g.drawLine(x1.toInt(), y1.toInt(), x2.toInt(), y2.toInt())
                    val angle = atan2((y2 - y1).toDouble(), (x2 - x1).toDouble())
                    val head = stroke * 5
                    for (side in listOf(-0.5, 0.5)) {
                        g.drawLine(
                            x2.toInt(), y2.toInt(),
                            (x2 - head * cos(angle + side)).toInt(), (y2 - head * sin(angle + side)).toInt(),
                        )
                    }
                }
            }
        }
        g.dispose()
        return out
    }

    /** Writes a marked copy of [file] next to it and returns the new file, or null when the image cannot be read. */
    fun saveCopy(file: File, marks: List<Annotation>, stamp: Long = System.currentTimeMillis()): File? {
        val source = runCatching { ImageIO.read(file) }.getOrNull() ?: return null
        val target = File(file.parentFile, Gallery.annotatedName(file, stamp))
        ImageIO.write(render(source, marks), "png", target)
        return target
    }
}
