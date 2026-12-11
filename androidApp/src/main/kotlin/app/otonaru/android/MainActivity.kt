package app.otonaru.android

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import app.otonaru.ui.OtonaruApp

class MainActivity : ComponentActivity() {
    private lateinit var player: AndroidPlayer

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        player = AndroidPlayer(this)
        val library = (application as OtonaruApplication).library
        setContent { OtonaruApp(library, player) }
    }

    override fun onDestroy() {
        player.close()
        super.onDestroy()
    }
}
