package com.marwadiuniversity.projam.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.marwadiuniversity.projam.R

enum class UserRole(
    @StringRes val titleRes: Int,
    @StringRes val descriptionRes: Int,
    @DrawableRes val iconRes: Int,
    val technicalName: String
) {
    STUDENT(
        titleRes = R.string.role_student_title,
        descriptionRes = R.string.role_student_desc,
        iconRes = R.drawable.ic_role_student,
        technicalName = "student"
    ),
    FACULTY(
        titleRes = R.string.role_faculty_title,
        descriptionRes = R.string.role_faculty_desc,
        iconRes = R.drawable.ic_role_guide,
        technicalName = "faculty"
    ),
    HOD(
        titleRes = R.string.role_hod_title,
        descriptionRes = R.string.role_hod_desc,
        iconRes = R.drawable.ic_role_hod,
        technicalName = "hod"
    );

    companion object {
        // Compatibility references to prevent breaking legacy call sites
        @JvmField
        val GUIDE_FACULTY = FACULTY

        @JvmField
        val REVIEW_PANEL = FACULTY

        fun fromTechnicalName(name: String?): UserRole? {
            return when (name?.lowercase()) {
                "student" -> STUDENT
                "faculty", "guide_faculty", "review_panel" -> FACULTY
                "hod" -> HOD
                else -> entries.firstOrNull { it.technicalName.equals(name, ignoreCase = true) }
            }
        }
    }
}
