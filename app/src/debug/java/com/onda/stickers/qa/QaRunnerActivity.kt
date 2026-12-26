package com.onda.stickers.qa

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.util.TypedValue
import android.widget.ScrollView
import android.widget.TextView

/**
 * Debug-only entry point to run [QaSmokeSuite] from adb:
 *   adb shell am start -n com.onda.stickers/.qa.QaRunnerActivity --es phase main
 *   adb shell am start -n com.onda.stickers/.qa.QaRunnerActivity --es phase verify_persist
 * Results are shown on screen and logged under the "OndaSmoke" tag.
 */
class QaRunnerActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val output = TextView(this).apply {
            setTextIsSelectable(true)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setTextColor(Color.rgb(23, 19, 31))
            setBackgroundColor(Color.rgb(255, 253, 249))
            setPadding(32, 48, 32, 48)
            text = "Onda QA running..."
        }
        setContentView(ScrollView(this).apply { addView(output) })
        val phase = intent?.getStringExtra("phase") ?: "main"
        Thread {
            val summary = QaSmokeSuite.run(applicationContext, phase)
            runOnUiThread {
                output.text = buildString {
                    appendLine("Onda QA · phase=$phase · pass=${summary.passed} fail=${summary.failed}")
                    appendLine()
                    summary.lines.forEach { appendLine(it); appendLine() }
                }
            }
        }.start()
    }
}
