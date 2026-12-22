// src/engines/CourseEngine.ts
import JSZip from 'jszip'
import { db } from '@/lib/db'
import { encryptExam, decryptExam } from '@/lib/crypto'
import type { CourseExportPayload, Course, CourseSection, CourseLesson, ContentPage, ContentBlock, CourseAsset } from '@/types'

export async function exportCourse(courseGlobalId: string): Promise<void> {
  // 1. Fetch Course from DB
  const course = await db.courses.where('globalId').equals(courseGlobalId).first()
  if (!course) throw new Error('الكورس غير موجود')

  // 2. Fetch all related assets
  const assets = await db.courseAssets.where('courseGlobalId').equals(courseGlobalId).toArray()

  // 3. Build CourseExportPayload
  const payload: CourseExportPayload = {
    course: {
      globalId: course.globalId,
      title: course.title,
      description: course.description || '',
      subject: 'عام',
      thumbnailUri: course.coverImageUrl || undefined,
      createdAt: course.createdAt
    },
    sections: course.sections.map(sec => ({
      section: {
        globalId: sec.id,
        title: sec.title,
        orderIndex: sec.orderIndex
      },
      lessons: sec.lessons.map(les => ({
        lesson: {
          globalId: les.id,
          title: les.title,
          orderIndex: les.orderIndex,
          isLocked: false
        },
        pages: les.pages.map(pg => ({
          globalId: pg.id,
          title: pg.title,
          orderIndex: pg.orderIndex,
          // STRINGIFY array of blocks to match Android perfectly
          contentJson: JSON.stringify(pg.blocks)
        }))
      }))
    })),
    metadata: {
      exportDate: Date.now(),
      appVersion: '1.0.0',
      platform: 'Web'
    }
  }

  // 4. Encrypt the payload JSON
  const payloadJson = JSON.stringify(payload)
  const encryptedStr = encryptExam(payloadJson)

  // 5. Create ZIP (.crs)
  const zip = new JSZip()
  
  // Root file
  zip.file('course.json', encryptedStr)
  
  // Assets folder
  const assetsFolder = zip.folder('assets/media')
  if (assetsFolder) {
    for (const asset of assets) {
      // asset.data is a Blob or ArrayBuffer
      assetsFolder.file(asset.fileName, asset.data)
    }
  }

  // Generate ZIP blob
  const zipBlob = await zip.generateAsync({ type: 'blob' })

  // Download logic
  const downloadUrl = URL.createObjectURL(zipBlob)
  const a = document.createElement('a')
  a.href = downloadUrl
  a.download = `${course.title}.crs`
  document.body.appendChild(a)
  a.click()
  document.body.removeChild(a)
  URL.revokeObjectURL(downloadUrl)
}

export async function importCourseFile(file: File, ownerId: string): Promise<string> {
  const zip = new JSZip()
  const loadedZip = await zip.loadAsync(file)

  // 1. Read and decrypt course.json
  const courseJsonFile = loadedZip.file('course.json')
  if (!courseJsonFile) throw new Error('الملف غير صالح، مفقود course.json')

  const encryptedStr = await courseJsonFile.async('string')
  const decryptedStr = await decryptExam(encryptedStr) // Reusing crypto logic
  if (!decryptedStr) throw new Error('فشل فك تشفير الكورس. الملف تالف أو مفتاح غير صالح.')

  const payload = JSON.parse(decryptedStr) as CourseExportPayload

  // 2. Convert payload to DB Course
  // Restore stringified pages to JSON blocks array
  const courseDb: Course = {
    globalId: payload.course.globalId,
    ownerId: ownerId,
    folderId: null,
    title: payload.course.title,
    description: payload.course.description,
    coverImageUrl: payload.course.thumbnailUri,
    isPublished: true, // Auto publish on import
    createdAt: Date.now(),
    updatedAt: Date.now(),
    sections: payload.sections.map(sec => ({
      id: sec.section.globalId,
      title: sec.section.title,
      orderIndex: sec.section.orderIndex,
      lessons: sec.lessons.map(les => ({
        id: les.lesson.globalId,
        title: les.lesson.title,
        orderIndex: les.lesson.orderIndex,
        pages: les.pages.map(pg => ({
          id: pg.globalId,
          title: pg.title,
          orderIndex: pg.orderIndex,
          blocks: JSON.parse(pg.contentJson)
        }))
      }))
    }))
  }

  // 3. Extract and save assets
  const assetsFolder = loadedZip.folder('assets/media')
  const newAssets: CourseAsset[] = []
  if (assetsFolder) {
    for (const relativePath in assetsFolder.files) {
      const f = assetsFolder.files[relativePath]
      if (!f.dir) {
        const arrayBuffer = await f.async('arraybuffer')
        let mimeType = 'application/octet-stream'
        if (relativePath.endsWith('.jpg') || relativePath.endsWith('.jpeg')) mimeType = 'image/jpeg'
        if (relativePath.endsWith('.png')) mimeType = 'image/png'
        if (relativePath.endsWith('.mp4')) mimeType = 'video/mp4'
        if (relativePath.endsWith('.mp3')) mimeType = 'audio/mpeg'
        if (relativePath.endsWith('.pdf')) mimeType = 'application/pdf'

        newAssets.push({
          globalId: crypto.randomUUID(),
          courseGlobalId: courseDb.globalId,
          fileName: relativePath,
          mimeType,
          data: new Blob([arrayBuffer], { type: mimeType }),
          createdAt: Date.now()
        })
      }
    }
  }

  // 4. Save to DB
  await db.transaction('rw', [db.courses, db.courseAssets], async () => {
    // Check if course exists to overwrite or skip
    const existing = await db.courses.where('globalId').equals(courseDb.globalId).first()
    if (existing && existing.id) {
      await db.courses.put({ ...courseDb, id: existing.id })
    } else {
      await db.courses.add(courseDb)
    }

    // Replace old assets
    await db.courseAssets.where('courseGlobalId').equals(courseDb.globalId).delete()
    if (newAssets.length > 0) {
      await db.courseAssets.bulkAdd(newAssets)
    }
  })

  return courseDb.globalId
}
