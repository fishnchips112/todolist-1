package com.example.todoapp

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.example.todoapp.ui.theme.ToDoAppTheme
import java.util.Calendar
import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    private val notificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { /* no-op */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        requestNotificationPermission()
        createNotificationChannel()

        setContent {
            ToDoAppTheme {
                TodoScreen()
            }
        }
    }

    private fun requestNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permission = Manifest.permission.POST_NOTIFICATIONS
            if (ContextCompat.checkSelfPermission(
                    this,
                    permission
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(permission)
            }
        }
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            "todo_channel",
            "Todo Notifications",
            NotificationManager.IMPORTANCE_HIGH
        )
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(channel)
    }
}


@Composable
fun TodoScreen() {
    val context = LocalContext.current
    val calendar = remember { Calendar.getInstance() }

    var note by remember { mutableStateOf("") }
    var pickedDate by remember { mutableStateOf("No date") }
    var pickedTime by remember { mutableStateOf("No time") }

    val todoList = remember {
        mutableStateListOf<TodoItem>().apply {
            addAll(loadTodos(context).sortedBy { it.timeMillis })
        }
    }




    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {

        TextField(
            value = note,
            onValueChange = { note = it },
            label = { Text("What to do?") },
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(modifier = Modifier.height(8.dp))

        Button(onClick = {
            android.app.DatePickerDialog(
                context,
                { _, y, m, d ->
                    calendar.set(y, m, d)
                    pickedDate = "$d/${m + 1}/$y"
                },
                calendar.get(Calendar.YEAR),
                calendar.get(Calendar.MONTH),
                calendar.get(Calendar.DAY_OF_MONTH)
            ).show()
        }) {
            Text("Pick Date: $pickedDate")
        }

        Spacer(modifier = Modifier.height(8.dp))

        Button(onClick = {
            android.app.TimePickerDialog(
                context,
                { _, h, min ->
                    calendar.set(Calendar.HOUR_OF_DAY, h)
                    calendar.set(Calendar.MINUTE, min)
                    pickedTime = "%02d:%02d".format(h, min)
                },
                calendar.get(Calendar.HOUR_OF_DAY),
                calendar.get(Calendar.MINUTE),
                true
            ).show()
        }) {
            Text("Pick Time: $pickedTime")
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                if (pickedDate == "No date" || pickedTime == "No time") {
                    android.widget.Toast
                        .makeText(context, "Please select date and time", android.widget.Toast.LENGTH_SHORT)
                        .show()
                    return@Button
                }

                val selectedTime = calendar.timeInMillis
                val now = System.currentTimeMillis()

                if (selectedTime <= now) {
                    android.widget.Toast
                        .makeText(context, "Time must be in the future", android.widget.Toast.LENGTH_SHORT)
                        .show()
                    return@Button
                }

                if (todoList.any { it.note == note && it.timeMillis == selectedTime }) {
                    android.widget.Toast
                        .makeText(context, "Task already exists", android.widget.Toast.LENGTH_SHORT)
                        .show()
                    return@Button
                }

                val oneYearFromNow = now + (365L * 24 * 60 * 60 * 1000)

                if (selectedTime > oneYearFromNow) {
                    android.widget.Toast
                        .makeText(context, "Task cannot be more than 1 year ahead", android.widget.Toast.LENGTH_SHORT)
                        .show()
                    return@Button
                }

                val todo = TodoItem(
                    note = note,
                    timeMillis = selectedTime,
                    displayTime = "$pickedDate $pickedTime"
                )

                todoList.add(todo)
                todoList.sortBy { it.timeMillis }
                saveTodos(context, todoList)

                scheduleNotification(context, todo.timeMillis, todo.note)

                note = ""
            },
            enabled = note.isNotBlank()
        ) {
            Text("Add Task")
        }


        Spacer(modifier = Modifier.height(24.dp))

        Divider()

        Text(
            text = "Your Tasks",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(vertical = 8.dp)
        )

        todoList.forEach { todo ->
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .padding(12.dp)
                        .fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column {
                        Text(todo.note)
                        Text(
                            todo.displayTime,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Button(onClick =
                        {
                        cancelNotification(context, todo.timeMillis)
                        todoList.remove(todo)
                        saveTodos(context, todoList)
                    }) {
                        Text("Delete")
                    }
                }
            }
        }
    }
}

fun scheduleNotification(context: Context, time: Long, note: String) {
    val intent = Intent(context, NotificationReceiver::class.java)
    intent.putExtra("note", note)

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        time.toInt(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    alarmManager.set(
        AlarmManager.RTC_WAKEUP,
        time,
        pendingIntent
    )
}

fun cancelNotification(context: Context, time: Long) {
    val intent = Intent(context, NotificationReceiver::class.java)

    val pendingIntent = PendingIntent.getBroadcast(
        context,
        time.toInt(),
        intent,
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    val alarmManager =
        context.getSystemService(Context.ALARM_SERVICE) as AlarmManager

    alarmManager.cancel(pendingIntent)
}


fun saveTodos(context: Context, todos: List<TodoItem>) {
    val prefs = context.getSharedPreferences("todos", Context.MODE_PRIVATE)
    val editor = prefs.edit()

    val serialized = todos.joinToString("|") {
        "${it.note};${it.timeMillis};${it.displayTime}"
    }

    editor.putString("todo_list", serialized)
    editor.apply()
}

fun loadTodos(context: Context): List<TodoItem> {
    val prefs = context.getSharedPreferences("todos", Context.MODE_PRIVATE)
    val data = prefs.getString("todo_list", "") ?: ""

    if (data.isBlank()) return emptyList()

    val now = System.currentTimeMillis()

    val validTodos = data.split("|").mapNotNull {
        val parts = it.split(";")
        if (parts.size == 3) {
            val time = parts[1].toLong()
            if (time > now) {
                TodoItem(
                    parts[0],
                    time,
                    parts[2]
                )
            } else null
        } else null
    }


    saveTodos(context, validTodos)

    return validTodos
}
