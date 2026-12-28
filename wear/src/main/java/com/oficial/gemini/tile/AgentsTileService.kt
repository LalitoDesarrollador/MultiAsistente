package com.oficial.gemini.tile

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.ColorBuilders.argb
import androidx.wear.protolayout.DeviceParametersBuilders.DeviceParameters
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.DimensionBuilders.sp
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders.AndroidImageResourceByResId
import androidx.wear.protolayout.ResourceBuilders.ImageResource
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.tiles.RequestBuilders
import androidx.wear.tiles.RequestBuilders.ResourcesRequest
import androidx.wear.tiles.TileBuilders
import androidx.wear.tiles.TileService
import androidx.wear.tiles.tooling.preview.Preview
import androidx.wear.tiles.tooling.preview.TilePreviewData
import androidx.wear.tooling.preview.devices.WearDevices
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.oficial.gemini.R
import com.oficial.gemini.core.idioma.tr
import com.oficial.gemini.core.idioma.traducir
import com.oficial.gemini.presentation.MainActivity
import com.oficial.gemini.presentation.PRIVATE_ASSISTANT_NAME

private const val AGENTS_RESOURCES = "2"

/** Mosaico con una cápsula por asistente; tocarla abre su esfera y empieza a hablar. */
class AgentsTileService : TileService() {
    override fun onTileRequest(requestParams: RequestBuilders.TileRequest): ListenableFuture<TileBuilders.Tile> =
        Futures.immediateFuture(agentsTile(this, requestParams.deviceConfiguration))

    override fun onTileResourcesRequest(requestParams: ResourcesRequest): ListenableFuture<Resources> =
        Futures.immediateFuture(agentsResources())
}

/**
 * Puerta del mosaico. Si la app ya estaba abierta con el teclado encima, Android la traería al frente sin decirle qué esfera se tocó;
 * esto cierra lo que haya encima y se lo dice.
 */
class OpenAgentActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startActivity(Intent(this, MainActivity::class.java).putExtra(MainActivity.EXTRA_PAGE, intent.getIntExtra(MainActivity.EXTRA_PAGE, -1))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP))
        finish()
    }
}

/** Los dibujos salen de Hilos.kt; los guarda la galería de la versión de pruebas (GaleriaActivity). */
private val DIBUJOS = mapOf("gemini" to R.drawable.capsula_gemini, "privado" to R.drawable.capsula_privado, "duet" to R.drawable.capsula_duet)

private fun agentsResources(): Resources = Resources.Builder().setVersion(AGENTS_RESOURCES).apply {
    DIBUJOS.forEach { (id, res) -> addIdToImageMapping(id, ImageResource.Builder()
        .setAndroidResourceByResId(AndroidImageResourceByResId.Builder().setResourceId(res).build()).build()) }
}.build()

internal fun texto(texto: String, tam: Float, color: Long): LayoutElementBuilders.LayoutElement = LayoutElementBuilders.Text.Builder().setText(texto)
    .setFontStyle(LayoutElementBuilders.FontStyle.Builder().setSize(sp(tam)).setColor(argb(color.toInt()))
        .setWeight(LayoutElementBuilders.FONT_WEIGHT_BOLD).build()).build()

internal fun hueco(alto: Float): LayoutElementBuilders.LayoutElement = LayoutElementBuilders.Spacer.Builder().setHeight(dp(alto)).build()

private fun capsula(context: Context, k: Float, id: String, nombre: String, page: Int, fondo: Long, tinta: Long): LayoutElementBuilders.LayoutElement {
    val activity = ActionBuilders.AndroidActivity.Builder()
        .setPackageName(context.packageName)
        .setClassName(OpenAgentActivity::class.java.name)
        .addKeyToExtraMapping(MainActivity.EXTRA_PAGE, ActionBuilders.AndroidIntExtra.Builder().setValue(page).build())
        .build()
    val modifiers = ModifiersBuilders.Modifiers.Builder()
        .setClickable(ModifiersBuilders.Clickable.Builder().setId("agent_$page")
            .setOnClick(ActionBuilders.LaunchAction.Builder().setAndroidActivity(activity).build()).build())
        .setBackground(ModifiersBuilders.Background.Builder().setColor(argb(fondo.toInt()))
            .setCorner(ModifiersBuilders.Corner.Builder().setRadius(dp(33f * k)).build()).build())
        .setSemantics(ModifiersBuilders.Semantics.Builder().setContentDescription(tr("Hablar con {0}", traducir(nombre))).build())
        .build()
    val dentro = LayoutElementBuilders.Column.Builder()
        .addContent(LayoutElementBuilders.Image.Builder().setResourceId(id).setWidth(dp(67f * k)).setHeight(dp(76f * k)).build())
        .addContent(hueco(2f * k)).addContent(texto(traducir(nombre), 13.5f, tinta)).addContent(hueco(13f * k)).build()
    return LayoutElementBuilders.Box.Builder().setWidth(dp(67f * k)).setHeight(dp(128f * k)).setModifiers(modifiers).addContent(dentro).build()
}

private fun agentsTile(context: Context, device: DeviceParameters): TileBuilders.Tile {
    val k = device.screenWidthDp / 233f // medidas del diseño: TicWatch Pro 5
    fun separa() = LayoutElementBuilders.Spacer.Builder().setWidth(dp(5f * k)).build()
    val fila = LayoutElementBuilders.Row.Builder()
        .addContent(capsula(context, k, "gemini", "Gemini", 0, 0xFF0C2430, 0xFF91F4DC)).addContent(separa())
        .addContent(capsula(context, k, "privado", PRIVATE_ASSISTANT_NAME, 1, 0xFF18240F, 0xFFB7EB73)).addContent(separa())
        .addContent(capsula(context, k, "duet", "Duet", 2, 0xFF2C1C17, 0xFFFFC491)).build()
    val columna = LayoutElementBuilders.Column.Builder()
        .addContent(texto(tr("¿Con quién hablas?"), 14f, 0xFFFFFFFF)).addContent(hueco(11f * k)).addContent(fila).addContent(hueco(22f * k)).build()
    val root = LayoutElementBuilders.Box.Builder().setWidth(expand()).setHeight(expand()).addContent(columna).build()
    return TileBuilders.Tile.Builder().setResourcesVersion(AGENTS_RESOURCES)
        .setTileTimeline(TimelineBuilders.Timeline.fromLayoutElement(root)).build()
}

@Preview(device = WearDevices.SMALL_ROUND)
@Preview(device = WearDevices.LARGE_ROUND)
fun agentsTilePreview(context: Context) = TilePreviewData({ agentsResources() }) { agentsTile(context, it.deviceConfiguration) }
