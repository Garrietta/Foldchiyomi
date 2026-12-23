package eu.kanade.tachiyomi.data.gemini

import android.content.Context
import java.io.IOException
import tachiyomi.core.common.i18n.pluralStringResource
import tachiyomi.core.common.i18n.stringResource
import tachiyomi.i18n.MR

val GeminiLibrarySorter.News.Failed.isAboutKey: Boolean
    get() = (error as? GeminiException)?.reason == GeminiException.Reason.BadKey

/** Says how a sort went, and what can be done about it when it didn't go well. */
fun GeminiLibrarySorter.News.message(context: Context): String = when (this) {
    is GeminiLibrarySorter.News.Sorted -> {
        context.pluralStringResource(MR.plurals.gemini_sorted, shelves, comics, shelves)
    }
    GeminiLibrarySorter.News.Undone -> context.stringResource(MR.strings.gemini_undone)
    is GeminiLibrarySorter.News.Failed -> when (error) {
        is GeminiException -> when (error.reason) {
            GeminiException.Reason.BadKey -> context.stringResource(MR.strings.gemini_error_key)
            GeminiException.Reason.OverLimit -> context.stringResource(MR.strings.gemini_error_limit)
            GeminiException.Reason.Busy -> context.stringResource(MR.strings.gemini_error_busy)
            GeminiException.Reason.NoSuchModel,
            GeminiException.Reason.NoAnswer,
            GeminiException.Reason.Unreadable,
            GeminiException.Reason.Other,
            -> context.stringResource(MR.strings.gemini_error_other, error.details ?: error.reason.name)
        }
        is IOException -> context.stringResource(MR.strings.gemini_error_offline)
        else -> context.stringResource(
            MR.strings.gemini_error_other,
            error.message ?: error::class.simpleName.orEmpty(),
        )
    }
}
