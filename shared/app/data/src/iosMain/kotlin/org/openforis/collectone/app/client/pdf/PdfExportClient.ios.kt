/*
 * Copyright 2026 The Collect One Authors.
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not use this file except
 * in compliance with the License. You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed under the License
 * is distributed on an "AS IS" BASIS, WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express
 * or implied. See the License for the specific language governing permissions and limitations under
 * the License.
 */
package org.openforis.collectone.app.client.pdf

import co.touchlab.kermit.Logger
import kotlinx.cinterop.BetaInteropApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import platform.Foundation.NSData
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSThread
import platform.Foundation.NSURL
import platform.Foundation.create
import platform.Foundation.writeToFile
import platform.QuickLook.QLPreviewController
import platform.QuickLook.QLPreviewControllerDataSourceProtocol
import platform.QuickLook.QLPreviewControllerDelegateProtocol
import platform.QuickLook.QLPreviewItemProtocol
import platform.UIKit.UIApplication
import platform.UIKit.UISceneActivationStateForegroundActive
import platform.UIKit.UIViewController
import platform.UIKit.UIWindow
import platform.UIKit.UIWindowScene
import platform.darwin.NSInteger
import platform.darwin.NSObject
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

private val log = Logger.withTag("PdfExport")

// Retained while Quick Look is on screen because QLPreviewController keeps weak references to its
// dataSource and delegate.
private var activePreviewSession: PdfPreviewSession? = null

/** Writes exported PDFs to the iOS temporary directory and previews them with Quick Look. */
internal actual fun platformCanShareFiles(): Boolean = false

internal actual fun platformSavePdf(fileName: String, bytes: ByteArray) {
  writePdfToTemp(fileName, bytes)
}

internal actual fun platformPreviewPdf(fileName: String, bytes: ByteArray): Boolean {
  val fileUrl = writePdfToTemp(fileName, bytes) ?: return false
  val item = PdfPreviewItem(url = fileUrl, title = fileName)
  if (NSThread.isMainThread()) {
    return presentPreview(item)
  }
  dispatch_async(dispatch_get_main_queue()) { presentPreview(item) }
  return true
}

internal actual fun platformSharePdf(
  fileName: String,
  title: String,
  bytes: ByteArray,
  onResult: (PdfExportResult) -> Unit,
) {
  platformSavePdf(fileName, bytes)
  onResult(PdfExportResult.SAVED)
}

@OptIn(ExperimentalForeignApi::class, BetaInteropApi::class)
private fun writePdfToTemp(fileName: String, bytes: ByteArray): NSURL? {
  val dir = NSTemporaryDirectory().trimEnd('/')
  val path = "$dir/$fileName"
  val nsData =
    if (bytes.isEmpty()) {
      NSData()
    } else {
      bytes.usePinned { pinned ->
        NSData.create(bytes = pinned.addressOf(0), length = bytes.size.toULong())
      }
    }
  if (!nsData.writeToFile(path, atomically = true)) {
    log.e { "Couldn't write PDF to $path" }
    return null
  }
  log.d { "Saved PDF to $path" }
  return NSURL.fileURLWithPath(path)
}

private fun presentPreview(item: PdfPreviewItem): Boolean {
  if (!QLPreviewController.canPreviewItem(item)) {
    log.w { "Quick Look cannot preview ${item.previewItemTitle()}" }
    return false
  }
  val presenter = topViewController()
  if (presenter == null) {
    log.w { "No view controller to present PDF preview for ${item.previewItemTitle()}" }
    return false
  }
  val session = PdfPreviewSession(item) { activePreviewSession = null }
  val controller =
    QLPreviewController().apply {
      dataSource = session
      delegate = session
    }
  activePreviewSession = session
  presenter.presentViewController(controller, animated = true, completion = null)
  return true
}

private fun topViewController(): UIViewController? {
  val application = UIApplication.sharedApplication
  val scenes = application.connectedScenes.filterIsInstance<UIWindowScene>()
  val scene =
    scenes.firstOrNull { it.activationState == UISceneActivationStateForegroundActive }
      ?: scenes.firstOrNull()
  val sceneWindows = scene?.windows?.filterIsInstance<UIWindow>().orEmpty()
  val window =
    sceneWindows.firstOrNull { it.isKeyWindow() }
      ?: sceneWindows.firstOrNull()
      ?: application.keyWindow
      ?: application.windows.firstOrNull() as? UIWindow
  var top = window?.rootViewController
  while (true) {
    top = top?.presentedViewController ?: break
  }
  return top
}

private class PdfPreviewItem(private val url: NSURL, private val title: String) :
  NSObject(), QLPreviewItemProtocol {
  override fun previewItemURL(): NSURL = url

  override fun previewItemTitle(): String = title
}

private class PdfPreviewSession(
  private val item: PdfPreviewItem,
  private val onDismiss: () -> Unit,
) : NSObject(), QLPreviewControllerDataSourceProtocol, QLPreviewControllerDelegateProtocol {
  override fun numberOfPreviewItemsInPreviewController(controller: QLPreviewController): NSInteger =
    1L

  override fun previewController(
    controller: QLPreviewController,
    previewItemAtIndex: NSInteger,
  ): QLPreviewItemProtocol = item

  override fun previewControllerDidDismiss(controller: QLPreviewController) {
    onDismiss()
  }
}
