package com.allhere.studyall.data.local.dao

import androidx.room.*
import com.allhere.studyall.data.local.entity.CourseEntity
import com.allhere.studyall.data.local.entity.CourseLessonEntity
import com.allhere.studyall.data.local.entity.CourseLessonPageEntity
import com.allhere.studyall.data.local.entity.CourseProgressEntity
import com.allhere.studyall.data.local.entity.CourseSectionEntity
import kotlinx.coroutines.flow.Flow

data class CourseWithSectionsAndLessons(
    @Embedded val course: CourseEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "courseId",
        entity = CourseSectionEntity::class
    )
    val sections: List<SectionWithLessons>
)

data class LessonWithPages(
    @Embedded val lesson: CourseLessonEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "lessonId"
    )
    val pages: List<CourseLessonPageEntity>
)

data class SectionWithLessons(
    @Embedded val section: CourseSectionEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "sectionId",
        entity = CourseLessonEntity::class
    )
    val lessons: List<LessonWithPages>
)

@Dao
interface CourseDao {

    // --- COURSES ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCourse(course: CourseEntity)

    @Update
    suspend fun updateCourse(course: CourseEntity)

    @Query("DELETE FROM courses WHERE id = :courseId")
    suspend fun deleteCourseById(courseId: String)

    @Query("DELETE FROM course_sections WHERE courseId = :courseId")
    suspend fun deleteSectionsByCourseId(courseId: String)

    @Query("DELETE FROM course_lessons WHERE sectionId IN (SELECT id FROM course_sections WHERE courseId = :courseId)")
    suspend fun deleteLessonsByCourseId(courseId: String)

    @Query("DELETE FROM course_progress WHERE courseId = :courseId")
    suspend fun deleteProgressByCourseId(courseId: String)

    @Transaction
    suspend fun deleteCourseCascade(course: CourseEntity) {
        val courseId = course.id
        deleteProgressByCourseId(courseId)
        deleteLessonsByCourseId(courseId)
        deleteSectionsByCourseId(courseId)
        deleteCourseById(courseId)
    }

    @Delete
    suspend fun deleteCourse(course: CourseEntity)

    @Query("SELECT * FROM courses WHERE id = :courseId")
    suspend fun getCourseById(courseId: String): CourseEntity?

    @Query("SELECT * FROM courses WHERE ownerId = :ownerId ORDER BY createdAt DESC")
    fun getCoursesByOwner(ownerId: String): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses WHERE visibility = 'PUBLIC' ORDER BY createdAt DESC")
    fun getPublicCourses(): Flow<List<CourseEntity>>

    @Transaction
    @Query("SELECT * FROM courses WHERE id = :courseId")
    fun getCourseWithDetails(courseId: String): Flow<CourseWithSectionsAndLessons?>

    @Query("SELECT * FROM courses WHERE folderId = :folderId ORDER BY createdAt DESC")
    fun observeCoursesInFolder(folderId: Int): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses WHERE folderId IS NULL AND ownerId = :ownerId ORDER BY createdAt DESC")
    fun observeRootCourses(ownerId: String): Flow<List<CourseEntity>>

    @Query("""
        WITH RECURSIVE descendants(id) AS (
            SELECT :folderId
            UNION ALL
            SELECT f.id FROM folders f
            INNER JOIN descendants d ON f.parentFolderId = d.id
            WHERE f.ownerId = :ownerId
            AND f.category = 'COURSES'
            AND f.isArchived = 0
        )
        SELECT * FROM courses
        WHERE folderId IN (SELECT id FROM descendants)
        ORDER BY createdAt DESC
    """)
    fun observeCoursesInFolderTree(folderId: Int, ownerId: String): Flow<List<CourseEntity>>

    @Query("SELECT * FROM courses ORDER BY createdAt DESC")
    fun observeAllCourses(): Flow<List<CourseEntity>>

    @Transaction
    @Query("SELECT * FROM courses WHERE id = :courseId")
    suspend fun getCourseWithDetailsSync(courseId: String): CourseWithSectionsAndLessons?

    // --- SECTIONS ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSection(section: CourseSectionEntity)

    @Update
    suspend fun updateSection(section: CourseSectionEntity)

    @Delete
    suspend fun deleteSection(section: CourseSectionEntity)

    @Query("SELECT * FROM course_sections WHERE id = :sectionId")
    suspend fun getSectionById(sectionId: String): CourseSectionEntity?

    @Query("SELECT * FROM course_sections WHERE courseId = :courseId ORDER BY orderIndex ASC")
    fun getSectionsForCourse(courseId: String): Flow<List<CourseSectionEntity>>

    // --- LESSONS ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLesson(lesson: CourseLessonEntity)

    @Update
    suspend fun updateLesson(lesson: CourseLessonEntity)

    @Delete
    suspend fun deleteLesson(lesson: CourseLessonEntity)

    @Query("SELECT * FROM course_lessons WHERE sectionId = :sectionId ORDER BY orderIndex ASC")
    fun getLessonsForSection(sectionId: String): Flow<List<CourseLessonEntity>>

    @Query("SELECT * FROM course_lessons WHERE sectionId = :sectionId ORDER BY orderIndex ASC")
    suspend fun getLessonsForSectionSync(sectionId: String): List<CourseLessonEntity>
    
    @Transaction
    @Query("SELECT * FROM course_lessons WHERE sectionId = :sectionId ORDER BY orderIndex ASC")
    suspend fun getLessonsWithPagesForSectionSync(sectionId: String): List<LessonWithPages>

    @Query("SELECT * FROM course_lessons WHERE id = :lessonId")
    suspend fun getLessonById(lessonId: String): CourseLessonEntity?

    @Transaction
    @Query("SELECT * FROM course_lessons WHERE id = :lessonId")
    fun getLessonWithPages(lessonId: String): Flow<LessonWithPages?>

    // --- PAGES ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPage(page: CourseLessonPageEntity)

    @Update
    suspend fun updatePage(page: CourseLessonPageEntity)

    @Delete
    suspend fun deletePage(page: CourseLessonPageEntity)

    @Query("SELECT * FROM course_lesson_pages WHERE id = :pageId")
    suspend fun getPageById(pageId: String): CourseLessonPageEntity?

    @Query("SELECT * FROM course_lesson_pages WHERE lessonId = :lessonId ORDER BY orderIndex ASC")
    fun getPagesForLesson(lessonId: String): Flow<List<CourseLessonPageEntity>>

    @Query("SELECT * FROM course_lesson_pages WHERE lessonId = :lessonId ORDER BY orderIndex ASC")
    suspend fun getPagesForLessonSync(lessonId: String): List<CourseLessonPageEntity>

    @Transaction
    suspend fun duplicateLesson(lessonId: String, newTitleSuffix: String = " (Copy)") {
        val original = getLessonById(lessonId) ?: return
        val newLessonId = java.util.UUID.randomUUID().toString()
        val newLesson = original.copy(
            id = newLessonId,
            title = original.title + newTitleSuffix,
            orderIndex = original.orderIndex + 1
        )
        insertLesson(newLesson)
        val pages = getPagesForLessonSync(lessonId)
        pages.forEach { page ->
            insertPage(page.copy(
                id = java.util.UUID.randomUUID().toString(),
                lessonId = newLessonId
            ))
        }
    }

    @Transaction
    suspend fun duplicateSection(sectionId: String, newTitleSuffix: String = " (Copy)") {
        val originalSection = getSectionById(sectionId) ?: return
        val newSectionId = java.util.UUID.randomUUID().toString()
        val newSection = originalSection.copy(
            id = newSectionId,
            title = originalSection.title + newTitleSuffix,
            orderIndex = originalSection.orderIndex + 1
        )
        insertSection(newSection)

        val lessons = getLessonsForSectionSync(sectionId)
        lessons.forEach { lesson ->
            val newLesson = lesson.copy(
                id = java.util.UUID.randomUUID().toString(),
                sectionId = newSectionId
            )
            insertLesson(newLesson)
        }
    }

    // --- PROGRESS ---
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateProgress(progress: CourseProgressEntity)

    @Query("SELECT * FROM course_progress WHERE studentId = :studentId AND courseId = :courseId")
    suspend fun getProgress(studentId: String, courseId: String): CourseProgressEntity?

    @Query("SELECT * FROM course_progress WHERE studentId = :studentId AND courseId = :courseId")
    fun getProgressFlow(studentId: String, courseId: String): Flow<CourseProgressEntity?>
    
    @Query("SELECT * FROM course_progress WHERE studentId = :studentId")
    fun getAllProgressFlow(studentId: String): Flow<List<CourseProgressEntity>>
    
    @Query("SELECT courses.* FROM courses INNER JOIN course_progress ON courses.id = course_progress.courseId WHERE course_progress.studentId = :studentId")
    fun getEnrolledCourses(studentId: String): Flow<List<CourseEntity>>

    @Query("UPDATE courses SET folderId = :folderId WHERE id = :courseId")
    suspend fun updateCourseFolderId(courseId: String, folderId: Int?)
}
