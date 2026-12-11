package com.k2fsa.sherpa.onnx.dictation.engine

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.GZIPOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class ModelDirectoryInspectorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun extractZipWithWindowsBackslashesAndWrapperDir_unwrapsAndDetectsKokoro() {
        val baos = ByteArrayOutputStream()
        ZipOutputStream(baos).use { zos ->
            fun putEntry(name: String, content: ByteArray = ByteArray(0)) {
                zos.putNextEntry(ZipEntry(name))
                if (content.isNotEmpty()) zos.write(content)
                zos.closeEntry()
            }
            putEntry("""kokoro-en-v0_19\model.onnx""", ByteArray(1024) { 1 })
            putEntry("""kokoro-en-v0_19\tokens.txt""", "a 1\n".toByteArray())
            putEntry("""kokoro-en-v0_19\voices.bin""", ByteArray(64) { 2 })
            putEntry("""kokoro-en-v0_19\lexicon-en-us.txt""", "hello || h ə l oʊ\n".toByteArray())
            putEntry("""kokoro-en-v0_19\espeak-ng-data\voices\""")
            putEntry("""kokoro-en-v0_19\espeak-ng-data\en_dict""", ByteArray(16) { 3 })
        }

        val zipBytes = baos.toByteArray()
        val staging = tempFolder.newFolder("staging_zip")
        ModelDirectoryInspector.extractZipStreamToDir(
            rawInput = ByteArrayInputStream(zipBytes),
            stagingDir = staging,
            totalCompressedBytes = zipBytes.size.toLong()
        )

        val normalizedRoot = ModelDirectoryInspector.normalizeExtractedModelRoot(staging)
        assertEquals("kokoro-en-v0_19", normalizedRoot.name)

        val modelsRoot = tempFolder.newFolder("internal_models_zip")
        val finalName = ModelDirectoryInspector.commitNormalizedDirToTarget(
            normalizedSource = normalizedRoot,
            modelsRoot = modelsRoot,
            desiredFolderName = "kokoro-en-v0_19_import_package"
        )
        assertEquals("kokoro-en-v0_19", finalName)

        val scanned = ModelDirectoryInspector.findModelCoreFiles(File(modelsRoot, finalName))
        assertEquals(ModelArchitecture.KOKORO, scanned.modelType)
        assertTrue(scanned.isUsable)
        assertTrue(File(scanned.mainOnnxPath).exists())
        assertTrue(File(scanned.tokensPath).exists())
        assertTrue(File(scanned.voicesPath).exists())
        assertTrue(File(scanned.lexiconPath).exists())
        assertTrue(File(scanned.dataDirPath).isDirectory)
    }

    @Test
    fun extractTarBz2AndTarGz_unwrapsNestedDirAndDetectsUsableKokoro() {
        fun buildTarBytes(): ByteArray {
            val tarOut = ByteArrayOutputStream()
            TarArchiveOutputStream(tarOut).use { tos ->
                tos.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                fun addFile(path: String, data: ByteArray) {
                    val entry = TarArchiveEntry(path)
                    entry.size = data.size.toLong()
                    tos.putArchiveEntry(entry)
                    tos.write(data)
                    tos.closeArchiveEntry()
                }
                addFile("kokoro-en-v0_19/model.onnx", ByteArray(512) { 7 })
                addFile("kokoro-en-v0_19/tokens.txt", "a 1\n".toByteArray())
                addFile("kokoro-en-v0_19/voices.bin", ByteArray(32) { 8 })
                addFile("kokoro-en-v0_19/lexicon-en-us.txt", "world || w ɜː l d\n".toByteArray())
            }
            return tarOut.toByteArray()
        }

        val tarBytes = buildTarBytes()

        // 1. .tar.bz2
        val bz2Baos = ByteArrayOutputStream()
        BZip2CompressorOutputStream(bz2Baos).use { it.write(tarBytes) }
        val bz2Bytes = bz2Baos.toByteArray()
        val stagingBz2 = tempFolder.newFolder("staging_bz2")
        ModelDirectoryInspector.extractTarStreamToDir(
            rawInput = ByteArrayInputStream(bz2Bytes),
            format = DetectedArchiveFormat.TAR_BZ2,
            stagingDir = stagingBz2,
            totalCompressedBytes = bz2Bytes.size.toLong()
        )
        val rootBz2 = ModelDirectoryInspector.normalizeExtractedModelRoot(stagingBz2)
        val scannedBz2 = ModelDirectoryInspector.findModelCoreFiles(rootBz2)
        assertEquals(ModelArchitecture.KOKORO, scannedBz2.modelType)
        assertTrue(scannedBz2.isUsable)

        // 2. .tar.gz
        val gzBaos = ByteArrayOutputStream()
        GZIPOutputStream(gzBaos).use { it.write(tarBytes) }
        val gzBytes = gzBaos.toByteArray()
        val stagingGz = tempFolder.newFolder("staging_gz")
        ModelDirectoryInspector.extractTarStreamToDir(
            rawInput = ByteArrayInputStream(gzBytes),
            format = DetectedArchiveFormat.TAR_GZ,
            stagingDir = stagingGz,
            totalCompressedBytes = gzBytes.size.toLong()
        )
        val rootGz = ModelDirectoryInspector.normalizeExtractedModelRoot(stagingGz)
        val scannedGz = ModelDirectoryInspector.findModelCoreFiles(rootGz)
        assertEquals(ModelArchitecture.KOKORO, scannedGz.modelType)
        assertTrue(scannedGz.isUsable)
    }

    @Test
    fun normalizeArchiveEntryPath_rejectsZipSlipTraversal() {
        for (malicious in listOf("../evil.txt", """..\..\evil.txt""", "foo/../../bar.onnx")) {
            var threw = false
            try {
                ModelDirectoryInspector.normalizeArchiveEntryPath(malicious)
            } catch (_: SecurityException) {
                threw = true
            }
            assertTrue("Expected SecurityException for $malicious", threw)
        }
    }

    @Test
    fun detectArchiveFormat_usesMagicBytesEvenWithoutExtension() {
        val zipHdr = byteArrayOf(0x50, 0x4B, 0x03, 0x04)
        val bz2Hdr = byteArrayOf(0x42, 0x5A, 0x68, 0x39)
        val gzHdr = byteArrayOf(0x1F, 0x8B.toByte(), 0x08, 0x00)
        val rarHdr = byteArrayOf(0x52, 0x61, 0x72, 0x21)
        val sevenZHdr = byteArrayOf(0x37, 0x7A, 0xBC.toByte(), 0xAF.toByte(), 0x27, 0x1C)
        val onnxHdr = byteArrayOf(0x08, 0x0A, 0x12, 0x07)

        assertEquals(DetectedArchiveFormat.ZIP, ModelDirectoryInspector.detectArchiveFormat(zipHdr, 4, "download_item"))
        assertEquals(DetectedArchiveFormat.SINGLE_FILE, ModelDirectoryInspector.detectArchiveFormat(zipHdr, 4, "weights.pth"))
        assertEquals(DetectedArchiveFormat.TAR_BZ2, ModelDirectoryInspector.detectArchiveFormat(bz2Hdr, 4, "archive_no_ext"))
        assertEquals(DetectedArchiveFormat.TAR_GZ, ModelDirectoryInspector.detectArchiveFormat(gzHdr, 4, "archive_no_ext"))
        assertEquals(DetectedArchiveFormat.UNSUPPORTED_ARCHIVE, ModelDirectoryInspector.detectArchiveFormat(rarHdr, 4, "file"))
        assertEquals(DetectedArchiveFormat.UNSUPPORTED_ARCHIVE, ModelDirectoryInspector.detectArchiveFormat(sevenZHdr, 6, "file"))
        assertEquals(DetectedArchiveFormat.SINGLE_FILE, ModelDirectoryInspector.detectArchiveFormat(onnxHdr, 4, "model.onnx"))
    }

    @Test
    fun inspectOnnxMetadata_identifiesKokoroPiperAndDisguisedPyTorch() {
        val kokoroFile = tempFolder.newFile("kokoro_test.onnx")
        kokoroFile.writeBytes(ByteArray(128) { 0x08 } + "kokoro v0.19 af_bella bm_lewis style_dim speaker2id".toByteArray())
        val kokoroMeta = ModelDirectoryInspector.inspectOnnxMetadata(kokoroFile)
        assertFalse(kokoroMeta.isPyTorchArchive)
        assertTrue(kokoroMeta.isKokoro)
        assertTrue(kokoroMeta.isKokoroEnV019)
        assertEquals("kokoro-en-v0_19", kokoroMeta.suggestedFolderName)

        val piperFile = tempFolder.newFile("piper_test.onnx")
        piperFile.writeBytes(ByteArray(128) { 0x08 } + "piper en_US vits sample_rate 22050".toByteArray())
        val piperMeta = ModelDirectoryInspector.inspectOnnxMetadata(piperFile)
        assertFalse(piperMeta.isPyTorchArchive)
        assertFalse(piperMeta.isKokoro)
        assertTrue(piperMeta.isPiperOrVits)

        val disguisedPt = tempFolder.newFile("fake_model.onnx")
        disguisedPt.writeBytes(byteArrayOf(0x50, 0x4B, 0x03, 0x04) + "archive/data.pkl".toByteArray())
        val ptMeta = ModelDirectoryInspector.inspectOnnxMetadata(disguisedPt)
        assertTrue(ptMeta.isPyTorchArchive)
    }

    @Test
    fun repairBackslashFilenamesInDir_fixesLegacyFlatWindowsFiles() {
        val brokenDir = tempFolder.newFolder("broken_legacy")
        File(brokenDir, """kokoro-en-v0_19\model.onnx""").writeBytes(ByteArray(256) { 1 })
        File(brokenDir, """kokoro-en-v0_19\tokens.txt""").writeText("a 1\n")
        File(brokenDir, """kokoro-en-v0_19\voices.bin""").writeBytes(ByteArray(32) { 2 })
        File(brokenDir, """kokoro-en-v0_19\lexicon.txt""").writeText("test || t ɛ s t\n")
        File(brokenDir, """kokoro-en-v0_19\espeak-ng-data\voices\""").writeBytes(ByteArray(0))

        ModelDirectoryInspector.repairBackslashFilenamesInDir(brokenDir)
        val scanned = ModelDirectoryInspector.findModelCoreFiles(brokenDir)
        assertEquals(ModelArchitecture.KOKORO, scanned.modelType)
        assertTrue(scanned.isUsable)
        assertFalse(File(brokenDir, """kokoro-en-v0_19\tokens.txt""").exists())
        assertTrue(File(brokenDir, "kokoro-en-v0_19/tokens.txt").exists())
        assertTrue(File(brokenDir, "kokoro-en-v0_19/espeak-ng-data/voices").isDirectory)
    }
}
