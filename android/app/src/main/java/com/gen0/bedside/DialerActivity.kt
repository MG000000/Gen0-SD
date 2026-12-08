package com.gen0.bedside

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.Toast
import androidx.activity.ComponentActivity

class DialerActivity : ComponentActivity() {
    private lateinit var numberInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        numberInput = EditText(this).apply {
            hint = "رقم الهاتف"
            inputType = android.text.InputType.TYPE_CLASS_PHONE
            textSize = 26f
            gravity = Gravity.CENTER
            setText(intent.data?.schemeSpecificPart.orEmpty())
        }

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(24, 16, 24, 16)
        }
        root.addView(numberInput, LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ))

        val keys = GridLayout(this).apply {
            columnCount = 3
            rowCount = 4
        }
        listOf("1", "2", "3", "4", "5", "6", "7", "8", "9", "*", "0", "#").forEach { key ->
            keys.addView(Button(this).apply {
                text = key
                textSize = 22f
                setOnClickListener { numberInput.append(key) }
            }, GridLayout.LayoutParams().apply {
                width = 110
                height = 64
                setMargins(4, 2, 4, 2)
            })
        }
        root.addView(keys)
        root.addView(Button(this).apply {
            text = "اتصال"
            setOnClickListener { placeCall() }
        })
        setContentView(root)
    }

    private fun placeCall() {
        val number = numberInput.text.toString().trim()
        if (number.isBlank()) return
        if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), REQUEST_CALL_PHONE)
            return
        }
        getSystemService(TelecomManager::class.java).placeCall(
            Uri.fromParts("tel", number, null),
            Bundle()
        )
        startActivity(
            Intent(this, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        )
        finish()
    }

    @Deprecated("Deprecated in Android")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_CALL_PHONE && grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
            placeCall()
        } else if (requestCode == REQUEST_CALL_PHONE) {
            Toast.makeText(this, "لا يمكن إجراء المكالمة بدون إذن الاتصال", Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        private const val REQUEST_CALL_PHONE = 102
    }
}
