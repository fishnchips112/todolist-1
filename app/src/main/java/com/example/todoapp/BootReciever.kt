package com.example.todoapp

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {

            val todos = loadTodos(context)

            todos.forEach {
                scheduleNotification(
                    context,
                    it.timeMillis,
                    it.note
                )
            }
        }
    }
}
