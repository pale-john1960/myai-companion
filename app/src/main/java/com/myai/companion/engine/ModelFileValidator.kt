package com.myai.companion.engine

import com.myai.companion.domain.AppError
import com.myai.companion.domain.AppResult
import java.io.File

/** Validates a local model file for the Add Model "Test Model" action.
 *  Pure JVM (java.io.File) so it is unit-testable. */
object ModelFileValidator {
    val SUPPORTED_EXTENSIONS = listOf(".litertlm", ".task")

    fun validate(path: String): AppResult<File> {
        val trimmed = path.trim()
        if (trimmed.isEmpty()) {
            return AppResult.Err(AppError.Validation("Enter or pick a model file path first."))
        }
        val file = File(trimmed)
        if (!file.exists() || !file.isFile) return AppResult.Err(AppError.ModelNotFound(trimmed))
        val lower = trimmed.lowercase()
        if (SUPPORTED_EXTENSIONS.none { lower.endsWith(it) }) {
            return AppResult.Err(
                AppError.ModelInvalid("expected a .litertlm or .task file.")
            )
        }
        if (file.length() == 0L) return AppResult.Err(AppError.ModelInvalid("the file is empty."))
        return AppResult.Ok(file)
    }
}
