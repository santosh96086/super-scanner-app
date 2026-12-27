package com.example.data.model

const val OWNER_ADMIN_EMAIL = "santosh96086@gmail.com"
const val DEVELOPER_NAME = "Santosh Kumar"
const val DEVELOPER_EMAIL = "santosh979896@gmail.com"
const val DEVELOPER_PHONE = "9798968971"

enum class UserRole(val key: String) {
    OWNER_ADMIN("OWNER_ADMIN"),
    SUPER_ADMIN("SUPER_ADMIN"),
    CLIENT("CLIENT");

    companion object {
        fun fromKey(raw: String?): UserRole =
            entries.firstOrNull { it.key == raw } ?: CLIENT
    }
}

enum class DocCategory(val key: String, val label: String) {
    PDF("PDF", "PDF"),
    WORD("WORD", "Word"),
    EXCEL("EXCEL", "Excel"),
    PPT("PPT", "PowerPoint"),
    SCAN("SCAN", "Scan"),
    IMAGE("IMAGE", "Image");

    companion object {
        fun fromKey(raw: String?): DocCategory =
            entries.firstOrNull { it.key == raw } ?: PDF

        fun fromExtension(ext: String): DocCategory = when (ext.lowercase()) {
            "pdf" -> PDF
            "doc", "docx", "txt" -> WORD
            "xls", "xlsx", "csv" -> EXCEL
            "ppt", "pptx" -> PPT
            "jpg", "jpeg", "png", "webp" -> IMAGE
            else -> PDF
        }
    }
}

enum class ScanFilter(val label: String) {
    ORIGINAL("Original"),
    HD_COLOR("HD Color"),
    ENHANCED("Enhanced"),
    GRAYSCALE("Grayscale"),
    BLACK_WHITE("B&W"),
    SHADOW_REMOVE("No Shadow")
}

enum class CompressionLevel(val label: String, val quality: Int, val maxDim: Int) {
    HIGH("High Quality", 85, 2200),
    MEDIUM("Medium", 60, 1500),
    MAX("Maximum", 35, 1000),
    CUSTOM("Custom", 55, 1400)
}

enum class SortOrder(val label: String) {
    DATE_DESC("Newest"),
    DATE_ASC("Oldest"),
    NAME_ASC("Name A-Z"),
    SIZE_DESC("Largest")
}

object EmailKey {
    fun encode(email: String): String =
        email.trim().lowercase().replace("@", "_at_").replace(".", "_dot_")
}

fun formatFileSize(bytes: Long): String {
    if (bytes < 1024L) return "$bytes B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format("%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format("%.2f MB", mb)
    return String.format("%.2f GB", mb / 1024.0)
}
