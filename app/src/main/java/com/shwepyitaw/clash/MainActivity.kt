package com.shwepyitaw.clash

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {
    private lateinit var voice: BurmeseVoice

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        voice = BurmeseVoice(this)
        setContentView(GameView(this, voice))
    }

    override fun onDestroy() {
        voice.release()
        super.onDestroy()
    }
}
