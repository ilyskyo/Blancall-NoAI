// Copyright (c) 2026 ilyskyo
// SPDX-License-Identifier: MIT

package com.ilyskyo.blancall.util

import android.content.Context
import android.net.Uri
import com.tom_roush.pdfbox.android.PDFBoxResourceLoader
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.text.PDFTextStripper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 文档组导入专用的 PDF 逐页文本抽取。
 *
 * 与 [FileTextExtractor] 的区别：这里保留页边界。角色识别、逐页对齐、
 * 章节切分都需要「第 N 页」这一层；整篇拼成一个字符串会丢失页码映射。
 * 不渲染页面、不加载图片位图，避免 20MB+ 教材 PDF 在导入时 OOM。
 */
object DocumentPdfExtractor {

    data class PdfDocumentText(
        val fileName: String,
        val pageCount: Int,
        val pages: List<String>,
    )

    suspend fun extract(context: Context, uri: Uri): PdfDocumentText = withContext(Dispatchers.IO) {
        runCatching { PDFBoxResourceLoader.init(context) }
        val fileName = FileTextExtractor.getFileName(context, uri)
            ?: "document-${System.currentTimeMillis()}.pdf"
        val input = context.contentResolver.openInputStream(uri)
            ?: throw IllegalStateException("\u65E0\u6CD5\u6253\u5F00\u6587\u4EF6")
        input.use { stream ->
            PDDocument.load(stream).use { document ->
                val count = document.numberOfPages
                val pages = ArrayList<String>(count)
                val stripper = PDFTextStripper()
                for (page in 1..count) {
                    stripper.startPage = page
                    stripper.endPage = page
                    val raw = stripper.getText(document)
                    pages += raw
                        .replace("\r\n", "\n")
                        .replace('\r', '\n')
                        .replace(Regex("[\\u0000-\\u0008\\u000B\\u000C\\u000E-\\u001F\\u007F]"), "")
                }
                PdfDocumentText(fileName = fileName, pageCount = count, pages = pages)
            }
        }
    }
}
