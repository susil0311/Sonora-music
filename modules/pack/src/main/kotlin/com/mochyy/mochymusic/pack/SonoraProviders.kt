package com.mochyy.mochymusic.pack

import java.io.File

/** Build input only. Keep Mochy's provider implementation and attribution intact. */
object SonoraProviders {
    @JvmStatic
    fun main(args: Array<String>) {
        val source = File(args[0])
        val out = File(args[1]).resolve("sonora")
        val verified = MochyPackReader.verify(source)
        check(verified is PackVerifyResult.Verified) { "Invalid Sonora provider input: $verified" }
        val index = verified.index
        check(index.providers.isNotEmpty() && index.codePath.isNotBlank())
        val code = checkNotNull(MochyPackReader.readEntryBytes(
            source, verified.header, index.codePath, maxBytes = 64 * 1024 * 1024,
        ))
        check(out.mkdirs() || out.isDirectory)
        out.resolve("providers.bin").writeBytes(code)
        // The header and provider descriptors are needed by the bridge, not the installer.
        out.resolve("providers.idx").writeBytes(source.inputStream().use {
            it.readNBytes(verified.header.payloadOffset.toInt())
        })
        out.resolve("source.sha256").writeText(verified.packSha256)
    }
}
