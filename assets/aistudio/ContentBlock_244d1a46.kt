package com.allhere.studyall.core.content

import java.util.UUID

/**
 * The base unit of content for the Study All Content Engine.
 * Represents a polymorphic block of content that can be rendered independently.
 */
sealed class ContentBlock {
    abstract val id: String
    abstract val type: String // Used for Gson Polymorphic serialization
    abstract val isHidden: Boolean

    data class TextBlock(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        val direction: ContentDirection = ContentDirection.AUTO,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "text"
    }

    data class ImageBlock(
        override val id: String = UUID.randomUUID().toString(),
        val url: String, // Can be a local path or a remote URL
        val caption: String? = null,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "image"
    }

    data class VideoBlock(
        override val id: String = UUID.randomUUID().toString(),
        val url: String, // e.g., YouTube URL
        val description: String? = null,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "video"
    }

    data class QuestionBlock(
        override val id: String = UUID.randomUUID().toString(),
        val questionGlobalId: String, // ID linking to the actual question entity
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "question"
    }

    data class SlideBreakBlock(
        override val id: String = UUID.randomUUID().toString(),
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "slide_break"
    }

    data class AudioBlock(
        override val id: String = UUID.randomUUID().toString(),
        val url: String, // Can be local path or remote URL
        val description: String? = null,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "audio"
    }

    data class PdfBlock(
        override val id: String = UUID.randomUUID().toString(),
        val url: String, // Can be local path or remote URL
        val title: String? = null,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "pdf"
    }
    data class QuizBlock(
        override val id: String = UUID.randomUUID().toString(),
        val title: String,
        val passingScore: Int = 50,
        val questionGlobalIds: List<String> = emptyList(),
        val randomizeQuestions: Boolean = false,
        val showResultImmediately: Boolean = true,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "quiz"
    }

    data class DividerBlock(
        override val id: String = UUID.randomUUID().toString(),
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "divider"
    }

    data class NoteBlock(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "note"
    }

    data class WarningBlock(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "warning"
    }

    data class QuranBlock(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "quran"
    }

    data class QuoteBlock(
        override val id: String = UUID.randomUUID().toString(),
        val text: String,
        val author: String? = null,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "quote"
    }

    data class HtmlPageBlock(
        override val id: String = UUID.randomUUID().toString(),
        val title: String,
        val htmlContent: String,
        override val isHidden: Boolean = false
    ) : ContentBlock() {
        override val type: String = "html_page"
    }
}
