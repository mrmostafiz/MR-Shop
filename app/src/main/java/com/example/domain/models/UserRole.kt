package com.example.domain.models

import com.example.utils.AppLanguage

enum class UserRole(val titleEn: String, val titleBn: String) {
    ADMINISTRATOR("Administrator", "অ্যাডমিনিস্ট্রেটর"),
    MANAGER("Manager", "ম্যানেজার"),
    SALES_STAFF("Sales Staff", "বিক্রয় কর্মী"),
    ACCOUNTANT("Accountant", "হিসাবরক্ষক");

    fun displayTitle(language: AppLanguage): String =
        if (language == AppLanguage.BANGLA) titleBn else titleEn

    companion object {
        fun fromName(name: String?): UserRole =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: SALES_STAFF
    }
}

enum class AppPermission(val titleEn: String, val titleBn: String) {
    MANAGE_USERS("Manage Users & Roles", "ইউজার ও পারমিশন নিয়ন্ত্রণ"),
    MANAGE_PRODUCTS("Add / Edit / Delete Products", "পণ্য যোগ, সম্পাদনা ও মুছুন"),
    VIEW_PRODUCTS("View Products", "পণ্য তালিকা দেখুন"),
    MANAGE_STOCK("Manage Stock & Purchases", "স্টক ও ক্রয় নিয়ন্ত্রণ"),
    CREATE_SALES("Create Sales & Invoices", "বিক্রয় ও ইনভয়েস তৈরি"),
    VIEW_ALL_SALES("View All Sales", "সকল বিক্রয় দেখুন"),
    MANAGE_EXPENSES("Manage Expenses", "খরচ ব্যবস্থাপনা"),
    MANAGE_PAYMENTS("Manage Payments & Due", "পেমেন্ট ও বাকি নিয়ন্ত্রণ"),
    MANAGE_CUSTOMERS("Manage Customers & Suppliers", "ক্রেতা ও সাপ্লায়ার নিয়ন্ত্রণ"),
    VIEW_REPORTS("View Business Reports", "ব্যবসায়িক রিপোর্ট দেখুন"),
    VIEW_PROFIT("View Profit & Cost Prices", "ক্রয়মূল্য ও লাভ দেখুন"),
    CONFIGURE_SHEETS("Configure Google Sheets", "Google Sheets সংযোগ"),
    BACKUP_RESTORE("Backup & Restore Data", "ব্যাকআপ ও রিস্টোর"),
    CHANGE_SETTINGS("Change Shop Settings", "দোকানের সেটিংস পরিবর্তন");

    fun displayTitle(language: AppLanguage): String =
        if (language == AppLanguage.BANGLA) titleBn else titleEn

    companion object {
        fun defaultForRole(role: UserRole): Set<AppPermission> = when (role) {
            UserRole.ADMINISTRATOR -> entries.toSet()
            UserRole.MANAGER -> setOf(
                MANAGE_PRODUCTS,
                VIEW_PRODUCTS,
                MANAGE_STOCK,
                CREATE_SALES,
                VIEW_ALL_SALES,
                MANAGE_CUSTOMERS,
                VIEW_REPORTS,
                VIEW_PROFIT
            )
            UserRole.SALES_STAFF -> setOf(
                VIEW_PRODUCTS,
                CREATE_SALES,
                MANAGE_CUSTOMERS
            )
            UserRole.ACCOUNTANT -> setOf(
                VIEW_PRODUCTS,
                VIEW_ALL_SALES,
                MANAGE_EXPENSES,
                MANAGE_PAYMENTS,
                VIEW_REPORTS,
                VIEW_PROFIT
            )
        }

        fun serialize(permissions: Set<AppPermission>): String =
            permissions.joinToString(",") { it.name }

        fun deserialize(raw: String, fallbackRole: UserRole): Set<AppPermission> {
            if (raw.isBlank()) return defaultForRole(fallbackRole)
            val parsed = raw.split(",")
                .mapNotNull { token -> entries.firstOrNull { it.name == token.trim() } }
                .toSet()
            return parsed.ifEmpty { defaultForRole(fallbackRole) }
        }
    }
}
