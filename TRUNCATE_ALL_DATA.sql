-- ============================================================================
-- PROJAM: COMPLETE CLEAN SLATE - DELETE ALL DATA & ALL AUTH USERS
-- ============================================================================
-- Run this in your Supabase SQL Editor.
-- 1. Truncates all 40 application tables (cascading all foreign keys).
-- 2. Deletes all user accounts from auth.users (cascades sessions & identities).
-- 3. Reseeds the 6 standard departments for user registration dropdowns.
-- ============================================================================

-- STEP 1: TRUNCATE ALL PUBLIC APPLICATION TABLES
TRUNCATE TABLE
    public.deliverable_audit_logs,
    public.submission_reviews,
    public.project_submissions,
    public.project_deliverables,
    public.project_document_versions,
    public.project_documents,
    public.project_github_activity_cache,
    public.project_github_repositories,
    public.user_device_tokens,
    public.notification_preferences,
    public.announcement_reads,
    public.announcements,
    public.notifications,
    public.student_result_snapshots,
    public.student_evaluation_results,
    public.evaluation_marks,
    public.student_evaluations,
    public.evaluations,
    public.review_team_schedules,
    public.panel_faculty_assignments,
    public.review_panels,
    public.evaluation_criteria,
    public.review_rounds,
    public.admin_audit_logs,
    public.meeting_records,
    public.guide_requests,
    public.faculty_profiles,
    public.task_cards,
    public.kanban_columns,
    public.kanban_boards,
    public.chat_read_receipts,
    public.chat_messages,
    public.team_conversations,
    public.team_invitations,
    public.projects,
    public.team_members,
    public.teams,
    public.academic_periods,
    public.departments,
    public.profiles
CASCADE;

-- STEP 2: DELETE ALL AUTH USERS (Removes all logins, sessions, and identities)
DELETE FROM auth.users;

-- STEP 3: RESEED STANDARD DEPARTMENTS (Ensures clean registration dropdowns)
INSERT INTO public.departments (code, name, description, is_active)
VALUES
    ('CE', 'Computer Engineering', 'Department of Computer Engineering', TRUE),
    ('IT', 'Information Technology', 'Department of Information Technology', TRUE),
    ('CIVIL', 'Civil Engineering', 'Department of Civil Engineering', TRUE),
    ('MECH', 'Mechanical Engineering', 'Department of Mechanical Engineering', TRUE),
    ('ELECT', 'Electrical Engineering', 'Department of Electrical Engineering', TRUE),
    ('CHEM', 'Chemical Engineering', 'Department of Chemical Engineering', TRUE)
ON CONFLICT (code) DO UPDATE
SET name = EXCLUDED.name, is_active = TRUE;
