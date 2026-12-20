package com.codewithrish.pdfreader.ui.components

import com.codewithrish.pdfreader.core.analytics.GrowthEvent
import com.codewithrish.pdfreader.core.analytics.LocalAnalyticsHelper
import com.codewithrish.pdfreader.core.analytics.track
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.RecognizerIntent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.codewithrish.pdfreader.R
import com.codewithrish.pdfreader.core.designsystem.icon.CwrIcons
import com.codewithrish.pdfreader.ui.theme.studioPalette
import com.codewithrish.pdfreader.ui.theme.studioGlassFill
import com.codewithrish.pdfreader.ui.theme.studioGlassRim

@Composable
internal fun DocumentSearchTopBar(
    query: String?,
    onQueryChange: (String?) -> Unit,
    hint: String = stringResource(R.string.search_documents),
    compact: Boolean = false,
) {
    val analytics = LocalAnalyticsHelper.current
    val palette = studioPalette()
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    var focusOnOpen by remember { mutableStateOf(false) }

    val voiceSearch = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            val spokenQuery = result.data
                ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
                ?.firstOrNull { it.isNotBlank() }
                ?.trim()
            if (spokenQuery != null) {
                focusOnOpen = false
                focusManager.clearFocus()
                keyboard?.hide()
                onQueryChange(spokenQuery)
            }
        }
    }

    fun launchVoiceSearch() {
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_PROMPT, hint)
        }
        try {
            voiceSearch.launch(intent)
            analytics.track(GrowthEvent.SEARCH_OPEN, "input" to "voice")
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(context, R.string.voice_search_unavailable, Toast.LENGTH_SHORT).show()
        }
    }

    fun closeSearch() {
        focusOnOpen = false
        keyboard?.hide()
        onQueryChange(null)
    }

    BackHandler(enabled = query != null) { closeSearch() }

    val idleHeight = if (compact) 50.dp else 56.dp
    if (query == null) {
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = if (compact) 5.dp else 8.dp),
            shape = CircleShape,
            color = Color.Transparent,
            contentColor = palette.ink,
            border = BorderStroke(1.dp, studioGlassRim(palette)),
        ) {
            Row(
                modifier = Modifier.background(studioGlassFill(palette)).heightIn(min = idleHeight).padding(end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f)
                        .heightIn(min = idleHeight)
                        .semantics { contentDescription = hint }
                        .clickable {
                            analytics.track(GrowthEvent.SEARCH_OPEN, "input" to "keyboard")
                            focusOnOpen = true
                            onQueryChange("")
                        }
                        .padding(start = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(CwrIcons.Search, contentDescription = null)
                    Text(
                        text = hint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
                VoiceSearchButton(onClick = ::launchVoiceSearch)
            }
        }
    } else {
        Surface(color = Color.Transparent, contentColor = palette.ink) {
            Column(Modifier.background(studioGlassFill(palette))) {
                Row(
                    modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = ::closeSearch) {
                        Icon(CwrIcons.BackArrow, contentDescription = stringResource(R.string.close_pdf_search))
                    }
                    BasicTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        modifier = Modifier.weight(1f)
                            .padding(horizontal = 4.dp, vertical = 12.dp)
                            .focusRequester(focusRequester)
                            .semantics { contentDescription = hint },
                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
                        decorationBox = { innerTextField ->
                            Box {
                                if (query.isEmpty()) {
                                    Text(
                                        text = hint,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                                innerTextField()
                            }
                        },
                    )
                    if (query.isEmpty()) {
                        VoiceSearchButton(onClick = ::launchVoiceSearch)
                    } else {
                        IconButton(onClick = {
                            onQueryChange("")
                            focusRequester.requestFocus()
                            keyboard?.show()
                        }) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(R.string.clear_pdf_search))
                        }
                    }
                }
                HorizontalDivider()
            }
        }
        LaunchedEffect(Unit) {
            if (focusOnOpen) {
                focusRequester.requestFocus()
                keyboard?.show()
                focusOnOpen = false
            }
        }
    }
}

@Composable
private fun VoiceSearchButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(
            Icons.Default.Mic,
            contentDescription = stringResource(R.string.voice_search),
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
