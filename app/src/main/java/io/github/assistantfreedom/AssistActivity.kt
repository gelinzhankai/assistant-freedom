package io.github.assistantfreedom

import android.app.Activity
import android.content.Intent
import android.os.Bundle

class AssistActivity : Activity() {
    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        route()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        route()
    }

    private fun route() {
        val target = ConfigStore.read(this).component
        val opened = runCatching {
            val route = target?.let { RoutePolicy.targetIntent(this, it) } ?: return@runCatching false
            startActivity(route.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
        if (!opened) startActivity(Intent(this, MainActivity::class.java))
        finish()
    }
}
