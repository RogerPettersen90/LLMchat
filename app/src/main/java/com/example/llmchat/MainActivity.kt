package com.example.llmchat

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.llmchat.ui.ChatScreen
import com.example.llmchat.ui.ChatViewModel
import com.example.llmchat.ui.theme.LLMchatTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Hoisted here so the chosen theme wraps the whole app and the same
            // ViewModel instance backs both the theme and the chat screen.
            val viewModel: ChatViewModel = viewModel()
            val state by viewModel.uiState.collectAsStateWithLifecycle()

            LLMchatTheme(darkTheme = state.darkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    ChatScreen(viewModel)
                }
            }
        }
    }
}
