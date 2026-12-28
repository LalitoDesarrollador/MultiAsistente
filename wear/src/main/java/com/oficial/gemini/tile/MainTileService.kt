package com.oficial.gemini.tile

import android.content.Context
import androidx.wear.protolayout.ActionBuilders
import androidx.wear.protolayout.DimensionBuilders.dp
import androidx.wear.protolayout.DimensionBuilders.expand
import androidx.wear.protolayout.ModifiersBuilders
import androidx.wear.protolayout.ResourceBuilders.Resources
import androidx.wear.protolayout.TimelineBuilders
import androidx.wear.protolayout.LayoutElementBuilders
import androidx.wear.protolayout.ResourceBuilders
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

private const val RESOURCES_VERSION = "3"

class MainTileService : TileService() {
    override fun onTileRequest(
        requestParams: RequestBuilders.TileRequest
    ): ListenableFuture<TileBuilders.Tile> =
        Futures.immediateFuture(buildTile(requestParams, this))

    override fun onTileResourcesRequest(
        requestParams: ResourcesRequest
    ): ListenableFuture<Resources> =
        Futures.immediateFuture(previewResources(requestParams))
}

private fun launchAssistantClickable(context: Context): ModifiersBuilders.Clickable {
    val activity = ActionBuilders.AndroidActivity.Builder()
        .setPackageName(context.packageName)
        .setClassName("com.oficial.gemini.presentation.MainActivity")
        .addKeyToExtraMapping(MainActivity.EXTRA_PAGE, ActionBuilders.AndroidIntExtra.Builder().setValue(1).build())
        .build()
    val launchAction = ActionBuilders.LaunchAction.Builder()
        .setAndroidActivity(activity)
        .build()
    return ModifiersBuilders.Clickable.Builder()
        .setId("open_gemini_assistant")
        .setOnClick(launchAction)
        .build()
}

private fun buildTile(
    requestParams: RequestBuilders.TileRequest,
    context: Context
): TileBuilders.Tile =
    TileBuilders.Tile.Builder()
        .setResourcesVersion(RESOURCES_VERSION)
        .setTileTimeline(
            TimelineBuilders.Timeline.fromLayoutElement(
                LayoutElementBuilders.Box.Builder().setWidth(expand()).setHeight(expand())
                    .setModifiers(ModifiersBuilders.Modifiers.Builder()
                        .setClickable(launchAssistantClickable(context))
                        .setSemantics(ModifiersBuilders.Semantics.Builder()
                            .setContentDescription(tr("Hablar con tu asistente privado")).build())
                        .build())
                    .addContent(LayoutElementBuilders.Column.Builder()
                        .addContent(LayoutElementBuilders.Image.Builder().setResourceId("orbitas")
                            .setWidth(dp(requestParams.deviceConfiguration.screenWidthDp * .56f))
                            .setHeight(dp(requestParams.deviceConfiguration.screenWidthDp * .56f)).build())
                        .addContent(texto(traducir(PRIVATE_ASSISTANT_NAME), 17f, 0xFFFFFFFF)).addContent(hueco(3f))
                        .addContent(texto(tr("Toca para hablar"), 13f, 0xFFB7EB73)).build())
                    .build()
            )
        )
        .build()

private fun previewResources(request: ResourcesRequest): Resources =
    Resources.Builder().setVersion(RESOURCES_VERSION)
        .addIdToImageMapping("orbitas", ResourceBuilders.ImageResource.Builder()
            .setAndroidResourceByResId(ResourceBuilders.AndroidImageResourceByResId.Builder()
                .setResourceId(R.drawable.orbitas_tile).build()).build()).build()

@Preview(device = WearDevices.SMALL_ROUND)
@Preview(device = WearDevices.LARGE_ROUND)
fun tilePreview(context: Context) = TilePreviewData(::previewResources) {
    buildTile(it, context)
}
