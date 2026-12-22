package com.allhere.studyall.domain.imt

import com.allhere.studyall.data.local.entity.ExamEntity
import com.allhere.studyall.data.local.entity.QuestionEntity
import java.io.File

/**
 * IMT (Interactive Media Token) Container V2 Contracts
 *
 * This architecture prepares the system for packaging Exams and content into
 * self-contained ZIP-based `.exam.imt` files without breaking current functionality.
 */

data class ImtManifest(
    val version: Int = 1,
    val containerType: String = "EXAM",      // e.g., EXAM, NOTEBOOK, COURSE
    val contentType: String = "application/imt-exam",
    val title: String,
    val description: String = "",
    val authorId: String = "",
    val authorName: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val language: String = "ar",             // "ar", "en", "auto"
    val contentId: String,                   // UUID mapping to ExamGlobalId
    val parentContentId: String? = null,
    val tags: List<String> = emptyList(),
    val thumbnail: String? = null,           // path inside assets/
    val studyAllVersion: String = "1.0.0",
    val assetCount: Int = 0,
    val blockCount: Int = 0
)

data class ImtQuestion(
    val globalId: String,
    val blocks: List<com.allhere.studyall.core.content.ContentBlock>,
    val options: List<List<com.allhere.studyall.core.content.ContentBlock>>,
    val correctOptionIndex: Int,
    val explanation: List<com.allhere.studyall.core.content.ContentBlock>? = null,
    val isRtl: Boolean = true,
    val orderIndex: Int = 0
)

sealed class ImtResult {
    data class Success(val manifest: ImtManifest, val examFile: File) : ImtResult()
    data class Error(val exception: Exception) : ImtResult()
}

/**
 * Interface defining how an Exam is packed into an IMT Container.
 */
interface IImtPacker {
    suspend fun pack(exam: ExamEntity, questions: List<QuestionEntity>, targetDir: File): ImtResult
}

/**
 * Interface defining how an IMT Container is extracted and parsed.
 */
interface IImtExtractor {
    suspend fun extract(file: File, tempDir: File): ImtResult
}
