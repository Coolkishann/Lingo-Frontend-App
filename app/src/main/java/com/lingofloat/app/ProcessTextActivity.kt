package com.lingofloat.app

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import com.lingofloat.app.data.ImproveResult
import com.lingofloat.app.data.LingoApiClient
import com.lingofloat.app.data.LingoPreferences
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

private sealed class ProcessUiState {
    data object Loading : ProcessUiState()
    data class Error(val message: String) : ProcessUiState()
    data class ReadOnlyResult(val improvedText: String) : ProcessUiState()
}

class ProcessTextActivity : ComponentActivity() {

    private val apiClient = LingoApiClient()
    private lateinit var prefs: LingoPreferences
    private var requestJob: Job? = null

    private var sourceText: String = ""
    private var isReadOnly: Boolean = false
    private var uiState by mutableStateOf<ProcessUiState>(ProcessUiState.Loading)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        prefs = LingoPreferences(this)
        sourceText = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.trim().orEmpty()
        isReadOnly = intent.getBooleanExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, false)

        if (sourceText.isEmpty()) {
            Toast.makeText(this, "Select some text first.", Toast.LENGTH_SHORT).show()
            setResult(RESULT_CANCELED)
            finish()
            return
        }

        setContent {
            ProcessTextPill(
                state = uiState,
                onRetry = { runImprove() },
                onCopyAndClose = { text ->
                    copyToClipboard(text)
                    Toast.makeText(this, "Copied to clipboard", Toast.LENGTH_SHORT).show()
                    setResult(RESULT_CANCELED)
                    finish()
                },
                onClose = {
                    requestJob?.cancel()
                    setResult(RESULT_CANCELED)
                    finish()
                }
            )
        }

        runImprove()
    }

    override fun onDestroy() {
        requestJob?.cancel()
        super.onDestroy()
    }

    private fun runImprove() {
        requestJob?.cancel()
        uiState = ProcessUiState.Loading

        val style = prefs.defaultStyle

        requestJob = lifecycleScope.launch {
            when (val result = apiClient.improveText(prefs.backendUrl, sourceText, style)) {
                is ImproveResult.Success -> {
                    val wordCount = sourceText.split(Regex("\\s+")).count { it.isNotBlank() }
                    prefs.recordImprovement(wordCount)

                    if (!isReadOnly) {
                        val out = Intent().apply {
                            putExtra(Intent.EXTRA_PROCESS_TEXT, result.improvedText)
                        }
                        setResult(RESULT_OK, out)
                        finish()
                    } else {
                        uiState = ProcessUiState.ReadOnlyResult(result.improvedText)
                    }
                }

                is ImproveResult.Error -> {
                    uiState = ProcessUiState.Error(result.message)
                }
            }
        }
    }

    private fun copyToClipboard(text: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("LingoFloat", text))
    }
}

@Composable
private fun ProcessTextPill(
    state: ProcessUiState,
    onRetry: () -> Unit,
    onCopyAndClose: (String) -> Unit,
    onClose: () -> Unit
) {
    val isError = state is ProcessUiState.Error
    val containerColor = if (isError) Color(0xFFFEF2F2) else Color(0xFFFAF9F5)
    val borderColor = if (isError) Color(0xFFFECACA) else Color(0xFFE6DFD8)

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        shape = RoundedCornerShape(22.dp),
        color = containerColor,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 10.dp
    ) {
        when (state) {
            is ProcessUiState.Loading -> {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.2.dp,
                        color = Color(0xFF4F46E5)
                    )
                    Text(
                        text = "Improving...",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF141413),
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Cancel",
                        tint = Color(0xFF6C6A64),
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = onClose)
                    )
                }
            }

            is ProcessUiState.Error -> {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = state.message,
                        fontSize = 13.sp,
                        color = Color(0xFFC64545),
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onRetry,
                        modifier = Modifier.height(34.dp),
                        shape = RoundedCornerShape(14.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4F46E5),
                            contentColor = Color.White
                        )
                    ) {
                        Text(text = "Retry", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close",
                        tint = Color(0xFF6C6A64),
                        modifier = Modifier
                            .size(20.dp)
                            .clickable(onClick = onClose)
                    )
                }
            }

            is ProcessUiState.ReadOnlyResult -> {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "IMPROVED TEXT",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color(0xFF4F46E5),
                            letterSpacing = 0.8.sp
                        )
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close",
                            tint = Color(0xFF6C6A64),
                            modifier = Modifier
                                .size(20.dp)
                                .clickable(onClick = onClose)
                        )
                    }
                    Text(
                        text = state.improvedText,
                        fontSize = 14.sp,
                        color = Color(0xFF141413),
                        lineHeight = 20.sp
                    )
                    Button(
                        onClick = { onCopyAndClose(state.improvedText) },
                        modifier = Modifier.fillMaxWidth().height(38.dp),
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4F46E5),
                            contentColor = Color.White
                        )
                    ) {
                        Text(text = "Copy & Close", fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}
