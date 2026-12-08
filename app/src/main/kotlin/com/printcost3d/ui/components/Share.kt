package com.printcost3d.ui.components

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.printcost3d.export.SharePayload

fun Context.sharePayload(payload: SharePayload) {
    val intent = Intent(Intent.ACTION_SEND).apply {
        type = payload.mime
        if (payload.uri != null) {
            putExtra(Intent.EXTRA_STREAM, payload.uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        payload.text?.let { putExtra(Intent.EXTRA_TEXT, it) }
        putExtra(Intent.EXTRA_SUBJECT, payload.title)
    }
    try {
        startActivity(Intent.createChooser(intent, payload.title))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(this, payload.title, Toast.LENGTH_SHORT).show()
    }
}
