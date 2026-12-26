package com.onda.stickers.smoke

import android.app.Instrumentation
import android.os.Bundle
import com.onda.stickers.qa.QaSmokeSuite

/**
 * On-device instrumentation entry point. Delegates to the debug-only
 * [QaSmokeSuite] so `adb shell am instrument` and the in-app QA activity run
 * exactly the same checks. Results are logged under the "OndaSmoke" tag.
 */
class OndaSmokeInstrumentation : Instrumentation() {
    private var args: Bundle? = null

    override fun onCreate(arguments: Bundle?) {
        args = arguments
        super.onCreate(arguments)
        start()
    }

    override fun onStart() {
        Thread {
            val phase = args?.getString("phase") ?: "main"
            val summary = QaSmokeSuite.run(targetContext, phase)
            val bundle = Bundle().apply {
                putStringArrayList("results", ArrayList(summary.lines))
            }
            finish(if (summary.failed == 0) 0 else 1, bundle)
        }.start()
    }
}
