package com.fosskit.phone.telecom

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class CallActionReceiver : BroadcastReceiver() {

    companion object {
        const val ACTION_ANSWER = "com.fosskit.phone.ACTION_ANSWER"
        const val ACTION_DECLINE = "com.fosskit.phone.ACTION_DECLINE"
        const val ACTION_END = "com.fosskit.phone.ACTION_END"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ANSWER -> CallManager.answer()
            ACTION_DECLINE, ACTION_END -> CallManager.rejectOrEnd()
        }
    }
}