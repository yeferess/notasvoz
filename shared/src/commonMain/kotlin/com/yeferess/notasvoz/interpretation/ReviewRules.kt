package com.yeferess.notasvoz.interpretation

import com.yeferess.notasvoz.interpretation.model.OperationDraft
import com.yeferess.notasvoz.interpretation.model.ReviewState

/** Autoguardado o revisión de cada operación (FR-008, SC-005). */
object ReviewRules {
    const val AUTO_SAVE_CONFIDENCE = 0.85

    fun initialState(op: OperationDraft, incomplete: Boolean): ReviewState =
        if (!incomplete && op.confidence >= AUTO_SAVE_CONFIDENCE && op.missing.isEmpty()) {
            ReviewState.AUTO_UNREVIEWED
        } else {
            ReviewState.PENDING_REVIEW
        }
}
