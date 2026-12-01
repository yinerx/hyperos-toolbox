package com.yiner.hyperostoolbox.assistant

import java.io.BufferedReader
import java.io.InputStreamReader
import kotlin.system.exitProcess

class ShellUserService : IShellService.Stub {
    constructor()
    constructor(@Suppress("UNUSED_PARAMETER") context: android.content.Context)

    override fun destroy() {
        exitProcess(0)
    }

    override fun exec(command: String): String {
        val process = Runtime.getRuntime().exec(arrayOf("sh", "-c", command))
        val stdout = process.inputStream.bufferedReaderUse()
        val stderr = process.errorStream.bufferedReaderUse()
        val code = process.waitFor()
        return if (code == 0) {
            stdout
        } else {
            "ERROR:$code:${stderr.ifBlank { stdout }.trim()}"
        }
    }

    private fun java.io.InputStream.bufferedReaderUse(): String {
        return BufferedReader(InputStreamReader(this)).use { it.readText() }
    }
}
