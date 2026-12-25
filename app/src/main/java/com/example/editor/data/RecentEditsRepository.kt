package com.example.editor.data

import android.content.Context
import com.example.editor.model.Adjustments
import com.example.editor.model.CropRect
import com.example.editor.model.DrawStroke
import com.example.editor.model.EditState
import com.example.editor.model.NormalizedPoint
import com.example.editor.model.RecentEditRecord
import com.example.editor.model.TextOverlay
import com.example.editor.model.TextOverlayStyle
import org.json.JSONArray
import org.json.JSONObject

class RecentEditsRepository(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadRecentEdits(): List<RecentEditRecord> {
        val raw = prefs.getString(KEY_RECENT_EDITS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.getJSONObject(i)
                    add(
                        RecentEditRecord(
                            id = obj.getString("id"),
                            sourceType = obj.getString("sourceType"),
                            sourceKey = obj.getString("sourceKey"),
                            title = obj.getString("title"),
                            updatedAtMillis = obj.getLong("updatedAtMillis"),
                            presetId = obj.optString("presetId", "original"),
                            editCount = obj.optInt("editCount", 0),
                            savedStateJson = obj.optString("savedStateJson", "{}"),
                        )
                    )
                }
            }.sortedByDescending { it.updatedAtMillis }
        }.getOrDefault(emptyList())
    }

    fun saveRecentEdit(record: RecentEditRecord): List<RecentEditRecord> {
        val updated = (listOf(record) + loadRecentEdits().filterNot { it.id == record.id })
            .take(MAX_RECENT_EDITS)
        persist(updated)
        return updated
    }

    fun deleteRecentEdit(id: String): List<RecentEditRecord> {
        val updated = loadRecentEdits().filterNot { it.id == id }
        persist(updated)
        return updated
    }

    private fun persist(records: List<RecentEditRecord>) {
        val array = JSONArray()
        records.forEach { rec ->
            array.put(
                JSONObject().apply {
                    put("id", rec.id)
                    put("sourceType", rec.sourceType)
                    put("sourceKey", rec.sourceKey)
                    put("title", rec.title)
                    put("updatedAtMillis", rec.updatedAtMillis)
                    put("presetId", rec.presetId)
                    put("editCount", rec.editCount)
                    put("savedStateJson", rec.savedStateJson)
                }
            )
        }
        prefs.edit().putString(KEY_RECENT_EDITS, array.toString()).apply()
    }

    fun serializeEditState(state: EditState): String = encodeEditState(state)

    fun deserializeEditState(raw: String): EditState = decodeEditState(raw)

    companion object {
        private const val PREFS_NAME = "chromalab_recent_edits"
        private const val KEY_RECENT_EDITS = "records_json"
        private const val MAX_RECENT_EDITS = 12

        fun encodeEditState(state: EditState): String {
            val adj = state.adjustments
            val json = JSONObject().apply {
                put("presetId", state.presetId)
                put("presetIntensity", state.presetIntensity.toDouble())
                put(
                    "adjustments",
                    JSONObject().apply {
                        put("exposure", adj.exposure.toDouble())
                        put("contrast", adj.contrast.toDouble())
                        put("brightness", adj.brightness.toDouble())
                        put("saturation", adj.saturation.toDouble())
                        put("warmth", adj.warmth.toDouble())
                        put("tint", adj.tint.toDouble())
                        put("fade", adj.fade.toDouble())
                        put("vignette", adj.vignette.toDouble())
                        put("grain", adj.grain.toDouble())
                        put("sharpen", adj.sharpen.toDouble())
                    },
                )
                put("rotationDegrees", state.rotationDegrees)
                put("straightenDegrees", state.straightenDegrees.toDouble())
                put("flipHorizontal", state.flipHorizontal)
                put("flipVertical", state.flipVertical)
                put(
                    "cropRect",
                    JSONObject().apply {
                        put("left", state.cropRect.left.toDouble())
                        put("top", state.cropRect.top.toDouble())
                        put("right", state.cropRect.right.toDouble())
                        put("bottom", state.cropRect.bottom.toDouble())
                    },
                )
                put(
                    "strokes",
                    JSONArray().apply {
                        state.strokes.forEach { stroke ->
                            put(
                                JSONObject().apply {
                                    put("id", stroke.id)
                                    put("colorArgb", stroke.colorArgb)
                                    put("widthFraction", stroke.widthFraction.toDouble())
                                    put(
                                        "points",
                                        JSONArray().apply {
                                            stroke.points.forEach { p ->
                                                put(JSONArray().put(p.x.toDouble()).put(p.y.toDouble()))
                                            }
                                        },
                                    )
                                }
                            )
                        }
                    },
                )
                put(
                    "textOverlays",
                    JSONArray().apply {
                        state.textOverlays.forEach { ov ->
                            put(
                                JSONObject().apply {
                                    put("id", ov.id)
                                    put("text", ov.text)
                                    put("x", ov.x.toDouble())
                                    put("y", ov.y.toDouble())
                                    put("scale", ov.scale.toDouble())
                                    put("colorArgb", ov.colorArgb)
                                    put("style", ov.style.name)
                                }
                            )
                        }
                    },
                )
            }
            return json.toString()
        }

        fun decodeEditState(raw: String): EditState = runCatching {
            val json = JSONObject(raw)
            val adjJson = json.optJSONObject("adjustments")
            val cropJson = json.optJSONObject("cropRect")
            val strokesArray = json.optJSONArray("strokes") ?: JSONArray()
            val textsArray = json.optJSONArray("textOverlays") ?: JSONArray()

            val strokes = buildList {
                for (i in 0 until strokesArray.length()) {
                    val s = strokesArray.getJSONObject(i)
                    val ptsArr = s.optJSONArray("points") ?: JSONArray()
                    val pts = buildList {
                        for (j in 0 until ptsArr.length()) {
                            val pair = ptsArr.getJSONArray(j)
                            add(NormalizedPoint(pair.getDouble(0).toFloat(), pair.getDouble(1).toFloat()))
                        }
                    }
                    add(
                        DrawStroke(
                            id = s.getLong("id"),
                            points = pts,
                            colorArgb = s.getLong("colorArgb"),
                            widthFraction = s.getDouble("widthFraction").toFloat(),
                        )
                    )
                }
            }

            val textOverlays = buildList {
                for (i in 0 until textsArray.length()) {
                    val t = textsArray.getJSONObject(i)
                    val styleName = t.optString("style", TextOverlayStyle.MINIMAL.name)
                    val style = TextOverlayStyle.entries.firstOrNull { it.name == styleName }
                        ?: TextOverlayStyle.MINIMAL
                    add(
                        TextOverlay(
                            id = t.getLong("id"),
                            text = t.getString("text"),
                            x = t.getDouble("x").toFloat(),
                            y = t.getDouble("y").toFloat(),
                            scale = t.optDouble("scale", 1.0).toFloat(),
                            colorArgb = t.optLong("colorArgb", 0xFFFFFFFFL),
                            style = style,
                        )
                    )
                }
            }

            EditState(
                presetId = json.optString("presetId", "original"),
                presetIntensity = json.optDouble("presetIntensity", 1.0).toFloat(),
                adjustments = if (adjJson != null) {
                    Adjustments(
                        exposure = adjJson.optDouble("exposure", 0.0).toFloat(),
                        contrast = adjJson.optDouble("contrast", 0.0).toFloat(),
                        brightness = adjJson.optDouble("brightness", 0.0).toFloat(),
                        saturation = adjJson.optDouble("saturation", 0.0).toFloat(),
                        warmth = adjJson.optDouble("warmth", 0.0).toFloat(),
                        tint = adjJson.optDouble("tint", 0.0).toFloat(),
                        fade = adjJson.optDouble("fade", 0.0).toFloat(),
                        vignette = adjJson.optDouble("vignette", 0.0).toFloat(),
                        grain = adjJson.optDouble("grain", 0.0).toFloat(),
                        sharpen = adjJson.optDouble("sharpen", 0.0).toFloat(),
                    )
                } else {
                    Adjustments()
                },
                rotationDegrees = json.optInt("rotationDegrees", 0),
                straightenDegrees = json.optDouble("straightenDegrees", 0.0).toFloat(),
                flipHorizontal = json.optBoolean("flipHorizontal", false),
                flipVertical = json.optBoolean("flipVertical", false),
                cropRect = if (cropJson != null) {
                    CropRect(
                        left = cropJson.optDouble("left", 0.0).toFloat(),
                        top = cropJson.optDouble("top", 0.0).toFloat(),
                        right = cropJson.optDouble("right", 1.0).toFloat(),
                        bottom = cropJson.optDouble("bottom", 1.0).toFloat(),
                    )
                } else {
                    CropRect()
                },
                strokes = strokes,
                textOverlays = textOverlays,
            )
        }.getOrDefault(EditState())
    }
}
