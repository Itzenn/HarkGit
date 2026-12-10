package com.itzenn.harkgit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.itzenn.harkgit.ui.HarkGitRoot
import com.itzenn.harkgit.ui.theme.HarkGitTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent { HarkGitTheme { HarkGitRoot() } }
    }
}
