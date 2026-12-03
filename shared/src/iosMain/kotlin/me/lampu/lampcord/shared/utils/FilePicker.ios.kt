package me.lampu.lampcord.shared.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.uikit.LocalUIViewController
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.ObjCObjectVar
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.usePinned
import kotlinx.cinterop.value
import platform.Foundation.NSData
import platform.Foundation.NSError
import platform.Foundation.NSFileHandle
import platform.Foundation.NSURL
import platform.Foundation.closeFile
import platform.Foundation.fileHandleForReadingAtPath
import platform.UIKit.UIDocumentPickerDelegateProtocol
import platform.UIKit.UIDocumentPickerMode
import platform.UIKit.UIDocumentPickerViewController
import platform.darwin.NSObject
import platform.UniformTypeIdentifiers.UTTypeItem

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
@Composable
actual fun FilePicker(
    show: Boolean,
    onFileSelected: (List<Pair<String, ByteArray>>) -> Unit,
    onDismiss: () -> Unit
) {
    val presenter = LocalUIViewController.current
    val delegate = remember {
        object : NSObject(), UIDocumentPickerDelegateProtocol {
            var onPicked: ((List<NSURL>) -> Unit)? = null
            var onCancelled: (() -> Unit)? = null

            override fun documentPicker(controller: UIDocumentPickerViewController, didPickDocumentsAtURLs: List<*>) {
                onPicked?.invoke(didPickDocumentsAtURLs.filterIsInstance<NSURL>())
            }

            override fun documentPickerWasCancelled(controller: UIDocumentPickerViewController) {
                onCancelled?.invoke()
            }
        }
    }

    LaunchedEffect(show) {
        if (!show) return@LaunchedEffect
        delegate.onPicked = { urls ->
            val files = urls.mapNotNull { url -> readUrl(url) }
            if (files.isNotEmpty()) onFileSelected(files)
            onDismiss()
        }
        delegate.onCancelled = { onDismiss() }

        val picker = UIDocumentPickerViewController(forOpeningContentTypes = listOf(UTTypeItem), asCopy = true)
        picker.allowsMultipleSelection = true
        picker.delegate = delegate
        presenter.presentViewController(picker, animated = true, completion = null)
    }
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun readUrl(url: NSURL): Pair<String, ByteArray>? {
    val accessed = url.startAccessingSecurityScopedResource()
    return try {
        val path = url.path ?: return null
        val name = url.lastPathComponent ?: "file"
        val file = NSFileHandle.fileHandleForReadingAtPath(path) ?: return null
        try {
            val data = memScoped {
                val err = alloc<ObjCObjectVar<NSError?>>()
                err.value = null
                val d = file.readDataToEndOfFileAndReturnError(err.ptr)
                if (err.value != null) null else d
            } ?: return null
            val length = data.length.toInt()
            if (length <= 0) return name to ByteArray(0)
            val bytes = ByteArray(length)
            bytes.usePinned { pinned ->
                platform.posix.memcpy(pinned.addressOf(0), data.bytes, data.length)
            }
            name to bytes
        } finally {
            file.closeFile()
        }
    } catch (_: Throwable) {
        null
    } finally {
        if (accessed) url.stopAccessingSecurityScopedResource()
    }
}
