package com.allhere.studyall.data.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.allhere.studyall.data.local.dao.CourseWithSectionsAndLessons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import com.allhere.studyall.data.local.entity.CourseLessonEntity
import com.allhere.studyall.features.teacher.course.CourseContainer
import com.allhere.studyall.features.teacher.course.LessonContainer

object CourseExporter {

    suspend fun exportAndShareCourse(
        context: Context,
        courseDetails: CourseWithSectionsAndLessons,
        questionsList: List<com.allhere.studyall.data.local.entity.QuestionEntity>
    ): Uri? = withContext(Dispatchers.IO) {
        try {
            // Generate ZIP payload using CourseContainer
            val zipBytes = CourseContainer.exportToZipBytes(context, courseDetails, questionsList)

            // Create temp file in cache directory
            val fileName = "${courseDetails.course.title.replace(" ", "_")}.crs"
            val exportDir = File(context.cacheDir, "exported_courses").apply { mkdirs() }
            val tempFile = File(exportDir, fileName)
            
            FileOutputStream(tempFile).use { fos ->
                fos.write(zipBytes)
            }

            // Return FileProvider URI for sharing
            val authority = "${context.packageName}.fileprovider"
            FileProvider.getUriForFile(context, authority, tempFile)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun downloadCourseToDownloads(
        context: Context,
        courseDetails: CourseWithSectionsAndLessons,
        questionsList: List<com.allhere.studyall.data.local.entity.QuestionEntity>
    ): String? = withContext(Dispatchers.IO) {
        try {
            val zipBytes = CourseContainer.exportToZipBytes(context, courseDetails, questionsList)
            val fileName = "${courseDetails.course.title.replace(" ", "_")}_${System.currentTimeMillis()}.crs"
            val uri = ExamExporter.exportBytesToMediaStore(context, zipBytes, fileName, "application/octet-stream")
            if (uri != null) {
                "Downloads/StudyAll/$fileName"
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    suspend fun downloadLessonToDownloads(
        context: Context,
        lesson: CourseLessonEntity,
        pages: List<com.allhere.studyall.data.local.entity.CourseLessonPageEntity> = emptyList(), // Added pages parameter
        questionsList: List<com.allhere.studyall.data.local.entity.QuestionEntity>
    ): String? = withContext(Dispatchers.IO) {
        try {
            val zipBytes = LessonContainer.exportToZipBytes(context, lesson, pages, questionsList)
            val fileName = "${lesson.title.replace(" ", "_")}_${System.currentTimeMillis()}.lsn"
            val uri = ExamExporter.exportBytesToMediaStore(context, zipBytes, fileName, "application/octet-stream")
            if (uri != null) {
                "Downloads/StudyAll/$fileName"
            } else {
                null
            }
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
