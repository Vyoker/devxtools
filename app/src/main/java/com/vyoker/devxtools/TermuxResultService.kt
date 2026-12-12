package com.vyoker.devxtools

import android.app.IntentService
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper

/**
 * Menerima hasil perintah Termux yang dikirim balik lewat PendingIntent
 * (intent RUN_COMMAND). Kunci bundle mengikuti TermuxConstants:
 * bundle "result" berisi stdout, stderr, exitCode, err, errmsg.
 * Parser dibuat toleran: kalau nama kunci berubah di versi Termux
 * berikutnya, isi bundle tetap ditampilkan apa adanya.
 */
@Suppress("DEPRECATION")
class TermuxResultService : IntentService("TermuxResultService") {

    data class Result(
        val executionId: Int,
        val stdout: String,
        val stderr: String,
        val exitCode: Int,
        val err: Int,
        val errmsg: String
    )

    companion object {
        const val EXTRA_EXECUTION_ID = "devxtools_execution_id"

        @Volatile
        var listener: ((Result) -> Unit)? = null
    }

    override fun onHandleIntent(intent: Intent?) {
        if (intent == null) return
        val executionId = intent.getIntExtra(EXTRA_EXECUTION_ID, 0)
        val bundle = findResultBundle(intent)
        val result = if (bundle != null) {
            Result(
                executionId = executionId,
                stdout = bundle.getString("stdout") ?: "",
                stderr = bundle.getString("stderr") ?: "",
                exitCode = bundle.getInt("exitCode", -1),
                err = bundle.getInt("err", -1),
                errmsg = bundle.getString("errmsg") ?: ""
            )
        } else {
            Result(
                executionId = executionId,
                stdout = "",
                stderr = "",
                exitCode = -1,
                err = 1,
                errmsg = "Termux tidak mengirim bundle hasil. " +
                    "Pastikan versi Termux 0.109 atau lebih baru."
            )
        }
        Handler(Looper.getMainLooper()).post { listener?.invoke(result) }
    }

    private fun findResultBundle(intent: Intent): Bundle? {
        intent.getBundleExtra("result")?.let { return it }
        val extras = intent.extras ?: return null
        for (key in extras.keySet()) {
            @Suppress("DEPRECATION")
            val value = extras.get(key)
            if (value is Bundle && (value.containsKey("stdout") || value.containsKey("err"))) {
                return value
            }
        }
        return null
    }
}
