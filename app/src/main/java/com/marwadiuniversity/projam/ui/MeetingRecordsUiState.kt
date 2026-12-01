package com.marwadiuniversity.projam.ui

import com.marwadiuniversity.projam.model.MeetingRecord

data class MeetingRecordsUiState(
    val isLoading: Boolean = false,
    val teamId: String = "",
    val teamName: String = "",
    val projectTitle: String = "",
    val isFacultyGuide: Boolean = false,
    val meetingRecords: List<MeetingRecord> = emptyList(),
    val isSubmitting: Boolean = false,
    val isDeleting: Boolean = false,
    val editingRecord: MeetingRecord? = null,
    val actionSuccessMessage: String? = null,
    val errorMessage: String? = null
)
