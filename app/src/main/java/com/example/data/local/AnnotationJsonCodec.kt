package com.example.data.local

import com.example.domain.model.AnnotationKind
import com.example.domain.model.AnnotationPayload
import com.example.domain.model.PageAnnotation
import com.example.domain.model.PenPreferencesState
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

object AnnotationJsonCodec {
    private val moshi: Moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()

    private val payloadAdapter = moshi.adapter(AnnotationPayload::class.java)
    private val prefsAdapter = moshi.adapter(PenPreferencesState::class.java)

    fun encodePayload(payload: AnnotationPayload): String = payloadAdapter.toJson(payload)

    fun decodePayload(json: String): AnnotationPayload? = runCatching {
        payloadAdapter.fromJson(json)
    }.getOrNull()

    fun encodePrefs(state: PenPreferencesState): String = prefsAdapter.toJson(state)

    fun decodePrefs(json: String): PenPreferencesState? = runCatching {
        prefsAdapter.fromJson(json)
    }.getOrNull()

    fun toEntity(annotation: PageAnnotation): AnnotationEntity = AnnotationEntity(
        id = annotation.id,
        documentId = annotation.documentId,
        pageIndex = annotation.pageIndex,
        kind = annotation.kind.name,
        zOrder = annotation.zOrder,
        payloadJson = encodePayload(annotation.payload),
        createdAt = annotation.createdAt,
        updatedAt = annotation.updatedAt
    )

    fun fromEntity(entity: AnnotationEntity): PageAnnotation? {
        val payload = decodePayload(entity.payloadJson) ?: return null
        val kind = runCatching { AnnotationKind.valueOf(entity.kind) }.getOrNull() ?: return null
        return PageAnnotation(
            id = entity.id,
            documentId = entity.documentId,
            pageIndex = entity.pageIndex,
            kind = kind,
            zOrder = entity.zOrder,
            payload = payload,
            createdAt = entity.createdAt,
            updatedAt = entity.updatedAt
        )
    }
}
