package com.codewithrish.pdfreader.ui.screen.tools

import com.codewithrish.pdfreader.core.pdf.PdfTool

internal fun readToolPins(value: String?): List<PdfTool> = value.orEmpty()
    .split(',')
    .mapNotNull { name -> PdfTool.entries.firstOrNull { it.name == name } }
    .distinct()

internal fun toggleToolPin(pinned: List<PdfTool>, tool: PdfTool): List<PdfTool> =
    if (tool in pinned) pinned - tool else listOf(tool) + pinned
