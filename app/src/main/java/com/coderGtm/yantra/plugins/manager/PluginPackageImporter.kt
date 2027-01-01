package com.coderGtm.yantra.plugins.manager

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.coderGtm.yantra.plugins.model.PluginPackage
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.util.zip.ZipInputStream

class PluginPackageImporter(
    private val context: Context?,
    private val registry: PluginRegistry,
    private val cacheRoot: File
) {
    constructor(context: Context, registry: PluginRegistry) : this(
        context = context,
        registry = registry,
        cacheRoot = context.cacheDir
    )

    data class Result(
        val success: Boolean,
        val plugin: PluginPackage? = null,
        val errors: List<String> = emptyList()
    )

    fun importFolderUri(treeUri: Uri): Result {
        val ctx = context ?: return Result(false, errors = listOf("Android context is unavailable."))
        val stagingRoot = createStagingDir()
        return try {
            copyTree(ctx, treeUri, stagingRoot)
            installFromStaging(stagingRoot)
        } catch (e: Exception) {
            Result(false, errors = listOf("Folder import failed: ${e.message ?: e.javaClass.simpleName}"))
        } finally {
            stagingRoot.deleteRecursively()
        }
    }

    fun importZipUri(zipUri: Uri): Result {
        val ctx = context ?: return Result(false, errors = listOf("Android context is unavailable."))
        return try {
            ctx.contentResolver.openInputStream(zipUri)?.use { stream ->
                importFromZipStream(stream)
            } ?: Result(false, errors = listOf("Unable to open selected archive."))
        } catch (e: Exception) {
            Result(false, errors = listOf("Archive import failed: ${e.message ?: e.javaClass.simpleName}"))
        }
    }

    fun importFromZipStream(inputStream: InputStream): Result {
        val stagingRoot = createStagingDir()
        return try {
            extractZipSafely(inputStream, stagingRoot)
            val contentRoot = unwrapSingleRootFolderIfManifestNested(stagingRoot)
            installFromStaging(contentRoot)
        } catch (e: Exception) {
            Result(false, errors = listOf("Archive import failed: ${e.message ?: e.javaClass.simpleName}"))
        } finally {
            stagingRoot.deleteRecursively()
        }
    }

    fun importFromDirectory(sourceDir: File): Result {
        val stagingRoot = createStagingDir()
        return try {
            if (!sourceDir.isDirectory) {
                return Result(false, errors = listOf("Source directory does not exist."))
            }
            sourceDir.copyRecursively(stagingRoot, overwrite = true)
            installFromStaging(stagingRoot)
        } catch (e: Exception) {
            Result(false, errors = listOf("Import failed: ${e.message ?: e.javaClass.simpleName}"))
        } finally {
            stagingRoot.deleteRecursively()
        }
    }

    private fun installFromStaging(stagingRoot: File): Result {
        val manifest = try {
            PluginManifestParser.parseDirectory(stagingRoot)
        } catch (e: Exception) {
            return Result(false, errors = listOf("Invalid manifest: ${e.message ?: "parse error"}"))
        }

        val errors = PluginValidator.validateDirectory(stagingRoot, manifest)
        if (errors.isNotEmpty()) {
            return Result(false, errors = errors)
        }

        val packageRoot = registry.packageRoot()
        packageRoot.mkdirs()
        val target = File(packageRoot, manifest.id)
        val oldTarget = File(packageRoot, "${manifest.id}.old_${System.currentTimeMillis()}")

        if (target.exists() && !target.renameTo(oldTarget)) {
            return Result(false, errors = listOf("Could not replace existing plugin '${manifest.id}'."))
        }

        if (!stagingRoot.renameTo(target)) {
            if (!stagingRoot.copyRecursively(target, overwrite = true)) {
                if (oldTarget.exists()) oldTarget.renameTo(target)
                return Result(false, errors = listOf("Could not install plugin '${manifest.id}'."))
            }
        }

        oldTarget.deleteRecursively()
        val pkg = registry.upsert(target, manifest)
        return Result(true, plugin = pkg)
    }

    private fun extractZipSafely(inputStream: InputStream, stagingRoot: File) {
        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val outFile = PluginValidator.safeZipEntryFile(stagingRoot, entry.name)
                    ?: throw SecurityException("Unsafe zip entry path: ${entry.name}")
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    outFile.outputStream().use { output ->
                        zip.copyTo(output)
                    }
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
    }

    private fun unwrapSingleRootFolderIfManifestNested(stagingRoot: File): File {
        val directPlugin = File(stagingRoot, PluginManifestParser.PLUGIN_MANIFEST_FILE)
        val directLegacy = File(stagingRoot, PluginManifestParser.LEGACY_GUI_MANIFEST_FILE)
        if (directPlugin.isFile || directLegacy.isFile) return stagingRoot

        val children = stagingRoot.listFiles().orEmpty().filter { it.name != "__MACOSX" }
        if (children.size == 1 && children[0].isDirectory) {
            return children[0]
        }
        return stagingRoot
    }

    private fun createStagingDir(): File {
        val dir = File(cacheRoot, "yantra_plugin_import_${System.nanoTime()}")
        dir.deleteRecursively()
        dir.mkdirs()
        return dir
    }

    private fun copyTree(ctx: Context, treeUri: Uri, destination: File) {
        val documentId = DocumentsContract.getTreeDocumentId(treeUri)
        copyDocument(ctx, DocumentsContract.buildDocumentUriUsingTree(treeUri, documentId), destination)
    }

    private fun copyDocument(ctx: Context, documentUri: Uri, destination: File) {
        val resolver = ctx.contentResolver
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_DOCUMENT_ID
        )
        val cursor = resolver.query(documentUri, projection, null, null, null)
            ?: throw IOException("Unable to read selected folder.")

        cursor.use {
            if (!it.moveToFirst()) throw IOException("Selected folder is empty or inaccessible.")
            val mime = it.getString(1)
            if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                destination.mkdirs()
                val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                    documentUri,
                    DocumentsContract.getDocumentId(documentUri)
                )
                val childCursor = resolver.query(childrenUri, projection, null, null, null)
                    ?: throw IOException("Unable to list plugin files.")
                childCursor.use { children ->
                    while (children.moveToNext()) {
                        val name = children.getString(0) ?: continue
                        val childMime = children.getString(1) ?: ""
                        if (name == "." || name == ".." || name.contains('/') || name.contains('\\')) continue
                        val childDocId = children.getString(
                            children.getColumnIndexOrThrow(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                        )
                        val childUri = DocumentsContract.buildDocumentUriUsingTree(documentUri, childDocId)
                        val childTarget = File(destination, name)
                        if (childMime == DocumentsContract.Document.MIME_TYPE_DIR) {
                            copyDocument(ctx, childUri, childTarget)
                        } else {
                            copyFile(ctx, childUri, childTarget)
                        }
                    }
                }
            } else {
                copyFile(ctx, documentUri, destination)
            }
        }
    }

    private fun copyFile(ctx: Context, uri: Uri, destination: File) {
        destination.parentFile?.mkdirs()
        ctx.contentResolver.openInputStream(uri)?.use { input ->
            destination.outputStream().use { output -> input.copyTo(output) }
        } ?: throw IOException("Unable to read ${destination.name}.")
    }
}
