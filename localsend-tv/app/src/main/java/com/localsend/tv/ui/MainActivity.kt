package com.localsend.tv.ui

import android.content.Intent
import android.os.Bundle
import androidx.fragment.app.FragmentActivity
import com.localsend.tv.R
import com.localsend.tv.service.LocalSendServerService
import com.localsend.tv.ui.home.HomeFragment
import com.localsend.tv.ui.receive.ReceiveConfirmActivity
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : FragmentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Start background server
        LocalSendServerService.start(this)

        if (savedInstanceState == null) {
            supportFragmentManager.beginTransaction()
                .replace(R.id.main_container, HomeFragment())
                .commit()
        }

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent?) {
        if (intent?.action == "com.localsend.tv.INCOMING") {
            // Show incoming transfer UI if we have a pending session
            startActivity(Intent(this, ReceiveConfirmActivity::class.java))
        }
    }
}
