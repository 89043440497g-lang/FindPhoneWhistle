package com.findphone.whistle

import android.app.Activity
import android.os.Bundle
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.graphics.Color
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {

    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.gravity = Gravity.CENTER
        layout.setPadding(30, 30, 30, 30)
        layout.setBackgroundColor(Color.rgb(25, 30, 45))

        val title = TextView(this)
        title.text = "НАЙДИ ТЕЛЕФОН ПО СВИСТУ"
        title.textSize = 25f
        title.setTextColor(Color.WHITE)
        title.gravity = Gravity.CENTER

        status = TextView(this)
        status.text = "Поиск выключен"
        status.textSize = 19f
        status.setTextColor(Color.GREEN)
        status.gravity = Gravity.CENTER

        val start = Button(this)
        start.text = "ВКЛЮЧИТЬ ПОИСК"

        val stop = Button(this)
        stop.text = "ОСТАНОВИТЬ"

        start.setOnClickListener {
            if (checkSelfPermission(Manifest.permission.RECORD_AUDIO)
                != PackageManager.PERMISSION_GRANTED) {

                requestPermissions(
                    arrayOf(
                        Manifest.permission.RECORD_AUDIO,
                        Manifest.permission.CAMERA
                    ), 100
                )
            } else {
                startSearch()
            }
        }

        stop.setOnClickListener {
            stopService(Intent(this, WhistleService::class.java))
            status.text = "Поиск выключен"
        }

        layout.addView(title)
        layout.addView(status)
        layout.addView(start)
        layout.addView(stop)

        setContentView(layout)
    }

    private fun startSearch() {
        val intent = Intent(this, WhistleService::class.java)

        if (Build.VERSION.SDK_INT >= 26) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }

        status.text = "СЛУШАЮ СВИСТ..."
        status.setTextColor(Color.GREEN)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(
            requestCode, permissions, grantResults
        )

        if (requestCode == 100 &&
            checkSelfPermission(Manifest.permission.RECORD_AUDIO)
            == PackageManager.PERMISSION_GRANTED) {
            startSearch()
        } else {
            status.text = "Нужно разрешить доступ к микрофону"
        }
    }
}
