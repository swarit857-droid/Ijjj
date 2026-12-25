package com.example.editor.data

import android.content.Context
import androidx.annotation.Keep
import com.example.R
import com.example.editor.model.Adjustments
import com.example.editor.model.CropRect
import com.example.editor.model.DrawStroke
import com.example.editor.model.EditState
import com.example.editor.model.NormalizedPoint
import com.example.editor.model.RecentEditRecord
import com.example.editor.model.TextOverlay
import com.example.editor.model.TextOverlayStyle
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.ServerTimestamp
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

@Keep
@IgnoreExtraProperties
data class CloudRecentEdit(
    @DocumentId val id: String = "",
    val userId: String = "",
    val sourceType: String = "sample",
    val sourceKey: String = "",
    val title: String = "",
    val presetId: String = "original",
    val presetIntensity: Double = 1.0,
    val editCount: Long = 0L,
    val adjustments: Map<String, Any> = emptyMap(),
    val cropRect: Map<String, Any> = emptyMap(),
    val rotationDegrees: Long = 0L,
    val straightenDegrees: Double = 0.0,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val textOverlays: List<Map<String, Any>> = emptyList(),
    val strokes: List<Map<String, Any>> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

class CloudRecentEditsRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    fun observeRecentEdits(userId: String): Flow<List<RecentEditRecord>> = flow {
        require(userId.isNotBlank()) { "User ID must not be blank" }
        val path = "users/$userId/recentEdits"
        emitAll(
            db.collection("users")
                .document(userId)
                .collection("recentEdits")
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .limit(MAX_CLOUD_EDITS)
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.mapNotNull { doc ->
                        val model = doc.toObject(
                            CloudRecentEdit::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE,
                        ) ?: return@mapNotNull null
                        model.toDomainRecord(fallbackId = doc.id)
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun upsertRecentEdit(
        userId: String,
        recordId: String,
        sourceType: String,
        sourceKey: String,
        title: String,
        editCount: Int,
        editState: EditState,
    ): Result<Unit> {
        val safeDocId = sanitizeDocId(recordId)
        val path = "users/$userId/recentEdits/$safeDocId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user write." }
            val safeSourceType = if (sourceType == "gallery") "gallery" else "sample"
            val safeSourceKey = sourceKey.take(512).ifBlank { "coastal" }
            val safeTitle = title.trim().take(120).ifBlank { "Untitled Photo" }
            val safePresetId = editState.presetId.trim().take(64).ifBlank { "original" }
            val safeEditCount = editCount.coerceIn(0, 500)
            val safeRotation = normalizeQuarterTurn(editState.rotationDegrees)

            val docRef = db.collection("users")
                .document(uid)
                .collection("recentEdits")
                .document(safeDocId)

            val mutableFields = mapOf<String, Any>(
                "sourceType" to safeSourceType,
                "sourceKey" to safeSourceKey,
                "title" to safeTitle,
                "presetId" to safePresetId,
                "presetIntensity" to editState.presetIntensity.coerceIn(0f, 1f).toDouble(),
                "editCount" to safeEditCount,
                "adjustments" to editState.adjustments.toFirestoreMap(),
                "cropRect" to editState.cropRect.toFirestoreMap(),
                "rotationDegrees" to safeRotation,
                "straightenDegrees" to editState.straightenDegrees.coerceIn(-45f, 45f).toDouble(),
                "flipHorizontal" to editState.flipHorizontal,
                "flipVertical" to editState.flipVertical,
                "textOverlays" to editState.textOverlays.take(MAX_TEXT_OVERLAYS).map { it.toFirestoreMap() },
                "strokes" to editState.strokes.take(MAX_STROKES).map { it.toFirestoreMap() },
                "updatedAt" to FieldValue.serverTimestamp(),
            )

            val existingSnap = docRef.get().await()
            if (existingSnap.exists()) {
                docRef.update(mutableFields).await()
            } else {
                val createPayload = mutableFields + mapOf(
                    "userId" to uid,
                    "createdAt" to FieldValue.serverTimestamp(),
                )
                docRef.set(createPayload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteRecentEdit(userId: String, recordId: String): Result<Unit> {
        val safeDocId = sanitizeDocId(recordId)
        val path = "users/$userId/recentEdits/$safeDocId"
        return try {
            val uid = requireUserId()
            check(uid == userId) { "Signed-in user changed; refusing cross-user delete." }
            db.collection("users")
                .document(uid)
                .collection("recentEdits")
                .document(safeDocId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    private fun CloudRecentEdit.toDomainRecord(fallbackId: String): RecentEditRecord {
        val safeId = id.ifBlank { fallbackId }
        val tsMillis = (updatedAt ?: createdAt)?.toDate()?.time ?: 0L
        val state = EditState(
            presetId = presetId.ifBlank { "original" },
            presetIntensity = presetIntensity.toFloat().coerceIn(0f, 1f),
            adjustments = adjustments.toAdjustments(),
            rotationDegrees = normalizeQuarterTurn(rotationDegrees.toInt()),
            straightenDegrees = straightenDegrees.toFloat().coerceIn(-45f, 45f),
            flipHorizontal = flipHorizontal,
            flipVertical = flipVertical,
            cropRect = cropRect.toCropRect(),
            strokes = strokes.mapNotNull { it.toDrawStroke() },
            textOverlays = textOverlays.mapNotNull { it.toTextOverlay() },
        )
        return RecentEditRecord(
            id = safeId,
            sourceType = sourceType,
            sourceKey = sourceKey,
            title = title.ifBlank { "Untitled Photo" },
            updatedAtMillis = tsMillis,
            presetId = state.presetId,
            editCount = editCount.toInt().coerceAtLeast(0),
            savedStateJson = RecentEditsRepository.encodeEditState(state),
        )
    }

    private fun Adjustments.toFirestoreMap(): Map<String, Any> = mapOf(
        "exposure" to exposure.coerceIn(-100f, 100f).toDouble(),
        "contrast" to contrast.coerceIn(-100f, 100f).toDouble(),
        "brightness" to brightness.coerceIn(-100f, 100f).toDouble(),
        "saturation" to saturation.coerceIn(-100f, 100f).toDouble(),
        "warmth" to warmth.coerceIn(-100f, 100f).toDouble(),
        "tint" to tint.coerceIn(-100f, 100f).toDouble(),
        "fade" to fade.coerceIn(0f, 100f).toDouble(),
        "vignette" to vignette.coerceIn(0f, 100f).toDouble(),
        "grain" to grain.coerceIn(0f, 100f).toDouble(),
        "sharpen" to sharpen.coerceIn(0f, 100f).toDouble(),
    )

    private fun CropRect.toFirestoreMap(): Map<String, Any> {
        val safeLeft = left.coerceIn(0f, 0.94f)
        val safeTop = top.coerceIn(0f, 0.94f)
        val safeRight = right.coerceIn(safeLeft + 0.05f, 1f)
        val safeBottom = bottom.coerceIn(safeTop + 0.05f, 1f)
        return mapOf(
            "left" to safeLeft.toDouble(),
            "top" to safeTop.toDouble(),
            "right" to safeRight.toDouble(),
            "bottom" to safeBottom.toDouble(),
        )
    }

    private fun TextOverlay.toFirestoreMap(): Map<String, Any> = mapOf(
        "id" to id,
        "text" to text.take(200),
        "x" to x.coerceIn(0f, 1f).toDouble(),
        "y" to y.coerceIn(0f, 1f).toDouble(),
        "scale" to scale.coerceIn(0.4f, 3f).toDouble(),
        "colorArgb" to colorArgb,
        "style" to style.name,
    )

    private fun DrawStroke.toFirestoreMap(): Map<String, Any> {
        val step = (points.size / MAX_POINTS_PER_STROKE).coerceAtLeast(1)
        val sampled = points.filterIndexed { index, _ -> index % step == 0 || index == points.lastIndex }
            .take(MAX_POINTS_PER_STROKE)
        return mapOf(
            "id" to id,
            "colorArgb" to colorArgb,
            "widthFraction" to widthFraction.coerceIn(0.002f, 0.1f).toDouble(),
            "points" to sampled.map { p ->
                mapOf(
                    "x" to p.x.coerceIn(0f, 1f).toDouble(),
                    "y" to p.y.coerceIn(0f, 1f).toDouble(),
                )
            },
        )
    }

    private fun Map<String, Any>.toAdjustments(): Adjustments = Adjustments(
        exposure = (this["exposure"] as? Number)?.toFloat()?.coerceIn(-100f, 100f) ?: 0f,
        contrast = (this["contrast"] as? Number)?.toFloat()?.coerceIn(-100f, 100f) ?: 0f,
        brightness = (this["brightness"] as? Number)?.toFloat()?.coerceIn(-100f, 100f) ?: 0f,
        saturation = (this["saturation"] as? Number)?.toFloat()?.coerceIn(-100f, 100f) ?: 0f,
        warmth = (this["warmth"] as? Number)?.toFloat()?.coerceIn(-100f, 100f) ?: 0f,
        tint = (this["tint"] as? Number)?.toFloat()?.coerceIn(-100f, 100f) ?: 0f,
        fade = (this["fade"] as? Number)?.toFloat()?.coerceIn(0f, 100f) ?: 0f,
        vignette = (this["vignette"] as? Number)?.toFloat()?.coerceIn(0f, 100f) ?: 0f,
        grain = (this["grain"] as? Number)?.toFloat()?.coerceIn(0f, 100f) ?: 0f,
        sharpen = (this["sharpen"] as? Number)?.toFloat()?.coerceIn(0f, 100f) ?: 0f,
    )

    private fun Map<String, Any>.toCropRect(): CropRect {
        val left = (this["left"] as? Number)?.toFloat()?.coerceIn(0f, 0.94f) ?: 0f
        val top = (this["top"] as? Number)?.toFloat()?.coerceIn(0f, 0.94f) ?: 0f
        val right = (this["right"] as? Number)?.toFloat()?.coerceIn(left + 0.05f, 1f) ?: 1f
        val bottom = (this["bottom"] as? Number)?.toFloat()?.coerceIn(top + 0.05f, 1f) ?: 1f
        return CropRect(left = left, top = top, right = right, bottom = bottom)
    }

    private fun Map<String, Any>.toTextOverlay(): TextOverlay? {
        val text = (this["text"] as? String)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val styleName = this["style"] as? String
        val style = enumValues<TextOverlayStyle>().firstOrNull { it.name == styleName }
            ?: TextOverlayStyle.MINIMAL
        return TextOverlay(
            id = (this["id"] as? Number)?.toLong() ?: 0L,
            text = text,
            x = (this["x"] as? Number)?.toFloat()?.coerceIn(0f, 1f) ?: 0.5f,
            y = (this["y"] as? Number)?.toFloat()?.coerceIn(0f, 1f) ?: 0.5f,
            scale = (this["scale"] as? Number)?.toFloat()?.coerceIn(0.4f, 3f) ?: 1f,
            colorArgb = (this["colorArgb"] as? Number)?.toLong() ?: 0xFFFFFFFFL,
            style = style,
        )
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<String, Any>.toDrawStroke(): DrawStroke? {
        val rawPoints = this["points"] as? List<*> ?: return null
        val pts = rawPoints.mapNotNull { entry ->
            val map = entry as? Map<*, *> ?: return@mapNotNull null
            val x = (map["x"] as? Number)?.toFloat() ?: return@mapNotNull null
            val y = (map["y"] as? Number)?.toFloat() ?: return@mapNotNull null
            NormalizedPoint(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
        }
        if (pts.size < 2) return null
        return DrawStroke(
            id = (this["id"] as? Number)?.toLong() ?: 0L,
            points = pts,
            colorArgb = (this["colorArgb"] as? Number)?.toLong() ?: 0xFFF5A623L,
            widthFraction = (this["widthFraction"] as? Number)?.toFloat()?.coerceIn(0.002f, 0.1f) ?: 0.016f,
        )
    }

    private fun normalizeQuarterTurn(degrees: Int): Int {
        val mod = ((degrees % 360) + 360) % 360
        return when {
            mod < 45 || mod >= 315 -> 0
            mod < 135 -> 90
            mod < 225 -> 180
            else -> 270
        }
    }

    companion object {
        private const val MAX_CLOUD_EDITS = 20L
        private const val MAX_TEXT_OVERLAYS = 20
        private const val MAX_STROKES = 40
        private const val MAX_POINTS_PER_STROKE = 80

        fun sanitizeDocId(raw: String): String {
            val cleaned = raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(128)
            return cleaned.ifBlank { "edit_default" }
        }
    }
}
