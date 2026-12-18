package app.examelon.domain.practice

import app.examelon.shared.api.ProfileOptions

/** True when [code] names an exam the learner is aiming at (not blank, not "no exam"). */
fun isTargetExam(code: String?): Boolean = !code.isNullOrBlank() && code != ProfileOptions.NO_EXAM

/** The task types the learner's target exam uses come first; otherwise the order stays as it was. */
fun <T> List<T>.targetExamFirst(targetExam: String?, exams: (T) -> List<String>): List<T> =
    if (!isTargetExam(targetExam)) this else sortedBy { if (targetExam in exams(it)) 0 else 1 }
