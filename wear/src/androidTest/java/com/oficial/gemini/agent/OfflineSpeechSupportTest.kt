package com.oficial.gemini.agent

import android.content.Intent
import android.speech.*
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class OfflineSpeechSupportTest {
    @Test fun inspectAndRequestSpanishModelIfSupported() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val done = CountDownLatch(1)
        var recognizer: SpeechRecognizer? = null
        instrumentation.runOnMainSync {
            val local = SpeechRecognizer.isOnDeviceRecognitionAvailable(context)
            println("OFFLINE_SPEECH onDeviceService=$local sdk=${android.os.Build.VERSION.SDK_INT}")
            recognizer = if (local) SpeechRecognizer.createOnDeviceSpeechRecognizer(context) else SpeechRecognizer.createSpeechRecognizer(context)
            val request = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "es-MX")
                .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            recognizer!!.checkRecognitionSupport(request, context.mainExecutor, object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    println("OFFLINE_SPEECH installed=${support.installedOnDeviceLanguages} pending=${support.pendingOnDeviceLanguages} available=${support.supportedOnDeviceLanguages} online=${support.onlineLanguages}")
                    val spanish = support.supportedOnDeviceLanguages.firstOrNull { it.startsWith("es", ignoreCase = true) }
                    if (support.installedOnDeviceLanguages.none { it.startsWith("es", true) } && spanish != null) {
                        request.putExtra(RecognizerIntent.EXTRA_LANGUAGE, spanish)
                        recognizer!!.triggerModelDownload(request)
                        println("OFFLINE_SPEECH downloadRequested=$spanish")
                    }
                    done.countDown()
                }
                override fun onError(error: Int) {
                    println("OFFLINE_SPEECH supportError=$error")
                    if (error == SpeechRecognizer.ERROR_CANNOT_CHECK_SUPPORT) {
                        runCatching { recognizer!!.triggerModelDownload(request) }
                            .onSuccess { println("OFFLINE_SPEECH downloadRequested=es-MX (unconfirmed)") }
                            .onFailure { println("OFFLINE_SPEECH downloadUnavailable=${it.javaClass.simpleName}") }
                    }
                    done.countDown()
                }
            })
        }
        println("OFFLINE_SPEECH callback=${done.await(5, TimeUnit.SECONDS)}")
        instrumentation.runOnMainSync { recognizer?.destroy() }
    }
}
