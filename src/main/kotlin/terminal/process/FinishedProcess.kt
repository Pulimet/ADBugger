package terminal.process

import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.OutputStream

/** A completed [Process] whose output was already read, so its streams can be read again from memory. */
class FinishedProcess(private val delegate: Process, private val out: ByteArray, private val err: ByteArray) : Process() {
    override fun getOutputStream(): OutputStream = delegate.outputStream
    override fun getInputStream(): InputStream = ByteArrayInputStream(out)
    override fun getErrorStream(): InputStream = ByteArrayInputStream(err)
    override fun waitFor(): Int = delegate.waitFor()
    override fun exitValue(): Int = delegate.exitValue()
    override fun destroy() = delegate.destroy()
}
