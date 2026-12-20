package com.codewithrish.pdfreader.ui.screen.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.common.util.DataUnitConverter
import com.codewithrish.pdfreader.core.designsystem.component.CwrText
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons
import com.codewithrish.pdfreader.core.model.home.Document
import com.codewithrish.pdfreader.ui.components.HeartExplosionAnimation
import com.codewithrish.pdfreader.ui.theme.Shape
import com.codewithrish.pdfreader.ui.theme.materialColor
import com.codewithrish.pdfreader.ui.theme.materialTextStyle
import com.codewithrish.pdfreader.ui.theme.pdfRedColor
import org.joda.time.DateTime

@Composable
fun DocumentDetails(
    document: Document,
    optionOneIcon: ImageVector? = null,
    optionTwoIcon: ImageVector? = null,
    optionIconSize: Dp = 24.dp,
    optionOneIconTint: Color = materialColor().onSurface,
    optionTwoIconTint: Color = materialColor().onSurface,
    modifier: Modifier = Modifier,
    onDocumentClick: (Document) -> Unit = {},
    optionOneClick: (Long, Boolean) -> Unit = { _, _ -> },
    optionTwoClick: (Document) -> Unit = { },
) {
    var bookmarkOffset by remember { mutableStateOf(Offset.Zero) }
    var animationKey by remember { mutableIntStateOf(0) }
    var isBookmarked by remember { mutableStateOf(document.bookmarked) }

    Box(
        modifier = modifier
            .fillMaxWidth() // Ensure the Box expands to full width
            .clickable {
                onDocumentClick(document)
            }
    ) {
        // Main content Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
        ) {
            // Thumbnail Icon
            Image(
                painter = painterResource(
                    id = when (document.mimeType) {
                        DocumentType.PDF.name -> if (document.isLocked) R.drawable.ic_pdf_locked else R.drawable.ic_pdf
                        DocumentType.WORD.name -> R.drawable.ic_doc
                        DocumentType.PPT.name -> R.drawable.ic_ppt
                        DocumentType.EXCEL.name -> R.drawable.ic_xls
                        DocumentType.CSV.name -> R.drawable.ic_csv
                        DocumentType.TXT.name -> R.drawable.ic_txt
                        DocumentType.EBOOK.name -> R.drawable.ic_ebook
                        else -> R.drawable.ic_unsupported
                    }
                ),
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            // Document Details
            Column(
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.Start,
                modifier = Modifier.weight(1f)
            ) {
                CwrText(
                    text = document.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = materialTextStyle().bodyMedium.copy(
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.2.sp
                    ),
                    modifier = Modifier.padding(vertical = 4.dp)
                )
                CwrText(
                    text = "${DataUnitConverter.formatDataSize(document.size)}  |  ${DateTime(document.modifiedMillis).toString("dd MMM yyyy")}",
                    style = materialTextStyle().bodySmall.copy(
                        letterSpacing = 1.sp
                    ),
                    modifier = Modifier.padding(vertical = 4.dp)
                )
            }
            // Bookmark Icon
            optionOneIcon?.let {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(Shape.small)
                        .background(Color.Transparent)
                        .onGloballyPositioned { coordinates ->
                            // Capture the global position and adjust for the parent layout's position
                            bookmarkOffset = coordinates.positionInRoot()
                        }
                        .clickable(
                            onClick = {
                                isBookmarked = !isBookmarked
                                optionOneClick(document.id, isBookmarked)
                                if (isBookmarked) {
                                    animationKey++
                                }
                            },
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isBookmarked) CwrIcons.BookmarkAdded else CwrIcons.BookmarkAdd,
                        contentDescription = null,
                        tint = if (isBookmarked) pdfRedColor else materialColor().onSurface,
                        modifier = Modifier.size(optionIconSize)
                    )
                }
            }
            // More Options Icon
            optionTwoIcon?.let {
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(Shape.small)
                        .background(Color.Transparent)
                        .clickable(
                            onClick = { optionTwoClick(document) },
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = optionTwoIcon,
                        contentDescription = null,
                        tint = optionTwoIconTint,
                        modifier = Modifier.size(optionIconSize)
                    )
                }
            }
        }

        // HeartExplosionAnimation - Positioned absolutely
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .wrapContentHeight() // Ensure the Box covers the entire layout
        ) {
            HeartExplosionAnimation(
                key = animationKey,
                isLiked = document.bookmarked,
                modifier = Modifier
                    .offset {
                        // Adjust the animation position relative to the parent layout
                        IntOffset(
                            x = bookmarkOffset.x.toInt(),
                            y = 0
                        )
                    }
                    .fillMaxHeight() // Allow animation to expand fully vertically
            )
        }

        // Horizontal Divider
        HorizontalDivider(
            thickness = 1.dp,
            color = materialColor().outlineVariant.copy(alpha = 0.2f),
            modifier = Modifier.align(Alignment.BottomCenter)
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun DocumentDetailsPreview() {
    DocumentDetails(
        document = Document(
            id = 1,
            path = "path",
            uri = "uri",
            name = "Rishabh Resume.pdf",
            dateTime = 123456789,
            mimeType = DocumentType.PDF.name,
            size = 123456789,
            bookmarked = false,
            isLocked = false,
        ),
    )
}