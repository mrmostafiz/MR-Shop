package com.example.utils

import androidx.compose.runtime.staticCompositionLocalOf

enum class AppLanguage(val code: String, val displayName: String) {
    BANGLA("bn", "বাংলা"),
    ENGLISH("en", "English");

    companion object {
        fun fromCode(code: String?): AppLanguage =
            entries.firstOrNull { it.code == code } ?: BANGLA
    }
}

val LocalAppLanguage = staticCompositionLocalOf { AppLanguage.BANGLA }
val LocalAppStrings = staticCompositionLocalOf<AppStrings> { BanglaStrings }
