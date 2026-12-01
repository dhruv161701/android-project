package com.marwadiuniversity.projam.model

import kotlinx.serialization.Serializable

@Serializable
enum class DocumentCategory(val technicalName: String, val displayName: String) {
    PROJECT_PROPOSAL("project_proposal", "Project Proposal"),
    REQUIREMENT_SPECIFICATION("requirement_specification", "Requirement Specification (SRS)"),
    DESIGN_DOCUMENT("design_document", "Design Document"),
    PROJECT_REPORT("project_report", "Project Report"),
    RESEARCH_PAPER("research_paper", "Research Paper"),
    PRESENTATION("presentation", "Presentation (PPT/PPTX)"),
    SOURCE_CODE_ARCHIVE("source_code_archive", "Source Code Archive"),
    OTHER("other", "Other Documents");

    companion object {
        fun fromTechnicalName(name: String?): DocumentCategory {
            return entries.firstOrNull { it.technicalName.equals(name, ignoreCase = true) } ?: OTHER
        }

        fun fromDisplayName(name: String?): DocumentCategory {
            return entries.firstOrNull { it.displayName.equals(name, ignoreCase = true) } ?: OTHER
        }
    }
}
