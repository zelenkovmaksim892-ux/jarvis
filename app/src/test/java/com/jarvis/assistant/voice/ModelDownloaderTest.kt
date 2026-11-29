package com.jarvis.assistant.voice

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class ModelDownloaderTest {
    @get:Rule val tmp = TemporaryFolder()

    private fun tarBz2(vararg entries: Pair<String, String?>): File {
        val f = File.createTempFile("model-", ".tar.bz2", tmp.root)
        TarArchiveOutputStream(BZip2CompressorOutputStream(f.outputStream())).use { tar ->
            // The second TarArchiveEntry constructor argument preserves absolute paths
            // so the security test can create a genuinely absolute-path TAR entry.
            for ((name, content) in entries) {
                val bytes = content?.toByteArray() ?: ByteArray(0)
                tar.putArchiveEntry(TarArchiveEntry(name, true).apply { size = bytes.size.toLong() })
                tar.write(bytes)
                tar.closeArchiveEntry()
            }
        }
        return f
    }

    @Test
    fun russianOfflineRecognizerIsTheDefaultAndUsesPinnedZipformerFiles() {
        val model = SpeechModel.spec("ru")!!
        assertEquals(SpeechModel.URL, model.url)
        assertEquals(24_110_855L, model.archiveSize)
        assertEquals(SpeechModel.ARCHIVE_SHA256, model.archiveSha256)
        assertEquals("encoder.int8.onnx", model.encoder)
        assertEquals("decoder.onnx", model.decoder)
        assertEquals("joiner.int8.onnx", model.joiner)
        assertEquals("zipformer2", model.modelType)
        assertTrue(model.keepFiles.containsAll(setOf(model.encoder, model.decoder, model.joiner, "tokens.txt")))
        assertEquals(model, SpeechModel.RUSSIAN)
    }

    @Test
    fun englishOfflineRecognizerRemainsAvailableForRealEngineTests() {
        val model = SpeechModel.spec("en")!!
        assertEquals(SpeechModel.ENGLISH_URL, model.url)
        assertEquals("encoder.onnx", model.encoder)
        assertEquals("decoder.onnx", model.decoder)
        assertEquals("joiner.onnx", model.joiner)
        assertEquals("zipformer2", model.modelType)
        assertEquals(model, SpeechModel.ENGLISH)
    }

    @Test
    fun unsupportedLanguageDoesNotSelectTheWrongOfflineModel() {
        assertEquals(null, SpeechModel.spec("hi"))
        assertEquals(null, SpeechModel.spec("pl"))
    }

    @Test
    fun unpacksKokoroLayoutWithoutTopFolder() {
        val archive = tarBz2(
            "kokoro-int8-en-v0_19/" to null,
            "kokoro-int8-en-v0_19/voices.bin" to "v",
            "kokoro-int8-en-v0_19/model.int8.onnx" to "m",
            "kokoro-int8-en-v0_19/espeak-ng-data/" to null,
            "kokoro-int8-en-v0_19/espeak-ng-data/en_dict" to "d",
        )
        val target = File(tmp.root, "kokoro").apply { mkdirs(); resolve("old.txt").writeText("stale") }
        ModelDownloader.unpack(archive, target, ModelDownloader::openTarBz2)
        assertEquals("v", target.resolve("voices.bin").readText())
        assertEquals("d", target.resolve("espeak-ng-data/en_dict").readText())
        assertFalse("old install replaced", target.resolve("old.txt").exists())
        assertFalse("staging cleaned up", File(tmp.root, "kokoro.new").exists())
    }


    @Test
    fun rejectsAbsoluteWindowsAndTraversalPathsBeforeExtraction() {
        assertTrue(runCatching { ModelDownloader.validateArchivePath("/top/escape.txt") }.isFailure)
        assertTrue(runCatching { ModelDownloader.validateArchivePath("C:/top/escape.txt") }.isFailure)
        assertTrue(runCatching { ModelDownloader.validateArchivePath("top\\..\\escape.txt") }.isFailure)
        assertTrue(runCatching { ModelDownloader.validateArchivePath("top/../../escape.txt") }.isFailure)
        assertTrue(runCatching { ModelDownloader.validateArchivePath("top/./escape.txt") }.isFailure)
    }


    @Test
    fun verifiesPinnedArchiveSizeAndSha256() {
        val archive = tmp.newFile("pinned.tar.bz2").apply { writeText("trusted model archive") }
        val digest = MessageDigest.getInstance("SHA-256").digest(archive.readBytes())
            .joinToString("") { "%02x".format(it) }
        ModelDownloader.verifyArchive(archive, archive.length(), digest)
        assertTrue(runCatching {
            ModelDownloader.verifyArchive(archive, archive.length() + 1, digest)
        }.isFailure)
        assertTrue(runCatching {
            ModelDownloader.verifyArchive(archive, archive.length(), "0".repeat(64))
        }.isFailure)
    }

    @Test
    fun rejectsPathTraversal() {
        val archive = tarBz2("top/../../evil.txt" to "x")
        val target = File(tmp.root, "kokoro").apply { mkdirs(); resolve("keep.txt").writeText("keep") }
        val failed = runCatching { ModelDownloader.unpack(archive, target, ModelDownloader::openTarBz2) }.isFailure
        assertTrue(failed)
        assertFalse(File(tmp.root.parentFile, "evil.txt").exists())
        assertTrue("existing install untouched", target.resolve("keep.txt").exists())
    }

    @Test
    fun downloadUrlValidationRejectsUntrustedHostsAndNonHttps() {
        assertTrue(runCatching { ModelDownloader.validateDownloadUrl("https://github.com/owner/repo/releases/download/v1/model.tar.bz2") }.isSuccess)
        assertTrue(runCatching { ModelDownloader.validateDownloadUrl("https://release-assets.githubusercontent.com/asset") }.isSuccess)
        assertTrue(runCatching { ModelDownloader.validateDownloadUrl("https://evil.example/model.tar.bz2") }.isFailure)
        assertTrue(runCatching { ModelDownloader.validateDownloadUrl("http://github.com/model.tar.bz2") }.isFailure)
        assertTrue(runCatching { ModelDownloader.validateDownloadUrl("https://github.com.evil.example/model.tar.bz2") }.isFailure)
    }
}
