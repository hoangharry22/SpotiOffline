package com.spotioffline.core.common.ui

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.annotation.StringRes

/** The toast still showing - cancelled by the next, so a burst of them replaces itself rather than queueing. */
private var shownToast: Toast? = null

private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

/** Shows [message] in place of whichever toast is still showing. Safe to call from any thread. */
fun Context.toast(message: CharSequence) {
    val show = {
        shownToast?.cancel()
        shownToast = Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).apply { show() }
    }
    if (Looper.myLooper() == Looper.getMainLooper()) show() else mainHandler.post(show)
}

fun Context.toast(@StringRes messageRes: Int) = toast(getText(messageRes))
