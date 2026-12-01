-- ============================================================================
-- PROJAM - COMPLETE UNIFIED SUPABASE SCHEMA, FUNCTIONS & POLICIES
-- ============================================================================
-- Description:
-- Complete, self-contained, idempotent SQL setup for Projam.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 0. COMPLETE DATABASE RESET / TRUNCATE ALL TABLES
-- ----------------------------------------------------------------------------
-- Run this section whenever you need a clean, 100% empty slate across all tables:
/*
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
    public.notifications,
    public.announcement_reads,
    public.announcements,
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
    public.faculty_profiles,
    public.academic_periods,
    public.departments,
    public.profiles
CASCADE;
*/

-- ----------------------------------------------------------------------------
-- 1. ENUMS & EXTENSIONS
-- ----------------------------------------------------------------------------
CREATE EXTENSION IF NOT EXISTS "uuid-ossp";

DO $$ BEGIN
    CREATE TYPE public.user_role AS ENUM ('student', 'faculty', 'hod', 'guide_faculty');
EXCEPTION
    WHEN duplicate_object THEN null;
END $$;

DO $$ BEGIN
    CREATE TYPE public.review_round_status AS ENUM ('draft', 'scheduled', 'in_progress', 'completed', 'published', 'cancelled');
EXCEPTION
    WHEN duplicate_object THEN null;
END $$;

DO $$ BEGIN
    CREATE TYPE public.guide_request_status AS ENUM ('pending', 'accepted', 'rejected', 'cancelled');
EXCEPTION
    WHEN duplicate_object THEN null;
END $$;

-- ----------------------------------------------------------------------------
-- 2. CORE TABLES
-- ----------------------------------------------------------------------------

-- 2a. Predefined Departments (6 Standard Departments)
CREATE TABLE IF NOT EXISTS public.departments (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    code TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL UNIQUE,
    description TEXT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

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

-- 2b. Profiles Table (Extends auth.users)
CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    email TEXT NOT NULL,
    full_name TEXT NOT NULL,
    avatar_url TEXT,
    role public.user_role DEFAULT 'student'::public.user_role NOT NULL,
    department TEXT DEFAULT 'Computer Engineering',
    phone TEXT,
    is_confirmed BOOLEAN DEFAULT FALSE NOT NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);

-- 2b. Faculty Profiles Table (Mentorship & Capacity)
CREATE TABLE IF NOT EXISTS public.faculty_profiles (
    id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    department TEXT DEFAULT 'Computer Engineering' NOT NULL,
    designation TEXT DEFAULT 'Assistant Professor' NOT NULL,
    cabin_location TEXT DEFAULT 'Staff Room 302',
    max_teams INT DEFAULT 3 NOT NULL,
    is_eligible BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);

-- 2c. Teams Table
CREATE TABLE IF NOT EXISTS public.teams (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    name TEXT NOT NULL,
    leader_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);

-- 2d. Projects Table
CREATE TABLE IF NOT EXISTS public.projects (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    team_id UUID NOT NULL UNIQUE REFERENCES public.teams(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    description TEXT,
    guide_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    status TEXT DEFAULT 'proposed' NOT NULL,
    progress_percentage INT DEFAULT 0 NOT NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);

-- 2e. Team Members Table
CREATE TABLE IF NOT EXISTS public.team_members (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role TEXT DEFAULT 'member' NOT NULL,
    is_active BOOLEAN DEFAULT TRUE NOT NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS uq_team_user ON public.team_members (team_id, user_id);

-- 2f. Team Invitations Table
CREATE TABLE IF NOT EXISTS public.team_invitations (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    recipient_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT DEFAULT 'pending' NOT NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_pending_invitation
    ON public.team_invitations(team_id, recipient_id)
    WHERE status = 'pending';

-- 2g. Guide Requests Table
CREATE TABLE IF NOT EXISTS public.guide_requests (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    faculty_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    leader_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT DEFAULT 'pending' NOT NULL,
    message TEXT,
    rejection_remarks TEXT,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_pending_team_guide_request
    ON public.guide_requests(team_id)
    WHERE status = 'pending';
ALTER TABLE public.teams ADD COLUMN IF NOT EXISTS guide_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL;

-- 2h. Review Rounds Table
CREATE TABLE IF NOT EXISTS public.review_rounds (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    department_id UUID,
    academic_period_id UUID,
    name TEXT,
    title TEXT,
    round_number INT DEFAULT 1,
    review_number INT DEFAULT 1,
    description TEXT,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status TEXT DEFAULT 'draft' NOT NULL,
    result_status TEXT DEFAULT 'pending' NOT NULL,
    weightage_percentage NUMERIC(5,2) DEFAULT 0.00 NOT NULL,
    rubric_template JSONB DEFAULT '{}'::jsonb,
    results_published_at TIMESTAMPTZ,
    results_published_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
ALTER TABLE public.review_rounds ALTER COLUMN department_id DROP NOT NULL;
ALTER TABLE public.review_rounds ALTER COLUMN academic_period_id DROP NOT NULL;
ALTER TABLE public.review_rounds ADD COLUMN IF NOT EXISTS name TEXT;
ALTER TABLE public.review_rounds ADD COLUMN IF NOT EXISTS title TEXT;
ALTER TABLE public.review_rounds ADD COLUMN IF NOT EXISTS review_number INT DEFAULT 1;
ALTER TABLE public.review_rounds ADD COLUMN IF NOT EXISTS round_number INT DEFAULT 1;
ALTER TABLE public.review_rounds ADD COLUMN IF NOT EXISTS result_status TEXT DEFAULT 'pending';
ALTER TABLE public.review_rounds ADD COLUMN IF NOT EXISTS results_published_at TIMESTAMPTZ;
ALTER TABLE public.review_rounds ADD COLUMN IF NOT EXISTS results_published_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL;
ALTER TABLE public.review_rounds DROP CONSTRAINT IF EXISTS uq_dept_period_review_num;
ALTER TABLE public.review_rounds DROP CONSTRAINT IF EXISTS chk_review_dates;
UPDATE public.review_rounds SET name = COALESCE(name, title, 'Review Round') WHERE name IS NULL;
UPDATE public.review_rounds SET review_number = COALESCE(review_number, round_number, 1) WHERE review_number IS NULL;
UPDATE public.review_rounds SET title = COALESCE(title, name, 'Review Round') WHERE title IS NULL;
UPDATE public.review_rounds SET round_number = COALESCE(round_number, review_number, 1) WHERE round_number IS NULL;

-- 2i. Evaluation Criteria Table
CREATE TABLE IF NOT EXISTS public.evaluation_criteria (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    title TEXT,
    name TEXT,
    description TEXT,
    max_marks NUMERIC(5,2) NOT NULL DEFAULT 20.00,
    order_index INT DEFAULT 0 NOT NULL,
    display_order INT DEFAULT 1 NOT NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
ALTER TABLE public.evaluation_criteria ADD COLUMN IF NOT EXISTS review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.evaluation_criteria ADD COLUMN IF NOT EXISTS round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.evaluation_criteria ADD COLUMN IF NOT EXISTS name TEXT;
ALTER TABLE public.evaluation_criteria ADD COLUMN IF NOT EXISTS title TEXT;
ALTER TABLE public.evaluation_criteria ADD COLUMN IF NOT EXISTS display_order INT DEFAULT 1;
ALTER TABLE public.evaluation_criteria ADD COLUMN IF NOT EXISTS order_index INT DEFAULT 1;
ALTER TABLE public.evaluation_criteria ALTER COLUMN round_id DROP NOT NULL;
UPDATE public.evaluation_criteria SET review_round_id = COALESCE(review_round_id, round_id) WHERE review_round_id IS NULL;
UPDATE public.evaluation_criteria SET name = COALESCE(name, title, 'Criterion') WHERE name IS NULL;
UPDATE public.evaluation_criteria SET title = COALESCE(title, name, 'Criterion') WHERE title IS NULL;
UPDATE public.evaluation_criteria SET display_order = COALESCE(display_order, order_index, 1) WHERE display_order IS NULL;

-- 2j. Review Panels Table
CREATE TABLE IF NOT EXISTS public.review_panels (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    panel_name TEXT,
    name TEXT,
    location TEXT,
    scheduled_date DATE,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS name TEXT;
ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS panel_name TEXT;
ALTER TABLE public.review_panels ALTER COLUMN round_id DROP NOT NULL;
UPDATE public.review_panels SET review_round_id = COALESCE(review_round_id, round_id) WHERE review_round_id IS NULL;
UPDATE public.review_panels SET name = COALESCE(name, panel_name, 'Panel') WHERE name IS NULL;
UPDATE public.review_panels SET panel_name = COALESCE(panel_name, name, 'Panel') WHERE panel_name IS NULL;

-- 2k. Panel Faculty Assignments Table (Real table used by ReviewRepository)
CREATE TABLE IF NOT EXISTS public.panel_faculty_assignments (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    panel_id UUID NOT NULL REFERENCES public.review_panels(id) ON DELETE CASCADE,
    faculty_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role TEXT DEFAULT 'reviewer' NOT NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
ALTER TABLE public.panel_faculty_assignments ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now());
CREATE UNIQUE INDEX IF NOT EXISTS uq_panel_faculty ON public.panel_faculty_assignments (panel_id, faculty_id);

-- Backward compatibility view (security_invoker = true to resolve Supabase linter warning)
DROP VIEW IF EXISTS public.review_panel_members;
CREATE OR REPLACE VIEW public.review_panel_members
WITH (security_invoker = true) AS
SELECT id, panel_id, faculty_id, role, created_at, COALESCE(updated_at, created_at) AS updated_at
FROM public.panel_faculty_assignments;

-- 2l. Review Team Schedules Table
CREATE TABLE IF NOT EXISTS public.review_team_schedules (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    panel_id UUID REFERENCES public.review_panels(id) ON DELETE CASCADE,
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    presentation_order INT DEFAULT 1 NOT NULL,
    scheduled_time TIMESTAMPTZ,
    scheduled_date DATE,
    start_time TIME,
    end_time TIME,
    location TEXT,
    status TEXT DEFAULT 'scheduled' NOT NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
ALTER TABLE public.review_team_schedules ADD COLUMN IF NOT EXISTS review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.review_team_schedules ADD COLUMN IF NOT EXISTS round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.review_team_schedules ALTER COLUMN round_id DROP NOT NULL;
UPDATE public.review_team_schedules SET review_round_id = COALESCE(review_round_id, round_id) WHERE review_round_id IS NULL;

DO $$ BEGIN
    CREATE UNIQUE INDEX IF NOT EXISTS uq_round_team ON public.review_team_schedules (COALESCE(review_round_id, round_id), team_id);
EXCEPTION WHEN OTHERS THEN NULL;
END $$;

-- 2m. Student Evaluations & Marks Tables (Real tables used by EvaluationRepository)
CREATE TABLE IF NOT EXISTS public.student_evaluations (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    schedule_id UUID REFERENCES public.review_team_schedules(id) ON DELETE SET NULL,
    team_id UUID REFERENCES public.teams(id) ON DELETE CASCADE,
    student_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    reviewer_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT DEFAULT 'draft' NOT NULL,
    total_obtained_marks NUMERIC(6,2) DEFAULT 0.00 NOT NULL,
    max_possible_marks NUMERIC(6,2) DEFAULT 0.00 NOT NULL,
    comments TEXT,
    overall_feedback TEXT,
    submitted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
ALTER TABLE public.student_evaluations ADD COLUMN IF NOT EXISTS max_possible_marks NUMERIC(6,2) DEFAULT 0.00;
ALTER TABLE public.student_evaluations ADD COLUMN IF NOT EXISTS comments TEXT;
ALTER TABLE public.student_evaluations ADD COLUMN IF NOT EXISTS submitted_at TIMESTAMPTZ;

DO $$ BEGIN
    CREATE UNIQUE INDEX IF NOT EXISTS uq_student_eval_entry ON public.student_evaluations (review_round_id, student_id, reviewer_id);
EXCEPTION WHEN OTHERS THEN NULL;
END $$;

CREATE TABLE IF NOT EXISTS public.evaluation_marks (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    evaluation_id UUID NOT NULL REFERENCES public.student_evaluations(id) ON DELETE CASCADE,
    criterion_id UUID NOT NULL REFERENCES public.evaluation_criteria(id) ON DELETE CASCADE,
    marks_obtained NUMERIC(6,2) DEFAULT 0.00 NOT NULL,
    max_marks NUMERIC(6,2) DEFAULT 0.00,
    comments TEXT,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
ALTER TABLE public.evaluation_marks ADD COLUMN IF NOT EXISTS max_marks NUMERIC(6,2) DEFAULT 0.00;
DO $$ BEGIN
    CREATE UNIQUE INDEX IF NOT EXISTS uq_eval_criterion ON public.evaluation_marks (evaluation_id, criterion_id);
EXCEPTION WHEN OTHERS THEN NULL;
END $$;

-- 2n. Student Evaluation Results (Aggregated per round per student)
CREATE TABLE IF NOT EXISTS public.student_evaluation_results (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    team_id UUID REFERENCES public.teams(id) ON DELETE CASCADE,
    student_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    total_evaluations_count INT DEFAULT 0 NOT NULL,
    total_evaluators_count INT DEFAULT 0 NOT NULL,
    average_score NUMERIC(6,2) DEFAULT 0.00 NOT NULL,
    max_possible_marks NUMERIC(6,2) DEFAULT 0.00 NOT NULL,
    percentage NUMERIC(5,2) DEFAULT 0.00 NOT NULL,
    is_published BOOLEAN DEFAULT FALSE NOT NULL,
    calculated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
ALTER TABLE public.student_evaluation_results ADD COLUMN IF NOT EXISTS review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
DO $$ BEGIN
    CREATE UNIQUE INDEX IF NOT EXISTS uq_student_round_result ON public.student_evaluation_results (COALESCE(review_round_id, round_id), student_id);
EXCEPTION WHEN OTHERS THEN NULL;
END $$;

-- 2o. Student Result Snapshots (Finalized & Published by HOD)
CREATE TABLE IF NOT EXISTS public.student_result_snapshots (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    team_id UUID REFERENCES public.teams(id) ON DELETE CASCADE,
    student_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    average_score NUMERIC(6,2) DEFAULT 0.00 NOT NULL,
    max_possible_marks NUMERIC(6,2) DEFAULT 0.00 NOT NULL,
    percentage NUMERIC(5,2) DEFAULT 0.00 NOT NULL,
    status TEXT DEFAULT 'pending' NOT NULL,
    published_at TIMESTAMPTZ,
    published_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
ALTER TABLE public.student_result_snapshots ADD COLUMN IF NOT EXISTS review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
DO $$ BEGIN
    CREATE UNIQUE INDEX IF NOT EXISTS uq_student_round_snapshot ON public.student_result_snapshots (COALESCE(review_round_id, round_id), student_id);
EXCEPTION WHEN OTHERS THEN NULL;
END $$;

-- Compatibility evaluations table
CREATE TABLE IF NOT EXISTS public.evaluations (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    panel_id UUID REFERENCES public.review_panels(id) ON DELETE CASCADE,
    team_id UUID REFERENCES public.teams(id) ON DELETE CASCADE,
    student_id UUID REFERENCES public.profiles(id) ON DELETE CASCADE,
    reviewer_id UUID REFERENCES public.profiles(id) ON DELETE CASCADE,
    criterion_id UUID REFERENCES public.evaluation_criteria(id) ON DELETE CASCADE,
    marks_obtained NUMERIC(5,2) DEFAULT 0.00,
    feedback TEXT,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
DO $$ BEGIN
    CREATE UNIQUE INDEX IF NOT EXISTS uq_evaluation_entry ON public.evaluations (round_id, team_id, student_id, reviewer_id, criterion_id);
EXCEPTION WHEN OTHERS THEN NULL;
END $$;

-- 2n. Student Evaluation Results Table
CREATE TABLE IF NOT EXISTS public.student_evaluation_results (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    team_id UUID REFERENCES public.teams(id) ON DELETE CASCADE,
    student_id UUID REFERENCES public.profiles(id) ON DELETE CASCADE,
    total_score NUMERIC(5,2) DEFAULT 0.00 NOT NULL,
    grade TEXT,
    is_published BOOLEAN DEFAULT FALSE NOT NULL,
    published_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);
DO $$ BEGIN
    CREATE UNIQUE INDEX IF NOT EXISTS uq_round_student_result ON public.student_evaluation_results (round_id, student_id);
EXCEPTION WHEN OTHERS THEN NULL;
END $$;

-- 2o. Defensive column migrations for existing databases
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS is_confirmed BOOLEAN DEFAULT FALSE;
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS department TEXT DEFAULT 'Computer Engineering';
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS phone TEXT;
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS avatar_url TEXT;

ALTER TABLE public.faculty_profiles ADD COLUMN IF NOT EXISTS max_teams INT DEFAULT 3;
ALTER TABLE public.faculty_profiles ADD COLUMN IF NOT EXISTS is_eligible BOOLEAN DEFAULT TRUE;
ALTER TABLE public.faculty_profiles ADD COLUMN IF NOT EXISTS designation TEXT DEFAULT 'Assistant Professor';
ALTER TABLE public.faculty_profiles ADD COLUMN IF NOT EXISTS department TEXT DEFAULT 'Computer Engineering';
ALTER TABLE public.faculty_profiles ADD COLUMN IF NOT EXISTS cabin_location TEXT DEFAULT 'Staff Room 302';

ALTER TABLE public.projects ADD COLUMN IF NOT EXISTS guide_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL;
ALTER TABLE public.projects ADD COLUMN IF NOT EXISTS status TEXT DEFAULT 'proposed';
ALTER TABLE public.projects ADD COLUMN IF NOT EXISTS progress_percentage INT DEFAULT 0;

ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS panel_name TEXT;
ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS name TEXT;
ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS location TEXT;
ALTER TABLE public.review_panels ADD COLUMN IF NOT EXISTS scheduled_date DATE;

ALTER TABLE public.panel_faculty_assignments ADD COLUMN IF NOT EXISTS role TEXT DEFAULT 'reviewer';
ALTER TABLE public.panel_faculty_assignments ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now());

ALTER TABLE public.review_team_schedules ADD COLUMN IF NOT EXISTS review_round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.review_team_schedules ADD COLUMN IF NOT EXISTS round_id UUID REFERENCES public.review_rounds(id) ON DELETE CASCADE;
ALTER TABLE public.review_team_schedules ADD COLUMN IF NOT EXISTS presentation_order INT DEFAULT 1;
ALTER TABLE public.review_team_schedules ADD COLUMN IF NOT EXISTS scheduled_time TIMESTAMPTZ;

ALTER TABLE public.student_evaluations ADD COLUMN IF NOT EXISTS status TEXT DEFAULT 'draft';
ALTER TABLE public.student_evaluations ADD COLUMN IF NOT EXISTS total_obtained_marks NUMERIC(5,2) DEFAULT 0.00;
ALTER TABLE public.student_evaluations ADD COLUMN IF NOT EXISTS overall_feedback TEXT;

-- 2p. Meeting Records Table
CREATE TABLE IF NOT EXISTS public.meeting_records (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    project_id UUID REFERENCES public.projects(id) ON DELETE CASCADE,
    faculty_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    meeting_date TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    notes TEXT,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);

-- 2q. Task Cards Table (Kanban)
CREATE TABLE IF NOT EXISTS public.task_cards (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    board_id UUID,
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    description TEXT,
    status TEXT DEFAULT 'todo' NOT NULL,
    assigned_to UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    display_order INT DEFAULT 1 NOT NULL,
    priority TEXT DEFAULT 'medium' NOT NULL,
    due_date DATE,
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL,
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()) NOT NULL
);

-- ----------------------------------------------------------------------------
-- 3. AUTOMATIC PROFILE CREATION TRIGGER (ANY EMAIL ALLOWED)
-- ----------------------------------------------------------------------------

DROP TRIGGER IF EXISTS trigger_check_role_transition ON public.profiles;

CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    extracted_name TEXT;
    extracted_avatar TEXT;
BEGIN
    extracted_name := COALESCE(
        NEW.raw_user_meta_data->>'full_name',
        NEW.raw_user_meta_data->>'name',
        split_part(NEW.email, '@', 1)
    );

    extracted_avatar := COALESCE(
        NEW.raw_user_meta_data->>'avatar_url',
        NEW.raw_user_meta_data->>'picture'
    );

    INSERT INTO public.profiles (
        id,
        email,
        full_name,
        avatar_url,
        role,
        is_confirmed
    )
    VALUES (
        NEW.id,
        NEW.email,
        extracted_name,
        extracted_avatar,
        'student'::public.user_role,
        FALSE
    )
    ON CONFLICT (id) DO UPDATE
    SET email = EXCLUDED.email,
        full_name = COALESCE(public.profiles.full_name, EXCLUDED.full_name),
        avatar_url = COALESCE(public.profiles.avatar_url, EXCLUDED.avatar_url),
        updated_at = timezone('utc'::text, now());

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW EXECUTE FUNCTION public.handle_new_user();

-- Trigger to automatically create faculty_profiles row when role = faculty
CREATE OR REPLACE FUNCTION public.sync_profile_faculty()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NEW.role::text IN ('faculty', 'guide_faculty', 'hod') THEN
        INSERT INTO public.faculty_profiles (id, department, designation, cabin_location, max_teams, is_eligible)
        VALUES (
            NEW.id,
            COALESCE(NEW.department, 'Computer Engineering'),
            CASE WHEN NEW.role::text = 'hod' THEN 'Head of Department' ELSE 'Assistant Professor' END,
            'Staff Room 302',
            3,
            TRUE
        )
        ON CONFLICT (id) DO UPDATE
        SET department = COALESCE(NEW.department, public.faculty_profiles.department),
            designation = CASE WHEN NEW.role::text = 'hod' THEN 'Head of Department' ELSE public.faculty_profiles.designation END,
            is_eligible = TRUE,
            updated_at = timezone('utc'::text, now());
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_profile_faculty_sync ON public.profiles;
CREATE TRIGGER on_profile_faculty_sync
    AFTER INSERT OR UPDATE OF role, department ON public.profiles
    FOR EACH ROW EXECUTE FUNCTION public.sync_profile_faculty();

-- ----------------------------------------------------------------------------
-- 4. ROLE MANAGEMENT & PROFILE ONBOARDING RPC
-- ----------------------------------------------------------------------------

DROP FUNCTION IF EXISTS public.set_my_role(TEXT, TEXT, UUID);
DROP FUNCTION IF EXISTS public.set_my_role(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.set_my_role(TEXT);
CREATE OR REPLACE FUNCTION public.set_my_role(
    p_role TEXT,
    p_department TEXT DEFAULT NULL,
    p_user_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := COALESCE(auth.uid(), p_user_id);
    v_clean_role TEXT := lower(trim(p_role));
    v_dept TEXT := COALESCE(NULLIF(trim(p_department), ''), 'Computer Engineering');
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF v_clean_role NOT IN ('student', 'faculty', 'hod') THEN
        RAISE EXCEPTION 'Invalid role specified.';
    END IF;

    UPDATE public.profiles
    SET role = v_clean_role::public.user_role,
        department = v_dept,
        is_confirmed = TRUE,
        updated_at = timezone('utc'::text, now())
    WHERE id = v_user_id;

    IF v_clean_role IN ('faculty', 'hod') THEN
        INSERT INTO public.faculty_profiles (id, department, designation, cabin_location, max_teams, is_eligible)
        VALUES (
            v_user_id,
            v_dept,
            CASE WHEN v_clean_role = 'hod' THEN 'Head of Department' ELSE 'Assistant Professor' END,
            'Staff Room 302',
            3,
            TRUE
        )
        ON CONFLICT (id) DO UPDATE
        SET department = v_dept,
            designation = CASE WHEN v_clean_role = 'hod' THEN 'Head of Department' ELSE public.faculty_profiles.designation END,
            is_eligible = TRUE,
            updated_at = timezone('utc'::text, now());
    END IF;

    RETURN jsonb_build_object(
        'success', TRUE,
        'role', v_clean_role,
        'department', v_dept
    );
END;
$$;

-- Helper HOD check
CREATE OR REPLACE FUNCTION public.is_hod(p_user_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
STABLE
AS $$
BEGIN
    RETURN EXISTS (
        SELECT 1 FROM public.profiles
        WHERE id = p_user_id AND role = 'hod'
    );
END;
$$;

-- ----------------------------------------------------------------------------
-- 5. STUDENT & TEAM MANAGEMENT RPCS
-- ----------------------------------------------------------------------------

-- 5a. Search eligible students (no email domain check, shows all available students)
DROP FUNCTION IF EXISTS public.search_eligible_students(TEXT, UUID);
DROP FUNCTION IF EXISTS public.search_eligible_students(TEXT);
CREATE OR REPLACE FUNCTION public.search_eligible_students(
    p_query TEXT,
    p_team_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_result JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Self-heal: ensure all registered auth.users have profile rows
    INSERT INTO public.profiles (id, email, full_name, role)
    SELECT
        u.id,
        u.email,
        COALESCE(u.raw_user_meta_data->>'full_name', u.raw_user_meta_data->>'name', split_part(u.email, '@', 1)),
        'student'::public.user_role
    FROM auth.users u
    WHERE NOT EXISTS (SELECT 1 FROM public.profiles p WHERE p.id = u.id)
    ON CONFLICT (id) DO NOTHING;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', p.id,
                'full_name', COALESCE(p.full_name, 'Student'),
                'email', p.email,
                'avatar_url', p.avatar_url,
                'has_active_team', EXISTS (
                    SELECT 1 FROM public.team_members tm
                    WHERE tm.user_id = p.id AND tm.is_active = TRUE
                ),
                'is_invited_to_team', EXISTS (
                    SELECT 1 FROM public.team_invitations ti
                    WHERE ti.team_id = p_team_id AND ti.recipient_id = p.id AND ti.status = 'pending'
                )
            )
        ),
        '[]'::jsonb
    )
    INTO v_result
    FROM public.profiles p
    WHERE p.id <> v_user_id
      AND COALESCE(p.role, 'student') = 'student'
      AND (
          p_query IS NULL OR p_query = '' OR
          p.full_name ILIKE '%' || p_query || '%' OR
          p.email ILIKE '%' || p_query || '%'
      );

    RETURN v_result;
END;
$$;

-- 5a2. Create Team and Project (Atomic Transaction)
DROP FUNCTION IF EXISTS public.create_team_and_project(TEXT, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.create_team_and_project(
    p_team_name TEXT,
    p_project_title TEXT,
    p_project_description TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_team_id UUID;
    v_project_id UUID;
    v_member_id UUID;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Self-heal creator profile if missing (e.g. after database truncate)
    INSERT INTO public.profiles (id, email, full_name, role)
    SELECT u.id, u.email, COALESCE(u.raw_user_meta_data->>'full_name', u.raw_user_meta_data->>'name', split_part(u.email, '@', 1)), 'student'::public.user_role
    FROM auth.users u WHERE u.id = v_user_id
    ON CONFLICT (id) DO NOTHING;

    IF EXISTS (
        SELECT 1 FROM public.team_members
        WHERE user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'User already belongs to an active team.';
    END IF;

    INSERT INTO public.teams (name, leader_id, created_at, updated_at)
    VALUES (trim(p_team_name), v_user_id, v_now, v_now)
    RETURNING id INTO v_team_id;

    INSERT INTO public.team_members (team_id, user_id, role, is_active)
    VALUES (v_team_id, v_user_id, 'leader', TRUE)
    RETURNING id INTO v_member_id;

    INSERT INTO public.projects (team_id, title, description, status, progress_percentage, created_at, updated_at)
    VALUES (v_team_id, trim(p_project_title), trim(COALESCE(p_project_description, '')), 'proposed', 0, v_now, v_now)
    RETURNING id INTO v_project_id;

    RETURN public.get_my_team_details();
END;
$$;

-- 5b. Send Team Invitation
DROP FUNCTION IF EXISTS public.send_team_invitation(UUID, UUID);
DROP FUNCTION IF EXISTS public.send_team_invitation(UUID, UUID, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.send_team_invitation(
    p_team_id UUID,
    p_recipient_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_team_name TEXT;
    v_project_title TEXT;
    v_sender_name TEXT;
    v_recipient_name TEXT;
    v_recipient_email TEXT;
    v_invitation_id UUID;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    IF v_user_id = p_recipient_id THEN
        RAISE EXCEPTION 'Team leader cannot invite themselves.';
    END IF;

    -- Self-heal sender profile
    INSERT INTO public.profiles (id, email, full_name, role)
    SELECT u.id, u.email, COALESCE(u.raw_user_meta_data->>'full_name', u.raw_user_meta_data->>'name', split_part(u.email, '@', 1)), 'student'::public.user_role
    FROM auth.users u WHERE u.id = v_user_id
    ON CONFLICT (id) DO NOTHING;

    -- Self-heal recipient profile
    INSERT INTO public.profiles (id, email, full_name, role)
    SELECT u.id, u.email, COALESCE(u.raw_user_meta_data->>'full_name', u.raw_user_meta_data->>'name', split_part(u.email, '@', 1)), 'student'::public.user_role
    FROM auth.users u WHERE u.id = p_recipient_id
    ON CONFLICT (id) DO NOTHING;

    IF NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND (
            leader_id = v_user_id OR
            EXISTS (SELECT 1 FROM public.team_members WHERE team_id = p_team_id AND user_id = v_user_id AND role = 'leader' AND is_active = TRUE)
        )
    ) THEN
        RAISE EXCEPTION 'Only the team leader can send invitations.';
    END IF;

    SELECT full_name, email INTO v_recipient_name, v_recipient_email
    FROM public.profiles WHERE id = p_recipient_id;

    IF v_recipient_email IS NULL THEN
        SELECT email, COALESCE(raw_user_meta_data->>'full_name', raw_user_meta_data->>'name', split_part(email, '@', 1))
        INTO v_recipient_email, v_recipient_name
        FROM auth.users WHERE id = p_recipient_id;
    END IF;

    -- Cannot invite student who already belongs to an active team
    IF EXISTS (
        SELECT 1 FROM public.team_members
        WHERE user_id = p_recipient_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Student already belongs to an active team.';
    END IF;

    -- Cannot invite student who is already a member of this team
    IF EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = p_recipient_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Student is already a member of this team.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM public.team_invitations
        WHERE team_id = p_team_id AND recipient_id = p_recipient_id AND status = 'pending'
    ) THEN
        RAISE EXCEPTION 'A pending invitation already exists for this student.';
    END IF;

    SELECT name INTO v_team_name FROM public.teams WHERE id = p_team_id;
    SELECT title INTO v_project_title FROM public.projects WHERE team_id = p_team_id;
    SELECT full_name INTO v_sender_name FROM public.profiles WHERE id = v_user_id;

    INSERT INTO public.team_invitations (
        team_id,
        sender_id,
        recipient_id,
        status,
        created_at,
        updated_at
    )
    VALUES (
        p_team_id,
        v_user_id,
        p_recipient_id,
        'pending',
        v_now,
        v_now
    )
    RETURNING id INTO v_invitation_id;

    RETURN jsonb_build_object(
        'id', v_invitation_id,
        'team_id', p_team_id,
        'team_name', v_team_name,
        'project_title', COALESCE(v_project_title, ''),
        'sender_id', v_user_id,
        'sender_name', COALESCE(v_sender_name, 'Team Leader'),
        'recipient_id', p_recipient_id,
        'recipient_name', v_recipient_name,
        'recipient_email', v_recipient_email,
        'status', 'pending',
        'created_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- 5c. Get My Received Invitations (Matches by ID or Email; blocked if user already has an active team)
DROP FUNCTION IF EXISTS public.get_my_received_invitations();
CREATE OR REPLACE FUNCTION public.get_my_received_invitations()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_user_email TEXT;
    v_result JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RETURN '[]'::jsonb;
    END IF;

    -- A student who already belongs to an active team cannot receive/view team invitations
    IF EXISTS (
        SELECT 1 FROM public.team_members
        WHERE user_id = v_user_id AND is_active = TRUE
    ) THEN
        RETURN '[]'::jsonb;
    END IF;

    SELECT email INTO v_user_email FROM public.profiles WHERE id = v_user_id;
    IF v_user_email IS NULL THEN
        SELECT email INTO v_user_email FROM auth.users WHERE id = v_user_id;
    END IF;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', ti.id,
                'team_id', ti.team_id,
                'team_name', t.name,
                'project_title', COALESCE(p.title, ''),
                'sender_id', ti.sender_id,
                'sender_name', COALESCE(sp.full_name, 'Team Leader'),
                'recipient_id', ti.recipient_id,
                'recipient_name', COALESCE(rp.full_name, 'Student'),
                'recipient_email', COALESCE(rp.email, v_user_email),
                'status', ti.status,
                'created_at', to_char(ti.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'updated_at', to_char(ti.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
            ) ORDER BY ti.created_at DESC
        ),
        '[]'::jsonb
    )
    INTO v_result
    FROM public.team_invitations ti
    JOIN public.teams t ON t.id = ti.team_id
    LEFT JOIN public.projects p ON p.team_id = ti.team_id
    LEFT JOIN public.profiles sp ON sp.id = ti.sender_id
    LEFT JOIN public.profiles rp ON rp.id = ti.recipient_id
    WHERE (ti.recipient_id = v_user_id
       OR (v_user_email IS NOT NULL AND lower(COALESCE(rp.email, '')) = lower(v_user_email)))
      AND ti.status = 'pending';

    RETURN v_result;
END;
$$;

-- 5d. Get Team Sent Invitations
DROP FUNCTION IF EXISTS public.get_team_invitations(UUID);
CREATE OR REPLACE FUNCTION public.get_team_invitations(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    RETURN (
        SELECT COALESCE(
            jsonb_agg(
                jsonb_build_object(
                    'id', ti.id,
                    'team_id', ti.team_id,
                    'team_name', t.name,
                    'project_title', COALESCE(p.title, ''),
                    'sender_id', ti.sender_id,
                    'sender_name', COALESCE(sp.full_name, 'Team Leader'),
                    'recipient_id', ti.recipient_id,
                    'recipient_name', COALESCE(rp.full_name, 'Student'),
                    'recipient_email', COALESCE(rp.email, ''),
                    'status', ti.status,
                    'created_at', to_char(ti.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                    'updated_at', to_char(ti.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
                ) ORDER BY ti.created_at DESC
            ),
            '[]'::jsonb
        )
        FROM public.team_invitations ti
        JOIN public.teams t ON t.id = ti.team_id
        LEFT JOIN public.projects p ON p.team_id = ti.team_id
        JOIN public.profiles sp ON sp.id = ti.sender_id
        JOIN public.profiles rp ON rp.id = ti.recipient_id
        WHERE ti.team_id = p_team_id
    );
END;
$$;

-- 5e. Accept Team Invitation
DROP FUNCTION IF EXISTS public.accept_team_invitation(UUID);
CREATE OR REPLACE FUNCTION public.accept_team_invitation(p_invitation_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_inv public.team_invitations%ROWTYPE;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT * INTO v_inv FROM public.team_invitations WHERE id = p_invitation_id;

    IF v_inv.id IS NULL THEN
        RAISE EXCEPTION 'Invitation not found';
    END IF;

    IF v_inv.recipient_id <> v_user_id THEN
        IF NOT EXISTS (
            SELECT 1 FROM public.profiles rp
            WHERE rp.id = v_inv.recipient_id AND lower(rp.email) = lower(auth.email())
        ) AND NOT EXISTS (
            SELECT 1 FROM auth.users u
            WHERE u.id = v_inv.recipient_id AND lower(u.email) = lower(auth.email())
        ) THEN
            RAISE EXCEPTION 'You are not the recipient of this invitation';
        END IF;
    END IF;

    IF v_inv.status <> 'pending' THEN
        RAISE EXCEPTION 'Invitation is no longer pending';
    END IF;

    -- Self-heal profile
    INSERT INTO public.profiles (id, email, full_name, role)
    SELECT u.id, u.email, COALESCE(u.raw_user_meta_data->>'full_name', u.raw_user_meta_data->>'name', split_part(u.email, '@', 1)), 'student'::public.user_role
    FROM auth.users u WHERE u.id = v_user_id
    ON CONFLICT (id) DO NOTHING;

    IF EXISTS (SELECT 1 FROM public.team_members WHERE user_id = v_user_id AND is_active = TRUE) THEN
        RAISE EXCEPTION 'You already belong to an active team';
    END IF;

    INSERT INTO public.team_members (team_id, user_id, role, is_active)
    VALUES (v_inv.team_id, v_user_id, 'member', TRUE)
    ON CONFLICT (team_id, user_id) DO UPDATE SET is_active = TRUE;

    UPDATE public.team_invitations
    SET status = 'accepted', updated_at = timezone('utc'::text, now())
    WHERE id = p_invitation_id;

    RETURN public.get_my_team_details();
END;
$$;

-- 5f. Reject Team Invitation
DROP FUNCTION IF EXISTS public.reject_team_invitation(UUID);
CREATE OR REPLACE FUNCTION public.reject_team_invitation(p_invitation_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    UPDATE public.team_invitations
    SET status = 'rejected', updated_at = timezone('utc'::text, now())
    WHERE id = p_invitation_id AND recipient_id = v_user_id;

    RETURN jsonb_build_object('success', TRUE);
END;
$$;

-- 5g. Get My Team Details
DROP FUNCTION IF EXISTS public.get_my_team_details();
CREATE OR REPLACE FUNCTION public.get_my_team_details()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_team_id UUID;
    v_team public.teams%ROWTYPE;
    v_project public.projects%ROWTYPE;
    v_is_leader BOOLEAN;
    v_members JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RETURN NULL;
    END IF;

    SELECT team_id INTO v_team_id
    FROM public.team_members
    WHERE user_id = v_user_id AND is_active = TRUE
    LIMIT 1;

    IF v_team_id IS NULL THEN
        SELECT id INTO v_team_id
        FROM public.teams
        WHERE leader_id = v_user_id
        LIMIT 1;
    END IF;

    IF v_team_id IS NULL THEN
        RETURN NULL;
    END IF;

    SELECT * INTO v_team FROM public.teams WHERE id = v_team_id;
    SELECT * INTO v_project FROM public.projects WHERE team_id = v_team_id;
    v_is_leader := (v_team.leader_id = v_user_id);

    SELECT jsonb_agg(
        jsonb_build_object(
            'id', tm.id,
            'team_id', tm.team_id,
            'user_id', tm.user_id,
            'role', tm.role,
            'full_name', p.full_name,
            'email', p.email,
            'avatar_url', p.avatar_url,
            'is_active', tm.is_active
        )
    )
    INTO v_members
    FROM public.team_members tm
    JOIN public.profiles p ON p.id = tm.user_id
    WHERE tm.team_id = v_team_id AND tm.is_active = TRUE;

    RETURN jsonb_build_object(
        'team', jsonb_build_object(
            'id', v_team.id,
            'name', v_team.name,
            'leader_id', v_team.leader_id
        ),
        'project', jsonb_build_object(
            'id', v_project.id,
            'team_id', v_project.team_id,
            'title', COALESCE(v_project.title, v_team.name || ' Project'),
            'description', COALESCE(v_project.description, ''),
            'status', COALESCE(v_project.status, 'proposed'),
            'progress_percentage', COALESCE(v_project.progress_percentage, 0),
            'guide_id', COALESCE(v_project.guide_id, v_team.guide_id),
            'guide_name', (SELECT full_name FROM public.profiles WHERE id = COALESCE(v_project.guide_id, v_team.guide_id))
        ),
        'members', COALESCE(v_members, '[]'::jsonb),
        'is_leader', v_is_leader
    );
END;
$$;

-- 5h. Remove Team Member (Leader Only)
DROP FUNCTION IF EXISTS public.remove_team_member(UUID, UUID);
CREATE OR REPLACE FUNCTION public.remove_team_member(
    p_team_id UUID,
    p_member_user_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Verify caller is active leader
    IF NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND leader_id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Only the team leader can remove members.';
    END IF;

    IF p_member_user_id = v_user_id THEN
        RAISE EXCEPTION 'Team leader cannot remove themselves from the team.';
    END IF;

    -- Deactivate member
    UPDATE public.team_members
    SET is_active = FALSE, updated_at = timezone('utc'::text, now())
    WHERE team_id = p_team_id AND user_id = p_member_user_id AND is_active = TRUE;

    RETURN public.get_my_team_details();
END;
$$;

-- 5i. Leave Team (Non-Leader Members Only)
DROP FUNCTION IF EXISTS public.leave_team(UUID);
CREATE OR REPLACE FUNCTION public.leave_team(p_team_id UUID)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Block leader from leaving
    IF EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND leader_id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Team leader cannot leave the team without transferring leadership.';
    END IF;

    -- Deactivate member
    UPDATE public.team_members
    SET is_active = FALSE, updated_at = timezone('utc'::text, now())
    WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Active membership not found.';
    END IF;
END;
$$;

-- ----------------------------------------------------------------------------
-- 6. FACULTY & GUIDE MANAGEMENT RPCS
-- ----------------------------------------------------------------------------

-- 6a. Get Faculty Guide Requests (Uses p_status parameter)
DROP FUNCTION IF EXISTS public.get_faculty_guide_requests(TEXT);
DROP FUNCTION IF EXISTS public.get_faculty_guide_requests();
CREATE OR REPLACE FUNCTION public.get_faculty_guide_requests(p_status TEXT DEFAULT NULL)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_result JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', gr.id,
                'team_id', gr.team_id,
                'team_name', t.name,
                'project_title', pr.title,
                'project_description', pr.description,
                'faculty_id', gr.faculty_id,
                'faculty_name', fp_prof.full_name,
                'faculty_avatar_url', fp_prof.avatar_url,
                'faculty_department', COALESCE(fac.department, fp_prof.department, 'Computer Engineering'),
                'leader_id', gr.leader_id,
                'leader_name', lp.full_name,
                'leader_avatar_url', lp.avatar_url,
                'member_count', COALESCE(mc.cnt, 1),
                'status', gr.status,
                'message', gr.message,
                'rejection_remarks', gr.rejection_remarks,
                'created_at', to_char(gr.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'updated_at', to_char(gr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
            ) ORDER BY gr.created_at DESC
        ),
        '[]'::jsonb
    )
    INTO v_result
    FROM public.guide_requests gr
    JOIN public.teams t ON t.id = gr.team_id
    JOIN public.projects pr ON pr.team_id = gr.team_id
    JOIN public.profiles fp_prof ON fp_prof.id = gr.faculty_id
    LEFT JOIN public.faculty_profiles fac ON fac.id = gr.faculty_id
    JOIN public.profiles lp ON lp.id = gr.leader_id
    LEFT JOIN (
        SELECT team_id, COUNT(*) AS cnt
        FROM public.team_members
        WHERE is_active = TRUE
        GROUP BY team_id
    ) mc ON mc.team_id = gr.team_id
    WHERE gr.faculty_id = v_user_id
      AND (p_status IS NULL OR p_status = 'all' OR gr.status = p_status);

    RETURN v_result;
END;
$$;

-- 6b. Respond to Guide Request
DROP FUNCTION IF EXISTS public.respond_guide_request(UUID, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.respond_guide_request(UUID, TEXT);
CREATE OR REPLACE FUNCTION public.respond_guide_request(
    p_request_id UUID,
    p_action TEXT,
    p_remarks TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_req public.guide_requests%ROWTYPE;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT * INTO v_req FROM public.guide_requests WHERE id = p_request_id;
    IF v_req.id IS NULL THEN
        RAISE EXCEPTION 'Request not found';
    END IF;

    IF v_req.faculty_id <> v_user_id THEN
        RAISE EXCEPTION 'Unauthorized response to guide request';
    END IF;

    IF p_action = 'accept' THEN
        UPDATE public.guide_requests
        SET status = 'accepted', updated_at = timezone('utc'::text, now())
        WHERE id = p_request_id;

        -- Ensure project exists and assign guide
        INSERT INTO public.projects (team_id, title, description, guide_id, status, progress_percentage, created_at, updated_at)
        VALUES (
            v_req.team_id,
            COALESCE((SELECT name FROM public.teams WHERE id = v_req.team_id), 'Capstone Project'),
            '',
            v_user_id,
            'in_progress',
            0,
            timezone('utc'::text, now()),
            timezone('utc'::text, now())
        )
        ON CONFLICT (team_id) DO UPDATE
        SET guide_id = v_user_id,
            status = 'in_progress',
            updated_at = timezone('utc'::text, now());

        -- Also record on teams table
        UPDATE public.teams
        SET guide_id = v_user_id,
            updated_at = timezone('utc'::text, now())
        WHERE id = v_req.team_id;

        -- Cancel any other pending requests for this team
        UPDATE public.guide_requests
        SET status = 'cancelled', updated_at = timezone('utc'::text, now())
        WHERE team_id = v_req.team_id AND id <> p_request_id AND status = 'pending';
    ELSE
        UPDATE public.guide_requests
        SET status = 'rejected', rejection_remarks = p_remarks, updated_at = timezone('utc'::text, now())
        WHERE id = p_request_id;
    END IF;

    RETURN (
        SELECT jsonb_build_object(
            'id', gr.id,
            'team_id', gr.team_id,
            'team_name', t.name,
            'project_title', COALESCE(pr.title, t.name || ' Project'),
            'project_description', COALESCE(pr.description, ''),
            'faculty_id', gr.faculty_id,
            'faculty_name', fp_prof.full_name,
            'faculty_avatar_url', fp_prof.avatar_url,
            'faculty_department', COALESCE(fac.department, fp_prof.department, 'Computer Engineering'),
            'leader_id', gr.leader_id,
            'leader_name', lp.full_name,
            'leader_avatar_url', lp.avatar_url,
            'members_count', COALESCE(mc.cnt, 1),
            'status', gr.status,
            'message', gr.message,
            'rejection_remarks', gr.rejection_remarks,
            'created_at', to_char(gr.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(gr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        )
        FROM public.guide_requests gr
        JOIN public.teams t ON t.id = gr.team_id
        LEFT JOIN public.projects pr ON pr.team_id = gr.team_id
        JOIN public.profiles fp_prof ON fp_prof.id = gr.faculty_id
        LEFT JOIN public.faculty_profiles fac ON fac.id = gr.faculty_id
        JOIN public.profiles lp ON lp.id = gr.leader_id
        LEFT JOIN (
            SELECT team_id, COUNT(*) AS cnt
            FROM public.team_members
            WHERE is_active = TRUE
            GROUP BY team_id
        ) mc ON mc.team_id = gr.team_id
        WHERE gr.id = p_request_id
    );
END;
$$;

-- 6b2. Get Faculty Assigned Projects
DROP FUNCTION IF EXISTS public.get_faculty_assigned_projects(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.get_faculty_assigned_projects();
CREATE OR REPLACE FUNCTION public.get_faculty_assigned_projects(
    p_query TEXT DEFAULT NULL,
    p_status TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_result JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'project_id', COALESCE(pr.id, t.id),
                'team_id', t.id,
                'title', COALESCE(pr.title, t.name || ' Project'),
                'description', COALESCE(pr.description, ''),
                'status', COALESCE(pr.status, 'in_progress'),
                'team_name', t.name,
                'leader_id', t.leader_id,
                'leader_name', COALESCE(lp.full_name, 'Team Leader'),
                'leader_email', lp.email,
                'leader_avatar_url', lp.avatar_url,
                'member_count', COALESCE(mc.cnt, 1),
                'members', COALESCE(tm_agg.members_json, '[]'::jsonb),
                'todo_count', COALESCE(ts.todo_cnt, 0),
                'in_progress_count', COALESCE(ts.inprogress_cnt, 0),
                'completed_count', COALESCE(ts.completed_cnt, 0),
                'total_tasks', COALESCE(ts.total_cnt, 0),
                'completion_percentage', CASE
                    WHEN COALESCE(ts.total_cnt, 0) > 0 THEN ROUND((COALESCE(ts.completed_cnt, 0) * 100.0) / ts.total_cnt)
                    ELSE COALESCE(pr.progress_percentage, 0)
                END,
                'last_activity_at', to_char(COALESCE(pr.updated_at, t.updated_at), 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'created_at', to_char(COALESCE(pr.created_at, t.created_at), 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'updated_at', to_char(COALESCE(pr.updated_at, t.updated_at), 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
            ) ORDER BY COALESCE(pr.updated_at, t.updated_at) DESC
        ),
        '[]'::jsonb
    )
    INTO v_result
    FROM public.teams t
    LEFT JOIN public.projects pr ON pr.team_id = t.id
    LEFT JOIN public.profiles lp ON lp.id = t.leader_id
    LEFT JOIN (
        SELECT team_id, COUNT(*) AS cnt
        FROM public.team_members
        WHERE is_active = TRUE
        GROUP BY team_id
    ) mc ON mc.team_id = t.id
    LEFT JOIN (
        SELECT tm.team_id,
               jsonb_agg(
                   jsonb_build_object(
                       'id', tm.id,
                       'team_id', tm.team_id,
                       'user_id', tm.user_id,
                       'role', tm.role,
                       'full_name', p.full_name,
                       'email', p.email,
                       'avatar_url', p.avatar_url,
                       'is_active', tm.is_active
                   )
               ) AS members_json
        FROM public.team_members tm
        JOIN public.profiles p ON p.id = tm.user_id
        WHERE tm.is_active = TRUE
        GROUP BY tm.team_id
    ) tm_agg ON tm_agg.team_id = t.id
    LEFT JOIN (
        SELECT team_id,
               COUNT(*) FILTER (WHERE status = 'todo') AS todo_cnt,
               COUNT(*) FILTER (WHERE status = 'in_progress') AS inprogress_cnt,
               COUNT(*) FILTER (WHERE status = 'completed') AS completed_cnt,
               COUNT(*) AS total_cnt
        FROM public.task_cards
        GROUP BY team_id
    ) ts ON ts.team_id = t.id
    WHERE (pr.guide_id = v_user_id OR t.guide_id = v_user_id)
      AND (
          p_query IS NULL OR length(trim(p_query)) = 0 OR
          COALESCE(pr.title, '') ILIKE '%' || trim(p_query) || '%' OR
          COALESCE(pr.description, '') ILIKE '%' || trim(p_query) || '%' OR
          t.name ILIKE '%' || trim(p_query) || '%' OR
          COALESCE(lp.full_name, '') ILIKE '%' || trim(p_query) || '%'
      )
      AND (
          p_status IS NULL OR p_status = 'All' OR
          COALESCE(pr.status, 'in_progress') ILIKE trim(p_status)
      );

    RETURN v_result;
END;
$$;

-- 6b3. Get Faculty Dashboard Overview
DROP FUNCTION IF EXISTS public.get_faculty_dashboard_overview();
CREATE OR REPLACE FUNCTION public.get_faculty_dashboard_overview()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_total_assigned INT := 0;
    v_total_active INT := 0;
    v_nearing_completion INT := 0;
    v_total_meetings INT := 0;
    v_assigned_projects JSONB := '[]'::jsonb;
    v_recent_meetings JSONB := '[]'::jsonb;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Total assigned teams
    SELECT COUNT(DISTINCT t.id) INTO v_total_assigned
    FROM public.teams t
    LEFT JOIN public.projects pr ON pr.team_id = t.id
    WHERE t.guide_id = v_user_id OR pr.guide_id = v_user_id;

    -- Total active projects
    SELECT COUNT(DISTINCT t.id) INTO v_total_active
    FROM public.teams t
    LEFT JOIN public.projects pr ON pr.team_id = t.id
    WHERE (t.guide_id = v_user_id OR pr.guide_id = v_user_id)
      AND COALESCE(pr.status, 'in_progress') IN ('proposed', 'approved', 'in_progress');

    -- Total meetings count
    SELECT COUNT(*) INTO v_total_meetings
    FROM public.meeting_records
    WHERE faculty_id = v_user_id;

    -- Assigned projects with team and task statistics
    SELECT COALESCE(
        jsonb_agg(sub.project_data),
        '[]'::jsonb
    )
    INTO v_assigned_projects
    FROM (
        SELECT jsonb_build_object(
            'project_id', COALESCE(pr.id, t.id),
            'team_id', t.id,
            'title', COALESCE(pr.title, t.name || ' Project'),
            'description', COALESCE(pr.description, ''),
            'status', COALESCE(pr.status, 'in_progress'),
            'team_name', t.name,
            'leader_id', t.leader_id,
            'leader_name', COALESCE(lp.full_name, 'Team Leader'),
            'leader_email', lp.email,
            'leader_avatar_url', lp.avatar_url,
            'member_count', COALESCE(mc.cnt, 1),
            'members', COALESCE(tm_agg.members_json, '[]'::jsonb),
            'todo_count', COALESCE(ts.todo_cnt, 0),
            'in_progress_count', COALESCE(ts.inprogress_cnt, 0),
            'completed_count', COALESCE(ts.completed_cnt, 0),
            'total_tasks', COALESCE(ts.total_cnt, 0),
            'completion_percentage', CASE
                WHEN COALESCE(ts.total_cnt, 0) > 0 THEN ROUND((COALESCE(ts.completed_cnt, 0) * 100.0) / ts.total_cnt)
                ELSE COALESCE(pr.progress_percentage, 0)
            END,
            'last_activity_at', to_char(COALESCE(pr.updated_at, t.updated_at), 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'created_at', to_char(COALESCE(pr.created_at, t.created_at), 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(COALESCE(pr.updated_at, t.updated_at), 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ) AS project_data
        FROM public.teams t
        LEFT JOIN public.projects pr ON pr.team_id = t.id
        LEFT JOIN public.profiles lp ON lp.id = t.leader_id
        LEFT JOIN (
            SELECT team_id, COUNT(*) AS cnt
            FROM public.team_members
            WHERE is_active = TRUE
            GROUP BY team_id
        ) mc ON mc.team_id = t.id
        LEFT JOIN (
            SELECT tm.team_id,
                   jsonb_agg(
                       jsonb_build_object(
                           'id', tm.id,
                           'team_id', tm.team_id,
                           'user_id', tm.user_id,
                           'role', tm.role,
                           'full_name', p.full_name,
                           'email', p.email,
                           'avatar_url', p.avatar_url,
                           'is_active', tm.is_active
                       )
                   ) AS members_json
        FROM public.team_members tm
        JOIN public.profiles p ON p.id = tm.user_id
        WHERE tm.is_active = TRUE
        GROUP BY tm.team_id
        ) tm_agg ON tm_agg.team_id = t.id
        LEFT JOIN (
            SELECT team_id,
                   COUNT(*) FILTER (WHERE status = 'todo') AS todo_cnt,
                   COUNT(*) FILTER (WHERE status = 'in_progress') AS inprogress_cnt,
                   COUNT(*) FILTER (WHERE status = 'completed') AS completed_cnt,
                   COUNT(*) AS total_cnt
            FROM public.task_cards
            GROUP BY team_id
        ) ts ON ts.team_id = t.id
        WHERE (pr.guide_id = v_user_id OR t.guide_id = v_user_id)
        ORDER BY COALESCE(pr.updated_at, t.updated_at) DESC
        LIMIT 10
    ) sub;

    -- Recent meetings logged by this faculty
    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', mr.id,
                'team_id', mr.team_id,
                'project_id', mr.project_id,
                'faculty_id', mr.faculty_id,
                'faculty_name', fp.full_name,
                'faculty_avatar_url', fp.avatar_url,
                'meeting_date', to_char(mr.meeting_date, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'notes', mr.notes,
                'created_at', to_char(mr.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'updated_at', to_char(mr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
            ) ORDER BY mr.meeting_date DESC
        ),
        '[]'::jsonb
    )
    INTO v_recent_meetings
    FROM (
        SELECT id, team_id, project_id, faculty_id, meeting_date, notes, created_at, updated_at
        FROM public.meeting_records
        WHERE faculty_id = v_user_id
        ORDER BY meeting_date DESC
        LIMIT 5
    ) mr
    JOIN public.profiles fp ON fp.id = mr.faculty_id;

    RETURN jsonb_build_object(
        'total_assigned_teams', COALESCE(v_total_assigned, 0),
        'total_active_projects', COALESCE(v_total_active, 0),
        'projects_nearing_completion', COALESCE(v_nearing_completion, 0),
        'total_meetings_count', COALESCE(v_total_meetings, 0),
        'assigned_projects', v_assigned_projects,
        'recent_meetings', v_recent_meetings
    );
END;
$$;

-- 6c. Send Guide Request (From student leader to faculty)
DROP FUNCTION IF EXISTS public.send_guide_request(UUID, UUID, TEXT);
DROP FUNCTION IF EXISTS public.send_guide_request(UUID, UUID);
CREATE OR REPLACE FUNCTION public.send_guide_request(
    p_team_id UUID,
    p_faculty_id UUID,
    p_message TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_req_id UUID;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Verify leader
    IF NOT EXISTS (SELECT 1 FROM public.teams WHERE id = p_team_id AND leader_id = v_user_id) THEN
        RAISE EXCEPTION 'Only team leader can send guide request';
    END IF;

    -- Verify team does not already have an assigned guide
    IF EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = p_team_id AND guide_id IS NOT NULL
    ) OR EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND guide_id IS NOT NULL
    ) THEN
        RAISE EXCEPTION 'This team already has an assigned guide.';
    END IF;

    -- Verify team does not already have an active pending guide request
    IF EXISTS (
        SELECT 1 FROM public.guide_requests
        WHERE team_id = p_team_id AND status = 'pending'
    ) THEN
        RAISE EXCEPTION 'A pending guide request already exists for this team. Please cancel it before sending a new request.';
    END IF;

    INSERT INTO public.guide_requests (team_id, faculty_id, leader_id, status, message, created_at, updated_at)
    VALUES (p_team_id, p_faculty_id, v_user_id, 'pending', p_message, v_now, v_now)
    RETURNING id INTO v_req_id;

    RETURN jsonb_build_object(
        'id', v_req_id,
        'team_id', p_team_id,
        'faculty_id', p_faculty_id,
        'leader_id', v_user_id,
        'status', 'pending',
        'message', p_message,
        'created_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- 6d. Cancel Guide Request
DROP FUNCTION IF EXISTS public.cancel_guide_request(UUID);
CREATE OR REPLACE FUNCTION public.cancel_guide_request(p_request_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    UPDATE public.guide_requests
    SET status = 'cancelled', updated_at = timezone('utc'::text, now())
    WHERE id = p_request_id AND leader_id = v_user_id AND status = 'pending';

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pending guide request not found or unauthorized.';
    END IF;

    RETURN jsonb_build_object('success', TRUE);
END;
$$;

-- ----------------------------------------------------------------------------
-- 7. HOD DASHBOARD & FACULTY DIRECTORY RPCS
-- ----------------------------------------------------------------------------

-- 7a. HOD Dashboard Overview (Live counts in real time)
DROP FUNCTION IF EXISTS public.get_hod_dashboard_overview();
CREATE OR REPLACE FUNCTION public.get_hod_dashboard_overview()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_dept TEXT := 'Computer Engineering';
    v_total_students INT := 0;
    v_total_faculty INT := 0;
    v_total_active_teams INT := 0;
    v_total_active_projects INT := 0;
    v_total_assigned_guides INT := 0;
    v_teams_without_guide INT := 0;
    v_dept_students INT := 0;
    v_dept_faculty INT := 0;
    v_dept_projects INT := 0;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    SELECT COALESCE(NULLIF(trim(department), ''), 'Computer Engineering')
    INTO v_dept
    FROM public.profiles
    WHERE id = v_user_id;

    IF v_dept IS NULL THEN
        v_dept := 'Computer Engineering';
    END IF;

    SELECT COUNT(*) INTO v_total_students FROM public.profiles WHERE role = 'student';
    SELECT COUNT(*) INTO v_total_faculty FROM public.profiles WHERE role::text IN ('faculty', 'guide_faculty');
    SELECT COUNT(*) INTO v_total_active_teams FROM public.teams;
    SELECT COUNT(*) INTO v_total_active_projects FROM public.projects WHERE status <> 'archived';

    SELECT COUNT(DISTINCT guide_id) INTO v_total_assigned_guides
    FROM public.projects WHERE guide_id IS NOT NULL;

    SELECT COUNT(*) INTO v_teams_without_guide
    FROM public.teams t
    WHERE NOT EXISTS (
        SELECT 1 FROM public.projects p WHERE p.team_id = t.id AND p.guide_id IS NOT NULL
    );

    SELECT COUNT(*) INTO v_dept_students
    FROM public.profiles
    WHERE role = 'student' AND (department = v_dept OR department IS NULL);

    SELECT COUNT(*) INTO v_dept_faculty
    FROM public.profiles
    WHERE role::text IN ('faculty', 'guide_faculty') AND (department = v_dept OR department IS NULL);

    SELECT COUNT(*) INTO v_dept_projects
    FROM public.projects p
    JOIN public.teams t ON t.id = p.team_id
    WHERE p.status <> 'archived';

    RETURN jsonb_build_object(
        'total_students', v_total_students,
        'total_faculty', v_total_faculty,
        'total_active_teams', v_total_active_teams,
        'total_active_projects', v_total_active_projects,
        'total_assigned_guides', v_total_assigned_guides,
        'teams_without_guide', v_teams_without_guide,
        'department_name', v_dept,
        'registered_students_in_dept', v_dept_students,
        'faculty_in_dept', v_dept_faculty,
        'active_projects_in_dept', v_dept_projects,
        'guide_distribution', '[]'::jsonb,
        'recent_activity', '[]'::jsonb
    );
END;
$$;

-- 7b. Faculty Directory for HOD (LEFT JOIN ensures all faculty are visible)
DROP FUNCTION IF EXISTS public.get_faculty_directory_for_hod(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.get_faculty_directory_for_hod();
CREATE OR REPLACE FUNCTION public.get_faculty_directory_for_hod(
    p_query TEXT DEFAULT NULL,
    p_department TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_clean_query TEXT := trim(COALESCE(p_query, ''));
    v_clean_dept TEXT := trim(COALESCE(p_department, ''));
    v_result JSONB := '[]'::jsonb;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    SELECT COALESCE(jsonb_agg(fac_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', p.id,
            'faculty_id', p.id,
            'full_name', p.full_name,
            'faculty_name', p.full_name,
            'email', p.email,
            'avatar_url', p.avatar_url,
            'department', COALESCE(fp.department, p.department, 'Computer Engineering'),
            'designation', COALESCE(fp.designation, 'Assistant Professor'),
            'cabin_location', fp.cabin_location,
            'assigned_teams_count', COALESCE(assigned.cnt, 0),
            'max_teams', COALESCE(fp.max_teams, 3),
            'max_teams_capacity', COALESCE(fp.max_teams, 3),
            'available_capacity', GREATEST(0, COALESCE(fp.max_teams, 3) - COALESCE(assigned.cnt, 0)),
            'is_at_capacity', (COALESCE(assigned.cnt, 0) >= COALESCE(fp.max_teams, 3)),
            'is_over_capacity', (COALESCE(assigned.cnt, 0) > COALESCE(fp.max_teams, 3)),
            'is_eligible', COALESCE(fp.is_eligible, TRUE)
        ) AS fac_data
        FROM public.profiles p
        LEFT JOIN public.faculty_profiles fp ON fp.id = p.id
        LEFT JOIN (
            SELECT guide_id, COUNT(*) AS cnt
            FROM public.projects
            WHERE guide_id IS NOT NULL
            GROUP BY guide_id
        ) assigned ON assigned.guide_id = p.id
        WHERE (p.role::text IN ('faculty', 'guide_faculty') OR fp.id IS NOT NULL)
          AND p.role::text <> 'hod'
          AND p.id <> v_user_id
          AND (
              v_clean_query = '' OR
              p.full_name ILIKE '%' || v_clean_query || '%' OR
              p.email ILIKE '%' || v_clean_query || '%'
          )
          AND (
              v_clean_dept = '' OR
              v_clean_dept = 'All' OR
              COALESCE(fp.department, p.department, 'Computer Engineering') ILIKE '%' || v_clean_dept || '%'
          )
        ORDER BY p.full_name ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- 7c. Update Faculty Guide Capacity (Upsert so it never fails)
DROP FUNCTION IF EXISTS public.update_faculty_guide_capacity(UUID, INT, BOOLEAN, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.update_faculty_guide_capacity(UUID, INT, BOOLEAN);
DROP FUNCTION IF EXISTS public.update_faculty_guide_capacity(UUID, INT);
CREATE OR REPLACE FUNCTION public.update_faculty_guide_capacity(
    p_faculty_id UUID,
    p_max_teams INT DEFAULT 3,
    p_is_eligible BOOLEAN DEFAULT TRUE,
    p_designation TEXT DEFAULT NULL,
    p_department TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_assigned_count INT := 0;
    v_new_max INT := GREATEST(1, COALESCE(p_max_teams, 3));
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    INSERT INTO public.faculty_profiles (id, max_teams, is_eligible, designation, department, updated_at)
    VALUES (
        p_faculty_id,
        v_new_max,
        COALESCE(p_is_eligible, TRUE),
        COALESCE(NULLIF(trim(p_designation), ''), 'Assistant Professor'),
        COALESCE(NULLIF(trim(p_department), ''), 'Computer Engineering'),
        timezone('utc'::text, now())
    )
    ON CONFLICT (id) DO UPDATE
    SET max_teams = v_new_max,
        is_eligible = COALESCE(p_is_eligible, TRUE),
        designation = COALESCE(NULLIF(trim(p_designation), ''), faculty_profiles.designation),
        department = COALESCE(NULLIF(trim(p_department), ''), faculty_profiles.department),
        updated_at = timezone('utc'::text, now());

    IF p_department IS NOT NULL AND trim(p_department) <> '' THEN
        UPDATE public.profiles
        SET department = trim(p_department)
        WHERE id = p_faculty_id;
    END IF;

    SELECT COUNT(*) INTO v_assigned_count
    FROM public.projects
    WHERE guide_id = p_faculty_id;

    RETURN jsonb_build_object(
        'success', TRUE,
        'faculty_id', p_faculty_id,
        'max_teams', v_new_max,
        'is_eligible', COALESCE(p_is_eligible, TRUE),
        'assigned_teams_count', v_assigned_count,
        'available_capacity', GREATEST(0, v_new_max - v_assigned_count)
    );
END;
$$;

-- 7d. User Directory for HOD
DROP FUNCTION IF EXISTS public.get_user_directory_for_hod(TEXT, TEXT, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.get_user_directory_for_hod();
CREATE OR REPLACE FUNCTION public.get_user_directory_for_hod(
    p_query TEXT DEFAULT NULL,
    p_role TEXT DEFAULT NULL,
    p_department TEXT DEFAULT NULL,
    p_status TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_clean_query TEXT := trim(COALESCE(p_query, ''));
    v_clean_role TEXT := lower(trim(COALESCE(p_role, '')));
    v_clean_dept TEXT := trim(COALESCE(p_department, ''));
    v_result JSONB := '[]'::jsonb;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    SELECT COALESCE(jsonb_agg(user_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', p.id,
            'name', p.full_name,
            'email', p.email,
            'role', p.role::text,
            'department', COALESCE(p.department, fp.department, 'Computer Engineering'),
            'avatar_url', p.avatar_url,
            'is_profile_confirmed', COALESCE(p.is_confirmed, TRUE),
            'active_team_name', team_info.name,
            'created_at', to_char(p.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ) AS user_data
        FROM public.profiles p
        LEFT JOIN public.faculty_profiles fp ON fp.id = p.id
        LEFT JOIN (
            SELECT tm.user_id, t.name
            FROM public.team_members tm
            JOIN public.teams t ON t.id = tm.team_id
            WHERE tm.is_active = TRUE
        ) team_info ON team_info.user_id = p.id
        WHERE (
            v_clean_query = '' OR
            p.full_name ILIKE '%' || v_clean_query || '%' OR
            p.email ILIKE '%' || v_clean_query || '%'
        )
        AND (
            v_clean_role = '' OR
            v_clean_role = 'all' OR
            p.role::text = v_clean_role OR
            (v_clean_role = 'faculty' AND p.role::text IN ('faculty', 'guide_faculty'))
        )
        AND (
            v_clean_dept = '' OR
            v_clean_dept = 'all' OR
            v_clean_dept = 'All' OR
            COALESCE(p.department, fp.department, 'Computer Engineering') ILIKE '%' || v_clean_dept || '%'
        )
        ORDER BY p.full_name ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- 7e. Report Export Data RPC
DROP FUNCTION IF EXISTS public.get_report_export_data(TEXT, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.get_report_export_data(TEXT);
CREATE OR REPLACE FUNCTION public.get_report_export_data(
    p_report_type TEXT,
    p_department TEXT DEFAULT NULL,
    p_academic_period TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_type TEXT := upper(trim(COALESCE(p_report_type, '')));
    v_rows JSONB := '[]'::jsonb;
    v_notes JSONB := '[]'::jsonb;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF v_type = 'STUDENT_DIRECTORY' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(substring(p.id::text, 1, 8), ''),
                COALESCE(p.full_name, 'Student'),
                COALESCE(p.email, ''),
                COALESCE(p.department, 'Computer Engineering'),
                'Semester 6',
                COALESCE(t.name, 'No Team'),
                COALESCE(pr.title, 'No Project Assigned'),
                COALESCE(g.full_name, 'No Guide Assigned')
            ) ORDER BY p.full_name ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.profiles p
        LEFT JOIN public.team_members tm ON tm.user_id = p.id AND tm.is_active = TRUE
        LEFT JOIN public.teams t ON t.id = tm.team_id
        LEFT JOIN public.projects pr ON pr.team_id = t.id
        LEFT JOIN public.profiles g ON g.id = pr.guide_id
        WHERE p.role = 'student';

    ELSIF v_type = 'FACULTY_DIRECTORY' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(substring(p.id::text, 1, 8), ''),
                COALESCE(p.full_name, 'Faculty Member'),
                COALESCE(fp.designation, 'Assistant Professor'),
                COALESCE(fp.department, p.department, 'Computer Engineering'),
                COALESCE(fp.max_teams, 3)::text,
                COALESCE(assigned.cnt, 0)::text,
                GREATEST(0, COALESCE(fp.max_teams, 3) - COALESCE(assigned.cnt, 0))::text,
                COALESCE(panels.cnt, 0)::text
            ) ORDER BY p.full_name ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.profiles p
        LEFT JOIN public.faculty_profiles fp ON fp.id = p.id
        LEFT JOIN (
            SELECT guide_id, COUNT(*) AS cnt
            FROM public.projects
            WHERE guide_id IS NOT NULL
            GROUP BY guide_id
        ) assigned ON assigned.guide_id = p.id
        LEFT JOIN (
            SELECT faculty_id, COUNT(*) AS cnt
            FROM public.panel_faculty_assignments
            GROUP BY faculty_id
        ) panels ON panels.faculty_id = p.id
        WHERE p.role::text IN ('faculty', 'guide_faculty');

    ELSIF v_type = 'TEAM_AND_PROJECT' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(t.name, 'Team'),
                COALESCE(pr.title, 'Untitled Project'),
                COALESCE(lp.full_name, 'Team Leader'),
                COALESCE(mc.cnt, 1)::text,
                COALESCE(gp.full_name, 'Not Assigned'),
                COALESCE(pr.status, 'proposed'),
                COALESCE(pr.progress_percentage, 0)::text || '%',
                'Active'
            ) ORDER BY t.name ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.teams t
        LEFT JOIN public.projects pr ON pr.team_id = t.id
        LEFT JOIN public.profiles lp ON lp.id = t.leader_id
        LEFT JOIN public.profiles gp ON gp.id = pr.guide_id
        LEFT JOIN (
            SELECT team_id, COUNT(*) AS cnt
            FROM public.team_members
            WHERE is_active = TRUE
            GROUP BY team_id
        ) mc ON mc.team_id = t.id;

    ELSIF v_type = 'GUIDE_ASSIGNMENT' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(gp.full_name, 'Faculty Guide'),
                COALESCE(fp.designation, 'Assistant Professor'),
                COALESCE(t.name, 'Team'),
                COALESCE(pr.title, 'Project'),
                '0',
                '0',
                (COALESCE(assigned.cnt, 0)::text || ' / ' || COALESCE(fp.max_teams, 3)::text)
            ) ORDER BY gp.full_name ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.projects pr
        JOIN public.teams t ON t.id = pr.team_id
        JOIN public.profiles gp ON gp.id = pr.guide_id
        LEFT JOIN public.faculty_profiles fp ON fp.id = gp.id
        LEFT JOIN (
            SELECT guide_id, COUNT(*) AS cnt
            FROM public.projects
            WHERE guide_id IS NOT NULL
            GROUP BY guide_id
        ) assigned ON assigned.guide_id = gp.id
        WHERE pr.guide_id IS NOT NULL;

    ELSIF v_type = 'PROJECT_PROGRESS' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(pr.title, 'Project'),
                COALESCE(t.name, 'Team'),
                COALESCE(gp.full_name, 'Unassigned'),
                '0',
                '0',
                COALESCE(pr.progress_percentage, 0)::text || '%',
                'Active',
                'No'
            ) ORDER BY pr.title ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.projects pr
        JOIN public.teams t ON t.id = pr.team_id
        LEFT JOIN public.profiles gp ON gp.id = pr.guide_id;

    ELSIF v_type = 'FACULTY_WORKLOAD' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(p.full_name, 'Faculty Member'),
                COALESCE(fp.department, p.department, 'Computer Engineering'),
                COALESCE(assigned.cnt, 0)::text,
                COALESCE(fp.max_teams, 3)::text,
                '0',
                COALESCE(panels.cnt, 0)::text,
                '0'
            ) ORDER BY p.full_name ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.profiles p
        LEFT JOIN public.faculty_profiles fp ON fp.id = p.id
        LEFT JOIN (
            SELECT guide_id, COUNT(*) AS cnt
            FROM public.projects
            WHERE guide_id IS NOT NULL
            GROUP BY guide_id
        ) assigned ON assigned.guide_id = p.id
        LEFT JOIN (
            SELECT faculty_id, COUNT(*) AS cnt
            FROM public.panel_faculty_assignments
            GROUP BY faculty_id
        ) panels ON panels.faculty_id = p.id
        WHERE p.role::text IN ('faculty', 'guide_faculty');

    ELSIF v_type = 'REVIEW_ROUND' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(rr.title, 'Round ' || rr.round_number::text),
                COALESCE(rr.status::text, 'draft'),
                COALESCE(sched.cnt, 0)::text,
                '0',
                '0',
                '0',
                '0.00'
            ) ORDER BY rr.round_number ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.review_rounds rr
        LEFT JOIN (
            SELECT COALESCE(review_round_id, round_id) AS r_id, COUNT(*) AS cnt
            FROM public.review_team_schedules
            GROUP BY COALESCE(review_round_id, round_id)
        ) sched ON sched.r_id = rr.id;

    ELSIF v_type = 'EVALUATION_COMPLETION' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(rr.title, 'Review Round'),
                COALESCE(rev.full_name, 'Reviewer'),
                COALESCE(rp.name, rp.panel_name, 'Panel'),
                COALESCE(sched.cnt, 0)::text,
                COALESCE(evals.cnt, 0)::text,
                GREATEST(0, COALESCE(sched.cnt, 0) - COALESCE(evals.cnt, 0))::text,
                '100%'
            ) ORDER BY rr.title ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.panel_faculty_assignments pfa
        JOIN public.review_panels rp ON rp.id = pfa.panel_id
        JOIN public.review_rounds rr ON rr.id = COALESCE(rp.review_round_id, rp.round_id)
        JOIN public.profiles rev ON rev.id = pfa.faculty_id
        LEFT JOIN (
            SELECT panel_id, COUNT(*) AS cnt
            FROM public.review_team_schedules
            GROUP BY panel_id
        ) sched ON sched.panel_id = rp.id
        LEFT JOIN (
            SELECT reviewer_id, COUNT(*) AS cnt
            FROM public.student_evaluations
            GROUP BY reviewer_id
        ) evals ON evals.reviewer_id = rev.id;

    ELSIF v_type = 'PUBLISHED_RESULTS' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(substring(p.id::text, 1, 8), ''),
                COALESCE(p.full_name, 'Student'),
                COALESCE(t.name, 'Team'),
                COALESCE(rr.title, 'Review Round'),
                COALESCE(ser.total_score::text, '0.00'),
                COALESCE(ser.grade, 'P'),
                CASE WHEN ser.is_published THEN 'Published' ELSE 'Draft' END,
                COALESCE(to_char(ser.published_at, 'YYYY-MM-DD'), 'Pending')
            ) ORDER BY p.full_name ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.student_evaluation_results ser
        JOIN public.profiles p ON p.id = ser.student_id
        JOIN public.teams t ON t.id = ser.team_id
        JOIN public.review_rounds rr ON rr.id = ser.round_id;

    ELSIF v_type = 'DELIVERABLE_SUBMISSION' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                COALESCE(pr.title, 'Project Document'),
                COALESCE(t.name, 'Team'),
                COALESCE(pr.title, 'Project'),
                COALESCE(gp.full_name, 'Not Assigned'),
                'Submitted',
                'v1.0',
                to_char(pr.updated_at, 'YYYY-MM-DD'),
                to_char(pr.created_at + INTERVAL '30 days', 'YYYY-MM-DD')
            ) ORDER BY pr.title ASC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.projects pr
        JOIN public.teams t ON t.id = pr.team_id
        LEFT JOIN public.profiles gp ON gp.id = pr.guide_id;

    ELSIF v_type = 'AUDIT_ACTIVITY' THEN
        SELECT COALESCE(jsonb_agg(
            jsonb_build_array(
                to_char(p.updated_at, 'YYYY-MM-DD HH24:MI'),
                COALESCE(p.full_name, 'System User'),
                COALESCE(p.role::text, 'user'),
                'PROFILE_ACTIVE',
                'profiles',
                substring(p.id::text, 1, 8),
                'Record verified'
            ) ORDER BY p.updated_at DESC
        ), '[]'::jsonb)
        INTO v_rows
        FROM public.profiles p
        LIMIT 50;
    END IF;

    IF jsonb_array_length(v_rows) = 0 THEN
        v_notes := jsonb_build_array('No records found matching criteria.');
    ELSE
        v_notes := jsonb_build_array('Total records: ' || jsonb_array_length(v_rows)::text);
    END IF;

    RETURN jsonb_build_object(
        'rows', v_rows,
        'summary_notes', v_notes
    );
END;
$$;

-- ----------------------------------------------------------------------------
-- 7b. REVIEW ROUNDS, PANELS, EVALUATION & RESULTS RPCS
-- ----------------------------------------------------------------------------

-- Clean up any conflicting function signatures before recreating
DROP FUNCTION IF EXISTS public.upsert_review_round(UUID, UUID, UUID, TEXT, TEXT, INT, DATE, DATE);
DROP FUNCTION IF EXISTS public.get_review_rounds(UUID, UUID, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.get_review_rounds();
DROP FUNCTION IF EXISTS public.get_review_dashboard_stats(UUID, UUID);
DROP FUNCTION IF EXISTS public.get_review_dashboard_stats();
DROP FUNCTION IF EXISTS public.cancel_review_round(UUID, TEXT);
DROP FUNCTION IF EXISTS public.cancel_review_round(UUID);
DROP FUNCTION IF EXISTS public.validate_review_round(UUID);
DROP FUNCTION IF EXISTS public.publish_review_round(UUID);
DROP FUNCTION IF EXISTS public.get_evaluation_criteria(UUID);
DROP FUNCTION IF EXISTS public.upsert_evaluation_criterion(UUID, UUID, TEXT, TEXT, NUMERIC, INT);
DROP FUNCTION IF EXISTS public.delete_evaluation_criterion(UUID, UUID);
DROP FUNCTION IF EXISTS public.delete_evaluation_criterion(UUID);
DROP FUNCTION IF EXISTS public.reorder_evaluation_criteria(UUID, UUID[]);
DROP FUNCTION IF EXISTS public.get_eligible_teams_for_review(UUID, TEXT);
DROP FUNCTION IF EXISTS public.get_eligible_teams_for_review(UUID);
DROP FUNCTION IF EXISTS public.get_review_team_schedules(UUID);
DROP FUNCTION IF EXISTS public.schedule_review_team(UUID, UUID, UUID, UUID, DATE, TIME, TIME, TEXT);
DROP FUNCTION IF EXISTS public.remove_team_from_review(UUID, UUID);
DROP FUNCTION IF EXISTS public.remove_team_from_review(UUID);
DROP FUNCTION IF EXISTS public.get_review_panels(UUID);
DROP FUNCTION IF EXISTS public.upsert_review_panel(UUID, UUID, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.delete_review_panel(UUID);
DROP FUNCTION IF EXISTS public.assign_faculty_to_panel(UUID, UUID, TEXT);
DROP FUNCTION IF EXISTS public.remove_faculty_from_panel(UUID, UUID);
DROP FUNCTION IF EXISTS public.remove_faculty_from_panel(UUID);
DROP FUNCTION IF EXISTS public.get_faculty_review_schedule_status(UUID);
DROP FUNCTION IF EXISTS public.get_faculty_review_schedule_status();
DROP FUNCTION IF EXISTS public.get_reviewer_dashboard_stats(UUID);
DROP FUNCTION IF EXISTS public.get_reviewer_dashboard_stats();
DROP FUNCTION IF EXISTS public.get_reviewer_sessions(UUID, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.get_reviewer_sessions(UUID);
DROP FUNCTION IF EXISTS public.get_reviewer_sessions();
DROP FUNCTION IF EXISTS public.get_review_session_details(UUID, UUID);
DROP FUNCTION IF EXISTS public.get_review_session_details(UUID);
DROP FUNCTION IF EXISTS public.save_student_evaluation_draft(UUID, UUID, JSONB, TEXT);
DROP FUNCTION IF EXISTS public.submit_student_evaluation(UUID, UUID, JSONB, TEXT);
DROP FUNCTION IF EXISTS public.calculate_student_review_result(UUID, UUID);
DROP FUNCTION IF EXISTS public.get_session_evaluation_summary(UUID, UUID);
DROP FUNCTION IF EXISTS public.get_session_evaluation_summary(UUID);
DROP FUNCTION IF EXISTS public.get_student_published_results(UUID);
DROP FUNCTION IF EXISTS public.get_student_published_results();
DROP FUNCTION IF EXISTS public.get_student_published_result_detail(UUID, UUID);
DROP FUNCTION IF EXISTS public.get_student_published_result_detail(UUID);
DROP FUNCTION IF EXISTS public.finalize_review_round_results(UUID, UUID);
DROP FUNCTION IF EXISTS public.finalize_review_round_results(UUID);
DROP FUNCTION IF EXISTS public.publish_review_round_results(UUID, UUID);
DROP FUNCTION IF EXISTS public.publish_review_round_results(UUID);
DROP FUNCTION IF EXISTS public.get_eligible_faculty(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.get_eligible_faculty();

-- RPC: Upsert Review Round (Create / Edit)
CREATE OR REPLACE FUNCTION public.upsert_review_round(
    p_id UUID DEFAULT NULL,
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL,
    p_name TEXT DEFAULT NULL,
    p_description TEXT DEFAULT NULL,
    p_review_number INT DEFAULT 1,
    p_start_date DATE DEFAULT NULL,
    p_end_date DATE DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_round_id UUID;
    v_current_status TEXT;
    v_dept_id UUID := p_department_id;
    v_period_id UUID := p_academic_period_id;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can create or update review rounds.';
    END IF;

    IF TRIM(COALESCE(p_name, '')) = '' THEN
        RAISE EXCEPTION 'Review name is required.';
    END IF;

    IF p_review_number <= 0 THEN
        RAISE EXCEPTION 'Review sequence number must be greater than zero.';
    END IF;

    IF p_start_date IS NULL OR p_end_date IS NULL THEN
        RAISE EXCEPTION 'Review start and end dates are required.';
    END IF;

    IF p_end_date < p_start_date THEN
        RAISE EXCEPTION 'End date cannot be earlier than start date.';
    END IF;

    -- Pick department from caller profile or active department if available
    IF v_dept_id IS NULL THEN
        SELECT COALESCE(p.department_id, (SELECT id FROM public.departments WHERE is_active = true LIMIT 1))
        INTO v_dept_id
        FROM public.profiles p WHERE p.id = v_caller_id;
    END IF;

    -- Pick active period if available
    IF v_period_id IS NULL THEN
        SELECT id INTO v_period_id
        FROM public.academic_periods
        WHERE is_active = true
        LIMIT 1;
    END IF;

    IF p_id IS NOT NULL THEN
        SELECT status INTO v_current_status FROM public.review_rounds WHERE id = p_id;
        IF v_current_status IS NULL THEN
            RAISE EXCEPTION 'Review round not found.';
        END IF;

        IF v_current_status IN ('completed', 'cancelled') THEN
            RAISE EXCEPTION 'Cannot edit a % review round.', v_current_status;
        END IF;

        UPDATE public.review_rounds
        SET name = TRIM(p_name),
            title = TRIM(p_name),
            description = TRIM(p_description),
            department_id = v_dept_id,
            academic_period_id = v_period_id,
            review_number = p_review_number,
            round_number = p_review_number,
            start_date = p_start_date,
            end_date = p_end_date,
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id
        RETURNING id INTO v_round_id;
    ELSE
        INSERT INTO public.review_rounds (
            department_id, academic_period_id, name, title, description, review_number, round_number,
            start_date, end_date, status, result_status, created_by
        )
        VALUES (
            v_dept_id, v_period_id, TRIM(p_name), TRIM(p_name), TRIM(p_description), p_review_number, p_review_number,
            p_start_date, p_end_date, 'draft', 'pending', v_caller_id
        )
        RETURNING id INTO v_round_id;
    END IF;

    SELECT round_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rr.id,
            'department_id', COALESCE(rr.department_id::text, ''),
            'department_name', COALESCE(d.name, 'Computer Engineering'),
            'department_code', COALESCE(d.code, 'CE'),
            'academic_period_id', COALESCE(rr.academic_period_id::text, ''),
            'academic_period_name', COALESCE(ap.name, '2025-26 Even Semester'),
            'name', rr.name,
            'description', rr.description,
            'review_number', rr.review_number,
            'start_date', rr.start_date,
            'end_date', rr.end_date,
            'status', rr.status,
            'created_by', rr.created_by,
            'created_at', rr.created_at,
            'updated_at', rr.updated_at
        ) AS round_data
        FROM public.review_rounds rr
        LEFT JOIN public.departments d ON d.id = rr.department_id
        LEFT JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        WHERE rr.id = v_round_id
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Get Review Rounds
CREATE OR REPLACE FUNCTION public.get_review_rounds(
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL,
    p_status TEXT DEFAULT NULL,
    p_query TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_clean_query TEXT := LOWER(TRIM(COALESCE(p_query, '')));
    v_clean_status TEXT := LOWER(TRIM(COALESCE(p_status, '')));
    v_result JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(round_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rr.id,
            'department_id', COALESCE(rr.department_id::text, ''),
            'department_name', COALESCE(d.name, 'Computer Engineering'),
            'department_code', COALESCE(d.code, 'CE'),
            'academic_period_id', COALESCE(rr.academic_period_id::text, ''),
            'academic_period_name', COALESCE(ap.name, '2025-26 Even Semester'),
            'name', rr.name,
            'description', rr.description,
            'review_number', rr.review_number,
            'start_date', rr.start_date,
            'end_date', rr.end_date,
            'status', rr.status,
            'created_by', rr.created_by,
            'created_at', rr.created_at,
            'updated_at', rr.updated_at,
            'assigned_teams_count', (
                SELECT COUNT(*) FROM public.review_team_schedules rts WHERE COALESCE(rts.review_round_id, rts.round_id) = rr.id
            ),
            'assigned_faculty_count', (
                SELECT COUNT(DISTINCT pfa.faculty_id)
                FROM public.panel_faculty_assignments pfa
                JOIN public.review_panels rp ON rp.id = pfa.panel_id
                WHERE COALESCE(rp.review_round_id, rp.round_id) = rr.id
            ),
            'total_criteria_count', (
                SELECT COUNT(*) FROM public.evaluation_criteria ec WHERE COALESCE(ec.review_round_id, ec.round_id) = rr.id
            ),
            'total_max_marks', (
                SELECT COALESCE(SUM(ec.max_marks), 0.0) FROM public.evaluation_criteria ec WHERE COALESCE(ec.review_round_id, ec.round_id) = rr.id
            )
        ) AS round_data
        FROM public.review_rounds rr
        LEFT JOIN public.departments d ON d.id = rr.department_id
        LEFT JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        WHERE (p_department_id IS NULL OR rr.department_id = p_department_id)
          AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id)
          AND (v_clean_status = '' OR v_clean_status = 'all' OR rr.status = v_clean_status)
          AND (v_clean_query = '' OR rr.name ILIKE '%' || v_clean_query || '%' OR COALESCE(d.name, '') ILIKE '%' || v_clean_query || '%')
        ORDER BY rr.start_date DESC, rr.review_number ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Get Review Dashboard Stats
CREATE OR REPLACE FUNCTION public.get_review_dashboard_stats(
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_total_rounds INT := 0;
    v_draft_rounds INT := 0;
    v_scheduled_rounds INT := 0;
    v_published_rounds INT := 0;
    v_completed_rounds INT := 0;
    v_upcoming_teams INT := 0;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can view review dashboard statistics.';
    END IF;

    SELECT
        COUNT(*),
        COUNT(*) FILTER (WHERE status = 'draft'),
        COUNT(*) FILTER (WHERE status = 'published' AND start_date > CURRENT_DATE),
        COUNT(*) FILTER (WHERE status = 'published'),
        COUNT(*) FILTER (WHERE status = 'completed')
    INTO
        v_total_rounds,
        v_draft_rounds,
        v_scheduled_rounds,
        v_published_rounds,
        v_completed_rounds
    FROM public.review_rounds
    WHERE (p_department_id IS NULL OR department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR academic_period_id = p_academic_period_id);

    SELECT COUNT(DISTINCT rts.team_id)
    INTO v_upcoming_teams
    FROM public.review_team_schedules rts
    JOIN public.review_rounds rr ON rr.id = COALESCE(rts.review_round_id, rts.round_id)
    WHERE rr.status = 'published'
      AND rts.scheduled_date >= CURRENT_DATE
      AND (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id);

    RETURN jsonb_build_object(
        'total_review_rounds', v_total_rounds,
        'draft_review_rounds', v_draft_rounds,
        'scheduled_review_rounds', v_scheduled_rounds,
        'published_review_rounds', v_published_rounds,
        'completed_review_rounds', v_completed_rounds,
        'total_teams_assigned_upcoming', v_upcoming_teams
    );
END;
$$;

-- RPC: Cancel Review Round
DROP FUNCTION IF EXISTS public.cancel_review_round(UUID, TEXT);
DROP FUNCTION IF EXISTS public.cancel_review_round(UUID);
CREATE OR REPLACE FUNCTION public.cancel_review_round(
    p_review_round_id UUID,
    p_reason TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can cancel review rounds.';
    END IF;

    UPDATE public.review_rounds
    SET status = 'cancelled',
        updated_at = timezone('utc'::text, now())
    WHERE id = p_review_round_id;

    RETURN jsonb_build_object('success', true, 'status', 'cancelled');
END;
$$;

-- RPC: Validate Review Round
CREATE OR REPLACE FUNCTION public.validate_review_round(
    p_review_round_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_round RECORD;
    v_criteria_count INT := 0;
    v_teams_count INT := 0;
    v_panels_count INT := 0;
    v_unscheduled_teams_count INT := 0;
    v_panels_without_faculty INT := 0;
    v_missing_reqs JSONB := '[]'::jsonb;
    v_conflicts JSONB := '[]'::jsonb;
BEGIN
    SELECT * INTO v_round FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round.id IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    SELECT COUNT(*) INTO v_criteria_count FROM public.evaluation_criteria WHERE COALESCE(review_round_id, round_id) = p_review_round_id;
    IF v_criteria_count = 0 THEN
        v_missing_reqs := v_missing_reqs || '["Configure at least one evaluation criterion"]'::jsonb;
    END IF;

    SELECT COUNT(*) INTO v_teams_count FROM public.review_team_schedules WHERE COALESCE(review_round_id, round_id) = p_review_round_id;
    IF v_teams_count = 0 THEN
        v_missing_reqs := v_missing_reqs || '["Assign at least one team to this review round"]'::jsonb;
    END IF;

    SELECT COUNT(*) INTO v_panels_count FROM public.review_panels WHERE COALESCE(review_round_id, round_id) = p_review_round_id;
    IF v_panels_count = 0 THEN
        v_missing_reqs := v_missing_reqs || '["Create at least one review panel with assigned faculty reviewers"]'::jsonb;
    ELSE
        SELECT COUNT(*) INTO v_panels_without_faculty
        FROM public.review_panels rp
        WHERE COALESCE(rp.review_round_id, rp.round_id) = p_review_round_id
          AND NOT EXISTS (SELECT 1 FROM public.panel_faculty_assignments pfa WHERE pfa.panel_id = rp.id);
        IF v_panels_without_faculty > 0 THEN
            v_missing_reqs := v_missing_reqs || jsonb_build_array(format('%s review panel(s) have no faculty reviewers assigned', v_panels_without_faculty));
        END IF;
    END IF;

    SELECT COUNT(*) INTO v_unscheduled_teams_count
    FROM public.review_team_schedules rts
    WHERE COALESCE(rts.review_round_id, rts.round_id) = p_review_round_id
      AND (rts.panel_id IS NULL OR rts.scheduled_date IS NULL);
    IF v_unscheduled_teams_count > 0 THEN
        v_missing_reqs := v_missing_reqs || jsonb_build_array(format('%s assigned team(s) lack a review panel or schedule date', v_unscheduled_teams_count));
    END IF;

    RETURN jsonb_build_object(
        'is_valid', (jsonb_array_length(v_missing_reqs) = 0),
        'has_valid_details', true,
        'has_criteria', (v_criteria_count > 0),
        'has_assigned_teams', (v_teams_count > 0),
        'has_configured_panels', (v_panels_count > 0 AND v_panels_without_faculty = 0),
        'has_all_teams_scheduled', (v_unscheduled_teams_count = 0),
        'missing_requirements', v_missing_reqs,
        'scheduling_conflicts', v_conflicts
    );
END;
$$;

-- RPC: Publish Review Round
CREATE OR REPLACE FUNCTION public.publish_review_round(
    p_review_round_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_validation JSONB;
    v_is_valid BOOLEAN;
    v_current_status TEXT;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can publish review rounds.';
    END IF;

    SELECT status INTO v_current_status FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_current_status IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    IF v_current_status != 'draft' THEN
        RAISE EXCEPTION 'Review round is already %.', v_current_status;
    END IF;

    v_validation := public.validate_review_round(p_review_round_id);
    v_is_valid := (v_validation->>'is_valid')::boolean;

    IF NOT v_is_valid THEN
        RAISE EXCEPTION 'Cannot publish review round: %', v_validation->>'missing_requirements';
    END IF;

    UPDATE public.review_rounds
    SET status = 'published',
        updated_at = timezone('utc'::text, now())
    WHERE id = p_review_round_id;

    SELECT round_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rr.id,
            'department_id', COALESCE(rr.department_id::text, ''),
            'department_name', COALESCE(d.name, 'Computer Engineering'),
            'department_code', COALESCE(d.code, 'CE'),
            'academic_period_id', COALESCE(rr.academic_period_id::text, ''),
            'academic_period_name', COALESCE(ap.name, '2025-26 Even Semester'),
            'name', rr.name,
            'description', rr.description,
            'review_number', rr.review_number,
            'start_date', rr.start_date,
            'end_date', rr.end_date,
            'status', rr.status
        ) AS round_data
        FROM public.review_rounds rr
        LEFT JOIN public.departments d ON d.id = rr.department_id
        LEFT JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        WHERE rr.id = p_review_round_id
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Get Evaluation Criteria
CREATE OR REPLACE FUNCTION public.get_evaluation_criteria(
    p_review_round_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_result JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(crit_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', ec.id,
            'review_round_id', COALESCE(ec.review_round_id, ec.round_id),
            'name', COALESCE(ec.name, ec.title, 'Criterion'),
            'description', ec.description,
            'max_marks', ec.max_marks,
            'display_order', COALESCE(ec.display_order, ec.order_index, 1),
            'created_at', ec.created_at,
            'updated_at', ec.updated_at
        ) AS crit_data
        FROM public.evaluation_criteria ec
        WHERE COALESCE(ec.review_round_id, ec.round_id) = p_review_round_id
        ORDER BY COALESCE(ec.display_order, ec.order_index, 1) ASC, ec.created_at ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Upsert Evaluation Criterion
CREATE OR REPLACE FUNCTION public.upsert_evaluation_criterion(
    p_id UUID DEFAULT NULL,
    p_review_round_id UUID DEFAULT NULL,
    p_name TEXT DEFAULT NULL,
    p_description TEXT DEFAULT NULL,
    p_max_marks NUMERIC DEFAULT 10,
    p_display_order INT DEFAULT 1
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_crit_id UUID;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can configure evaluation criteria.';
    END IF;

    IF p_review_round_id IS NULL THEN
        RAISE EXCEPTION 'Review round ID is required.';
    END IF;

    IF TRIM(COALESCE(p_name, '')) = '' THEN
        RAISE EXCEPTION 'Criterion name cannot be empty.';
    END IF;

    IF p_max_marks <= 0 THEN
        RAISE EXCEPTION 'Maximum marks must be a positive number greater than zero.';
    END IF;

    IF p_id IS NOT NULL THEN
        UPDATE public.evaluation_criteria
        SET name = TRIM(p_name),
            title = TRIM(p_name),
            description = TRIM(p_description),
            max_marks = p_max_marks,
            display_order = COALESCE(p_display_order, 1),
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id AND COALESCE(review_round_id, round_id) = p_review_round_id
        RETURNING id INTO v_crit_id;
    ELSE
        INSERT INTO public.evaluation_criteria (
            review_round_id, round_id, name, title, description, max_marks, display_order
        )
        VALUES (
            p_review_round_id, p_review_round_id, TRIM(p_name), TRIM(p_name), TRIM(p_description), p_max_marks,
            COALESCE(p_display_order, (
                SELECT COALESCE(MAX(COALESCE(display_order, order_index, 0)), 0) + 1 FROM public.evaluation_criteria WHERE COALESCE(review_round_id, round_id) = p_review_round_id
            ))
        )
        RETURNING id INTO v_crit_id;
    END IF;

    SELECT crit_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', ec.id,
            'review_round_id', COALESCE(ec.review_round_id, ec.round_id),
            'name', COALESCE(ec.name, ec.title),
            'description', ec.description,
            'max_marks', ec.max_marks,
            'display_order', COALESCE(ec.display_order, ec.order_index, 1),
            'created_at', ec.created_at,
            'updated_at', ec.updated_at
        ) AS crit_data
        FROM public.evaluation_criteria ec
        WHERE ec.id = v_crit_id
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Delete Evaluation Criterion
CREATE OR REPLACE FUNCTION public.delete_evaluation_criterion(
    p_id UUID,
    p_review_round_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can delete evaluation criteria.';
    END IF;

    DELETE FROM public.evaluation_criteria
    WHERE id = p_id AND COALESCE(review_round_id, round_id) = p_review_round_id;

    RETURN true;
END;
$$;

-- RPC: Reorder Evaluation Criteria
CREATE OR REPLACE FUNCTION public.reorder_evaluation_criteria(
    p_review_round_id UUID,
    p_criterion_ids UUID[]
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_idx INT;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can reorder evaluation criteria.';
    END IF;

    FOR v_idx IN 1 .. array_length(p_criterion_ids, 1) LOOP
        UPDATE public.evaluation_criteria
        SET display_order = v_idx,
            order_index = v_idx,
            updated_at = timezone('utc'::text, now())
        WHERE id = p_criterion_ids[v_idx] AND COALESCE(review_round_id, round_id) = p_review_round_id;
    END LOOP;

    RETURN public.get_evaluation_criteria(p_review_round_id);
END;
$$;

-- RPC: Get Eligible Teams for Review
CREATE OR REPLACE FUNCTION public.get_eligible_teams_for_review(
    p_review_round_id UUID,
    p_query TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_clean_query TEXT := LOWER(TRIM(COALESCE(p_query, '')));
    v_result JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(team_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'team_id', t.id,
            'team_name', t.name,
            'project_title', COALESCE(p.title, 'Capstone Project'),
            'project_id', p.id,
            'leader_name', COALESCE(leader.full_name, 'Student Leader'),
            'leader_email', leader.email,
            'guide_id', p.guide_id,
            'guide_name', guide.full_name,
            'department_id', '',
            'is_assigned_to_review', EXISTS (
                SELECT 1 FROM public.review_team_schedules rts
                WHERE COALESCE(rts.review_round_id, rts.round_id) = p_review_round_id AND rts.team_id = t.id
            )
        ) AS team_data
        FROM public.teams t
        LEFT JOIN public.projects p ON p.team_id = t.id
        LEFT JOIN public.profiles leader ON leader.id = t.leader_id
        LEFT JOIN public.profiles guide ON guide.id = p.guide_id
        WHERE (v_clean_query = '' OR t.name ILIKE '%' || v_clean_query || '%' OR COALESCE(p.title, '') ILIKE '%' || v_clean_query || '%')
        ORDER BY t.name ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Get Review Team Schedules
CREATE OR REPLACE FUNCTION public.get_review_team_schedules(
    p_review_round_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_result JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(sched_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rts.id,
            'review_round_id', COALESCE(rts.review_round_id, rts.round_id),
            'team_id', rts.team_id,
            'team_name', t.name,
            'project_title', p.title,
            'leader_name', leader.full_name,
            'guide_id', p.guide_id,
            'guide_name', guide.full_name,
            'panel_id', rts.panel_id,
            'panel_name', COALESCE(rp.name, rp.panel_name, 'Unassigned Panel'),
            'scheduled_date', rts.scheduled_date,
            'start_time', rts.start_time,
            'end_time', rts.end_time,
            'location', rts.location,
            'status', rts.status,
            'created_at', rts.created_at,
            'updated_at', rts.updated_at
        ) AS sched_data
        FROM public.review_team_schedules rts
        JOIN public.teams t ON t.id = rts.team_id
        LEFT JOIN public.projects p ON p.team_id = t.id
        LEFT JOIN public.profiles leader ON leader.id = t.leader_id
        LEFT JOIN public.profiles guide ON guide.id = p.guide_id
        LEFT JOIN public.review_panels rp ON rp.id = rts.panel_id
        WHERE COALESCE(rts.review_round_id, rts.round_id) = p_review_round_id
        ORDER BY rts.scheduled_date ASC, rts.start_time ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Schedule / Assign Team to Review
CREATE OR REPLACE FUNCTION public.schedule_review_team(
    p_id UUID DEFAULT NULL,
    p_review_round_id UUID DEFAULT NULL,
    p_team_id UUID DEFAULT NULL,
    p_panel_id UUID DEFAULT NULL,
    p_scheduled_date DATE DEFAULT NULL,
    p_start_time TIME DEFAULT NULL,
    p_end_time TIME DEFAULT NULL,
    p_location TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_schedule_id UUID;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can schedule team reviews.';
    END IF;

    IF p_review_round_id IS NULL OR p_team_id IS NULL THEN
        RAISE EXCEPTION 'Review round ID and Team ID are required.';
    END IF;

    IF p_scheduled_date IS NULL THEN
        RAISE EXCEPTION 'Scheduled date is required.';
    END IF;

    IF p_id IS NOT NULL THEN
        UPDATE public.review_team_schedules
        SET panel_id = p_panel_id,
            scheduled_date = p_scheduled_date,
            start_time = p_start_time,
            end_time = p_end_time,
            location = TRIM(p_location),
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id AND COALESCE(review_round_id, round_id) = p_review_round_id
        RETURNING id INTO v_schedule_id;
    ELSE
        INSERT INTO public.review_team_schedules (
            review_round_id, round_id, team_id, panel_id, scheduled_date, start_time, end_time, location
        )
        VALUES (
            p_review_round_id, p_review_round_id, p_team_id, p_panel_id, p_scheduled_date, p_start_time, p_end_time, TRIM(p_location)
        )
        ON CONFLICT (COALESCE(review_round_id, round_id), team_id) DO UPDATE
        SET panel_id = EXCLUDED.panel_id,
            scheduled_date = EXCLUDED.scheduled_date,
            start_time = EXCLUDED.start_time,
            end_time = EXCLUDED.end_time,
            location = EXCLUDED.location,
            updated_at = timezone('utc'::text, now())
        RETURNING id INTO v_schedule_id;
    END IF;

    SELECT sched_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rts.id,
            'review_round_id', COALESCE(rts.review_round_id, rts.round_id),
            'team_id', rts.team_id,
            'team_name', t.name,
            'project_title', p.title,
            'leader_name', leader.full_name,
            'guide_id', p.guide_id,
            'guide_name', guide.full_name,
            'panel_id', rts.panel_id,
            'panel_name', COALESCE(rp.name, rp.panel_name),
            'scheduled_date', rts.scheduled_date,
            'start_time', rts.start_time,
            'end_time', rts.end_time,
            'location', rts.location,
            'status', rts.status
        ) AS sched_data
        FROM public.review_team_schedules rts
        JOIN public.teams t ON t.id = rts.team_id
        LEFT JOIN public.projects p ON p.team_id = t.id
        LEFT JOIN public.profiles leader ON leader.id = t.leader_id
        LEFT JOIN public.profiles guide ON guide.id = p.guide_id
        LEFT JOIN public.review_panels rp ON rp.id = rts.panel_id
        WHERE rts.id = v_schedule_id
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Remove Team from Review
CREATE OR REPLACE FUNCTION public.remove_team_from_review(
    p_review_round_id UUID,
    p_team_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can remove teams from review.';
    END IF;

    DELETE FROM public.review_team_schedules
    WHERE COALESCE(review_round_id, round_id) = p_review_round_id AND team_id = p_team_id;

    RETURN true;
END;
$$;

-- RPC: Get Review Panels
CREATE OR REPLACE FUNCTION public.get_review_panels(
    p_review_round_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_result JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(panel_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rp.id,
            'review_round_id', COALESCE(rp.review_round_id, rp.round_id),
            'name', COALESCE(rp.name, rp.panel_name, 'Panel'),
            'description', rp.description,
            'created_at', rp.created_at,
            'assigned_teams_count', (
                SELECT COUNT(*) FROM public.review_team_schedules rts WHERE rts.panel_id = rp.id
            ),
            'faculty_members', (
                SELECT COALESCE(jsonb_agg(f_data), '[]'::jsonb)
                FROM (
                    SELECT jsonb_build_object(
                        'id', pfa.id,
                        'faculty_id', prof.id,
                        'faculty_name', prof.full_name,
                        'faculty_email', prof.email,
                        'designation', fp.designation,
                        'department', COALESCE(prof.department, fp.department),
                        'role', pfa.role,
                        'is_eligible', fp.is_eligible
                    ) AS f_data
                    FROM public.panel_faculty_assignments pfa
                    JOIN public.profiles prof ON prof.id = pfa.faculty_id
                    LEFT JOIN public.faculty_profiles fp ON fp.id = prof.id
                    WHERE pfa.panel_id = rp.id
                    ORDER BY (CASE WHEN pfa.role = 'chair' THEN 1 ELSE 2 END), prof.full_name ASC
                ) sub_f
            )
        ) AS panel_data
        FROM public.review_panels rp
        WHERE COALESCE(rp.review_round_id, rp.round_id) = p_review_round_id
        ORDER BY COALESCE(rp.name, rp.panel_name) ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Upsert Review Panel
CREATE OR REPLACE FUNCTION public.upsert_review_panel(
    p_id UUID DEFAULT NULL,
    p_review_round_id UUID DEFAULT NULL,
    p_name TEXT DEFAULT NULL,
    p_description TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_panel_id UUID;
    v_result JSONB;
BEGIN
    IF v_caller_id IS NOT NULL AND NOT public.is_hod(v_caller_id) AND NOT EXISTS (SELECT 1 FROM public.profiles WHERE id = v_caller_id AND role IN ('hod', 'faculty')) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can configure review panels.';
    END IF;

    IF p_review_round_id IS NULL THEN
        RAISE EXCEPTION 'Review round ID is required.';
    END IF;

    IF TRIM(COALESCE(p_name, '')) = '' THEN
        RAISE EXCEPTION 'Panel name cannot be empty.';
    END IF;

    IF p_id IS NOT NULL THEN
        UPDATE public.review_panels
        SET name = TRIM(p_name),
            panel_name = TRIM(p_name),
            description = TRIM(p_description),
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id AND COALESCE(review_round_id, round_id) = p_review_round_id
        RETURNING id INTO v_panel_id;
    ELSE
        INSERT INTO public.review_panels (review_round_id, round_id, name, panel_name, description)
        VALUES (p_review_round_id, p_review_round_id, TRIM(p_name), TRIM(p_name), TRIM(p_description))
        RETURNING id INTO v_panel_id;
    END IF;

    SELECT panel_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rp.id,
            'review_round_id', COALESCE(rp.review_round_id, rp.round_id),
            'name', COALESCE(rp.name, rp.panel_name),
            'description', rp.description,
            'created_at', rp.created_at,
            'assigned_teams_count', (
                SELECT COUNT(*) FROM public.review_team_schedules rts WHERE rts.panel_id = rp.id
            ),
            'faculty_members', '[]'::jsonb
        ) AS panel_data
        FROM public.review_panels rp
        WHERE rp.id = v_panel_id
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Delete Review Panel
CREATE OR REPLACE FUNCTION public.delete_review_panel(
    p_panel_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can delete review panels.';
    END IF;

    UPDATE public.review_team_schedules
    SET panel_id = NULL
    WHERE panel_id = p_panel_id;

    DELETE FROM public.review_panels WHERE id = p_panel_id;
    RETURN true;
END;
$$;

-- RPC: Assign Faculty to Panel
CREATE OR REPLACE FUNCTION public.assign_faculty_to_panel(
    p_panel_id UUID,
    p_faculty_id UUID,
    p_role TEXT DEFAULT 'reviewer'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_assignment_id UUID;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can assign faculty to review panels.';
    END IF;

    INSERT INTO public.panel_faculty_assignments (panel_id, faculty_id, role)
    VALUES (p_panel_id, p_faculty_id, COALESCE(p_role, 'reviewer'))
    ON CONFLICT (panel_id, faculty_id) DO UPDATE
    SET role = EXCLUDED.role,
        updated_at = timezone('utc'::text, now())
    RETURNING id INTO v_assignment_id;

    SELECT f_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', pfa.id,
            'faculty_id', prof.id,
            'faculty_name', prof.full_name,
            'faculty_email', prof.email,
            'designation', fp.designation,
            'department', COALESCE(prof.department, fp.department),
            'role', pfa.role,
            'is_eligible', fp.is_eligible
        ) AS f_data
        FROM public.panel_faculty_assignments pfa
        JOIN public.profiles prof ON prof.id = pfa.faculty_id
        LEFT JOIN public.faculty_profiles fp ON fp.id = prof.id
        WHERE pfa.id = v_assignment_id
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Remove Faculty from Panel
CREATE OR REPLACE FUNCTION public.remove_faculty_from_panel(
    p_panel_id UUID,
    p_faculty_id UUID
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can remove faculty from review panels.';
    END IF;

    DELETE FROM public.panel_faculty_assignments
    WHERE panel_id = p_panel_id AND faculty_id = p_faculty_id;

    RETURN true;
END;
$$;

-- RPC: Get Faculty Review Schedule Status (Date-Locked to Today in Asia/Kolkata)
CREATE OR REPLACE FUNCTION public.get_faculty_review_schedule_status(
    p_faculty_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_faculty_id, auth.uid());
    v_current_date DATE := (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata')::DATE;
    v_active_round RECORD;
    v_upcoming_round RECORD;
    v_ended_round RECORD;
    v_total_assigned INT := 0;
    v_is_active BOOLEAN := false;
    v_can_enter BOOLEAN := false;
    v_status_code TEXT := 'NO_REVIEWS';
    v_status_message TEXT := 'No reviews scheduled';
    v_display_date TEXT := NULL;
    v_round_id UUID := NULL;
    v_round_name TEXT := NULL;
BEGIN
    SELECT COUNT(*) INTO v_total_assigned
    FROM public.panel_faculty_assignments pfa
    JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
    JOIN public.review_rounds rr ON rr.id = COALESCE(rts.review_round_id, rts.round_id)
    WHERE pfa.faculty_id = v_caller_id
      AND rr.status IN ('published', 'in_progress', 'completed')
      AND rts.status != 'cancelled';

    -- 1. Review session scheduled TODAY
    SELECT
        rts.id AS schedule_id,
        rr.id AS round_id,
        rr.name AS round_name,
        rts.scheduled_date,
        rts.start_time,
        rts.end_time
    INTO v_active_round
    FROM public.panel_faculty_assignments pfa
    JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
    JOIN public.review_rounds rr ON rr.id = COALESCE(rts.review_round_id, rts.round_id)
    WHERE pfa.faculty_id = v_caller_id
      AND rr.status IN ('published', 'in_progress')
      AND rts.status != 'cancelled'
      AND rts.scheduled_date = v_current_date
    ORDER BY rts.start_time ASC
    LIMIT 1;

    IF v_active_round.round_id IS NOT NULL THEN
        v_is_active := true;
        v_can_enter := true;
        v_status_code := 'ACTIVE';
        v_round_id := v_active_round.round_id;
        v_round_name := v_active_round.round_name;
        v_status_message := 'Review Scheduled Today — Marks Entry Open';
        v_display_date := TO_CHAR(v_active_round.scheduled_date, 'DD Mon YYYY');
    ELSE
        -- 2. Check for UPCOMING review session
        SELECT
            rts.id AS schedule_id,
            rr.id AS round_id,
            rr.name AS round_name,
            rts.scheduled_date,
            rts.start_time,
            rts.end_time
        INTO v_upcoming_round
        FROM public.panel_faculty_assignments pfa
        JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
        JOIN public.review_rounds rr ON rr.id = COALESCE(rts.review_round_id, rts.round_id)
        WHERE pfa.faculty_id = v_caller_id
          AND rr.status IN ('published', 'in_progress')
          AND rts.status != 'cancelled'
          AND rts.scheduled_date > v_current_date
        ORDER BY rts.scheduled_date ASC, rts.start_time ASC
        LIMIT 1;

        IF v_upcoming_round.round_id IS NOT NULL THEN
            v_status_code := 'UPCOMING';
            v_can_enter := false;
            v_round_id := v_upcoming_round.round_id;
            v_round_name := v_upcoming_round.round_name;
            v_display_date := TO_CHAR(v_upcoming_round.scheduled_date, 'DD Mon YYYY');
            v_status_message := 'Review scheduled for ' || TO_CHAR(v_upcoming_round.scheduled_date, 'DD Mon YYYY');
        ELSE
            -- 3. Check for recently ENDED review session
            SELECT
                rts.id AS schedule_id,
                rr.id AS round_id,
                rr.name AS round_name,
                rts.scheduled_date,
                rts.start_time,
                rts.end_time
            INTO v_ended_round
            FROM public.panel_faculty_assignments pfa
            JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
            JOIN public.review_rounds rr ON rr.id = COALESCE(rts.review_round_id, rts.round_id)
            WHERE pfa.faculty_id = v_caller_id
              AND rts.scheduled_date < v_current_date
            ORDER BY rts.scheduled_date DESC, rts.end_time DESC
            LIMIT 1;

            IF v_ended_round.round_id IS NOT NULL THEN
                v_status_code := 'ENDED';
                v_can_enter := false;
                v_round_id := v_ended_round.round_id;
                v_round_name := v_ended_round.round_name;
                v_display_date := TO_CHAR(v_ended_round.scheduled_date, 'DD Mon YYYY');
                v_status_message := 'Review concluded on ' || TO_CHAR(v_ended_round.scheduled_date, 'DD Mon YYYY');
            ELSE
                v_status_code := 'NO_REVIEWS';
                v_status_message := 'No review sessions assigned';
            END IF;
        END IF;
    END IF;

    RETURN jsonb_build_object(
        'status_code', v_status_code,
        'status_message', v_status_message,
        'can_enter', v_can_enter,
        'is_active', v_is_active,
        'round_id', v_round_id,
        'round_name', v_round_name,
        'display_date', v_display_date,
        'total_assigned_sessions', v_total_assigned,
        'server_timestamp', (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata')::TEXT,
        'timezone', 'Asia/Kolkata'
    );
END;
$$;

-- RPC: Get Reviewer Dashboard Stats
CREATE OR REPLACE FUNCTION public.get_reviewer_dashboard_stats(
    p_faculty_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_faculty_id, auth.uid());
    v_current_date DATE := (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata')::DATE;
    v_total_assigned INT := 0;
    v_upcoming INT := 0;
    v_today INT := 0;
    v_completed_evals INT := 0;
    v_pending_evals INT := 0;
BEGIN
    SELECT
        COUNT(DISTINCT rts.id),
        COUNT(DISTINCT rts.id) FILTER (WHERE rts.scheduled_date > v_current_date),
        COUNT(DISTINCT rts.id) FILTER (WHERE rts.scheduled_date = v_current_date)
    INTO
        v_total_assigned,
        v_upcoming,
        v_today
    FROM public.panel_faculty_assignments pfa
    JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
    JOIN public.review_rounds rr ON rr.id = COALESCE(rts.review_round_id, rts.round_id)
    JOIN public.projects p ON p.team_id = rts.team_id
    WHERE pfa.faculty_id = v_caller_id
      AND rr.status IN ('published', 'in_progress', 'completed')
      AND rts.status != 'cancelled'
      AND (p.guide_id IS NULL OR p.guide_id != v_caller_id);

    SELECT
        COUNT(*) FILTER (WHERE se.status = 'submitted'),
        COUNT(*) FILTER (WHERE se.status = 'draft' OR se.id IS NULL)
    INTO
        v_completed_evals,
        v_pending_evals
    FROM public.panel_faculty_assignments pfa
    JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
    JOIN public.review_rounds rr ON rr.id = COALESCE(rts.review_round_id, rts.round_id)
    JOIN public.team_members tm ON tm.team_id = rts.team_id AND tm.is_active = true
    JOIN public.projects p ON p.team_id = rts.team_id
    LEFT JOIN public.student_evaluations se
        ON se.review_round_id = rr.id
       AND se.student_id = tm.user_id
       AND se.reviewer_id = v_caller_id
    WHERE pfa.faculty_id = v_caller_id
      AND rr.status IN ('published', 'in_progress', 'completed')
      AND rts.status != 'cancelled'
      AND (p.guide_id IS NULL OR p.guide_id != v_caller_id);

    RETURN jsonb_build_object(
        'total_assigned_sessions', v_total_assigned,
        'upcoming_sessions', v_upcoming,
        'today_sessions', v_today,
        'completed_evaluations', v_completed_evals,
        'pending_evaluations', v_pending_evals
    );
END;
$$;

-- RPC: Get Reviewer Sessions (With Date Lock: can_evaluate is true ONLY on scheduled review date)
CREATE OR REPLACE FUNCTION public.get_reviewer_sessions(
    p_faculty_id UUID DEFAULT NULL,
    p_status TEXT DEFAULT NULL,
    p_query TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_faculty_id, auth.uid());
    v_clean_query TEXT := LOWER(TRIM(COALESCE(p_query, '')));
    v_clean_status TEXT := LOWER(TRIM(COALESCE(p_status, '')));
    v_current_date DATE := (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata')::DATE;
    v_result JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(session_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'schedule_id', rts.id,
            'review_round_id', rr.id,
            'review_name', rr.name,
            'review_number', rr.review_number,
            'department_id', COALESCE(rr.department_id::text, ''),
            'department_name', COALESCE(d.name, 'Computer Engineering'),
            'academic_period_name', COALESCE(ap.name, '2025-26 Even Semester'),
            'scheduled_date', rts.scheduled_date,
            'start_time', rts.start_time,
            'end_time', rts.end_time,
            'location', rts.location,
            'status', rts.status,
            'team_id', t.id,
            'team_name', t.name,
            'project_title', p.title,
            'guide_id', p.guide_id,
            'guide_name', (SELECT full_name FROM public.profiles WHERE id = p.guide_id),
            'is_guide', (p.guide_id IS NOT NULL AND p.guide_id = v_caller_id),
            'can_evaluate', ( (p.guide_id IS NULL OR p.guide_id != v_caller_id) AND rts.scheduled_date = v_current_date ),
            'panel_id', rp.id,
            'panel_name', COALESCE(rp.name, rp.panel_name, 'Panel'),
            'fellow_reviewers_count', (
                SELECT COUNT(*) FROM public.panel_faculty_assignments pfa2
                WHERE pfa2.panel_id = rp.id AND pfa2.faculty_id != v_caller_id
            ),
            'review_partner_name', (
                SELECT string_agg(prof.full_name, ', ')
                FROM public.panel_faculty_assignments pfa2
                JOIN public.profiles prof ON prof.id = pfa2.faculty_id
                WHERE pfa2.panel_id = rp.id AND pfa2.faculty_id != v_caller_id
            ),
            'total_students_count', (
                SELECT COUNT(*) FROM public.team_members tm WHERE tm.team_id = t.id AND tm.is_active = true
            ),
            'submitted_evaluations_count', (
                SELECT COUNT(*) FROM public.student_evaluations se
                WHERE se.schedule_id = rts.id AND se.reviewer_id = v_caller_id AND se.status = 'submitted'
            ),
            'draft_evaluations_count', (
                SELECT COUNT(*) FROM public.student_evaluations se
                WHERE se.schedule_id = rts.id AND se.reviewer_id = v_caller_id AND se.status = 'draft'
            )
        ) AS session_data
        FROM public.panel_faculty_assignments pfa
        JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
        JOIN public.review_rounds rr ON rr.id = COALESCE(rts.review_round_id, rts.round_id)
        LEFT JOIN public.departments d ON d.id = rr.department_id
        LEFT JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        JOIN public.teams t ON t.id = rts.team_id
        LEFT JOIN public.projects p ON p.team_id = t.id
        JOIN public.review_panels rp ON rp.id = rts.panel_id
        WHERE pfa.faculty_id = v_caller_id
          AND rr.status IN ('published', 'in_progress', 'completed')
          AND rts.status != 'cancelled'
          AND (
              v_clean_query = '' OR
              t.name ILIKE '%' || v_clean_query || '%' OR
              COALESCE(p.title, '') ILIKE '%' || v_clean_query || '%' OR
              rr.name ILIKE '%' || v_clean_query || '%'
          )
        ORDER BY rts.scheduled_date ASC, rts.start_time ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Get Review Session Details
CREATE OR REPLACE FUNCTION public.get_review_session_details(
    p_schedule_id UUID,
    p_faculty_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_faculty_id, auth.uid());
    v_schedule RECORD;
    v_round RECORD;
    v_project RECORD;
    v_team RECORD;
    v_panel RECORD;
    v_students JSONB;
    v_criteria JSONB;
    v_fellow_faculty JSONB;
    v_is_guide BOOLEAN := false;
    v_current_date DATE := (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata')::DATE;
BEGIN
    SELECT * INTO v_schedule FROM public.review_team_schedules WHERE id = p_schedule_id;
    IF v_schedule.id IS NULL THEN
        RAISE EXCEPTION 'Review session not found.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = COALESCE(v_schedule.review_round_id, v_schedule.round_id);
    SELECT * INTO v_team FROM public.teams WHERE id = v_schedule.team_id;
    SELECT * INTO v_project FROM public.projects WHERE team_id = v_schedule.team_id;
    SELECT * INTO v_panel FROM public.review_panels WHERE id = v_schedule.panel_id;

    IF NOT EXISTS (
        SELECT 1 FROM public.panel_faculty_assignments pfa
        WHERE pfa.panel_id = v_schedule.panel_id AND pfa.faculty_id = v_caller_id
    ) AND NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Access denied: You are not an assigned reviewer for this review session.';
    END IF;

    v_is_guide := (v_project.guide_id IS NOT NULL AND v_project.guide_id = v_caller_id);

    SELECT COALESCE(jsonb_agg(s_data), '[]'::jsonb)
    INTO v_students
    FROM (
        SELECT jsonb_build_object(
            'student_id', prof.id,
            'student_name', prof.full_name,
            'student_email', prof.email,
            'avatar_url', prof.avatar_url,
            'is_leader', (v_team.leader_id = prof.id),
            'evaluation_status', (
                CASE
                    WHEN v_is_guide THEN 'observer'
                    ELSE COALESCE(se.status, 'not_started')
                END
            ),
            'total_obtained_marks', COALESCE(se.total_obtained_marks, 0.0),
            'max_possible_marks', COALESCE(se.max_possible_marks, (
                SELECT COALESCE(SUM(max_marks), 0.0) FROM public.evaluation_criteria WHERE COALESCE(review_round_id, round_id) = v_round.id
            )),
            'submitted_at', se.submitted_at
        ) AS s_data
        FROM public.team_members tm
        JOIN public.profiles prof ON prof.id = tm.user_id
        LEFT JOIN public.student_evaluations se
            ON se.review_round_id = v_round.id
           AND se.student_id = prof.id
           AND se.reviewer_id = v_caller_id
        WHERE tm.team_id = v_team.id AND tm.is_active = true
        ORDER BY (CASE WHEN v_team.leader_id = prof.id THEN 1 ELSE 2 END), prof.full_name ASC
    ) sub_s;

    SELECT COALESCE(jsonb_agg(c_data), '[]'::jsonb)
    INTO v_criteria
    FROM (
        SELECT jsonb_build_object(
            'id', ec.id,
            'review_round_id', v_round.id,
            'name', COALESCE(ec.name, ec.title),
            'description', ec.description,
            'max_marks', ec.max_marks,
            'display_order', COALESCE(ec.display_order, ec.order_index, 1)
        ) AS c_data
        FROM public.evaluation_criteria ec
        WHERE COALESCE(ec.review_round_id, ec.round_id) = v_round.id
        ORDER BY COALESCE(ec.display_order, ec.order_index, 1) ASC
    ) sub_c;

    SELECT COALESCE(jsonb_agg(f_data), '[]'::jsonb)
    INTO v_fellow_faculty
    FROM (
        SELECT jsonb_build_object(
            'faculty_id', prof.id,
            'faculty_name', prof.full_name,
            'role', pfa.role,
            'is_self', (prof.id = v_caller_id)
        ) AS f_data
        FROM public.panel_faculty_assignments pfa
        JOIN public.profiles prof ON prof.id = pfa.faculty_id
        WHERE pfa.panel_id = v_panel.id
        ORDER BY (CASE WHEN pfa.role = 'chair' THEN 1 ELSE 2 END), prof.full_name ASC
    ) sub_f;

    RETURN jsonb_build_object(
        'schedule_id', v_schedule.id,
        'review_round_id', v_round.id,
        'review_name', v_round.name,
        'review_number', v_round.review_number,
        'scheduled_date', v_schedule.scheduled_date,
        'start_time', v_schedule.start_time,
        'end_time', v_schedule.end_time,
        'location', v_schedule.location,
        'session_status', v_schedule.status,
        'round_status', v_round.status,
        'team_id', v_team.id,
        'team_name', v_team.name,
        'project_title', v_project.title,
        'project_description', v_project.description,
        'guide_id', v_project.guide_id,
        'guide_name', (SELECT full_name FROM public.profiles WHERE id = v_project.guide_id),
        'is_guide', v_is_guide,
        'can_evaluate', ( NOT v_is_guide AND v_schedule.scheduled_date = v_current_date ),
        'panel_id', v_panel.id,
        'panel_name', COALESCE(v_panel.name, v_panel.panel_name),
        'panel_faculty', v_fellow_faculty,
        'criteria', v_criteria,
        'students', v_students
    );
END;
$$;

-- RPC: Save Student Evaluation Draft (With Date Lock)
CREATE OR REPLACE FUNCTION public.save_student_evaluation_draft(
    p_schedule_id UUID,
    p_student_id UUID,
    p_marks JSONB,
    p_comments TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_schedule RECORD;
    v_round RECORD;
    v_project RECORD;
    v_eval_id UUID;
    v_total_obtained NUMERIC(6,2) := 0.0;
    v_total_max NUMERIC(6,2) := 0.0;
    v_mark_item JSONB;
    v_crit_id UUID;
    v_crit_max NUMERIC(5,2);
    v_crit_marks NUMERIC(5,2);
    v_current_date DATE := (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata')::DATE;
BEGIN
    SELECT * INTO v_schedule FROM public.review_team_schedules WHERE id = p_schedule_id;
    IF v_schedule.id IS NULL THEN
        RAISE EXCEPTION 'Review session not found.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = COALESCE(v_schedule.review_round_id, v_schedule.round_id);
    SELECT * INTO v_project FROM public.projects WHERE team_id = v_schedule.team_id;

    IF NOT EXISTS (
        SELECT 1 FROM public.panel_faculty_assignments pfa
        WHERE pfa.panel_id = v_schedule.panel_id AND pfa.faculty_id = v_caller_id
    ) THEN
        RAISE EXCEPTION 'Access denied: You are not assigned to evaluate this session.';
    END IF;

    IF v_project.guide_id = v_caller_id THEN
        RAISE EXCEPTION 'Conflict: The project guide cannot evaluate their own team. Guide observation access only.';
    END IF;

    -- Date lock check
    IF v_schedule.scheduled_date <> v_current_date THEN
        RAISE EXCEPTION 'Evaluations and marks input are only allowed on the scheduled review date (%). Today is %.',
            v_schedule.scheduled_date, v_current_date;
    END IF;

    SELECT id INTO v_eval_id
    FROM public.student_evaluations
    WHERE review_round_id = v_round.id AND student_id = p_student_id AND reviewer_id = v_caller_id;

    IF v_eval_id IS NOT NULL AND EXISTS (
        SELECT 1 FROM public.student_evaluations WHERE id = v_eval_id AND status = 'submitted'
    ) THEN
        RAISE EXCEPTION 'Immutable: This evaluation has already been submitted and cannot be edited.';
    END IF;

    SELECT COALESCE(SUM(max_marks), 0.0) INTO v_total_max
    FROM public.evaluation_criteria
    WHERE COALESCE(review_round_id, round_id) = v_round.id;

    FOR v_mark_item IN SELECT * FROM jsonb_array_elements(p_marks)
    LOOP
        v_crit_marks := COALESCE((v_mark_item->>'marks_obtained')::NUMERIC, 0.0);
        v_total_obtained := v_total_obtained + v_crit_marks;
    END LOOP;

    INSERT INTO public.student_evaluations (
        review_round_id, schedule_id, team_id, student_id, reviewer_id,
        status, total_obtained_marks, max_possible_marks, comments, updated_at
    )
    VALUES (
        v_round.id, v_schedule.id, v_schedule.team_id, p_student_id, v_caller_id,
        'draft', v_total_obtained, v_total_max, p_comments, timezone('utc'::text, now())
    )
    ON CONFLICT (review_round_id, student_id, reviewer_id) DO UPDATE
    SET status = 'draft',
        total_obtained_marks = EXCLUDED.total_obtained_marks,
        max_possible_marks = EXCLUDED.max_possible_marks,
        comments = EXCLUDED.comments,
        updated_at = timezone('utc'::text, now())
    RETURNING id INTO v_eval_id;

    FOR v_mark_item IN SELECT * FROM jsonb_array_elements(p_marks)
    LOOP
        v_crit_id := (v_mark_item->>'criterion_id')::UUID;
        v_crit_marks := COALESCE((v_mark_item->>'marks_obtained')::NUMERIC, 0.0);

        SELECT max_marks INTO v_crit_max
        FROM public.evaluation_criteria
        WHERE id = v_crit_id;

        INSERT INTO public.evaluation_marks (
            evaluation_id, criterion_id, marks_obtained, max_marks, comments, updated_at
        )
        VALUES (
            v_eval_id, v_crit_id, v_crit_marks, COALESCE(v_crit_max, 10.0), v_mark_item->>'comments', timezone('utc'::text, now())
        )
        ON CONFLICT (evaluation_id, criterion_id) DO UPDATE
        SET marks_obtained = EXCLUDED.marks_obtained,
            max_marks = EXCLUDED.max_marks,
            comments = EXCLUDED.comments,
            updated_at = timezone('utc'::text, now());
    END LOOP;

    RETURN jsonb_build_object(
        'evaluation_id', v_eval_id,
        'status', 'draft',
        'total_obtained_marks', v_total_obtained,
        'max_possible_marks', v_total_max
    );
END;
$$;

-- RPC: Submit Student Evaluation (With Date Lock)
CREATE OR REPLACE FUNCTION public.submit_student_evaluation(
    p_schedule_id UUID,
    p_student_id UUID,
    p_marks JSONB,
    p_comments TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_schedule RECORD;
    v_round RECORD;
    v_project RECORD;
    v_eval_id UUID;
    v_total_obtained NUMERIC(6,2) := 0.0;
    v_total_max NUMERIC(6,2) := 0.0;
    v_mark_item JSONB;
    v_crit_id UUID;
    v_crit_max NUMERIC(5,2);
    v_crit_marks NUMERIC(5,2);
    v_current_date DATE := (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata')::DATE;
    v_submission_timestamp TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    SELECT * INTO v_schedule FROM public.review_team_schedules WHERE id = p_schedule_id;
    IF v_schedule.id IS NULL THEN
        RAISE EXCEPTION 'Review session not found.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = COALESCE(v_schedule.review_round_id, v_schedule.round_id);
    SELECT * INTO v_project FROM public.projects WHERE team_id = v_schedule.team_id;

    IF NOT EXISTS (
        SELECT 1 FROM public.panel_faculty_assignments pfa
        WHERE pfa.panel_id = v_schedule.panel_id AND pfa.faculty_id = v_caller_id
    ) THEN
        RAISE EXCEPTION 'Access denied: You are not assigned to evaluate this session.';
    END IF;

    IF v_project.guide_id = v_caller_id THEN
        RAISE EXCEPTION 'Conflict: The project guide cannot evaluate their own team. Guide observation access only.';
    END IF;

    -- Strict Date Lock Check (Review date must be today in Asia/Kolkata timezone)
    IF v_schedule.scheduled_date <> v_current_date THEN
        RAISE EXCEPTION 'Evaluations and marks input are only allowed on the scheduled review date (%). Today is %.',
            v_schedule.scheduled_date, v_current_date;
    END IF;

    SELECT id INTO v_eval_id
    FROM public.student_evaluations
    WHERE review_round_id = v_round.id AND student_id = p_student_id AND reviewer_id = v_caller_id;

    IF v_eval_id IS NOT NULL AND EXISTS (
        SELECT 1 FROM public.student_evaluations WHERE id = v_eval_id AND status = 'submitted'
    ) THEN
        RAISE EXCEPTION 'Immutable: This evaluation has already been submitted and cannot be resubmitted.';
    END IF;

    SELECT COALESCE(SUM(max_marks), 0.0) INTO v_total_max
    FROM public.evaluation_criteria
    WHERE COALESCE(review_round_id, round_id) = v_round.id;

    FOR v_mark_item IN SELECT * FROM jsonb_array_elements(p_marks)
    LOOP
        v_crit_id := (v_mark_item->>'criterion_id')::UUID;
        v_crit_marks := (v_mark_item->>'marks_obtained')::NUMERIC;

        SELECT max_marks INTO v_crit_max
        FROM public.evaluation_criteria
        WHERE id = v_crit_id;

        IF v_crit_max IS NOT NULL AND v_crit_marks > v_crit_max THEN
            RAISE EXCEPTION 'Marks (%s) exceed criterion maximum (%s).', v_crit_marks, v_crit_max;
        END IF;

        v_total_obtained := v_total_obtained + v_crit_marks;
    END LOOP;

    INSERT INTO public.student_evaluations (
        review_round_id, schedule_id, team_id, student_id, reviewer_id,
        status, total_obtained_marks, max_possible_marks, comments, submitted_at, updated_at
    )
    VALUES (
        v_round.id, v_schedule.id, v_schedule.team_id, p_student_id, v_caller_id,
        'submitted', v_total_obtained, v_total_max, p_comments, v_submission_timestamp, v_submission_timestamp
    )
    ON CONFLICT (review_round_id, student_id, reviewer_id) DO UPDATE
    SET status = 'submitted',
        total_obtained_marks = EXCLUDED.total_obtained_marks,
        max_possible_marks = EXCLUDED.max_possible_marks,
        comments = EXCLUDED.comments,
        submitted_at = v_submission_timestamp,
        updated_at = v_submission_timestamp
    RETURNING id INTO v_eval_id;

    FOR v_mark_item IN SELECT * FROM jsonb_array_elements(p_marks)
    LOOP
        v_crit_id := (v_mark_item->>'criterion_id')::UUID;
        v_crit_marks := (v_mark_item->>'marks_obtained')::NUMERIC;

        SELECT max_marks INTO v_crit_max
        FROM public.evaluation_criteria
        WHERE id = v_crit_id;

        INSERT INTO public.evaluation_marks (
            evaluation_id, criterion_id, marks_obtained, max_marks, comments, updated_at
        )
        VALUES (
            v_eval_id, v_crit_id, v_crit_marks, COALESCE(v_crit_max, 10.0), v_mark_item->>'comments', v_submission_timestamp
        )
        ON CONFLICT (evaluation_id, criterion_id) DO UPDATE
        SET marks_obtained = EXCLUDED.marks_obtained,
            max_marks = EXCLUDED.max_marks,
            comments = EXCLUDED.comments,
            updated_at = v_submission_timestamp;
    END LOOP;

    -- Calculate aggregate result
    PERFORM public.calculate_student_review_result(v_round.id, p_student_id);

    IF v_round.status = 'published' THEN
        UPDATE public.review_rounds SET status = 'in_progress', updated_at = v_submission_timestamp WHERE id = v_round.id;
    END IF;

    RETURN jsonb_build_object(
        'evaluation_id', v_eval_id,
        'status', 'submitted',
        'total_obtained_marks', v_total_obtained,
        'max_possible_marks', v_total_max,
        'submitted_at', v_submission_timestamp
    );
END;
$$;

-- RPC: Calculate Student Review Result
CREATE OR REPLACE FUNCTION public.calculate_student_review_result(
    p_review_round_id UUID,
    p_student_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_team_id UUID;
    v_total_evals INT := 0;
    v_sum_scores NUMERIC(10,2) := 0.0;
    v_avg_score NUMERIC(6,2) := 0.0;
    v_max_marks NUMERIC(6,2) := 0.0;
    v_percentage NUMERIC(5,2) := 0.0;
BEGIN
    SELECT team_id INTO v_team_id
    FROM public.team_members
    WHERE user_id = p_student_id AND is_active = true
    LIMIT 1;

    SELECT COALESCE(SUM(max_marks), 0.0) INTO v_max_marks
    FROM public.evaluation_criteria
    WHERE COALESCE(review_round_id, round_id) = p_review_round_id;

    SELECT
        COUNT(*),
        COALESCE(SUM(se.total_obtained_marks), 0.0)
    INTO
        v_total_evals,
        v_sum_scores
    FROM public.student_evaluations se
    WHERE se.review_round_id = p_review_round_id
      AND se.student_id = p_student_id
      AND se.status = 'submitted';

    IF v_total_evals > 0 THEN
        v_avg_score := ROUND((v_sum_scores / v_total_evals)::NUMERIC, 2);
        IF v_max_marks > 0 THEN
            v_percentage := ROUND(((v_avg_score / v_max_marks) * 100)::NUMERIC, 2);
        END IF;
    END IF;

    INSERT INTO public.student_evaluation_results (
        review_round_id, round_id, team_id, student_id, total_evaluations_count, total_evaluators_count,
        average_score, max_possible_marks, percentage, is_published, calculated_at, updated_at
    )
    VALUES (
        p_review_round_id, p_review_round_id, v_team_id, p_student_id, v_total_evals, v_total_evals,
        v_avg_score, v_max_marks, v_percentage, true, timezone('utc'::text, now()), timezone('utc'::text, now())
    )
    ON CONFLICT (COALESCE(review_round_id, round_id), student_id) DO UPDATE
    SET total_evaluations_count = EXCLUDED.total_evaluations_count,
        total_evaluators_count = EXCLUDED.total_evaluators_count,
        average_score = EXCLUDED.average_score,
        max_possible_marks = EXCLUDED.max_possible_marks,
        percentage = EXCLUDED.percentage,
        is_published = true,
        updated_at = timezone('utc'::text, now());

    RETURN jsonb_build_object(
        'student_id', p_student_id,
        'average_score', v_avg_score,
        'max_possible_marks', v_max_marks,
        'percentage', v_percentage
    );
END;
$$;

-- RPC: Get Session Evaluation Summary
CREATE OR REPLACE FUNCTION public.get_session_evaluation_summary(
    p_schedule_id UUID,
    p_faculty_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_faculty_id, auth.uid());
    v_schedule RECORD;
    v_round RECORD;
    v_team RECORD;
    v_total_students INT := 0;
    v_submitted_count INT := 0;
    v_eval_list JSONB;
BEGIN
    SELECT * INTO v_schedule FROM public.review_team_schedules WHERE id = p_schedule_id;
    IF v_schedule.id IS NULL THEN
        RAISE EXCEPTION 'Review session not found.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = COALESCE(v_schedule.review_round_id, v_schedule.round_id);
    SELECT * INTO v_team FROM public.teams WHERE id = v_schedule.team_id;

    SELECT COUNT(*) INTO v_total_students
    FROM public.team_members WHERE team_id = v_schedule.team_id AND is_active = true;

    SELECT COUNT(*) INTO v_submitted_count
    FROM public.student_evaluations
    WHERE schedule_id = p_schedule_id AND reviewer_id = v_caller_id AND status = 'submitted';

    SELECT COALESCE(jsonb_agg(e_data), '[]'::jsonb)
    INTO v_eval_list
    FROM (
        SELECT jsonb_build_object(
            'student_id', prof.id,
            'student_name', prof.full_name,
            'status', COALESCE(se.status, 'not_started'),
            'total_obtained_marks', COALESCE(se.total_obtained_marks, 0.0),
            'max_possible_marks', COALESCE(se.max_possible_marks, 0.0),
            'submitted_at', se.submitted_at
        ) AS e_data
        FROM public.team_members tm
        JOIN public.profiles prof ON prof.id = tm.user_id
        LEFT JOIN public.student_evaluations se
            ON se.schedule_id = p_schedule_id AND se.student_id = prof.id AND se.reviewer_id = v_caller_id
        WHERE tm.team_id = v_schedule.team_id AND tm.is_active = true
        ORDER BY prof.full_name ASC
    ) sub;

    RETURN jsonb_build_object(
        'schedule_id', p_schedule_id,
        'team_id', v_team.id,
        'team_name', v_team.name,
        'review_round_id', v_round.id,
        'review_name', v_round.name,
        'total_students_count', v_total_students,
        'submitted_evaluations_count', v_submitted_count,
        'evaluations', v_eval_list
    );
END;
$$;

-- RPC: Get Student Published Results (Scoped to Student and their Teammates)
CREATE OR REPLACE FUNCTION public.get_student_published_results(
    p_student_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_student_id, auth.uid());
    v_team_id UUID;
    v_result JSONB;
BEGIN
    SELECT team_id INTO v_team_id
    FROM public.team_members
    WHERE user_id = v_caller_id AND is_active = true
    LIMIT 1;

    SELECT COALESCE(jsonb_agg(res_item), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'result_id', srs.id,
            'student_id', srs.student_id,
            'student_name', prof.full_name,
            'review_round_id', rr.id,
            'review_name', rr.name,
            'review_number', rr.review_number,
            'academic_period_name', COALESCE(ap.name, '2025-26 Even Semester'),
            'department_name', COALESCE(d.name, 'Computer Engineering'),
            'published_at', srs.published_at,
            'total_obtained_marks', srs.average_score,
            'max_possible_marks', srs.max_possible_marks,
            'percentage', srs.percentage,
            'status', 'published'
        ) AS res_item
        FROM public.student_result_snapshots srs
        JOIN public.review_rounds rr ON rr.id = COALESCE(srs.review_round_id, srs.round_id)
        LEFT JOIN public.departments d ON d.id = rr.department_id
        LEFT JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        JOIN public.profiles prof ON prof.id = srs.student_id
        WHERE srs.status = 'published'
          AND (
              (v_team_id IS NOT NULL AND srs.team_id = v_team_id)
              OR (v_team_id IS NOT NULL AND srs.student_id IN (
                  SELECT user_id FROM public.team_members WHERE team_id = v_team_id AND is_active = true
              ))
              OR srs.student_id = v_caller_id
          )

        UNION ALL

        SELECT jsonb_build_object(
            'result_id', ser.id,
            'student_id', ser.student_id,
            'student_name', prof.full_name,
            'review_round_id', rr.id,
            'review_name', rr.name,
            'review_number', rr.review_number,
            'academic_period_name', COALESCE(ap.name, '2025-26 Even Semester'),
            'department_name', COALESCE(d.name, 'Computer Engineering'),
            'published_at', ser.calculated_at,
            'total_obtained_marks', ser.average_score,
            'max_possible_marks', ser.max_possible_marks,
            'percentage', ser.percentage,
            'status', 'published'
        ) AS res_item
        FROM public.student_evaluation_results ser
        JOIN public.review_rounds rr ON rr.id = COALESCE(ser.review_round_id, ser.round_id)
        LEFT JOIN public.departments d ON d.id = rr.department_id
        LEFT JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        JOIN public.profiles prof ON prof.id = ser.student_id
        WHERE ser.total_evaluations_count > 0
          AND NOT EXISTS (
              SELECT 1 FROM public.student_result_snapshots srs2
              WHERE COALESCE(srs2.review_round_id, srs2.round_id) = COALESCE(ser.review_round_id, ser.round_id)
                AND srs2.student_id = ser.student_id
                AND srs2.status = 'published'
          )
          AND (
              (v_team_id IS NOT NULL AND ser.team_id = v_team_id)
              OR (v_team_id IS NOT NULL AND ser.student_id IN (
                  SELECT user_id FROM public.team_members WHERE team_id = v_team_id AND is_active = true
              ))
              OR ser.student_id = v_caller_id
          )
        ORDER BY (res_item->>'review_number')::INT DESC, (res_item->>'student_name') ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Get Student Published Result Detail (Allows viewing for self and teammates)
CREATE OR REPLACE FUNCTION public.get_student_published_result_detail(
    p_result_id UUID,
    p_student_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_student_id, auth.uid());
    v_team_id UUID;
    v_snapshot RECORD;
    v_round RECORD;
    v_student_id UUID;
    v_student_name TEXT;
    v_total_obtained NUMERIC(6,2);
    v_max_possible NUMERIC(6,2);
    v_percentage NUMERIC(5,2);
    v_published_at TIMESTAMPTZ;
    v_round_id UUID;
    v_breakdown JSONB;
BEGIN
    SELECT team_id INTO v_team_id
    FROM public.team_members
    WHERE user_id = v_caller_id AND is_active = true
    LIMIT 1;

    SELECT * INTO v_snapshot
    FROM public.student_result_snapshots
    WHERE id = p_result_id;

    IF v_snapshot.id IS NOT NULL THEN
        IF v_snapshot.student_id != v_caller_id
           AND (v_team_id IS NULL OR v_snapshot.team_id != v_team_id)
           AND NOT public.is_hod(v_caller_id) THEN
            RAISE EXCEPTION 'Access denied to this result.';
        END IF;

        v_round_id := COALESCE(v_snapshot.review_round_id, v_snapshot.round_id);
        v_student_id := v_snapshot.student_id;
        v_total_obtained := v_snapshot.average_score;
        v_max_possible := v_snapshot.max_possible_marks;
        v_percentage := v_snapshot.percentage;
        v_published_at := v_snapshot.published_at;
    ELSE
        SELECT * INTO v_snapshot
        FROM public.student_evaluation_results
        WHERE id = p_result_id;

        IF v_snapshot.id IS NULL THEN
            RAISE EXCEPTION 'Published result not found.';
        END IF;

        IF v_snapshot.student_id != v_caller_id
           AND (v_team_id IS NULL OR v_snapshot.team_id != v_team_id)
           AND NOT public.is_hod(v_caller_id) THEN
            RAISE EXCEPTION 'Access denied to this result.';
        END IF;

        v_round_id := COALESCE(v_snapshot.review_round_id, v_snapshot.round_id);
        v_student_id := v_snapshot.student_id;
        v_total_obtained := v_snapshot.average_score;
        v_max_possible := v_snapshot.max_possible_marks;
        v_percentage := v_snapshot.percentage;
        v_published_at := v_snapshot.calculated_at;
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = v_round_id;
    SELECT full_name INTO v_student_name FROM public.profiles WHERE id = v_student_id;

    SELECT COALESCE(jsonb_agg(crit_data), '[]'::jsonb)
    INTO v_breakdown
    FROM (
        SELECT jsonb_build_object(
            'criterion_id', ec.id,
            'criterion_name', COALESCE(ec.name, ec.title),
            'description', ec.description,
            'max_marks', ec.max_marks,
            'obtained_marks', COALESCE(ROUND(AVG(em.marks_obtained)::NUMERIC, 2), 0.0)
        ) AS crit_data
        FROM public.evaluation_criteria ec
        LEFT JOIN public.evaluation_marks em ON em.criterion_id = ec.id
        LEFT JOIN public.student_evaluations se ON se.id = em.evaluation_id
             AND se.student_id = v_student_id
             AND se.review_round_id = v_round.id
             AND se.status = 'submitted'
        WHERE COALESCE(ec.review_round_id, ec.round_id) = v_round.id
        GROUP BY ec.id, ec.name, ec.title, ec.description, ec.max_marks, ec.display_order, ec.order_index
        ORDER BY COALESCE(ec.display_order, ec.order_index, 1) ASC
    ) sub;

    RETURN jsonb_build_object(
        'result_id', p_result_id,
        'student_id', v_student_id,
        'student_name', v_student_name,
        'review_round_id', v_round.id,
        'review_name', v_round.name,
        'review_number', v_round.review_number,
        'academic_period_name', '2025-26 Even Semester',
        'published_at', v_published_at,
        'total_obtained_marks', v_total_obtained,
        'max_possible_marks', v_max_possible,
        'percentage', v_percentage,
        'status', 'published',
        'criterion_breakdown', v_breakdown
    );
END;
$$;

-- RPC: Finalize Review Round Results
CREATE OR REPLACE FUNCTION public.finalize_review_round_results(
    p_round_id UUID,
    p_hod_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_hod_id, auth.uid());
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can finalize review results.';
    END IF;

    INSERT INTO public.student_result_snapshots (
        review_round_id, round_id, team_id, student_id, average_score, max_possible_marks, percentage, status, created_at, updated_at
    )
    SELECT
        COALESCE(ser.review_round_id, ser.round_id), COALESCE(ser.review_round_id, ser.round_id), ser.team_id, ser.student_id, ser.average_score, ser.max_possible_marks, ser.percentage, 'finalized', v_now, v_now
    FROM public.student_evaluation_results ser
    WHERE COALESCE(ser.review_round_id, ser.round_id) = p_round_id
    ON CONFLICT (COALESCE(review_round_id, round_id), student_id) DO UPDATE
    SET average_score = EXCLUDED.average_score,
        max_possible_marks = EXCLUDED.max_possible_marks,
        percentage = EXCLUDED.percentage,
        status = 'finalized',
        updated_at = v_now;

    UPDATE public.review_rounds
    SET result_status = 'finalized',
        updated_at = v_now
    WHERE id = p_round_id;

    RETURN jsonb_build_object('success', true, 'status', 'finalized', 'round_id', p_round_id);
END;
$$;

-- RPC: Publish Review Round Results
CREATE OR REPLACE FUNCTION public.publish_review_round_results(
    p_round_id UUID,
    p_hod_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_hod_id, auth.uid());
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can publish review results.';
    END IF;

    UPDATE public.student_result_snapshots
    SET status = 'published',
        published_at = v_now,
        published_by = v_caller_id,
        updated_at = v_now
    WHERE COALESCE(review_round_id, round_id) = p_round_id;

    UPDATE public.student_evaluation_results
    SET is_published = true,
        updated_at = v_now
    WHERE COALESCE(review_round_id, round_id) = p_round_id;

    UPDATE public.review_rounds
    SET result_status = 'published',
        status = 'completed',
        results_published_at = v_now,
        results_published_by = v_caller_id,
        updated_at = v_now
    WHERE id = p_round_id;

    RETURN jsonb_build_object('success', true, 'status', 'published', 'round_id', p_round_id);
END;
$$;

-- RPC: Get Eligible Faculty
CREATE OR REPLACE FUNCTION public.get_eligible_faculty(
    p_department TEXT DEFAULT NULL,
    p_query TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_result JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', p.id,
                'full_name', COALESCE(p.full_name, 'Faculty Member'),
                'email', p.email,
                'avatar_url', p.avatar_url,
                'department', COALESCE(fp.department, p.department, 'Computer Engineering'),
                'designation', COALESCE(fp.designation, 'Assistant Professor'),
                'cabin_location', fp.cabin_location,
                'max_teams', COALESCE(fp.max_teams, 3),
                'active_teams_count', COALESCE(active_counts.cnt, 0),
                'is_at_capacity', (COALESCE(active_counts.cnt, 0) >= COALESCE(fp.max_teams, 3))
            ) ORDER BY p.full_name ASC
        ),
        '[]'::jsonb
    )
    INTO v_result
    FROM public.profiles p
    LEFT JOIN public.faculty_profiles fp ON fp.id = p.id
    LEFT JOIN (
        SELECT guide_id, COUNT(*) AS cnt
        FROM public.projects
        WHERE guide_id IS NOT NULL
        GROUP BY guide_id
    ) active_counts ON active_counts.guide_id = p.id
    WHERE p.role::text IN ('faculty', 'guide_faculty', 'review_panel')
      AND (p_department IS NULL OR p_department = 'All' OR COALESCE(fp.department, p.department) ILIKE '%' || p_department || '%')
      AND (
          p_query IS NULL OR length(trim(p_query)) = 0 OR
          p.full_name ILIKE '%' || trim(p_query) || '%' OR
          p.email ILIKE '%' || trim(p_query) || '%' OR
          fp.designation ILIKE '%' || trim(p_query) || '%' OR
          fp.cabin_location ILIKE '%' || trim(p_query) || '%'
      );

    RETURN v_result;
END;
$$;

-- ----------------------------------------------------------------------------
-- 7c. GITHUB INTEGRATION TABLES & RPCS
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.project_github_repositories (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE UNIQUE,
    project_id UUID REFERENCES public.projects(id) ON DELETE SET NULL,
    repo_name TEXT NOT NULL,
    repo_owner TEXT NOT NULL,
    repo_full_name TEXT NOT NULL,
    repo_url TEXT NOT NULL,
    description TEXT,
    default_branch TEXT NOT NULL DEFAULT 'main',
    is_private BOOLEAN NOT NULL DEFAULT false,
    status TEXT NOT NULL DEFAULT 'CONNECTED',
    connected_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    connected_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now())
);

CREATE TABLE IF NOT EXISTS public.project_github_activity_cache (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE UNIQUE,
    project_id UUID REFERENCES public.projects(id) ON DELETE SET NULL,
    activity_data JSONB NOT NULL DEFAULT '{}'::jsonb,
    last_fetched_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now())
);

CREATE OR REPLACE FUNCTION public.can_view_team_github_repo(p_team_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public, pg_temp
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.teams t WHERE t.id = p_team_id AND t.leader_id = auth.uid()
        UNION ALL
        SELECT 1 FROM public.team_members tm WHERE tm.team_id = p_team_id AND tm.user_id = auth.uid()
        UNION ALL
        SELECT 1 FROM public.projects p WHERE p.team_id = p_team_id AND p.guide_id = auth.uid()
        UNION ALL
        SELECT 1 FROM public.profiles prof WHERE prof.id = auth.uid() AND prof.role::text IN ('faculty', 'guide_faculty', 'review_panel', 'hod')
    );
$$;

CREATE OR REPLACE FUNCTION public.can_manage_team_github_repo(p_team_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public, pg_temp
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.teams t WHERE t.id = p_team_id AND t.leader_id = auth.uid()
    );
$$;

DROP FUNCTION IF EXISTS public.get_project_github_repository(UUID);
CREATE OR REPLACE FUNCTION public.get_project_github_repository(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_repo RECORD;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF NOT public.can_view_team_github_repo(p_team_id) THEN
        RAISE EXCEPTION 'Access denied: You are not authorized to view this team repository.';
    END IF;

    SELECT * INTO v_repo
    FROM public.project_github_repositories
    WHERE team_id = p_team_id AND status = 'CONNECTED';

    IF v_repo.id IS NULL THEN
        RETURN 'null'::jsonb;
    END IF;

    RETURN jsonb_build_object(
        'id', v_repo.id,
        'team_id', v_repo.team_id,
        'project_id', v_repo.project_id,
        'repo_name', v_repo.repo_name,
        'repo_owner', v_repo.repo_owner,
        'repo_full_name', v_repo.repo_full_name,
        'repo_url', v_repo.repo_url,
        'description', v_repo.description,
        'default_branch', v_repo.default_branch,
        'is_private', v_repo.is_private,
        'status', v_repo.status,
        'connected_by', v_repo.connected_by,
        'connected_at', to_char(v_repo.connected_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_repo.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

DROP FUNCTION IF EXISTS public.link_project_github_repository(UUID, UUID, TEXT, TEXT, TEXT, TEXT, TEXT, BOOLEAN);
CREATE OR REPLACE FUNCTION public.link_project_github_repository(
    p_team_id UUID,
    p_project_id UUID DEFAULT NULL,
    p_repo_owner TEXT DEFAULT NULL,
    p_repo_name TEXT DEFAULT NULL,
    p_repo_url TEXT DEFAULT NULL,
    p_description TEXT DEFAULT NULL,
    p_default_branch TEXT DEFAULT 'main',
    p_is_private BOOLEAN DEFAULT FALSE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_proj_id UUID := p_project_id;
    v_repo RECORD;
    v_full_name TEXT;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF NOT public.can_manage_team_github_repo(p_team_id) THEN
        RAISE EXCEPTION 'Access denied: Only the team leader can link a GitHub repository.';
    END IF;

    IF TRIM(COALESCE(p_repo_owner, '')) = '' OR TRIM(COALESCE(p_repo_name, '')) = '' THEN
        RAISE EXCEPTION 'Repository owner and name are required.';
    END IF;

    v_full_name := TRIM(p_repo_owner) || '/' || TRIM(p_repo_name);

    IF v_proj_id IS NULL THEN
        SELECT id INTO v_proj_id FROM public.projects WHERE team_id = p_team_id LIMIT 1;
    END IF;

    INSERT INTO public.project_github_repositories (
        team_id, project_id, repo_name, repo_owner, repo_full_name,
        repo_url, description, default_branch, is_private,
        status, connected_by, connected_at, updated_at
    ) VALUES (
        p_team_id, v_proj_id, TRIM(p_repo_name), TRIM(p_repo_owner), v_full_name,
        TRIM(COALESCE(p_repo_url, 'https://github.com/' || v_full_name)),
        p_description, COALESCE(NULLIF(TRIM(p_default_branch), ''), 'main'),
        p_is_private, 'CONNECTED', v_caller_id,
        timezone('utc'::text, now()), timezone('utc'::text, now())
    )
    ON CONFLICT (team_id) DO UPDATE SET
        project_id = EXCLUDED.project_id,
        repo_name = EXCLUDED.repo_name,
        repo_owner = EXCLUDED.repo_owner,
        repo_full_name = EXCLUDED.repo_full_name,
        repo_url = EXCLUDED.repo_url,
        description = EXCLUDED.description,
        default_branch = EXCLUDED.default_branch,
        is_private = EXCLUDED.is_private,
        status = 'CONNECTED',
        connected_by = v_caller_id,
        updated_at = timezone('utc'::text, now())
    RETURNING * INTO v_repo;

    RETURN jsonb_build_object(
        'id', v_repo.id,
        'team_id', v_repo.team_id,
        'project_id', v_repo.project_id,
        'repo_name', v_repo.repo_name,
        'repo_owner', v_repo.repo_owner,
        'repo_full_name', v_repo.repo_full_name,
        'repo_url', v_repo.repo_url,
        'description', v_repo.description,
        'default_branch', v_repo.default_branch,
        'is_private', v_repo.is_private,
        'status', v_repo.status,
        'connected_by', v_repo.connected_by,
        'connected_at', to_char(v_repo.connected_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_repo.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

DROP FUNCTION IF EXISTS public.disconnect_project_github_repository(UUID);
CREATE OR REPLACE FUNCTION public.disconnect_project_github_repository(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF NOT public.can_manage_team_github_repo(p_team_id) THEN
        RAISE EXCEPTION 'Access denied: Only the team leader can disconnect the GitHub repository.';
    END IF;

    DELETE FROM public.project_github_repositories
    WHERE team_id = p_team_id;

    DELETE FROM public.project_github_activity_cache
    WHERE team_id = p_team_id;

    RETURN jsonb_build_object('success', true);
END;
$$;

-- ----------------------------------------------------------------------------
-- 7d. ANNOUNCEMENTS & NOTIFICATIONS TABLES & RPCS
-- ----------------------------------------------------------------------------

CREATE TABLE IF NOT EXISTS public.announcements (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    title TEXT NOT NULL,
    message TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'general',
    target_audience TEXT NOT NULL DEFAULT 'all',
    department_id UUID,
    academic_period_id UUID,
    status TEXT NOT NULL DEFAULT 'draft',
    attachment_url TEXT,
    attachment_name TEXT,
    created_by UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    published_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ
);
ALTER TABLE public.announcements ADD COLUMN IF NOT EXISTS attachment_url TEXT;
ALTER TABLE public.announcements ADD COLUMN IF NOT EXISTS attachment_name TEXT;

CREATE TABLE IF NOT EXISTS public.announcement_reads (
    announcement_id UUID NOT NULL REFERENCES public.announcements(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    read_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    PRIMARY KEY (announcement_id, user_id)
);

CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT uuid_generate_v4(),
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    message TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'system',
    entity_type TEXT,
    entity_id TEXT,
    is_read BOOLEAN NOT NULL DEFAULT false,
    is_archived BOOLEAN NOT NULL DEFAULT false,
    sender_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    sender_name TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    read_at TIMESTAMPTZ
);

CREATE TABLE IF NOT EXISTS public.notification_preferences (
    user_id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    team_invitations BOOLEAN NOT NULL DEFAULT true,
    team_activity BOOLEAN NOT NULL DEFAULT true,
    chat_messages BOOLEAN NOT NULL DEFAULT true,
    guide_updates BOOLEAN NOT NULL DEFAULT true,
    meeting_updates BOOLEAN NOT NULL DEFAULT true,
    review_schedule BOOLEAN NOT NULL DEFAULT true,
    evaluation_updates BOOLEAN NOT NULL DEFAULT true,
    announcements BOOLEAN NOT NULL DEFAULT true,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

DROP FUNCTION IF EXISTS public.get_announcements_feed(TEXT);
DROP FUNCTION IF EXISTS public.get_announcements_feed();
CREATE OR REPLACE FUNCTION public.get_announcements_feed(
    p_category TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_user_role TEXT;
    v_result JSONB;
BEGIN
    SELECT role::text INTO v_user_role FROM public.profiles WHERE id = v_caller_id;

    SELECT COALESCE(jsonb_agg(ann_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', a.id,
            'title', a.title,
            'message', a.message,
            'category', a.category,
            'target_audience', a.target_audience,
            'status', a.status,
            'attachment_url', a.attachment_url,
            'attachment_name', a.attachment_name,
            'created_by', a.created_by,
            'author_name', COALESCE(prof.full_name, 'HOD Office'),
            'created_at', to_char(a.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'published_at', to_char(a.published_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'expires_at', to_char(a.expires_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'is_read', EXISTS (
                SELECT 1 FROM public.announcement_reads ar
                WHERE ar.announcement_id = a.id AND ar.user_id = v_caller_id
            )
        ) AS ann_data
        FROM public.announcements a
        LEFT JOIN public.profiles prof ON prof.id = a.created_by
        WHERE a.status = 'published'
          AND (a.expires_at IS NULL OR a.expires_at > timezone('utc'::text, now()))
          AND (p_category IS NULL OR p_category = 'all' OR a.category = p_category)
          AND (
              a.target_audience = 'all'
              OR (a.target_audience IN ('students', 'Students Only') AND v_user_role = 'student')
              OR (a.target_audience IN ('guides', 'Faculty / Guides Only') AND v_user_role IN ('faculty', 'guide_faculty'))
              OR (a.target_audience IN ('reviewers', 'Review Panel Only') AND v_user_role IN ('faculty', 'guide_faculty', 'review_panel'))
              OR public.is_hod(v_caller_id)
          )
        ORDER BY a.published_at DESC NULLS LAST, a.created_at DESC
        LIMIT 50
    ) sub;

    RETURN v_result;
END;
$$;

DROP FUNCTION IF EXISTS public.mark_announcement_as_read(UUID);
CREATE OR REPLACE FUNCTION public.mark_announcement_as_read(p_announcement_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    INSERT INTO public.announcement_reads (announcement_id, user_id)
    VALUES (p_announcement_id, v_caller_id)
    ON CONFLICT (announcement_id, user_id) DO NOTHING;

    RETURN jsonb_build_object('success', true);
END;
$$;

DROP FUNCTION IF EXISTS public.get_hod_announcements(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.get_hod_announcements();
CREATE OR REPLACE FUNCTION public.get_hod_announcements(
    p_status TEXT DEFAULT NULL,
    p_query TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_clean_query TEXT := LOWER(TRIM(COALESCE(p_query, '')));
    v_clean_status TEXT := LOWER(TRIM(COALESCE(p_status, '')));
    v_result JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(ann_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', a.id,
            'title', a.title,
            'message', a.message,
            'category', a.category,
            'target_audience', a.target_audience,
            'status', a.status,
            'attachment_url', a.attachment_url,
            'attachment_name', a.attachment_name,
            'created_by', a.created_by,
            'author_name', COALESCE(prof.full_name, 'HOD Office'),
            'created_at', to_char(a.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'published_at', to_char(a.published_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'expires_at', to_char(a.expires_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'is_read', true
        ) AS ann_data
        FROM public.announcements a
        LEFT JOIN public.profiles prof ON prof.id = a.created_by
        WHERE (v_clean_status = '' OR v_clean_status = 'all' OR a.status = v_clean_status)
          AND (
              v_clean_query = '' OR
              a.title ILIKE '%' || v_clean_query || '%' OR
              a.message ILIKE '%' || v_clean_query || '%'
          )
        ORDER BY a.created_at DESC
    ) sub;

    RETURN v_result;
END;
$$;

DROP FUNCTION IF EXISTS public.upsert_announcement(UUID, TEXT, TEXT, TEXT, TEXT, UUID, UUID, TIMESTAMPTZ, TEXT, TEXT);
DROP FUNCTION IF EXISTS public.upsert_announcement(UUID, TEXT, TEXT, TEXT, TEXT, UUID, UUID, TIMESTAMPTZ);
DROP FUNCTION IF EXISTS public.upsert_announcement(UUID, TEXT, TEXT, TEXT, TEXT);
CREATE OR REPLACE FUNCTION public.upsert_announcement(
    p_id UUID DEFAULT NULL,
    p_title TEXT DEFAULT NULL,
    p_message TEXT DEFAULT NULL,
    p_category TEXT DEFAULT 'general',
    p_target_audience TEXT DEFAULT 'all',
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL,
    p_expires_at TIMESTAMPTZ DEFAULT NULL,
    p_attachment_url TEXT DEFAULT NULL,
    p_attachment_name TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_ann_id UUID;
    v_result JSONB;
BEGIN
    IF TRIM(COALESCE(p_title, '')) = '' THEN
        RAISE EXCEPTION 'Announcement title is required.';
    END IF;

    IF TRIM(COALESCE(p_message, '')) = '' THEN
        RAISE EXCEPTION 'Announcement body message is required.';
    END IF;

    IF p_id IS NOT NULL THEN
        UPDATE public.announcements
        SET title = TRIM(p_title),
            message = TRIM(p_message),
            category = p_category,
            target_audience = p_target_audience,
            expires_at = p_expires_at,
            attachment_url = COALESCE(p_attachment_url, attachment_url),
            attachment_name = COALESCE(p_attachment_name, attachment_name),
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id
        RETURNING id INTO v_ann_id;
    ELSE
        INSERT INTO public.announcements (
            title, message, category, target_audience,
            department_id, academic_period_id, status, created_by,
            expires_at, attachment_url, attachment_name
        ) VALUES (
            TRIM(p_title), TRIM(p_message), p_category, p_target_audience,
            p_department_id, p_academic_period_id, 'draft', v_caller_id,
            p_expires_at, p_attachment_url, p_attachment_name
        )
        RETURNING id INTO v_ann_id;
    END IF;

    SELECT ann_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', a.id,
            'title', a.title,
            'message', a.message,
            'category', a.category,
            'target_audience', a.target_audience,
            'status', a.status,
            'attachment_url', a.attachment_url,
            'attachment_name', a.attachment_name,
            'created_by', a.created_by,
            'created_at', to_char(a.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'published_at', to_char(a.published_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'expires_at', to_char(a.expires_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ) AS ann_data
        FROM public.announcements a
        WHERE a.id = v_ann_id
    ) sub;

    RETURN v_result;
END;
$$;

DROP FUNCTION IF EXISTS public.publish_announcement(UUID);
CREATE OR REPLACE FUNCTION public.publish_announcement(p_announcement_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_ann RECORD;
    v_recipient RECORD;
    v_notif_count INT := 0;
BEGIN
    SELECT * INTO v_ann FROM public.announcements WHERE id = p_announcement_id;
    IF v_ann.id IS NULL THEN
        RAISE EXCEPTION 'Announcement not found.';
    END IF;

    UPDATE public.announcements
    SET status = 'published',
        published_at = timezone('utc'::text, now()),
        updated_at = timezone('utc'::text, now())
    WHERE id = p_announcement_id;

    -- Create notification for all target recipients
    FOR v_recipient IN
        SELECT DISTINCT p.id
        FROM public.profiles p
        WHERE p.id != v_caller_id
          AND (
              v_ann.target_audience = 'all'
              OR (v_ann.target_audience IN ('students', 'Students Only') AND p.role = 'student')
              OR (v_ann.target_audience IN ('guides', 'Faculty / Guides Only') AND p.role::text IN ('faculty', 'guide_faculty'))
              OR (v_ann.target_audience IN ('reviewers', 'Review Panel Only') AND p.role::text IN ('faculty', 'guide_faculty', 'review_panel'))
          )
    LOOP
        INSERT INTO public.notifications (
            user_id, title, message, category, entity_type, entity_id, sender_id, sender_name, created_at
        ) VALUES (
            v_recipient.id,
            'Announcement: ' || v_ann.title,
            substring(v_ann.message, 1, 120),
            'announcement',
            'announcement',
            v_ann.id::text,
            v_caller_id,
            'HOD Office',
            timezone('utc'::text, now())
        );
        v_notif_count := v_notif_count + 1;
    END LOOP;

    RETURN jsonb_build_object(
        'success', true,
        'announcement_id', p_announcement_id,
        'dispatched_notifications', v_notif_count
    );
END;
$$;

DROP FUNCTION IF EXISTS public.archive_announcement(UUID);
CREATE OR REPLACE FUNCTION public.archive_announcement(p_announcement_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
BEGIN
    UPDATE public.announcements
    SET status = 'archived',
        updated_at = timezone('utc'::text, now())
    WHERE id = p_announcement_id;

    RETURN jsonb_build_object('success', true);
END;
$$;

DROP FUNCTION IF EXISTS public.get_notifications(TEXT, TEXT);
DROP FUNCTION IF EXISTS public.get_notifications();
CREATE OR REPLACE FUNCTION public.get_notifications(
    p_category TEXT DEFAULT NULL,
    p_filter TEXT DEFAULT 'all'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_result JSONB;
BEGIN
    IF v_caller_id IS NULL THEN
        RETURN '[]'::jsonb;
    END IF;

    SELECT COALESCE(jsonb_agg(notif_item), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', n.id,
            'user_id', n.user_id,
            'title', n.title,
            'message', n.message,
            'category', n.category,
            'entity_type', n.entity_type,
            'entity_id', n.entity_id,
            'sender_id', n.sender_id,
            'sender_name', n.sender_name,
            'is_read', n.is_read,
            'read_at', to_char(n.read_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'is_archived', n.is_archived,
            'created_at', to_char(n.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ) AS notif_item
        FROM public.notifications n
        WHERE n.user_id = v_caller_id
          AND n.is_archived = false
          AND (p_category IS NULL OR p_category = 'all' OR n.category = p_category)
          AND (
              p_filter = 'all' OR
              (p_filter = 'unread' AND n.is_read = false) OR
              (p_filter = 'read' AND n.is_read = true)
          )
        ORDER BY n.created_at DESC
        LIMIT 100
    ) sub;

    RETURN v_result;
END;
$$;

DROP FUNCTION IF EXISTS public.get_unread_notification_count();
CREATE OR REPLACE FUNCTION public.get_unread_notification_count()
RETURNS INT
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_count INT := 0;
BEGIN
    IF v_caller_id IS NULL THEN
        RETURN 0;
    END IF;

    SELECT COUNT(*) INTO v_count
    FROM public.notifications
    WHERE user_id = v_caller_id AND is_read = false AND is_archived = false;

    RETURN v_count;
END;
$$;

DROP FUNCTION IF EXISTS public.mark_notification_as_read(UUID);
CREATE OR REPLACE FUNCTION public.mark_notification_as_read(p_notification_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    UPDATE public.notifications
    SET is_read = true,
        read_at = timezone('utc'::text, now())
    WHERE id = p_notification_id AND user_id = v_caller_id;

    RETURN jsonb_build_object('success', true);
END;
$$;

DROP FUNCTION IF EXISTS public.mark_all_notifications_as_read();
CREATE OR REPLACE FUNCTION public.mark_all_notifications_as_read()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_rows INT := 0;
BEGIN
    UPDATE public.notifications
    SET is_read = true,
        read_at = timezone('utc'::text, now())
    WHERE user_id = v_caller_id AND is_read = false AND is_archived = false;

    GET DIAGNOSTICS v_rows = ROW_COUNT;

    RETURN jsonb_build_object('success', true, 'updated_count', v_rows);
END;
$$;

DROP FUNCTION IF EXISTS public.archive_notification(UUID);
CREATE OR REPLACE FUNCTION public.archive_notification(p_notification_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    UPDATE public.notifications
    SET is_archived = true
    WHERE id = p_notification_id AND user_id = v_caller_id;

    RETURN jsonb_build_object('success', true);
END;
$$;

DROP FUNCTION IF EXISTS public.get_notification_preferences();
CREATE OR REPLACE FUNCTION public.get_notification_preferences()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_prefs RECORD;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    SELECT * INTO v_prefs FROM public.notification_preferences WHERE user_id = v_caller_id;

    IF v_prefs.user_id IS NULL THEN
        INSERT INTO public.notification_preferences (user_id)
        VALUES (v_caller_id)
        ON CONFLICT (user_id) DO NOTHING;

        SELECT * INTO v_prefs FROM public.notification_preferences WHERE user_id = v_caller_id;
    END IF;

    RETURN jsonb_build_object(
        'user_id', v_prefs.user_id,
        'team_invitations', v_prefs.team_invitations,
        'team_activity', v_prefs.team_activity,
        'chat_messages', v_prefs.chat_messages,
        'guide_updates', v_prefs.guide_updates,
        'meeting_updates', v_prefs.meeting_updates,
        'review_schedule', v_prefs.review_schedule,
        'evaluation_updates', v_prefs.evaluation_updates,
        'announcements', v_prefs.announcements,
        'updated_at', to_char(v_prefs.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

DROP FUNCTION IF EXISTS public.update_notification_preferences(BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN);
CREATE OR REPLACE FUNCTION public.update_notification_preferences(
    p_team_invitations BOOLEAN DEFAULT TRUE,
    p_team_activity BOOLEAN DEFAULT TRUE,
    p_chat_messages BOOLEAN DEFAULT TRUE,
    p_guide_updates BOOLEAN DEFAULT TRUE,
    p_meeting_updates BOOLEAN DEFAULT TRUE,
    p_review_schedule BOOLEAN DEFAULT TRUE,
    p_evaluation_updates BOOLEAN DEFAULT TRUE,
    p_announcements BOOLEAN DEFAULT TRUE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    INSERT INTO public.notification_preferences (
        user_id, team_invitations, team_activity, chat_messages,
        guide_updates, meeting_updates, review_schedule, evaluation_updates,
        announcements, updated_at
    ) VALUES (
        v_caller_id, p_team_invitations, p_team_activity, p_chat_messages,
        p_guide_updates, p_meeting_updates, p_review_schedule, p_evaluation_updates,
        p_announcements, timezone('utc'::text, now())
    )
    ON CONFLICT (user_id) DO UPDATE SET
        team_invitations = EXCLUDED.team_invitations,
        team_activity = EXCLUDED.team_activity,
        chat_messages = EXCLUDED.chat_messages,
        guide_updates = EXCLUDED.guide_updates,
        meeting_updates = EXCLUDED.meeting_updates,
        review_schedule = EXCLUDED.review_schedule,
        evaluation_updates = EXCLUDED.evaluation_updates,
        announcements = EXCLUDED.announcements,
        updated_at = timezone('utc'::text, now());

    RETURN jsonb_build_object('success', true);
END;
$$;

-- ----------------------------------------------------------------------------
-- 8. ROW LEVEL SECURITY (RLS) POLICIES
-- ----------------------------------------------------------------------------

ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.faculty_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.teams ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.projects ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.team_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.team_invitations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.guide_requests ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.meeting_records ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.task_cards ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.review_rounds ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.evaluation_criteria ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.review_panels ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.panel_faculty_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.review_team_schedules ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.student_evaluations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.evaluation_marks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.evaluations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.student_evaluation_results ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.project_github_repositories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.project_github_activity_cache ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.announcements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.announcement_reads ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notification_preferences ENABLE ROW LEVEL SECURITY;

-- GitHub RLS
DROP POLICY IF EXISTS "Authorized users can view team GitHub repo" ON public.project_github_repositories;
CREATE POLICY "Authorized users can view team GitHub repo" ON public.project_github_repositories FOR SELECT TO authenticated USING (public.can_view_team_github_repo(team_id));

DROP POLICY IF EXISTS "Team leader can manage team GitHub repo" ON public.project_github_repositories;
CREATE POLICY "Team leader can manage team GitHub repo" ON public.project_github_repositories FOR ALL TO authenticated USING (public.can_manage_team_github_repo(team_id));

-- Announcements & Notifications RLS
DROP POLICY IF EXISTS "Authenticated users view published announcements" ON public.announcements;
CREATE POLICY "Authenticated users view published announcements" ON public.announcements FOR SELECT TO authenticated USING (status = 'published' OR public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "HOD can manage announcements" ON public.announcements;
CREATE POLICY "HOD can manage announcements" ON public.announcements FOR ALL TO authenticated USING (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "Users can manage own announcement reads" ON public.announcement_reads;
CREATE POLICY "Users can manage own announcement reads" ON public.announcement_reads FOR ALL TO authenticated USING (user_id = auth.uid());

DROP POLICY IF EXISTS "Users view and manage own notifications" ON public.notifications;
CREATE POLICY "Users view and manage own notifications" ON public.notifications FOR ALL TO authenticated USING (user_id = auth.uid());

DROP POLICY IF EXISTS "Users manage own notification preferences" ON public.notification_preferences;
CREATE POLICY "Users manage own notification preferences" ON public.notification_preferences FOR ALL TO authenticated USING (user_id = auth.uid());

-- Profiles: Authenticated users can read all profiles; users can update their own
DROP POLICY IF EXISTS "Authenticated users can read all profiles" ON public.profiles;
CREATE POLICY "Authenticated users can read all profiles" ON public.profiles FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Users can update own profile" ON public.profiles;
CREATE POLICY "Users can update own profile" ON public.profiles FOR UPDATE TO authenticated USING (id = auth.uid());

DROP POLICY IF EXISTS "Users can insert own profile" ON public.profiles;
CREATE POLICY "Users can insert own profile" ON public.profiles FOR INSERT TO authenticated WITH CHECK (id = auth.uid());

-- Faculty Profiles: Authenticated users can view
DROP POLICY IF EXISTS "Authenticated users can view faculty profiles" ON public.faculty_profiles;
CREATE POLICY "Authenticated users can view faculty profiles" ON public.faculty_profiles FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Faculty can update own profile" ON public.faculty_profiles;
CREATE POLICY "Faculty can update own profile" ON public.faculty_profiles FOR ALL TO authenticated USING (id = auth.uid() OR public.is_hod(auth.uid()));

-- Teams & Projects: Open select for authenticated users (eliminates recursive RLS)
DROP POLICY IF EXISTS "Team members can view their team" ON public.teams;
DROP POLICY IF EXISTS "Authenticated users can view teams" ON public.teams;
CREATE POLICY "Authenticated users can view teams" ON public.teams FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Team leaders can manage teams" ON public.teams;
CREATE POLICY "Team leaders can manage teams" ON public.teams FOR ALL TO authenticated USING (leader_id = auth.uid());

DROP POLICY IF EXISTS "Authenticated users can view projects" ON public.projects;
CREATE POLICY "Authenticated users can view projects" ON public.projects FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Team leaders can update projects" ON public.projects;
CREATE POLICY "Team leaders can update projects" ON public.projects FOR ALL TO authenticated USING (
    EXISTS (SELECT 1 FROM public.teams WHERE id = projects.team_id AND leader_id = auth.uid())
);

-- Team Members: Explicitly drop legacy recursive policies
DROP POLICY IF EXISTS "Members can view teammates" ON public.team_members;
DROP POLICY IF EXISTS "Leader can insert team members" ON public.team_members;
DROP POLICY IF EXISTS "Leader or member can update membership" ON public.team_members;
DROP POLICY IF EXISTS "Authenticated users can view team members" ON public.team_members;
CREATE POLICY "Authenticated users can view team members" ON public.team_members FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Authenticated users can insert team members" ON public.team_members;
CREATE POLICY "Authenticated users can insert team members" ON public.team_members FOR INSERT TO authenticated WITH CHECK (TRUE);

DROP POLICY IF EXISTS "Authenticated users can update team members" ON public.team_members;
CREATE POLICY "Authenticated users can update team members" ON public.team_members FOR UPDATE TO authenticated USING (TRUE);

-- Team Invitations
DROP POLICY IF EXISTS "Users can view their team invitations" ON public.team_invitations;
CREATE POLICY "Users can view their team invitations" ON public.team_invitations FOR SELECT TO authenticated USING (
    sender_id = auth.uid() OR recipient_id = auth.uid()
);

DROP POLICY IF EXISTS "Leaders can insert invitations" ON public.team_invitations;
CREATE POLICY "Leaders can insert invitations" ON public.team_invitations FOR INSERT TO authenticated WITH CHECK (
    sender_id = auth.uid()
);

DROP POLICY IF EXISTS "Recipients and leaders can update invitations" ON public.team_invitations;
CREATE POLICY "Recipients and leaders can update invitations" ON public.team_invitations FOR UPDATE TO authenticated USING (
    recipient_id = auth.uid() OR sender_id = auth.uid()
);

-- Guide Requests
DROP POLICY IF EXISTS "Users can view their guide requests" ON public.guide_requests;
CREATE POLICY "Users can view their guide requests" ON public.guide_requests FOR SELECT TO authenticated USING (TRUE);

-- Meeting Records
DROP POLICY IF EXISTS "Authenticated users can view meetings" ON public.meeting_records;
CREATE POLICY "Authenticated users can view meetings" ON public.meeting_records FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Faculty can manage meetings" ON public.meeting_records;
CREATE POLICY "Faculty can manage meetings" ON public.meeting_records FOR ALL TO authenticated USING (faculty_id = auth.uid());

-- Task Cards
DROP POLICY IF EXISTS "Authenticated users can view tasks" ON public.task_cards;
CREATE POLICY "Authenticated users can view tasks" ON public.task_cards FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Team members and guide can manage tasks" ON public.task_cards;
CREATE POLICY "Team members and guide can manage tasks" ON public.task_cards FOR ALL TO authenticated USING (TRUE);

-- Review Rounds & Evaluations: Authenticated users can read
DROP POLICY IF EXISTS "Authenticated users can view review rounds" ON public.review_rounds;
CREATE POLICY "Authenticated users can view review rounds" ON public.review_rounds FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Authenticated users can view evaluation criteria" ON public.evaluation_criteria;
CREATE POLICY "Authenticated users can view evaluation criteria" ON public.evaluation_criteria FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Authenticated users can view review panels" ON public.review_panels;
CREATE POLICY "Authenticated users can view review panels" ON public.review_panels FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Authenticated users can view panel members" ON public.panel_faculty_assignments;
CREATE POLICY "Authenticated users can view panel members" ON public.panel_faculty_assignments FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Authenticated users can view team schedules" ON public.review_team_schedules;
CREATE POLICY "Authenticated users can view team schedules" ON public.review_team_schedules FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Reviewers and HOD can manage student evaluations" ON public.student_evaluations;
CREATE POLICY "Reviewers and HOD can manage student evaluations" ON public.student_evaluations FOR ALL TO authenticated USING (
    reviewer_id = auth.uid() OR public.is_hod(auth.uid())
);

DROP POLICY IF EXISTS "Users can view student evaluations" ON public.student_evaluations;
CREATE POLICY "Users can view student evaluations" ON public.student_evaluations FOR SELECT TO authenticated USING (
    student_id = auth.uid() OR reviewer_id = auth.uid() OR public.is_hod(auth.uid())
);

DROP POLICY IF EXISTS "Authenticated users can view evaluation marks" ON public.evaluation_marks;
CREATE POLICY "Authenticated users can view evaluation marks" ON public.evaluation_marks FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Reviewers and HOD can manage evaluations" ON public.evaluations;
CREATE POLICY "Reviewers and HOD can manage evaluations" ON public.evaluations FOR ALL TO authenticated USING (
    reviewer_id = auth.uid() OR public.is_hod(auth.uid())
);

DROP POLICY IF EXISTS "Authenticated users can view published results" ON public.student_evaluation_results;
CREATE POLICY "Authenticated users can view published results" ON public.student_evaluation_results FOR SELECT TO authenticated USING (
    is_published = TRUE OR student_id = auth.uid() OR public.is_hod(auth.uid())
);

ALTER TABLE public.student_result_snapshots ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Authenticated users can view published snapshots" ON public.student_result_snapshots;
CREATE POLICY "Authenticated users can view published snapshots" ON public.student_result_snapshots FOR SELECT TO authenticated USING (
    status = 'published' OR student_id = auth.uid() OR public.is_hod(auth.uid())
);

-- ============================================================================
-- 10. NOTIFICATION TRIGGERS REPAIR (Fixing "created_by", "requested_by", "student_id")
-- ============================================================================

ALTER TABLE public.team_members ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now());
ALTER TABLE public.notifications ADD COLUMN IF NOT EXISTS event_key TEXT;
ALTER TABLE public.guide_requests ADD COLUMN IF NOT EXISTS leader_id UUID REFERENCES public.profiles(id);
ALTER TABLE public.guide_requests ADD COLUMN IF NOT EXISTS rejection_remarks TEXT;
ALTER TABLE public.guide_requests ADD COLUMN IF NOT EXISTS message TEXT;

-- 10a. Internal Notification Creation Function
CREATE OR REPLACE FUNCTION public.create_notification_internal(
    p_user_id UUID,
    p_title TEXT,
    p_message TEXT,
    p_category TEXT,
    p_entity_type TEXT DEFAULT NULL,
    p_entity_id TEXT DEFAULT NULL,
    p_sender_id UUID DEFAULT NULL,
    p_sender_name TEXT DEFAULT NULL,
    p_event_key TEXT DEFAULT NULL
)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_pref RECORD;
    v_allowed BOOLEAN := true;
BEGIN
    IF p_user_id IS NULL OR (p_sender_id IS NOT NULL AND p_user_id = p_sender_id) THEN
        RETURN false;
    END IF;

    IF p_category != 'system' THEN
        SELECT * INTO v_pref FROM public.notification_preferences WHERE user_id = p_user_id;
        IF v_pref.user_id IS NOT NULL THEN
            CASE p_category
                WHEN 'team_invitation' THEN v_allowed := v_pref.team_invitations;
                WHEN 'team_activity' THEN v_allowed := v_pref.team_activity;
                WHEN 'chat' THEN v_allowed := v_pref.chat_messages;
                WHEN 'guide_update' THEN v_allowed := v_pref.guide_updates;
                WHEN 'meeting_update' THEN v_allowed := v_pref.meeting_updates;
                WHEN 'review_schedule' THEN v_allowed := v_pref.review_schedule;
                WHEN 'evaluation_update' THEN v_allowed := v_pref.evaluation_updates;
                WHEN 'announcement' THEN v_allowed := v_pref.announcements;
                ELSE v_allowed := true;
            END CASE;
        END IF;
    END IF;

    IF NOT v_allowed THEN
        RETURN false;
    END IF;

    IF p_event_key IS NOT NULL THEN
        IF EXISTS (
            SELECT 1 FROM public.notifications
            WHERE user_id = p_user_id AND event_key = p_event_key
        ) THEN
            RETURN false;
        END IF;
    END IF;

    INSERT INTO public.notifications (
        user_id, title, message, category,
        entity_type, entity_id, sender_id, sender_name,
        event_key
    ) VALUES (
        p_user_id, p_title, p_message, p_category,
        p_entity_type, p_entity_id, p_sender_id, p_sender_name,
        p_event_key
    )
    ON CONFLICT DO NOTHING;

    RETURN true;
END;
$$;

-- 10b. Team Invitations Trigger Function (Fixed: teams.leader_id, sender_id, recipient_id)
CREATE OR REPLACE FUNCTION public.trg_notify_team_invitations_func()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_team_name TEXT;
    v_inviter_name TEXT;
    v_leader_id UUID;
    v_member_name TEXT;
BEGIN
    SELECT name, leader_id INTO v_team_name, v_leader_id FROM public.teams WHERE id = NEW.team_id;

    IF TG_OP = 'INSERT' AND NEW.status = 'pending' THEN
        SELECT full_name INTO v_inviter_name FROM public.profiles WHERE id = NEW.sender_id;
        PERFORM public.create_notification_internal(
            NEW.recipient_id,
            'Team Invitation Received',
            COALESCE(v_inviter_name, 'A team leader') || ' invited you to join team "' || COALESCE(v_team_name, 'Project Team') || '".',
            'team_invitation',
            'team',
            NEW.team_id::text,
            NEW.sender_id,
            v_inviter_name,
            'team_inv_pend:' || NEW.id::text || ':' || NEW.recipient_id::text
        );
    ELSIF TG_OP = 'UPDATE' AND OLD.status = 'pending' AND NEW.status = 'accepted' THEN
        SELECT full_name INTO v_member_name FROM public.profiles WHERE id = NEW.recipient_id;
        IF v_leader_id IS NOT NULL THEN
            PERFORM public.create_notification_internal(
                v_leader_id,
                'Invitation Accepted',
                COALESCE(v_member_name, 'A student') || ' accepted the invite and joined "' || COALESCE(v_team_name, 'your team') || '".',
                'team_activity',
                'team',
                NEW.team_id::text,
                NEW.recipient_id,
                v_member_name,
                'team_inv_acc:' || NEW.id::text || ':' || v_leader_id::text
            );
        END IF;
    ELSIF TG_OP = 'UPDATE' AND OLD.status = 'pending' AND NEW.status = 'rejected' THEN
        SELECT full_name INTO v_member_name FROM public.profiles WHERE id = NEW.recipient_id;
        IF v_leader_id IS NOT NULL THEN
            PERFORM public.create_notification_internal(
                v_leader_id,
                'Invitation Declined',
                COALESCE(v_member_name, 'An invited student') || ' declined the invitation to join "' || COALESCE(v_team_name, 'your team') || '".',
                'team_activity',
                'team',
                NEW.team_id::text,
                NEW.recipient_id,
                v_member_name,
                'team_inv_rej:' || NEW.id::text || ':' || v_leader_id::text
            );
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_team_invitations ON public.team_invitations;
CREATE TRIGGER trg_notify_team_invitations
    AFTER INSERT OR UPDATE OF status ON public.team_invitations
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_team_invitations_func();

-- 10c. Guide Requests Trigger Function (Fixed: leader_id, user_id)
CREATE OR REPLACE FUNCTION public.trg_notify_guide_requests_func()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_team_name TEXT;
    v_leader_name TEXT;
    v_faculty_name TEXT;
    v_member RECORD;
BEGIN
    SELECT name INTO v_team_name FROM public.teams WHERE id = NEW.team_id;
    SELECT full_name INTO v_faculty_name FROM public.profiles WHERE id = NEW.faculty_id;
    SELECT full_name INTO v_leader_name FROM public.profiles WHERE id = NEW.leader_id;

    IF TG_OP = 'INSERT' AND NEW.status = 'pending' THEN
        PERFORM public.create_notification_internal(
            NEW.faculty_id,
            'New Guide Request',
            'Team "' || COALESCE(v_team_name, 'Project Team') || '" has requested you as their project guide.',
            'guide_update',
            'guide_request',
            NEW.id::text,
            NEW.leader_id,
            v_leader_name,
            'guide_req_sub:' || NEW.id::text || ':' || NEW.faculty_id::text
        );
    ELSIF TG_OP = 'UPDATE' AND OLD.status = 'pending' AND NEW.status = 'accepted' THEN
        FOR v_member IN SELECT user_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.user_id,
                'Guide Request Accepted',
                'Prof. ' || COALESCE(v_faculty_name, 'Faculty') || ' has accepted your team''s project guide request!',
                'guide_update',
                'team',
                NEW.team_id::text,
                NEW.faculty_id,
                v_faculty_name,
                'guide_req_acc:' || NEW.id::text || ':' || v_member.user_id::text
            );
        END LOOP;
    ELSIF TG_OP = 'UPDATE' AND OLD.status = 'pending' AND NEW.status = 'rejected' THEN
        FOR v_member IN SELECT user_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.user_id,
                'Guide Request Declined',
                'Prof. ' || COALESCE(v_faculty_name, 'Faculty') || ' declined the guide request. Remarks: ' || COALESCE(NEW.rejection_remarks, 'None provided.'),
                'guide_update',
                'guide_request',
                NEW.id::text,
                NEW.faculty_id,
                v_faculty_name,
                'guide_req_rej:' || NEW.id::text || ':' || v_member.user_id::text
            );
        END LOOP;
    ELSIF TG_OP = 'UPDATE' AND OLD.status = 'pending' AND NEW.status = 'cancelled' THEN
        PERFORM public.create_notification_internal(
            NEW.faculty_id,
            'Guide Request Cancelled',
            'Team "' || COALESCE(v_team_name, 'Project Team') || '" cancelled their guide request.',
            'guide_update',
            'guide_request',
            NEW.id::text,
            NULL,
            v_team_name,
            'guide_req_canc:' || NEW.id::text || ':' || NEW.faculty_id::text
        );
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_guide_requests ON public.guide_requests;
CREATE TRIGGER trg_notify_guide_requests
    AFTER INSERT OR UPDATE OF status ON public.guide_requests
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_guide_requests_func();

-- 10d. Meeting Records Trigger Function (Fixed: user_id)
CREATE OR REPLACE FUNCTION public.trg_notify_meeting_records_func()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_faculty_name TEXT;
    v_member RECORD;
BEGIN
    SELECT full_name INTO v_faculty_name FROM public.profiles WHERE id = NEW.faculty_id;

    IF TG_OP = 'INSERT' THEN
        FOR v_member IN SELECT user_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.user_id,
                'New Meeting Record Logged',
                'Prof. ' || COALESCE(v_faculty_name, 'Guide') || ' logged a project guidance meeting on ' || NEW.meeting_date::text || '.',
                'meeting_update',
                'meeting',
                NEW.id::text,
                NEW.faculty_id,
                v_faculty_name,
                'meeting_ins:' || NEW.id::text || ':' || v_member.user_id::text
            );
        END LOOP;
    ELSIF TG_OP = 'UPDATE' THEN
        FOR v_member IN SELECT user_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.user_id,
                'Meeting Record Updated',
                'Meeting record on ' || NEW.meeting_date::text || ' was updated by Prof. ' || COALESCE(v_faculty_name, 'Guide') || '.',
                'meeting_update',
                'meeting',
                NEW.id::text,
                NEW.faculty_id,
                v_faculty_name,
                'meeting_upd:' || NEW.id::text || ':' || v_member.user_id::text || ':' || floor(extract(epoch from now()))::text
            );
        END LOOP;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_meeting_records ON public.meeting_records;
CREATE TRIGGER trg_notify_meeting_records
    AFTER INSERT OR UPDATE ON public.meeting_records
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_meeting_records_func();

-- 10e. Chat Messages Trigger Function (Fixed: user_id)
CREATE OR REPLACE FUNCTION public.trg_notify_chat_messages_func()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_team_id UUID;
    v_sender_name TEXT;
    v_member RECORD;
BEGIN
    SELECT team_id INTO v_team_id FROM public.team_conversations WHERE id = NEW.conversation_id;
    SELECT full_name INTO v_sender_name FROM public.profiles WHERE id = NEW.sender_id;

    IF v_team_id IS NOT NULL THEN
        FOR v_member IN
            SELECT user_id FROM public.team_members
            WHERE team_id = v_team_id AND user_id != NEW.sender_id
        LOOP
            PERFORM public.create_notification_internal(
                v_member.user_id,
                'New Team Message',
                COALESCE(v_sender_name, 'Teammate') || ': ' || substring(NEW.message, 1, 60),
                'chat',
                'chat',
                NEW.conversation_id::text,
                NEW.sender_id,
                v_sender_name,
                'chat_msg:' || NEW.id::text || ':' || v_member.user_id::text
            );
        END LOOP;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_chat_messages ON public.chat_messages;
CREATE TRIGGER trg_notify_chat_messages
    AFTER INSERT ON public.chat_messages
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_chat_messages_func();

-- 10f. Review Schedules Trigger Function (Fixed: user_id)
CREATE OR REPLACE FUNCTION public.trg_notify_review_schedules_func()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_round_name TEXT;
    v_member RECORD;
BEGIN
    SELECT name INTO v_round_name FROM public.review_rounds WHERE id = NEW.review_round_id;

    IF TG_OP = 'INSERT' OR (TG_OP = 'UPDATE' AND (
        OLD.scheduled_date IS DISTINCT FROM NEW.scheduled_date OR
        OLD.start_time IS DISTINCT FROM NEW.start_time OR
        OLD.location IS DISTINCT FROM NEW.location
    )) THEN
        FOR v_member IN SELECT user_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.user_id,
                'Review Session Scheduled',
                COALESCE(v_round_name, 'Review Round') || ' scheduled for ' || NEW.scheduled_date::text || ' at ' || NEW.start_time::text || ' in ' || COALESCE(NEW.location, 'TBD') || '.',
                'review_schedule',
                'review_round',
                NEW.review_round_id::text,
                NULL,
                'Review Committee',
                'rev_sched:' || NEW.id::text || ':' || v_member.user_id::text || ':' || NEW.scheduled_date::text
            );
        END LOOP;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_review_schedules ON public.review_team_schedules;
CREATE TRIGGER trg_notify_review_schedules
    AFTER INSERT OR UPDATE OF scheduled_date, start_time, location ON public.review_team_schedules
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_review_schedules_func();

-- ============================================================================
-- 11. KANBAN BOARD & TASK CARDS RPCS
-- ============================================================================

CREATE TABLE IF NOT EXISTS public.kanban_boards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL UNIQUE REFERENCES public.teams(id) ON DELETE CASCADE,
    title TEXT NOT NULL DEFAULT 'Project Kanban Board',
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE TABLE IF NOT EXISTS public.kanban_columns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    board_id UUID NOT NULL REFERENCES public.kanban_boards(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    status_key TEXT NOT NULL CHECK (status_key IN ('todo', 'in_progress', 'completed')),
    order_index INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_board_status_key UNIQUE (board_id, status_key)
);

ALTER TABLE public.task_cards ADD COLUMN IF NOT EXISTS board_id UUID REFERENCES public.kanban_boards(id) ON DELETE CASCADE;
ALTER TABLE public.task_cards ADD COLUMN IF NOT EXISTS created_by UUID REFERENCES public.profiles(id);

-- 11a. Get Team Members RPC
DROP FUNCTION IF EXISTS public.get_team_members(UUID);
CREATE OR REPLACE FUNCTION public.get_team_members(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_result JSONB;
BEGIN
    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', tm.id,
                'team_id', tm.team_id,
                'user_id', tm.user_id,
                'role', tm.role,
                'full_name', COALESCE(p.full_name, 'Team Member'),
                'email', COALESCE(p.email, ''),
                'avatar_url', p.avatar_url,
                'is_active', tm.is_active
            ) ORDER BY (CASE WHEN tm.role = 'leader' THEN 1 ELSE 2 END), p.full_name ASC
        ),
        '[]'::jsonb
    )
    INTO v_result
    FROM public.team_members tm
    JOIN public.profiles p ON p.id = tm.user_id
    WHERE tm.team_id = p_team_id AND tm.is_active = TRUE;

    RETURN v_result;
END;
$$;

-- 11b. Get Team Kanban Board RPC
DROP FUNCTION IF EXISTS public.get_team_kanban_board(UUID);
CREATE OR REPLACE FUNCTION public.get_team_kanban_board(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_board_id UUID;
    v_board_title TEXT;
    v_team_name TEXT;
    v_result JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Verify caller is active team member OR guide of team/project OR HOD
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
    ) AND NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND guide_id = v_user_id
    ) AND NOT EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = p_team_id AND guide_id = v_user_id
    ) AND NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Unauthorized: User is not associated with this team.';
    END IF;

    SELECT name INTO v_team_name FROM public.teams WHERE id = p_team_id;

    INSERT INTO public.kanban_boards (team_id, title)
    VALUES (p_team_id, COALESCE(v_team_name, 'Project') || ' Kanban Board')
    ON CONFLICT (team_id) DO UPDATE SET updated_at = timezone('utc'::text, now())
    RETURNING id, title INTO v_board_id, v_board_title;

    IF v_board_id IS NULL THEN
        SELECT id, title INTO v_board_id, v_board_title FROM public.kanban_boards WHERE team_id = p_team_id;
    END IF;

    INSERT INTO public.kanban_columns (board_id, name, status_key, order_index)
    VALUES
        (v_board_id, 'To Do', 'todo', 0),
        (v_board_id, 'In Progress', 'in_progress', 1),
        (v_board_id, 'Completed', 'completed', 2)
    ON CONFLICT (board_id, status_key) DO NOTHING;

    SELECT jsonb_build_object(
        'board_id', v_board_id,
        'team_id', p_team_id,
        'board_title', v_board_title,
        'tasks', COALESCE(
            jsonb_agg(
                jsonb_build_object(
                    'id', tc.id,
                    'board_id', COALESCE(tc.board_id, v_board_id),
                    'team_id', tc.team_id,
                    'title', tc.title,
                    'description', COALESCE(tc.description, ''),
                    'status', tc.status,
                    'priority', tc.priority,
                    'assigned_to', tc.assigned_to,
                    'assignee_name', COALESCE(ap.full_name, 'Unassigned'),
                    'assignee_avatar_url', ap.avatar_url,
                    'created_by', tc.created_by,
                    'creator_name', COALESCE(cp.full_name, 'Team Member'),
                    'due_date', CASE WHEN tc.due_date IS NOT NULL THEN to_char(tc.due_date, 'YYYY-MM-DD"T"HH24:MI:SS"Z"') ELSE NULL END,
                    'created_at', to_char(tc.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                    'updated_at', to_char(tc.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
                ) ORDER BY tc.created_at DESC
            ) FILTER (WHERE tc.id IS NOT NULL),
            '[]'::jsonb
        )
    )
    INTO v_result
    FROM public.kanban_boards kb
    LEFT JOIN public.task_cards tc ON (tc.team_id = p_team_id OR tc.board_id = kb.id)
    LEFT JOIN public.profiles ap ON ap.id = tc.assigned_to
    LEFT JOIN public.profiles cp ON cp.id = tc.created_by
    WHERE kb.id = v_board_id
    GROUP BY kb.id, v_board_id, v_board_title;

    RETURN v_result;
END;
$$;

-- 11c. Create Kanban Task RPC
DROP FUNCTION IF EXISTS public.create_kanban_task(UUID, TEXT, TEXT, UUID, TEXT, TIMESTAMPTZ, TEXT);
CREATE OR REPLACE FUNCTION public.create_kanban_task(
    p_team_id UUID,
    p_title TEXT,
    p_description TEXT DEFAULT NULL,
    p_assigned_to UUID DEFAULT NULL,
    p_priority TEXT DEFAULT 'medium',
    p_due_date TIMESTAMPTZ DEFAULT NULL,
    p_status TEXT DEFAULT 'todo'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_board_id UUID;
    v_task_id UUID;
    v_trimmed_title TEXT := trim(p_title);
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_assignee_name TEXT;
    v_assignee_avatar TEXT;
    v_creator_name TEXT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    IF length(v_trimmed_title) = 0 THEN
        RAISE EXCEPTION 'Task title cannot be empty.';
    END IF;

    -- Verify caller is associated with this team
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
    ) AND NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND guide_id = v_user_id
    ) AND NOT EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = p_team_id AND guide_id = v_user_id
    ) AND NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Unauthorized: User is not associated with this team.';
    END IF;

    SELECT id INTO v_board_id FROM public.kanban_boards WHERE team_id = p_team_id;
    IF v_board_id IS NULL THEN
        INSERT INTO public.kanban_boards (team_id, title)
        VALUES (p_team_id, 'Project Kanban Board')
        ON CONFLICT (team_id) DO NOTHING;

        SELECT id INTO v_board_id FROM public.kanban_boards WHERE team_id = p_team_id;
    END IF;

    SELECT full_name INTO v_creator_name FROM public.profiles WHERE id = v_user_id;

    IF p_assigned_to IS NOT NULL THEN
        SELECT full_name, avatar_url INTO v_assignee_name, v_assignee_avatar
        FROM public.profiles WHERE id = p_assigned_to;
    END IF;

    INSERT INTO public.task_cards (
        board_id,
        team_id,
        title,
        description,
        status,
        priority,
        assigned_to,
        created_by,
        due_date,
        created_at,
        updated_at
    )
    VALUES (
        v_board_id,
        p_team_id,
        v_trimmed_title,
        trim(p_description),
        COALESCE(p_status, 'todo'),
        COALESCE(p_priority, 'medium'),
        p_assigned_to,
        v_user_id,
        p_due_date,
        v_now,
        v_now
    )
    RETURNING id INTO v_task_id;

    RETURN jsonb_build_object(
        'id', v_task_id,
        'board_id', v_board_id,
        'team_id', p_team_id,
        'title', v_trimmed_title,
        'description', trim(p_description),
        'status', COALESCE(p_status, 'todo'),
        'priority', COALESCE(p_priority, 'medium'),
        'assigned_to', p_assigned_to,
        'assignee_name', v_assignee_name,
        'assignee_avatar_url', v_assignee_avatar,
        'created_by', v_user_id,
        'creator_name', COALESCE(v_creator_name, 'Team Member'),
        'due_date', CASE WHEN p_due_date IS NOT NULL THEN to_char(p_due_date, 'YYYY-MM-DD"T"HH24:MI:SS"Z"') ELSE NULL END,
        'created_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- 11d. Update Kanban Task RPC
DROP FUNCTION IF EXISTS public.update_kanban_task(UUID, TEXT, TEXT, UUID, TEXT, TIMESTAMPTZ, TEXT);
CREATE OR REPLACE FUNCTION public.update_kanban_task(
    p_task_id UUID,
    p_title TEXT,
    p_description TEXT DEFAULT NULL,
    p_assigned_to UUID DEFAULT NULL,
    p_priority TEXT DEFAULT 'medium',
    p_due_date TIMESTAMPTZ DEFAULT NULL,
    p_status TEXT DEFAULT 'todo'
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_task public.task_cards%ROWTYPE;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_assignee_name TEXT;
    v_assignee_avatar TEXT;
    v_creator_name TEXT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT * INTO v_task FROM public.task_cards WHERE id = p_task_id;
    IF v_task.id IS NULL THEN
        RAISE EXCEPTION 'Task not found';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = v_task.team_id AND user_id = v_user_id AND is_active = TRUE
    ) AND NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = v_task.team_id AND guide_id = v_user_id
    ) AND NOT EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = v_task.team_id AND guide_id = v_user_id
    ) AND NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Unauthorized: User is not associated with this team.';
    END IF;

    IF p_assigned_to IS NOT NULL THEN
        SELECT full_name, avatar_url INTO v_assignee_name, v_assignee_avatar
        FROM public.profiles WHERE id = p_assigned_to;
    END IF;

    SELECT full_name INTO v_creator_name FROM public.profiles WHERE id = v_task.created_by;

    UPDATE public.task_cards
    SET title = trim(p_title),
        description = trim(p_description),
        assigned_to = p_assigned_to,
        priority = COALESCE(p_priority, v_task.priority),
        due_date = p_due_date,
        status = COALESCE(p_status, v_task.status),
        updated_at = v_now
    WHERE id = p_task_id;

    RETURN jsonb_build_object(
        'id', p_task_id,
        'board_id', v_task.board_id,
        'team_id', v_task.team_id,
        'title', trim(p_title),
        'description', trim(p_description),
        'status', COALESCE(p_status, v_task.status),
        'priority', COALESCE(p_priority, v_task.priority),
        'assigned_to', p_assigned_to,
        'assignee_name', v_assignee_name,
        'assignee_avatar_url', v_assignee_avatar,
        'created_by', v_task.created_by,
        'creator_name', COALESCE(v_creator_name, 'Team Member'),
        'due_date', CASE WHEN p_due_date IS NOT NULL THEN to_char(p_due_date, 'YYYY-MM-DD"T"HH24:MI:SS"Z"') ELSE NULL END,
        'created_at', to_char(v_task.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- 11e. Update Task Status RPC
DROP FUNCTION IF EXISTS public.update_task_status(UUID, TEXT);
CREATE OR REPLACE FUNCTION public.update_task_status(
    p_task_id UUID,
    p_status TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_task public.task_cards%ROWTYPE;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT * INTO v_task FROM public.task_cards WHERE id = p_task_id;
    IF v_task.id IS NULL THEN
        RAISE EXCEPTION 'Task not found';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = v_task.team_id AND user_id = v_user_id AND is_active = TRUE
    ) AND NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = v_task.team_id AND guide_id = v_user_id
    ) AND NOT EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = v_task.team_id AND guide_id = v_user_id
    ) AND NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Unauthorized: User is not associated with this team.';
    END IF;

    UPDATE public.task_cards
    SET status = p_status,
        updated_at = v_now
    WHERE id = p_task_id;

    RETURN jsonb_build_object(
        'id', v_task.id,
        'board_id', v_task.board_id,
        'team_id', v_task.team_id,
        'title', v_task.title,
        'description', v_task.description,
        'status', p_status,
        'priority', v_task.priority,
        'assigned_to', v_task.assigned_to,
        'created_by', v_task.created_by,
        'due_date', CASE WHEN v_task.due_date IS NOT NULL THEN to_char(v_task.due_date, 'YYYY-MM-DD"T"HH24:MI:SS"Z"') ELSE NULL END,
        'created_at', to_char(v_task.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- 11f. Delete Kanban Task RPC
DROP FUNCTION IF EXISTS public.delete_kanban_task(UUID);
CREATE OR REPLACE FUNCTION public.delete_kanban_task(p_task_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_task public.task_cards%ROWTYPE;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT * INTO v_task FROM public.task_cards WHERE id = p_task_id;
    IF v_task.id IS NULL THEN
        RAISE EXCEPTION 'Task not found';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = v_task.team_id AND user_id = v_user_id AND is_active = TRUE
    ) AND NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = v_task.team_id AND guide_id = v_user_id
    ) AND NOT EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = v_task.team_id AND guide_id = v_user_id
    ) AND NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Unauthorized: User is not associated with this team.';
    END IF;

    DELETE FROM public.task_cards WHERE id = p_task_id;

    RETURN jsonb_build_object('success', TRUE);
END;
$$;

-- ----------------------------------------------------------------------------
-- 9. GRANT PERMISSIONS
-- ----------------------------------------------------------------------------
GRANT USAGE ON SCHEMA public TO anon, authenticated, service_role;
GRANT ALL ON ALL TABLES IN SCHEMA public TO authenticated, service_role;
GRANT ALL ON ALL SEQUENCES IN SCHEMA public TO authenticated, service_role;
GRANT EXECUTE ON ALL FUNCTIONS IN SCHEMA public TO authenticated, service_role, anon;

-- ============================================================================
-- END OF ALL_SQL_QUERIES_COMPLETE.sql
-- ============================================================================
-- ============================================================================