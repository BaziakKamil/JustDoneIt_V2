/*
 * Copyright (c) 2026 Kamil Baziak. All rights reserved.
 * Proprietary software. See LICENSE for terms.
 */

package pl.kamilbaziak.justdoneit.ui.common

/**
 * Locale-independent semantic test tags exposed as Android resource IDs (`testTagsAsResourceId`)
 * for Compose UI tests and Maestro E2E flows.
 */
object UiTestTags {
    // Auth & platform guard
    const val LOGIN_COMPANY_SLUG_FIELD = "login_company_slug_field"
    const val LOGIN_USERNAME_FIELD = "login_username_field"
    const val LOGIN_PASSWORD_FIELD = "login_password_field"
    const val LOGIN_PASSWORD_VISIBILITY_TOGGLE = "login_password_visibility_toggle"
    const val LOGIN_SUBMIT_BUTTON = "login_submit_button"
    const val LOGIN_ERROR_BANNER = "login_error_banner"
    const val SUPER_ADMIN_WEB_ONLY_SCREEN = "super_admin_web_only_screen"
    const val SUPER_ADMIN_LOGOUT_BUTTON = "super_admin_logout_button"

    // Navigation chrome
    const val NAV_TAB_PROJECTS = "nav_tab_projects"
    const val NAV_TAB_POOL = "nav_tab_pool"
    const val NAV_TAB_NOTIFICATIONS = "nav_tab_notifications"
    const val NAV_TAB_TEAM = "nav_tab_team"
    const val NAV_TAB_PROFILE = "nav_tab_profile"
    const val TOP_BAR_PROFILE_ACTION = "top_bar_profile_action"
    const val TOP_BAR_CREATE_PROJECT_ACTION = "top_bar_create_project_action"
    const val TOP_BAR_CREATE_USER_ACTION = "top_bar_create_user_action"

    // Projects & Pool
    const val PROJECTS_FILTER_ACTIVE = "projects_filter_active"
    const val PROJECTS_FILTER_POOL = "projects_filter_pool"
    const val PROJECTS_FILTER_COMPLETED = "projects_filter_completed"
    const val PROJECTS_FILTER_CLOSED = "projects_filter_closed"
    const val PROJECT_CARD_CLAIM_BUTTON = "project_card_claim_button"

    // Project Detail
    const val PROJECT_DETAIL_TAB_STAGE = "project_detail_tab_stage"
    const val PROJECT_DETAIL_TAB_MATERIALS = "project_detail_tab_materials"
    const val PROJECT_DETAIL_TAB_ATTACHMENTS = "project_detail_tab_attachments"
    const val PROJECT_DETAIL_TAB_COMMENTS = "project_detail_tab_comments"
    const val PROJECT_DETAIL_OVERFLOW_MENU = "project_detail_overflow_menu"
    const val PROJECT_DETAIL_MENU_CLOSE = "project_detail_menu_close"
    const val STAGE_ACTION_CLAIM = "stage_action_claim"
    const val STAGE_ACTION_START = "stage_action_start"
    const val STAGE_ACTION_COMPLETE = "stage_action_complete"
    const val STAGE_ACTION_CLOSE = "stage_action_close"
    const val STAGE_ACTION_REOPEN = "stage_action_reopen"
    const val CLOSED_ARCHIVE_BANNER = "closed_archive_banner"

    // Materials, dialogs, retry, profile & notifications
    const val MATERIALS_REPORT_BUTTON = "materials_report_button"
    const val REPORT_MATERIAL_ITEM_FIELD = "report_material_item_field"
    const val REPORT_MATERIAL_QUANTITY_FIELD = "report_material_quantity_field"
    const val REPORT_MATERIAL_SUBMIT_BUTTON = "report_material_submit_button"
    const val MATERIAL_ACTION_PREPARED = "material_action_prepared"
    const val MATERIAL_ACTION_RESOLVED = "material_action_resolved"
    const val RETRY_BANNER = "retry_banner"
    const val RETRY_BANNER_ACTION = "retry_banner_action"
    const val CLOSE_PROJECT_REASON_FIELD = "close_project_reason_field"
    const val CLOSE_PROJECT_CONFIRM_BUTTON = "close_project_confirm_button"
    const val COMPLETE_STAGE_SUMMARY_FIELD = "complete_stage_summary_field"
    const val COMPLETE_STAGE_SUBMIT_BUTTON = "complete_stage_submit_button"
    const val PROFILE_LOGOUT_BUTTON = "profile_logout_button"
    const val NOTIFICATIONS_MARK_ALL_READ_BUTTON = "notifications_mark_all_read_button"
}
