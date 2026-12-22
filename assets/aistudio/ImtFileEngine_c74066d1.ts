// src/engines/ImtFileEngine.ts
import { encryptExam, decryptAndValidateImt } from '@/lib/crypto'
import { db, withTransaction } from '@/lib/db'
import { isElectron } from '@/lib/platform'
import type { Exam, Question, ImtFileContent } from '@/types'
import { createImtTextFallback } from '@/engines/imtRichText'

export interface ImportResult { success:boolean; examId?:number; title?:string; questionCount?:number; error?:string }

export async function importFromFile(file: File, folderId: number|null, ownerId: string): Promise<ImportResult> {
  return importFromBase64(await readBase64(file), folderId, ownerId)
}

export async function importFromBase64(b64: string, folderId: number|null, ownerId: string): Promise<ImportResult> {
  const { valid, data, error } = decryptAndValidateImt(b64)
  if (!valid || !data) return { success:false, error }

  // Detect Android DTO vs Web format
  const isAndroidFormat = !data.exam && data.globalId;
  const examData = isAndroidFormat ? data : data.exam;
  const settingsData = isAndroidFormat ? data : data.settings;
  const questionsList = data.questions || [];

  if (!examData || !examData.globalId) {
    return { success: false, error: 'بنية الملف غير مدعومة. لم يتم العثور على Exam ID.' }
  }

  const existing = await db.exams.where('globalId').equals(examData.globalId).first()
  if (existing) {
    return withTransaction(async () => {
      await db.exams.update(existing.examId!, {
        title: examData.title, description: examData.description || '', subject: examData.subject || '',
        mode: examData.mode || settingsData?.type || 'PRACTICE', durationMinutes: examData.durationMinutes || settingsData?.duration || null,
        maxAttempts: examData.maxAttempts || settingsData?.maxAttempts || null,
        password: examData.password || settingsData?.password || null,
        showResult: examData.showResult ?? settingsData?.showResult ?? true,
        showReview: examData.showReview ?? settingsData?.showReview ?? true,
        shuffleQuestions: examData.shuffleQuestions ?? settingsData?.shuffleQuestions ?? false,
        shuffleAnswers: examData.shuffleOptions ?? examData.shuffleAnswers ?? settingsData?.shuffleAnswers ?? false,
        folderId, ownerId, lastOpenedAt: Date.now()
      })
      await db.questions.where('examId').equals(existing.examId!).delete()
      
      await db.questions.bulkAdd(questionsList.map((q: any)=> {
        const isOptsArrayOfBlocks = q.options && q.options.length > 0 && Array.isArray(q.options[0]);
        const optsStrings = isOptsArrayOfBlocks 
          ? q.options.map((arr: any[]) => arr.find((b:any) => b.type.toLowerCase() === 'text')?.text || 'خيار مصور/برمجي')
          : (q.options || []);
        const optsBlocks = isOptsArrayOfBlocks ? q.options : (q.optionsBlocks || []);
        const expStr = typeof q.explanation === 'string' ? q.explanation : null;
        const expExtract = Array.isArray(q.explanation) ? q.explanation.find((b:any) => b.type === 'text' || b.type === 'TEXT')?.text || null : null;

        return {
          globalId: q.globalId ?? crypto.randomUUID(), examId: existing.examId, questionText: q.questionText || q.text || '', 
          options: optsStrings,
          blocks: q.blocks || q.contentBlocking || [], optionsBlocks: optsBlocks,
          correctOptionIndex: q.correctOptionIndex ?? 0, explanation: expStr || expExtract || null, studentPersonalNote: '',
          orderIndex: q.orderIndex ?? 0, difficulty: q.difficulty ?? 'MEDIUM', tags: q.tags ?? [], bankFolderId: null
        } as Question;
      }))
      return { success:true, examId:existing.examId, title:examData.title, questionCount:questionsList.length }
    })
  }
  
  return withTransaction(async () => {
    const examId = await db.exams.add({
      globalId: examData.globalId, title: examData.title, description: examData.description || '', subject: examData.subject || '',
      mode: examData.mode || settingsData?.type || 'PRACTICE', durationMinutes: examData.durationMinutes || settingsData?.duration || null, 
      maxAttempts: examData.maxAttempts || settingsData?.maxAttempts || null,
      password: examData.password || settingsData?.password || null, 
      showResult: examData.showResult ?? settingsData?.showResult ?? true, 
      showReview: examData.showReview ?? settingsData?.showReview ?? true,
      shuffleQuestions: examData.shuffleQuestions ?? settingsData?.shuffleQuestions ?? false, 
      shuffleAnswers: examData.shuffleOptions ?? examData.shuffleAnswers ?? settingsData?.shuffleAnswers ?? false,
      totalScore: null, isDraft: false, folderId, ownerId, lastOpenedAt: Date.now(), progressPercentage: 0,
      teacherWebhookUrl: '', shareMode: 'DISABLED', driveFileId: null, createdAt: Date.now(), availableFrom: 0, availableUntil: 0,
      practiceUnlockDays: 0, isMonitoringEnabled: false, allowExternalStudents: false
    } as Exam) as number

    await db.questions.bulkAdd(questionsList.map((q: any)=> {
      const isOptsArrayOfBlocks = q.options && q.options.length > 0 && Array.isArray(q.options[0]);
      
      const optsStrings = isOptsArrayOfBlocks 
        ? q.options.map((arr: any[]) => arr.find((b:any) => b.type.toLowerCase() === 'text')?.text || 'خيار مصور/برمجي')
        : (q.options || []);
        
      const optsBlocks = isOptsArrayOfBlocks ? q.options : (q.optionsBlocks || []);
      
      const expStr = typeof q.explanation === 'string' ? q.explanation : null;
      // If explanation is an array of blocks, we can extract text for now or save it elsewhere. We will just save text if available.
      const expExtract = Array.isArray(q.explanation) ? q.explanation.find((b:any) => b.type === 'text' || b.type === 'TEXT')?.text || null : null;

      return {
        globalId: q.globalId ?? crypto.randomUUID(), examId, questionText: q.questionText || q.text || '', 
        options: optsStrings,
        blocks: q.blocks || q.contentBlocking || [], optionsBlocks: optsBlocks,
        correctOptionIndex: q.correctOptionIndex ?? 0, explanation: expStr || expExtract || null, studentPersonalNote: '',
        orderIndex: q.orderIndex ?? 0, difficulty: q.difficulty ?? 'MEDIUM', tags: q.tags ?? [], bankFolderId: null
      } as Question;
    }))
    return { success:true, examId, title:examData.title, questionCount:questionsList.length }
  })
}

export async function importFromUrl(url: string, folderId: number|null, ownerId: string): Promise<ImportResult> {
  try {
    const direct = url.match(/\/file\/d\/([a-zA-Z0-9_-]+)/) ? `https://drive.google.com/uc?export=download&id=${url.match(/\/file\/d\/([a-zA-Z0-9_-]+)/)![1]}` : url
    const res = await fetch(`/api/proxy/drive?url=${encodeURIComponent(direct)}`)
    if (!res.ok) return { success:false, error:`فشل التحميل (${res.status})` }
    return importFromFile(new File([await res.blob()], 'exam.imt'), folderId, ownerId)
  } catch { return { success:false, error:'تعذّر الاتصال بالرابط' } }
}

import { platform } from '@/platform'

export async function exportExam(examId: number): Promise<void> {
  const { fileName, blob } = await buildImt(examId)
  await platform.saveFile(blob, fileName)
}

export async function buildImt(examId: number): Promise<{fileName:string;base64:string;blob:Blob}> {
  const exam = await db.exams.get(examId)
  if (!exam) throw new Error('الامتحان غير موجود')
  const qs   = await db.questions.where('examId').equals(examId).sortBy('orderIndex')
  
  const qsExport = await Promise.all(qs.map(async (q) => {
    let qBlocks = q.blocks && q.blocks.length > 0
      ? q.blocks
      : createImtTextFallback(q.questionText || q.text || '');
    qBlocks = await inlineImageBlocks(qBlocks);

    let oBlocks = q.optionsBlocks && q.optionsBlocks.length > 0 
        ? q.optionsBlocks 
        : (q.options ? q.options.map(opt => [{ id: crypto.randomUUID(), type: "text", isHidden: false, text: opt }]) : []);
    oBlocks = await Promise.all(oBlocks.map(ob => inlineImageBlocks(ob)));

    let expBlocks: any[] | null = q.explanation ? createImtTextFallback(q.explanation) : null;
    if (expBlocks) expBlocks = await inlineImageBlocks(expBlocks);

    return {
      globalId: q.globalId,
      blocks: qBlocks,
      options: oBlocks,
      correctOptionIndex: q.correctOptionIndex,
      explanation: expBlocks,
      orderIndex: q.orderIndex
    };
  }));

  const c: any = {
    globalId: exam.globalId,
    title: exam.title,
    subject: exam.subject,
    folderName: null,
    mode: exam.mode,
    durationMinutes: exam.durationMinutes ?? null,
    totalScore: exam.totalScore ?? null,
    createdAt: exam.createdAt,
    isOfficial: exam.isOfficial ?? false,
    availableFrom: exam.availableFrom,
    availableUntil: exam.availableUntil,
    maxAttempts: exam.maxAttempts ?? 0,
    reviewUnlockMode: exam.reviewUnlockMode ?? "IMMEDIATE",
    reviewUnlockValue: 0,
    showScoreImmediately: exam.showScoreImmediately ?? true,
    shuffleQuestions: exam.shuffleQuestions,
    shuffleOptions: exam.shuffleAnswers,
    passwordHash: exam.password ? (exam.password.length === 64 ? exam.password : '') : '',
    questions: qsExport
  };

  const b64  = encryptExam(JSON.stringify(c))
  return { fileName:`${exam.title}.imt`, base64:b64, blob:new Blob([b64],{type:'text/plain'}) }
}

function readBase64(file: File): Promise<string> {
  return new Promise((res,rej)=>{ const r=new FileReader(); r.onload=()=>res(r.result as string); r.onerror=()=>rej(new Error('فشل قراءة الملف')); r.readAsText(file) })
}

async function inlineImageBlocks(blocks: import('@/types').AndroidContentBlock[]): Promise<import('@/types').AndroidContentBlock[]> {
  const result = [];
  for (const b of blocks) {
    if (b.type.toLowerCase() === 'image' && b.url?.startsWith('studyall://media/')) {
      const fileName = b.url.replace('studyall://media/', '');
      const asset = await db.courseAssets.where('fileName').equals(fileName).first();
      if (asset && asset.data) {
        let base64 = '';
        if (asset.data instanceof Blob) {
          base64 = await new Promise((res, rej) => {
            const r = new FileReader();
            r.onload = () => res(r.result as string);
            r.onerror = () => rej(r.error);
            r.readAsDataURL(asset.data as Blob);
          });
        } else if (asset.data instanceof ArrayBuffer) {
          const bytes = new Uint8Array(asset.data);
          let binary = '';
          for (let i = 0; i < bytes.byteLength; i++) binary += String.fromCharCode(bytes[i]);
          base64 = `data:${asset.mimeType};base64,${btoa(binary)}`;
        }
        result.push({ ...b, url: base64 });
        continue;
      }
    }
    result.push({ ...b });
  }
  return result;
}
