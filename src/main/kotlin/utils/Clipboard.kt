package utils

import java.awt.datatransfer.Clipboard
import java.awt.Image
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException

object Clipboard {
    fun copyAllLogsToClipboard(clipboard: Clipboard, list: List<String>) {
        val logs = list.joinToString("\n")
        clipboard.setContents(StringSelection(logs), null)
    }

    fun copyImage(clipboard: Clipboard, image: Image) {
        clipboard.setContents(ImageSelection(image), null)
    }

    private class ImageSelection(private val image: Image) : Transferable {
        override fun getTransferDataFlavors() = arrayOf(DataFlavor.imageFlavor)
        override fun isDataFlavorSupported(flavor: DataFlavor) = flavor == DataFlavor.imageFlavor
        override fun getTransferData(flavor: DataFlavor): Any {
            if (!isDataFlavorSupported(flavor)) throw UnsupportedFlavorException(flavor)
            return image
        }
    }
}
