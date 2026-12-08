package ir.hfathi.setwise

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.ui.tooling.preview.Preview
import ir.hfathi.setwise.video.AndroidVideoPlayerLab
import ir.hfathi.setwise.video.VideoLabApp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)

        setContent {
            VideoLabApp { labels, colors, onBack -> AndroidVideoPlayerLab(labels, colors, onBack) }
        }
    }
}

@Preview
@Composable
fun AppAndroidPreview() {
    App()
}
