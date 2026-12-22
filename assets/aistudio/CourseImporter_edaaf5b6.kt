package com.allhere.studyall.data.importexport

import android.content.Context
import android.net.Uri
import com.allhere.studyall.core.content.AppGson
import com.allhere.studyall.core.security.ExamCrypto
import com.allhere.studyall.core.util.AssetResolver
import com.allhere.studyall.data.local.dao.CourseDao
import com.allhere.studyall.data.local.dao.CourseWithSectionsAndLessons
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.zip.ZipInputStream

object CourseImporter {

    /**
     * Extracts a .stuc file, decrypts the JSON, moves media to permanent storage,
     * remaps paths, and inserts directly into Room DB.
     */
    suspend fun importCourse(context: Context, uri: Uri, courseDao: CourseDao): Boolean =
        withContext(Dispatchers.IO) {
            try {
                val cacheDir = File(context.cacheDir, "import_${System.currentTimeMillis()}")
                cacheDir.mkdirs()

                // 1. Unzip the file
                context.contentResolver.openInputStream(uri)?.use { inputStream ->
                    ZipInputStream(inputStream).use { zis ->
                        var zipEntry = zis.nextEntry
                        while (zipEntry != null) {
                            val newFile = File(cacheDir, zipEntry.name)
                            if (zipEntry.isDirectory) {
                                newFile.mkdirs()
                            } else {
                                newFile.parentFile?.mkdirs()
                                newFile.outputStream().use { out ->
                                    zis.copyTo(out)
                                }
                            }
                            zipEntry = zis.nextEntry
                        }
                    }
                }

                // 2. Read and decrypt course.json
                val encryptedCourseFile = File(cacheDir, "course.json")
                if (!encryptedCourseFile.exists()) return@withContext false

                val encryptedJson = encryptedCourseFile.readText()
                val decryptedJson = ExamCrypto.decrypt(encryptedJson)
                val container = AppGson.customGson.fromJson(
                    decryptedJson,
                    CourseWithSectionsAndLessons::class.java
                )

                // 3. Move assets and remap paths
                val assetsDir = File(cacheDir, "assets")
                val newAssetsMap = mutableMapOf<String, String>()

                if (assetsDir.exists() && assetsDir.isDirectory) {
                    assetsDir.listFiles()?.forEach { assetFile ->
                        // Copy to permanent CourseAssets directory
                        val newUri = Uri.fromFile(assetFile)
                        val newPath =
                            AssetResolver.copyToCourseAssets(context, newUri, assetFile.extension)
                        newAssetsMap[assetFile.name] = newPath
                    }
                }

                // Remap lesson JSONs and Insert into Room DB
                courseDao.insertCourse(container.course)
                container.sections.forEach { sectionWithLessons ->
                    courseDao.insertSection(sectionWithLessons.section)
                    sectionWithLessons.lessons.forEach { lessonWithPages ->
                        var modifiedJson = lessonWithPages.lesson.contentJson
                        newAssetsMap.forEach { (oldFilename, newAbsolutePath) ->
                            // Replace the old relative placeholder with the new absolute local path
                            modifiedJson =
                                modifiedJson.replace("assets/$oldFilename", newAbsolutePath)
                        }
                        val updatedLesson = lessonWithPages.lesson.copy(contentJson = modifiedJson)
                        courseDao.insertLesson(updatedLesson)

                        lessonWithPages.pages.forEach { page ->
                            var modifiedPageJson = page.contentJson
                            newAssetsMap.forEach { (oldFilename, newAbsolutePath) ->
                                modifiedPageJson =
                                    modifiedPageJson.replace("assets/$oldFilename", newAbsolutePath)
                            }
                            val updatedPage = page.copy(contentJson = modifiedPageJson)
                            courseDao.insertPage(updatedPage)
                        }
                    }
                }

                // Cleanup
                cacheDir.deleteRecursively()
                true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
}
