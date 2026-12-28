package com.oficial.gemini.complication

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.oficial.gemini.R
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.presentation.MainActivity

class MainComplicationService : SuspendingComplicationDataSourceService() {
    override fun getPreviewData(type: ComplicationType): ComplicationData? =
        if (type == ComplicationType.SHORT_TEXT) createComplicationData() else null

    override suspend fun onComplicationRequest(
        request: ComplicationRequest
    ): ComplicationData = createComplicationData()

    private fun createComplicationData(): ComplicationData {
        val launchIntent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return ShortTextComplicationData.Builder(
            text = PlainComplicationText.Builder(
                getString(R.string.complication_short_text)
            ).build(),
            contentDescription = PlainComplicationText.Builder(
                tr("Abrir Multi Asistente")
            ).build()
        )
            .setTapAction(pendingIntent)
            .build()
    }
}
