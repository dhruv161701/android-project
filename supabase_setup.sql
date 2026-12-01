-- ============================================================================
-- PROJAM — COMPLETE CONSOLIDATED DATABASE INITIALIZATION SCRIPT (BATCHES 1, 2, 3, 4 & 5)
-- ============================================================================
-- Run this complete script in the Supabase Dashboard:
-- Supabase Dashboard -> SQL Editor -> New Query -> Run
--
-- This script contains:
-- 1. Base Auth & User Profile initialization (Profiles, Roles, Triggers).
-- 2. Role Transition Integrity (Student locked to Student; HOD locked to HOD).
-- 3. Core Tables: Teams, Team Members, Projects.
-- 4. Batch 3 Table: Team Invitations with unique pending constraint.
-- 5. Batch 4 Tables: Team Conversations, Chat Messages, Chat Read Receipts.
-- 6. Batch 5 Tables: Kanban Boards, Kanban Columns, Task Cards.
-- 7. Row Level Security (RLS) policies for all tables.
-- 8. Atomic RPC Functions:
--    - create_team_and_project
--    - get_my_team_details
--    - search_eligible_students
--    - send_team_invitation
--    - get_my_received_invitations
--    - get_team_invitations
--    - accept_team_invitation
--    - reject_team_invitation
--    - remove_team_member
--    - leave_team
--    - get_team_conversation
--    - get_team_messages
--    - send_chat_message
--    - delete_chat_message
--    - mark_chat_messages_read
--    - get_team_kanban_board
--    - create_kanban_task
--    - update_kanban_task
--    - update_kanban_task_status
--    - delete_kanban_task
-- 9. Realtime Publication configuration (supabase_realtime).
-- 9. Grants and Permissions.
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. DROP OLD / BROKEN TRIGGERS AND FUNCTIONS
-- ----------------------------------------------------------------------------
DROP TRIGGER IF EXISTS on_auth_user_created ON auth.users;
DROP TRIGGER IF EXISTS on_user_created ON auth.users;
DROP FUNCTION IF EXISTS public.handle_new_user() CASCADE;

-- ----------------------------------------------------------------------------
-- 2. CREATE ROLE ENUM
-- ----------------------------------------------------------------------------
DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_type WHERE typname = 'user_role') THEN
        CREATE TYPE public.user_role AS ENUM (
            'student',
            'guide_faculty',
            'review_panel',
            'hod'
        );
    END IF;
END $$;

-- ----------------------------------------------------------------------------
-- 3. CREATE PROFILES TABLE
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.profiles (
    id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
    email TEXT NOT NULL,
    full_name TEXT,
    avatar_url TEXT,
    department TEXT,
    role public.user_role NOT NULL DEFAULT 'student',
    is_confirmed BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS department TEXT;

CREATE INDEX IF NOT EXISTS idx_profiles_email ON public.profiles(email);
CREATE INDEX IF NOT EXISTS idx_profiles_role ON public.profiles(role);

ALTER TABLE public.profiles ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users can view own profile" ON public.profiles;
DROP POLICY IF EXISTS "Users can update own profile" ON public.profiles;
DROP POLICY IF EXISTS "Users can insert own profile" ON public.profiles;
DROP POLICY IF EXISTS "Members can view teammate profiles" ON public.profiles;
DROP POLICY IF EXISTS "Students can view other student profiles for team search" ON public.profiles;

CREATE POLICY "Users can view own profile"
    ON public.profiles
    FOR SELECT
    USING (auth.uid() = id);

CREATE POLICY "Users can update own profile"
    ON public.profiles
    FOR UPDATE
    USING (auth.uid() = id)
    WITH CHECK (auth.uid() = id);

CREATE POLICY "Users can insert own profile"
    ON public.profiles
    FOR INSERT
    WITH CHECK (auth.uid() = id);

-- Allow authenticated students to view student profiles for team search & teammate views
CREATE POLICY "Students can view other student profiles for team search"
    ON public.profiles
    FOR SELECT
    USING (role = 'student');

-- ----------------------------------------------------------------------------
-- 4. ROLE TRANSITION INTEGRITY TRIGGER
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.check_profile_role_transition()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.role = NEW.role THEN
        RETURN NEW;
    END IF;

    -- Only block transition if account was already confirmed as a student
    IF OLD.role = 'student' AND NEW.role <> 'student' AND OLD.is_confirmed = TRUE THEN
        -- Allow university faculty domain emails
        IF NEW.email NOT LIKE '%@marwadiuniversity.ac.in' AND NEW.email NOT LIKE '%@marwadieducation.edu.in' THEN
            RAISE EXCEPTION 'A confirmed student account cannot switch to faculty or HOD.';
        END IF;
    END IF;

    IF OLD.role = 'hod' AND NEW.role <> 'hod' AND OLD.is_confirmed = TRUE THEN
        RAISE EXCEPTION 'A confirmed HOD account cannot switch to student or faculty.';
    END IF;

    IF OLD.role IN ('faculty', 'guide_faculty', 'review_panel') AND NEW.role NOT IN ('faculty', 'guide_faculty', 'review_panel') AND OLD.is_confirmed = TRUE THEN
        RAISE EXCEPTION 'A confirmed faculty account cannot switch to student or HOD.';
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trigger_check_role_transition ON public.profiles;
CREATE TRIGGER trigger_check_role_transition
    BEFORE UPDATE OF role ON public.profiles
    FOR EACH ROW
    EXECUTE FUNCTION public.check_profile_role_transition();

-- RPC for development & onboarding to set user's initial role
CREATE OR REPLACE FUNCTION public.set_my_role(p_role TEXT)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_clean_role TEXT := lower(trim(p_role));
    v_current_role TEXT;
    v_is_confirmed BOOLEAN;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF v_clean_role NOT IN ('student', 'faculty', 'hod') THEN
        RAISE EXCEPTION 'Invalid role specified.';
    END IF;

    SELECT role, COALESCE(is_confirmed, false)
    INTO v_current_role, v_is_confirmed
    FROM public.profiles
    WHERE id = v_user_id;

    -- If already confirmed as student, cannot switch to faculty or HOD
    IF v_is_confirmed AND v_current_role = 'student' AND v_clean_role <> 'student' THEN
        RAISE EXCEPTION 'A confirmed student account cannot switch to faculty or HOD.';
    END IF;

    UPDATE public.profiles
    SET role = v_clean_role,
        is_confirmed = true,
        updated_at = timezone('utc'::text, now())
    WHERE id = v_user_id;

    IF v_clean_role = 'faculty' THEN
        INSERT INTO public.faculty_profiles (id, department, designation, cabin_location, max_teams, is_eligible)
        VALUES (
            v_user_id,
            COALESCE((SELECT department FROM public.profiles WHERE id = v_user_id), 'Computer Engineering'),
            'Assistant Professor',
            'Staff Room 302',
            3,
            true
        )
        ON CONFLICT (id) DO UPDATE
        SET is_eligible = true,
            updated_at = timezone('utc'::text, now());
    END IF;

    RETURN jsonb_build_object('success', true, 'role', v_clean_role);
END;
$$;

GRANT EXECUTE ON FUNCTION public.set_my_role(TEXT) TO authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 5. SAFE 'handle_new_user' TRIGGER FUNCTION
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    extracted_name TEXT;
    extracted_avatar TEXT;
    assigned_role TEXT;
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

    IF NEW.email LIKE '%@marwadieducation.edu.in' OR NEW.email LIKE '%@marwadiuniversity.ac.in' THEN
        assigned_role := 'faculty';
    ELSE
        assigned_role := 'student';
    END IF;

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
        assigned_role,
        FALSE
    )
    ON CONFLICT (id) DO UPDATE
    SET
        email = EXCLUDED.email,
        full_name = COALESCE(EXCLUDED.full_name, public.profiles.full_name),
        avatar_url = COALESCE(EXCLUDED.avatar_url, public.profiles.avatar_url),
        updated_at = timezone('utc'::text, now());

    RETURN NEW;
EXCEPTION
    WHEN OTHERS THEN
        RAISE WARNING 'handle_new_user error for user %: %', NEW.id, SQLERRM;
        RETURN NEW;
END;
$$;

CREATE TRIGGER on_auth_user_created
    AFTER INSERT ON auth.users
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_new_user();

-- ----------------------------------------------------------------------------
-- 6. TEAMS, TEAM_MEMBERS, PROJECTS
-- ----------------------------------------------------------------------------

-- Table: Teams
CREATE TABLE IF NOT EXISTS public.teams (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name TEXT NOT NULL,
    leader_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_teams_leader ON public.teams(leader_id);

-- Table: Team Members
CREATE TABLE IF NOT EXISTS public.team_members (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    role TEXT NOT NULL DEFAULT 'member' CHECK (role IN ('leader', 'member')),
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_team_members_team ON public.team_members(team_id);
CREATE INDEX IF NOT EXISTS idx_team_members_user ON public.team_members(user_id);

-- CRITICAL RULE: A student can belong to only ONE active team at a time
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_active_user_team
    ON public.team_members(user_id)
    WHERE is_active = TRUE;

-- Table: Projects
CREATE TABLE IF NOT EXISTS public.projects (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL UNIQUE REFERENCES public.teams(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    description TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'proposed' CHECK (status IN ('proposed', 'approved', 'in_progress', 'completed', 'rejected')),
    guide_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    progress_percentage INTEGER NOT NULL DEFAULT 0 CHECK (progress_percentage >= 0 AND progress_percentage <= 100),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_projects_team ON public.projects(team_id);
CREATE INDEX IF NOT EXISTS idx_projects_guide ON public.projects(guide_id);

-- ----------------------------------------------------------------------------
-- 7. BATCH 3 TABLE: TEAM_INVITATIONS
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.team_invitations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    recipient_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'rejected', 'expired')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_invitations_recipient ON public.team_invitations(recipient_id);
CREATE INDEX IF NOT EXISTS idx_invitations_team ON public.team_invitations(team_id);
CREATE INDEX IF NOT EXISTS idx_invitations_sender ON public.team_invitations(sender_id);
CREATE INDEX IF NOT EXISTS idx_invitations_status ON public.team_invitations(status);

-- CRITICAL BUSINESS CONSTRAINT: One pending invitation per student per team
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_pending_invitation
    ON public.team_invitations(team_id, recipient_id)
    WHERE status = 'pending';

-- Enable RLS on all tables
ALTER TABLE public.teams ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.team_members ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.projects ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.team_invitations ENABLE ROW LEVEL SECURITY;

-- ----------------------------------------------------------------------------
-- 8. ROW LEVEL SECURITY POLICIES
-- ----------------------------------------------------------------------------

-- Teams policies
DROP POLICY IF EXISTS "Members can view own team" ON public.teams;
CREATE POLICY "Members can view own team"
    ON public.teams
    FOR SELECT
    USING (
        leader_id = auth.uid() OR
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = teams.id AND tm.user_id = auth.uid() AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Authenticated users can create team" ON public.teams;
CREATE POLICY "Authenticated users can create team"
    ON public.teams
    FOR INSERT
    WITH CHECK (leader_id = auth.uid());

DROP POLICY IF EXISTS "Leader can update team" ON public.teams;
CREATE POLICY "Leader can update team"
    ON public.teams
    FOR UPDATE
    USING (leader_id = auth.uid())
    WITH CHECK (leader_id = auth.uid());

-- Team Members policies
DROP POLICY IF EXISTS "Members can view teammates" ON public.team_members;
CREATE POLICY "Members can view teammates"
    ON public.team_members
    FOR SELECT
    USING (
        user_id = auth.uid() OR
        team_id IN (
            SELECT tm.team_id FROM public.team_members tm
            WHERE tm.user_id = auth.uid() AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Leader can insert team members" ON public.team_members;
CREATE POLICY "Leader can insert team members"
    ON public.team_members
    FOR INSERT
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.teams t
            WHERE t.id = team_members.team_id AND t.leader_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "Leader or member can update membership" ON public.team_members;
CREATE POLICY "Leader or member can update membership"
    ON public.team_members
    FOR UPDATE
    USING (
        user_id = auth.uid() OR
        EXISTS (
            SELECT 1 FROM public.teams t
            WHERE t.id = team_members.team_id AND t.leader_id = auth.uid()
        )
    );

-- Projects policies
DROP POLICY IF EXISTS "Team members can view their project" ON public.projects;
CREATE POLICY "Team members can view their project"
    ON public.projects
    FOR SELECT
    USING (
        team_id IN (
            SELECT tm.team_id FROM public.team_members tm
            WHERE tm.user_id = auth.uid() AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Leader can update project" ON public.projects;
CREATE POLICY "Leader can update project"
    ON public.projects
    FOR UPDATE
    USING (
        EXISTS (
            SELECT 1 FROM public.teams t
            WHERE t.id = projects.team_id AND t.leader_id = auth.uid()
        )
    );

-- Team Invitations policies
DROP POLICY IF EXISTS "Users can view relevant invitations" ON public.team_invitations;
CREATE POLICY "Users can view relevant invitations"
    ON public.team_invitations
    FOR SELECT
    USING (
        recipient_id = auth.uid() OR
        sender_id = auth.uid() OR
        team_id IN (
            SELECT tm.team_id FROM public.team_members tm
            WHERE tm.user_id = auth.uid() AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Leaders can insert invitations" ON public.team_invitations;
CREATE POLICY "Leaders can insert invitations"
    ON public.team_invitations
    FOR INSERT
    WITH CHECK (
        sender_id = auth.uid() AND
        EXISTS (
            SELECT 1 FROM public.teams t
            WHERE t.id = team_id AND t.leader_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "Recipients and leaders can update invitations" ON public.team_invitations;
CREATE POLICY "Recipients and leaders can update invitations"
    ON public.team_invitations
    FOR UPDATE
    USING (
        recipient_id = auth.uid() OR sender_id = auth.uid()
    );

-- ----------------------------------------------------------------------------
-- 9. ATOMIC RPC FUNCTIONS (SECURITY DEFINER)
-- ----------------------------------------------------------------------------

-- RPC: create_team_and_project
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
    v_user_id UUID;
    v_user_role public.user_role;
    v_team_id UUID;
    v_project_id UUID;
    v_member_id UUID;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_result JSONB;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT role INTO v_user_role FROM public.profiles WHERE id = v_user_id;
    IF v_user_role IS NOT NULL AND v_user_role <> 'student' THEN
        RAISE EXCEPTION 'Only students can create a team.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM public.team_members
        WHERE user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'User already belongs to an active team.';
    END IF;

    INSERT INTO public.teams (name, leader_id, created_at, updated_at)
    VALUES (p_team_name, v_user_id, v_now, v_now)
    RETURNING id INTO v_team_id;

    INSERT INTO public.team_members (team_id, user_id, role, is_active, created_at)
    VALUES (v_team_id, v_user_id, 'leader', TRUE, v_now)
    RETURNING id INTO v_member_id;

    INSERT INTO public.projects (team_id, title, description, status, progress_percentage, created_at, updated_at)
    VALUES (v_team_id, p_project_title, p_project_description, 'proposed', 0, v_now, v_now)
    RETURNING id INTO v_project_id;

    SELECT jsonb_build_object(
        'team', jsonb_build_object(
            'id', t.id,
            'name', t.name,
            'leader_id', t.leader_id,
            'created_at', to_char(t.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(t.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ),
        'project', jsonb_build_object(
            'id', p.id,
            'team_id', p.team_id,
            'title', p.title,
            'description', p.description,
            'status', p.status,
            'guide_id', p.guide_id,
            'guide_name', NULL,
            'progress_percentage', p.progress_percentage,
            'created_at', to_char(p.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(p.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ),
        'members', jsonb_build_array(
            jsonb_build_object(
                'id', tm.id,
                'team_id', tm.team_id,
                'user_id', tm.user_id,
                'role', tm.role,
                'full_name', COALESCE(pr.full_name, 'Student Leader'),
                'email', pr.email,
                'avatar_url', pr.avatar_url,
                'is_active', tm.is_active,
                'created_at', to_char(tm.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
            )
        ),
        'is_leader', TRUE,
        'invitations', '[]'::jsonb
    )
    INTO v_result
    FROM public.teams t
    JOIN public.projects p ON p.team_id = t.id
    JOIN public.team_members tm ON tm.id = v_member_id
    JOIN public.profiles pr ON pr.id = tm.user_id
    WHERE t.id = v_team_id;

    RETURN v_result;
END;
$$;

-- RPC: get_my_team_details
CREATE OR REPLACE FUNCTION public.get_my_team_details()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID;
    v_team_id UUID;
    v_is_leader BOOLEAN;
    v_result JSONB;
BEGIN
    v_user_id := auth.uid();
    IF v_user_id IS NULL THEN
        RETURN NULL;
    END IF;

    SELECT tm.team_id, (tm.role = 'leader')
    INTO v_team_id, v_is_leader
    FROM public.team_members tm
    WHERE tm.user_id = v_user_id AND tm.is_active = TRUE
    LIMIT 1;

    IF v_team_id IS NULL THEN
        RETURN NULL;
    END IF;

    SELECT jsonb_build_object(
        'team', jsonb_build_object(
            'id', t.id,
            'name', t.name,
            'leader_id', t.leader_id,
            'created_at', to_char(t.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(t.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ),
        'project', jsonb_build_object(
            'id', p.id,
            'team_id', p.team_id,
            'title', p.title,
            'description', p.description,
            'status', p.status,
            'guide_id', p.guide_id,
            'guide_name', gp.full_name,
            'progress_percentage', p.progress_percentage,
            'created_at', to_char(p.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(p.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ),
        'members', (
            SELECT COALESCE(
                jsonb_agg(
                    jsonb_build_object(
                        'id', m.id,
                        'team_id', m.team_id,
                        'user_id', m.user_id,
                        'role', m.role,
                        'full_name', COALESCE(mp.full_name, 'Team Member'),
                        'email', mp.email,
                        'avatar_url', mp.avatar_url,
                        'is_active', m.is_active,
                        'created_at', to_char(m.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
                    ) ORDER BY (m.role = 'leader') DESC, m.created_at ASC
                ),
                '[]'::jsonb
            )
            FROM public.team_members m
            JOIN public.profiles mp ON mp.id = m.user_id
            WHERE m.team_id = t.id AND m.is_active = TRUE
        ),
        'is_leader', v_is_leader,
        'invitations', (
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
                        'recipient_name', rp.full_name,
                        'recipient_email', rp.email,
                        'status', ti.status,
                        'created_at', to_char(ti.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                        'updated_at', to_char(ti.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
                    ) ORDER BY ti.created_at DESC
                ),
                '[]'::jsonb
            )
            FROM public.team_invitations ti
            JOIN public.profiles sp ON sp.id = ti.sender_id
            JOIN public.profiles rp ON rp.id = ti.recipient_id
            WHERE ti.team_id = t.id
        )
    )
    INTO v_result
    FROM public.teams t
    LEFT JOIN public.projects p ON p.team_id = t.id
    LEFT JOIN public.profiles gp ON gp.id = p.guide_id
    WHERE t.id = v_team_id;

    RETURN v_result;
END;
$$;

-- RPC: search_eligible_students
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
    WHERE p.role = 'student'
      AND p.id <> v_user_id
      AND (
          p.full_name ILIKE '%' || p_query || '%' OR
          p.email ILIKE '%' || p_query || '%'
      )
    LIMIT 20;

    RETURN v_result;
END;
$$;

-- RPC: send_team_invitation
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
    v_recipient_role public.user_role;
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

    -- Verify authenticated user is active leader of team
    IF NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND leader_id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Only the team leader can send invitations.';
    END IF;

    -- Verify recipient is student
    SELECT role, full_name, email INTO v_recipient_role, v_recipient_name, v_recipient_email
    FROM public.profiles WHERE id = p_recipient_id;

    IF v_recipient_role IS NULL OR v_recipient_role <> 'student' THEN
        RAISE EXCEPTION 'Only students can be invited to a project team.';
    END IF;

    -- Verify recipient is not already in an active team
    IF EXISTS (
        SELECT 1 FROM public.team_members
        WHERE user_id = p_recipient_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Student already belongs to an active team.';
    END IF;

    -- Verify no pending invitation exists for this team and recipient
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

-- RPC: get_my_received_invitations
CREATE OR REPLACE FUNCTION public.get_my_received_invitations()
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
        RETURN '[]'::jsonb;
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
                'recipient_name', rp.full_name,
                'recipient_email', rp.email,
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
    JOIN public.profiles sp ON sp.id = ti.sender_id
    JOIN public.profiles rp ON rp.id = ti.recipient_id
    WHERE ti.recipient_id = v_user_id;

    RETURN v_result;
END;
$$;

-- RPC: get_team_invitations
CREATE OR REPLACE FUNCTION public.get_team_invitations(p_team_id UUID)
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
        RETURN '[]'::jsonb;
    END IF;

    -- Verify user is member of this team
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
    ) AND NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND leader_id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Unauthorized to view team invitations.';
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
                'recipient_name', rp.full_name,
                'recipient_email', rp.email,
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
    JOIN public.profiles sp ON sp.id = ti.sender_id
    JOIN public.profiles rp ON rp.id = ti.recipient_id
    WHERE ti.team_id = p_team_id;

    RETURN v_result;
END;
$$;

-- RPC: accept_team_invitation
CREATE OR REPLACE FUNCTION public.accept_team_invitation(p_invitation_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_inv RECORD;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Lock invitation row to prevent race conditions
    SELECT * INTO v_inv
    FROM public.team_invitations
    WHERE id = p_invitation_id
    FOR UPDATE;

    IF v_inv.id IS NULL THEN
        RAISE EXCEPTION 'Invitation not found.';
    END IF;

    IF v_inv.recipient_id <> v_user_id THEN
        RAISE EXCEPTION 'Unauthorized: You are not the recipient of this invitation.';
    END IF;

    IF v_inv.status <> 'pending' THEN
        RAISE EXCEPTION 'Invitation is no longer pending (current status: %)', v_inv.status;
    END IF;

    -- Verify user does not already belong to an active team
    IF EXISTS (
        SELECT 1 FROM public.team_members
        WHERE user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'User already belongs to an active team.';
    END IF;

    -- Add to team members
    INSERT INTO public.team_members (team_id, user_id, role, is_active, created_at)
    VALUES (v_inv.team_id, v_user_id, 'member', TRUE, timezone('utc'::text, now()));

    -- Update invitation status
    UPDATE public.team_invitations
    SET status = 'accepted', updated_at = timezone('utc'::text, now())
    WHERE id = p_invitation_id;

    -- Expire any other pending invitations for this recipient
    UPDATE public.team_invitations
    SET status = 'expired', updated_at = timezone('utc'::text, now())
    WHERE recipient_id = v_user_id AND id <> p_invitation_id AND status = 'pending';

    RETURN public.get_my_team_details();
END;
$$;

-- RPC: reject_team_invitation
CREATE OR REPLACE FUNCTION public.reject_team_invitation(p_invitation_id UUID)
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

    UPDATE public.team_invitations
    SET status = 'rejected', updated_at = timezone('utc'::text, now())
    WHERE id = p_invitation_id AND recipient_id = v_user_id AND status = 'pending';

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Invitation not found or not in pending status.';
    END IF;
END;
$$;

-- RPC: remove_team_member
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
    SET is_active = FALSE
    WHERE team_id = p_team_id AND user_id = p_member_user_id AND is_active = TRUE;

    RETURN public.get_my_team_details();
END;
$$;

-- RPC: leave_team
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
    SET is_active = FALSE
    WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Active membership not found.';
    END IF;
END;
$$;

-- ----------------------------------------------------------------------------
-- ----------------------------------------------------------------------------
-- 10. BATCH 4 TABLES: TEAM CONVERSATIONS, CHAT MESSAGES, CHAT READ RECEIPTS
-- ----------------------------------------------------------------------------

-- Table: team_conversations
CREATE TABLE IF NOT EXISTS public.team_conversations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL UNIQUE REFERENCES public.teams(id) ON DELETE CASCADE,
    last_message_text TEXT,
    last_message_sender_id UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    last_message_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_conversations_team ON public.team_conversations(team_id);

-- Backfill conversations for any existing teams
INSERT INTO public.team_conversations (team_id)
SELECT id FROM public.teams
ON CONFLICT (team_id) DO NOTHING;

-- Table: chat_messages
CREATE TABLE IF NOT EXISTS public.chat_messages (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES public.team_conversations(id) ON DELETE CASCADE,
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    sender_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    message_text TEXT NOT NULL,
    is_deleted BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_chat_messages_team ON public.chat_messages(team_id);
CREATE INDEX IF NOT EXISTS idx_chat_messages_conv_created ON public.chat_messages(conversation_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_chat_messages_sender ON public.chat_messages(sender_id);

-- Table: chat_read_receipts
CREATE TABLE IF NOT EXISTS public.chat_read_receipts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    conversation_id UUID NOT NULL REFERENCES public.team_conversations(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    last_read_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_user_conversation_read UNIQUE (conversation_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_chat_read_receipts_user ON public.chat_read_receipts(user_id);
CREATE INDEX IF NOT EXISTS idx_chat_read_receipts_conv ON public.chat_read_receipts(conversation_id);

-- Auto-create conversation trigger for newly created teams
CREATE OR REPLACE FUNCTION public.handle_new_team_conversation()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    INSERT INTO public.team_conversations (team_id)
    VALUES (NEW.id)
    ON CONFLICT (team_id) DO NOTHING;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_team_created_conversation ON public.teams;
CREATE TRIGGER on_team_created_conversation
    AFTER INSERT ON public.teams
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_new_team_conversation();

-- ----------------------------------------------------------------------------
-- 11. BATCH 4 ROW LEVEL SECURITY (RLS) POLICIES
-- ----------------------------------------------------------------------------
ALTER TABLE public.team_conversations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.chat_messages ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.chat_read_receipts ENABLE ROW LEVEL SECURITY;

-- Team Conversations policies
DROP POLICY IF EXISTS "Active team members can view conversation" ON public.team_conversations;
CREATE POLICY "Active team members can view conversation"
    ON public.team_conversations
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = team_conversations.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Active team members can update conversation" ON public.team_conversations;
CREATE POLICY "Active team members can update conversation"
    ON public.team_conversations
    FOR UPDATE
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = team_conversations.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

-- Chat Messages policies
DROP POLICY IF EXISTS "Active team members can view chat messages" ON public.chat_messages;
CREATE POLICY "Active team members can view chat messages"
    ON public.chat_messages
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = chat_messages.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Active team members can insert own chat messages" ON public.chat_messages;
CREATE POLICY "Active team members can insert own chat messages"
    ON public.chat_messages
    FOR INSERT
    WITH CHECK (
        sender_id = auth.uid() AND
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = chat_messages.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Senders can update own chat messages" ON public.chat_messages;
CREATE POLICY "Senders can update own chat messages"
    ON public.chat_messages
    FOR UPDATE
    USING (
        sender_id = auth.uid() AND
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = chat_messages.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Senders can delete own chat messages" ON public.chat_messages;
CREATE POLICY "Senders can delete own chat messages"
    ON public.chat_messages
    FOR DELETE
    USING (
        sender_id = auth.uid() AND
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = chat_messages.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

-- Chat Read Receipts policies
DROP POLICY IF EXISTS "Users can view own read receipts" ON public.chat_read_receipts;
CREATE POLICY "Users can view own read receipts"
    ON public.chat_read_receipts
    FOR SELECT
    USING (user_id = auth.uid());

DROP POLICY IF EXISTS "Users can insert own read receipts" ON public.chat_read_receipts;
CREATE POLICY "Users can insert own read receipts"
    ON public.chat_read_receipts
    FOR INSERT
    WITH CHECK (user_id = auth.uid());

DROP POLICY IF EXISTS "Users can update own read receipts" ON public.chat_read_receipts;
CREATE POLICY "Users can update own read receipts"
    ON public.chat_read_receipts
    FOR UPDATE
    USING (user_id = auth.uid());

-- ----------------------------------------------------------------------------
-- 12. BATCH 4 RPC FUNCTIONS (SECURITY DEFINER)
-- ----------------------------------------------------------------------------

-- RPC: get_team_conversation
CREATE OR REPLACE FUNCTION public.get_team_conversation(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_team_name TEXT;
    v_member_count INT;
    v_conv_id UUID;
    v_last_text TEXT;
    v_last_sender_name TEXT;
    v_last_at TIMESTAMPTZ;
    v_last_read_at TIMESTAMPTZ;
    v_unread_count INT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Verify user is active member of this team
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is not an active member of this team.';
    END IF;

    -- Ensure conversation exists for team
    INSERT INTO public.team_conversations (team_id)
    VALUES (p_team_id)
    ON CONFLICT (team_id) DO NOTHING;

    SELECT id, last_message_text, last_message_at
    INTO v_conv_id, v_last_text, v_last_at
    FROM public.team_conversations
    WHERE team_id = p_team_id;

    SELECT name INTO v_team_name FROM public.teams WHERE id = p_team_id;

    SELECT COUNT(*) INTO v_member_count
    FROM public.team_members
    WHERE team_id = p_team_id AND is_active = TRUE;

    -- Get sender name of last message if present
    IF v_conv_id IS NOT NULL THEN
        SELECT p.full_name INTO v_last_sender_name
        FROM public.chat_messages m
        JOIN public.profiles p ON p.id = m.sender_id
        WHERE m.conversation_id = v_conv_id AND m.is_deleted = FALSE
        ORDER BY m.created_at DESC
        LIMIT 1;
    END IF;

    -- Get user's last read timestamp
    SELECT last_read_at INTO v_last_read_at
    FROM public.chat_read_receipts
    WHERE conversation_id = v_conv_id AND user_id = v_user_id;

    -- Count unread messages
    IF v_last_read_at IS NOT NULL THEN
        SELECT COUNT(*) INTO v_unread_count
        FROM public.chat_messages
        WHERE conversation_id = v_conv_id
          AND created_at > v_last_read_at
          AND sender_id <> v_user_id
          AND is_deleted = FALSE;
    ELSE
        SELECT COUNT(*) INTO v_unread_count
        FROM public.chat_messages
        WHERE conversation_id = v_conv_id
          AND sender_id <> v_user_id
          AND is_deleted = FALSE;
    END IF;

    RETURN jsonb_build_object(
        'id', v_conv_id,
        'team_id', p_team_id,
        'team_name', v_team_name,
        'member_count', v_member_count,
        'last_message_text', v_last_text,
        'last_message_sender_name', v_last_sender_name,
        'last_message_at', CASE WHEN v_last_at IS NOT NULL THEN to_char(v_last_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"') ELSE NULL END,
        'unread_count', COALESCE(v_unread_count, 0)
    );
END;
$$;

-- RPC: get_team_messages
CREATE OR REPLACE FUNCTION public.get_team_messages(
    p_team_id UUID,
    p_limit INT DEFAULT 50,
    p_before TIMESTAMPTZ DEFAULT NULL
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

    -- Verify user is active member of this team
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is not an active member of this team.';
    END IF;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', sub.id,
                'conversation_id', sub.conversation_id,
                'team_id', sub.team_id,
                'sender_id', sub.sender_id,
                'sender_name', sub.sender_name,
                'sender_avatar_url', sub.sender_avatar_url,
                'message_text', CASE WHEN sub.is_deleted THEN 'This message was deleted' ELSE sub.message_text END,
                'is_deleted', sub.is_deleted,
                'created_at', to_char(sub.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'updated_at', to_char(sub.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'is_mine', (sub.sender_id = v_user_id)
            ) ORDER BY sub.created_at ASC
        ),
        '[]'::jsonb
    )
    INTO v_result
    FROM (
        SELECT m.id, m.conversation_id, m.team_id, m.sender_id,
               COALESCE(p.full_name, 'Team Member') AS sender_name,
               p.avatar_url AS sender_avatar_url,
               m.message_text, m.is_deleted, m.created_at, m.updated_at
        FROM public.chat_messages m
        JOIN public.profiles p ON p.id = m.sender_id
        WHERE m.team_id = p_team_id
          AND (p_before IS NULL OR m.created_at < p_before)
        ORDER BY m.created_at DESC
        LIMIT LEAST(p_limit, 100)
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: send_chat_message
CREATE OR REPLACE FUNCTION public.send_chat_message(
    p_team_id UUID,
    p_message_text TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_conv_id UUID;
    v_message_id UUID;
    v_trimmed TEXT := trim(p_message_text);
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_sender_name TEXT;
    v_sender_avatar TEXT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    IF length(v_trimmed) = 0 THEN
        RAISE EXCEPTION 'Message text cannot be empty.';
    END IF;

    -- Verify user is active member of this team
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is not an active member of this team.';
    END IF;

    -- Ensure conversation exists
    INSERT INTO public.team_conversations (team_id, last_message_text, last_message_sender_id, last_message_at, updated_at)
    VALUES (p_team_id, v_trimmed, v_user_id, v_now, v_now)
    ON CONFLICT (team_id) DO UPDATE
    SET last_message_text = EXCLUDED.last_message_text,
        last_message_sender_id = EXCLUDED.last_message_sender_id,
        last_message_at = EXCLUDED.last_message_at,
        updated_at = EXCLUDED.updated_at
    RETURNING id INTO v_conv_id;

    -- Insert message
    INSERT INTO public.chat_messages (
        conversation_id,
        team_id,
        sender_id,
        message_text,
        is_deleted,
        created_at,
        updated_at
    )
    VALUES (
        v_conv_id,
        p_team_id,
        v_user_id,
        v_trimmed,
        FALSE,
        v_now,
        v_now
    )
    RETURNING id INTO v_message_id;

    -- Update sender's read receipt
    INSERT INTO public.chat_read_receipts (conversation_id, user_id, last_read_at, updated_at)
    VALUES (v_conv_id, v_user_id, v_now, v_now)
    ON CONFLICT (conversation_id, user_id) DO UPDATE
    SET last_read_at = EXCLUDED.last_read_at,
        updated_at = EXCLUDED.updated_at;

    SELECT full_name, avatar_url INTO v_sender_name, v_sender_avatar
    FROM public.profiles WHERE id = v_user_id;

    RETURN jsonb_build_object(
        'id', v_message_id,
        'conversation_id', v_conv_id,
        'team_id', p_team_id,
        'sender_id', v_user_id,
        'sender_name', COALESCE(v_sender_name, 'Team Member'),
        'sender_avatar_url', v_sender_avatar,
        'message_text', v_trimmed,
        'is_deleted', FALSE,
        'created_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'is_mine', TRUE
    );
END;
$$;

-- RPC: delete_chat_message
CREATE OR REPLACE FUNCTION public.delete_chat_message(p_message_id UUID)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_team_id UUID;
    v_sender_id UUID;
    v_conv_id UUID;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT team_id, sender_id, conversation_id
    INTO v_team_id, v_sender_id, v_conv_id
    FROM public.chat_messages
    WHERE id = p_message_id;

    IF v_sender_id IS NULL THEN
        RAISE EXCEPTION 'Message not found.';
    END IF;

    IF v_sender_id <> v_user_id THEN
        RAISE EXCEPTION 'Unauthorized: You can delete only your own messages.';
    END IF;

    -- Verify user is still active member
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = v_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is no longer an active member of this team.';
    END IF;

    UPDATE public.chat_messages
    SET is_deleted = TRUE,
        message_text = 'This message was deleted',
        updated_at = v_now
    WHERE id = p_message_id;

    -- Update conversation last_message if needed
    UPDATE public.team_conversations
    SET last_message_text = 'This message was deleted',
        updated_at = v_now
    WHERE id = v_conv_id AND last_message_at = (
        SELECT created_at FROM public.chat_messages WHERE id = p_message_id
    );
END;
$$;

-- RPC: mark_chat_messages_read
CREATE OR REPLACE FUNCTION public.mark_chat_messages_read(p_team_id UUID)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_conv_id UUID;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RETURN;
    END IF;

    SELECT id INTO v_conv_id FROM public.team_conversations WHERE team_id = p_team_id;
    IF v_conv_id IS NULL THEN
        RETURN;
    END IF;

    INSERT INTO public.chat_read_receipts (conversation_id, user_id, last_read_at, updated_at)
    VALUES (v_conv_id, v_user_id, v_now, v_now)
    ON CONFLICT (conversation_id, user_id) DO UPDATE
    SET last_read_at = EXCLUDED.last_read_at,
        updated_at = EXCLUDED.updated_at;
END;
$$;

-- ----------------------------------------------------------------------------
-- 13. REALTIME CONFIGURATION
-- ----------------------------------------------------------------------------
ALTER TABLE public.team_invitations REPLICA IDENTITY FULL;
ALTER TABLE public.team_members REPLICA IDENTITY FULL;
ALTER TABLE public.teams REPLICA IDENTITY FULL;
ALTER TABLE public.team_conversations REPLICA IDENTITY FULL;
ALTER TABLE public.chat_messages REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'team_invitations'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.team_invitations;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'team_members'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.team_members;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'teams'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.teams;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'team_conversations'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.team_conversations;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'chat_messages'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.chat_messages;
    END IF;
END $$;

-- ----------------------------------------------------------------------------
-- 14. BATCH 5 TABLES: KANBAN BOARDS, KANBAN COLUMNS, TASK CARDS
-- ----------------------------------------------------------------------------

-- Table: kanban_boards
CREATE TABLE IF NOT EXISTS public.kanban_boards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL UNIQUE REFERENCES public.teams(id) ON DELETE CASCADE,
    title TEXT NOT NULL DEFAULT 'Project Kanban Board',
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_kanban_boards_team ON public.kanban_boards(team_id);

-- Table: kanban_columns
CREATE TABLE IF NOT EXISTS public.kanban_columns (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    board_id UUID NOT NULL REFERENCES public.kanban_boards(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    status_key TEXT NOT NULL CHECK (status_key IN ('todo', 'in_progress', 'completed')),
    order_index INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_board_status_key UNIQUE (board_id, status_key)
);

CREATE INDEX IF NOT EXISTS idx_kanban_columns_board ON public.kanban_columns(board_id);

-- Table: task_cards
CREATE TABLE IF NOT EXISTS public.task_cards (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    board_id UUID NOT NULL REFERENCES public.kanban_boards(id) ON DELETE CASCADE,
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    description TEXT,
    status TEXT NOT NULL DEFAULT 'todo' CHECK (status IN ('todo', 'in_progress', 'completed')),
    priority TEXT NOT NULL DEFAULT 'medium' CHECK (priority IN ('low', 'medium', 'high', 'urgent')),
    assigned_to UUID REFERENCES public.profiles(id) ON DELETE SET NULL,
    created_by UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    due_date TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_task_cards_board ON public.task_cards(board_id);
CREATE INDEX IF NOT EXISTS idx_task_cards_team ON public.task_cards(team_id);
CREATE INDEX IF NOT EXISTS idx_task_cards_status ON public.task_cards(status);
CREATE INDEX IF NOT EXISTS idx_task_cards_assigned ON public.task_cards(assigned_to);

-- Function: Auto-create board and default columns for new teams
CREATE OR REPLACE FUNCTION public.handle_new_team_kanban()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_board_id UUID;
BEGIN
    INSERT INTO public.kanban_boards (team_id, title)
    VALUES (NEW.id, NEW.name || ' Kanban Board')
    ON CONFLICT (team_id) DO NOTHING
    RETURNING id INTO v_board_id;

    IF v_board_id IS NOT NULL THEN
        INSERT INTO public.kanban_columns (board_id, name, status_key, order_index)
        VALUES
            (v_board_id, 'To Do', 'todo', 0),
            (v_board_id, 'In Progress', 'in_progress', 1),
            (v_board_id, 'Completed', 'completed', 2)
        ON CONFLICT (board_id, status_key) DO NOTHING;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_team_created_kanban ON public.teams;
CREATE TRIGGER on_team_created_kanban
    AFTER INSERT ON public.teams
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_new_team_kanban();

-- Backfill boards and columns for any existing teams
DO $$
DECLARE
    r RECORD;
    v_bid UUID;
BEGIN
    FOR r IN SELECT id, name FROM public.teams LOOP
        INSERT INTO public.kanban_boards (team_id, title)
        VALUES (r.id, r.name || ' Kanban Board')
        ON CONFLICT (team_id) DO UPDATE SET updated_at = timezone('utc'::text, now())
        RETURNING id INTO v_bid;

        IF v_bid IS NOT NULL THEN
            INSERT INTO public.kanban_columns (board_id, name, status_key, order_index)
            VALUES
                (v_bid, 'To Do', 'todo', 0),
                (v_bid, 'In Progress', 'in_progress', 1),
                (v_bid, 'Completed', 'completed', 2)
            ON CONFLICT (board_id, status_key) DO NOTHING;
        END IF;
    END LOOP;
END $$;

-- ----------------------------------------------------------------------------
-- 15. BATCH 5 ROW LEVEL SECURITY (RLS) POLICIES
-- ----------------------------------------------------------------------------
ALTER TABLE public.kanban_boards ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.kanban_columns ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.task_cards ENABLE ROW LEVEL SECURITY;

-- Policies: kanban_boards
DROP POLICY IF EXISTS "Active team members can view kanban board" ON public.kanban_boards;
CREATE POLICY "Active team members can view kanban board"
    ON public.kanban_boards
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = kanban_boards.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Active team members can update kanban board" ON public.kanban_boards;
CREATE POLICY "Active team members can update kanban board"
    ON public.kanban_boards
    FOR UPDATE
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = kanban_boards.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

-- Policies: kanban_columns
DROP POLICY IF EXISTS "Active team members can view columns" ON public.kanban_columns;
CREATE POLICY "Active team members can view columns"
    ON public.kanban_columns
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.kanban_boards kb
            JOIN public.team_members tm ON tm.team_id = kb.team_id
            WHERE kb.id = kanban_columns.board_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

-- Policies: task_cards
DROP POLICY IF EXISTS "Active team members can view task cards" ON public.task_cards;
CREATE POLICY "Active team members can view task cards"
    ON public.task_cards
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = task_cards.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Active team members can insert task cards" ON public.task_cards;
CREATE POLICY "Active team members can insert task cards"
    ON public.task_cards
    FOR INSERT
    WITH CHECK (
        created_by = auth.uid() AND
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = task_cards.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        ) AND
        (
            assigned_to IS NULL OR
            EXISTS (
                SELECT 1 FROM public.team_members am
                WHERE am.team_id = task_cards.team_id
                  AND am.user_id = task_cards.assigned_to
                  AND am.is_active = TRUE
            )
        )
    );

DROP POLICY IF EXISTS "Active team members can update task cards" ON public.task_cards;
CREATE POLICY "Active team members can update task cards"
    ON public.task_cards
    FOR UPDATE
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = task_cards.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = task_cards.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        ) AND
        (
            assigned_to IS NULL OR
            EXISTS (
                SELECT 1 FROM public.team_members am
                WHERE am.team_id = task_cards.team_id
                  AND am.user_id = task_cards.assigned_to
                  AND am.is_active = TRUE
            )
        )
    );

DROP POLICY IF EXISTS "Active team members can delete task cards" ON public.task_cards;
CREATE POLICY "Active team members can delete task cards"
    ON public.task_cards
    FOR DELETE
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = task_cards.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

-- ----------------------------------------------------------------------------
-- 16. BATCH 5 RPC FUNCTIONS (SECURITY DEFINER)
-- ----------------------------------------------------------------------------

-- RPC: get_team_kanban_board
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

    -- Verify caller is active member of team
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is not an active member of this team.';
    END IF;

    SELECT name INTO v_team_name FROM public.teams WHERE id = p_team_id;

    -- Ensure board exists
    INSERT INTO public.kanban_boards (team_id, title)
    VALUES (p_team_id, COALESCE(v_team_name, 'Project') || ' Kanban Board')
    ON CONFLICT (team_id) DO NOTHING;

    SELECT id, title INTO v_board_id, v_board_title
    FROM public.kanban_boards
    WHERE team_id = p_team_id;

    -- Ensure 3 default columns exist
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
                    'board_id', tc.board_id,
                    'team_id', tc.team_id,
                    'title', tc.title,
                    'description', tc.description,
                    'status', tc.status,
                    'priority', tc.priority,
                    'assigned_to', tc.assigned_to,
                    'assignee_name', ap.full_name,
                    'assignee_avatar_url', ap.avatar_url,
                    'created_by', tc.created_by,
                    'creator_name', cp.full_name,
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
    LEFT JOIN public.task_cards tc ON tc.board_id = kb.id
    LEFT JOIN public.profiles ap ON ap.id = tc.assigned_to
    LEFT JOIN public.profiles cp ON cp.id = tc.created_by
    WHERE kb.id = v_board_id
    GROUP BY kb.id, v_board_id, v_board_title;

    RETURN v_result;
END;
$$;

-- RPC: create_kanban_task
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

    -- Verify user is active team member
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is not an active member of this team.';
    END IF;

    -- Verify assignee (if provided) is active member of the same team
    IF p_assigned_to IS NOT NULL THEN
        IF NOT EXISTS (
            SELECT 1 FROM public.team_members
            WHERE team_id = p_team_id AND user_id = p_assigned_to AND is_active = TRUE
        ) THEN
            RAISE EXCEPTION 'Assigned member must be an active member of the same team.';
        END IF;

        SELECT full_name, avatar_url INTO v_assignee_name, v_assignee_avatar
        FROM public.profiles WHERE id = p_assigned_to;
    END IF;

    -- Verify status and priority
    IF p_status NOT IN ('todo', 'in_progress', 'completed') THEN
        RAISE EXCEPTION 'Invalid status: %', p_status;
    END IF;

    IF p_priority NOT IN ('low', 'medium', 'high', 'urgent') THEN
        RAISE EXCEPTION 'Invalid priority: %', p_priority;
    END IF;

    SELECT id INTO v_board_id FROM public.kanban_boards WHERE team_id = p_team_id;
    IF v_board_id IS NULL THEN
        INSERT INTO public.kanban_boards (team_id)
        VALUES (p_team_id)
        RETURNING id INTO v_board_id;
    END IF;

    SELECT full_name INTO v_creator_name FROM public.profiles WHERE id = v_user_id;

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
        p_status,
        p_priority,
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
        'status', p_status,
        'priority', p_priority,
        'assigned_to', p_assigned_to,
        'assignee_name', v_assignee_name,
        'assignee_avatar_url', v_assignee_avatar,
        'created_by', v_user_id,
        'creator_name', v_creator_name,
        'due_date', CASE WHEN p_due_date IS NOT NULL THEN to_char(p_due_date, 'YYYY-MM-DD"T"HH24:MI:SS"Z"') ELSE NULL END,
        'created_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- RPC: update_kanban_task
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
    v_team_id UUID;
    v_board_id UUID;
    v_trimmed_title TEXT := trim(p_title);
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_assignee_name TEXT;
    v_assignee_avatar TEXT;
    v_creator_name TEXT;
    v_created_by UUID;
    v_created_at TIMESTAMPTZ;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    IF length(v_trimmed_title) = 0 THEN
        RAISE EXCEPTION 'Task title cannot be empty.';
    END IF;

    SELECT team_id, board_id, created_by, created_at
    INTO v_team_id, v_board_id, v_created_by, v_created_at
    FROM public.task_cards
    WHERE id = p_task_id;

    IF v_team_id IS NULL THEN
        RAISE EXCEPTION 'Task not found.';
    END IF;

    -- Verify caller is active team member
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = v_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is not an active member of this team.';
    END IF;

    -- Verify assignee (if provided) is active team member
    IF p_assigned_to IS NOT NULL THEN
        IF NOT EXISTS (
            SELECT 1 FROM public.team_members
            WHERE team_id = v_team_id AND user_id = p_assigned_to AND is_active = TRUE
        ) THEN
            RAISE EXCEPTION 'Assigned member must be an active member of the same team.';
        END IF;

        SELECT full_name, avatar_url INTO v_assignee_name, v_assignee_avatar
        FROM public.profiles WHERE id = p_assigned_to;
    END IF;

    -- Verify status and priority
    IF p_status NOT IN ('todo', 'in_progress', 'completed') THEN
        RAISE EXCEPTION 'Invalid status: %', p_status;
    END IF;

    IF p_priority NOT IN ('low', 'medium', 'high', 'urgent') THEN
        RAISE EXCEPTION 'Invalid priority: %', p_priority;
    END IF;

    UPDATE public.task_cards
    SET title = v_trimmed_title,
        description = trim(p_description),
        assigned_to = p_assigned_to,
        priority = p_priority,
        due_date = p_due_date,
        status = p_status,
        updated_at = v_now
    WHERE id = p_task_id;

    SELECT full_name INTO v_creator_name FROM public.profiles WHERE id = v_created_by;

    RETURN jsonb_build_object(
        'id', p_task_id,
        'board_id', v_board_id,
        'team_id', v_team_id,
        'title', v_trimmed_title,
        'description', trim(p_description),
        'status', p_status,
        'priority', p_priority,
        'assigned_to', p_assigned_to,
        'assignee_name', v_assignee_name,
        'assignee_avatar_url', v_assignee_avatar,
        'created_by', v_created_by,
        'creator_name', v_creator_name,
        'due_date', CASE WHEN p_due_date IS NOT NULL THEN to_char(p_due_date, 'YYYY-MM-DD"T"HH24:MI:SS"Z"') ELSE NULL END,
        'created_at', to_char(v_created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- RPC: update_kanban_task_status
CREATE OR REPLACE FUNCTION public.update_kanban_task_status(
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
    v_team_id UUID;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    IF p_status NOT IN ('todo', 'in_progress', 'completed') THEN
        RAISE EXCEPTION 'Invalid status: %', p_status;
    END IF;

    SELECT team_id INTO v_team_id FROM public.task_cards WHERE id = p_task_id;
    IF v_team_id IS NULL THEN
        RAISE EXCEPTION 'Task not found.';
    END IF;

    -- Verify caller is active team member
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = v_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is not an active member of this team.';
    END IF;

    UPDATE public.task_cards
    SET status = p_status,
        updated_at = v_now
    WHERE id = p_task_id;

    RETURN (
        SELECT jsonb_build_object(
            'id', tc.id,
            'board_id', tc.board_id,
            'team_id', tc.team_id,
            'title', tc.title,
            'description', tc.description,
            'status', tc.status,
            'priority', tc.priority,
            'assigned_to', tc.assigned_to,
            'assignee_name', ap.full_name,
            'assignee_avatar_url', ap.avatar_url,
            'created_by', tc.created_by,
            'creator_name', cp.full_name,
            'due_date', CASE WHEN tc.due_date IS NOT NULL THEN to_char(tc.due_date, 'YYYY-MM-DD"T"HH24:MI:SS"Z"') ELSE NULL END,
            'created_at', to_char(tc.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(tc.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        )
        FROM public.task_cards tc
        LEFT JOIN public.profiles ap ON ap.id = tc.assigned_to
        LEFT JOIN public.profiles cp ON cp.id = tc.created_by
        WHERE tc.id = p_task_id
    );
END;
$$;

-- RPC: delete_kanban_task
CREATE OR REPLACE FUNCTION public.delete_kanban_task(p_task_id UUID)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_team_id UUID;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT team_id INTO v_team_id FROM public.task_cards WHERE id = p_task_id;
    IF v_team_id IS NULL THEN
        RAISE EXCEPTION 'Task not found.';
    END IF;

    -- Verify caller is active team member
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = v_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is not an active member of this team.';
    END IF;

    DELETE FROM public.task_cards WHERE id = p_task_id;
END;
$$;

-- ----------------------------------------------------------------------------
-- 17. REALTIME CONFIGURATION (BATCHES 1–5)
-- ----------------------------------------------------------------------------
ALTER TABLE public.team_invitations REPLICA IDENTITY FULL;
ALTER TABLE public.team_members REPLICA IDENTITY FULL;
ALTER TABLE public.teams REPLICA IDENTITY FULL;
ALTER TABLE public.team_conversations REPLICA IDENTITY FULL;
ALTER TABLE public.chat_messages REPLICA IDENTITY FULL;
ALTER TABLE public.kanban_boards REPLICA IDENTITY FULL;
ALTER TABLE public.kanban_columns REPLICA IDENTITY FULL;
ALTER TABLE public.task_cards REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'team_invitations'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.team_invitations;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'team_members'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.team_members;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'teams'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.teams;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'team_conversations'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.team_conversations;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'chat_messages'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.chat_messages;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'kanban_boards'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.kanban_boards;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'kanban_columns'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.kanban_columns;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'task_cards'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.task_cards;
    END IF;
END $$;

-- ----------------------------------------------------------------------------
-- 18. PERMISSIONS AND GRANTS (BATCHES 1–5)
-- ----------------------------------------------------------------------------
GRANT USAGE ON SCHEMA public TO anon, authenticated, service_role;

GRANT ALL ON TABLE public.profiles TO authenticated, service_role;
GRANT SELECT ON TABLE public.profiles TO anon;

GRANT ALL ON TABLE public.teams TO authenticated, service_role;
GRANT ALL ON TABLE public.team_members TO authenticated, service_role;
GRANT ALL ON TABLE public.projects TO authenticated, service_role;
GRANT ALL ON TABLE public.team_invitations TO authenticated, service_role;
GRANT ALL ON TABLE public.team_conversations TO authenticated, service_role;
GRANT ALL ON TABLE public.chat_messages TO authenticated, service_role;
GRANT ALL ON TABLE public.chat_read_receipts TO authenticated, service_role;
GRANT ALL ON TABLE public.kanban_boards TO authenticated, service_role;
GRANT ALL ON TABLE public.kanban_columns TO authenticated, service_role;
GRANT ALL ON TABLE public.task_cards TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.create_team_and_project(TEXT, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_my_team_details() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.search_eligible_students(TEXT, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.send_team_invitation(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_my_received_invitations() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_team_invitations(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.accept_team_invitation(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.reject_team_invitation(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.remove_team_member(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.leave_team(UUID) TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.get_team_conversation(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_team_messages(UUID, INT, TIMESTAMPTZ) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.send_chat_message(UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.delete_chat_message(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.mark_chat_messages_read(UUID) TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.get_team_kanban_board(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.create_kanban_task(UUID, TEXT, TEXT, UUID, TEXT, TIMESTAMPTZ, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.update_kanban_task(UUID, TEXT, TEXT, UUID, TEXT, TIMESTAMPTZ, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.update_kanban_task_status(UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.delete_kanban_task(UUID) TO authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 19. BATCH 6 TABLES: FACULTY PROFILES & GUIDE REQUESTS
-- ----------------------------------------------------------------------------

-- Ensure department column exists on profiles table if not previously added
ALTER TABLE public.profiles ADD COLUMN IF NOT EXISTS department TEXT;

-- Table: faculty_profiles
CREATE TABLE IF NOT EXISTS public.faculty_profiles (
    id UUID PRIMARY KEY REFERENCES public.profiles(id) ON DELETE CASCADE,
    department TEXT NOT NULL DEFAULT 'Computer Engineering',
    designation TEXT NOT NULL DEFAULT 'Assistant Professor',
    cabin_location TEXT,
    max_teams INT NOT NULL DEFAULT 3,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_faculty_profiles_dept ON public.faculty_profiles(department);

-- Auto-create faculty_profile row when a profile with role 'guide_faculty' is created or updated
CREATE OR REPLACE FUNCTION public.handle_faculty_profile()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NEW.role IN ('faculty', 'guide_faculty') THEN
        INSERT INTO public.faculty_profiles (id, department, designation, cabin_location, max_teams)
        VALUES (
            NEW.id,
            COALESCE(NEW.department, 'Computer Engineering'),
            'Assistant Professor',
            'Staff Room 302',
            3
        )
        ON CONFLICT (id) DO UPDATE
        SET department = COALESCE(NEW.department, public.faculty_profiles.department),
            updated_at = timezone('utc'::text, now());
    END IF;
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS on_profile_faculty_sync ON public.profiles;
CREATE TRIGGER on_profile_faculty_sync
    AFTER INSERT OR UPDATE OF role ON public.profiles
    FOR EACH ROW
    EXECUTE FUNCTION public.handle_faculty_profile();

-- Backfill faculty profiles for existing guide_faculty profiles
INSERT INTO public.faculty_profiles (id, department, designation, cabin_location, max_teams)
SELECT p.id, COALESCE(p.department, 'Computer Engineering'), 'Assistant Professor', 'Staff Room 302', 3
FROM public.profiles p
WHERE p.role = 'guide_faculty'
ON CONFLICT (id) DO NOTHING;

-- Table: guide_requests
CREATE TABLE IF NOT EXISTS public.guide_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    faculty_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    leader_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    status TEXT NOT NULL DEFAULT 'pending' CHECK (status IN ('pending', 'accepted', 'rejected', 'cancelled')),
    message TEXT,
    rejection_remarks TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_guide_requests_team ON public.guide_requests(team_id);
CREATE INDEX IF NOT EXISTS idx_guide_requests_faculty ON public.guide_requests(faculty_id);
CREATE INDEX IF NOT EXISTS idx_guide_requests_leader ON public.guide_requests(leader_id);
CREATE INDEX IF NOT EXISTS idx_guide_requests_status ON public.guide_requests(status);

-- Partial Unique Index: A team can have only ONE active (pending) guide request at any time
CREATE UNIQUE INDEX IF NOT EXISTS idx_unique_pending_team_guide_request
    ON public.guide_requests(team_id)
    WHERE status = 'pending';

-- ----------------------------------------------------------------------------
-- 20. BATCH 6 ROW LEVEL SECURITY (RLS) POLICIES
-- ----------------------------------------------------------------------------
ALTER TABLE public.faculty_profiles ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.guide_requests ENABLE ROW LEVEL SECURITY;

-- Allow all authenticated users to read faculty profiles
DROP POLICY IF EXISTS "Authenticated users can view faculty profiles" ON public.faculty_profiles;
CREATE POLICY "Authenticated users can view faculty profiles"
    ON public.faculty_profiles
    FOR SELECT
    USING (auth.role() = 'authenticated');

-- Faculty can update their own faculty profile
DROP POLICY IF EXISTS "Faculty can update own faculty profile" ON public.faculty_profiles;
CREATE POLICY "Faculty can update own faculty profile"
    ON public.faculty_profiles
    FOR UPDATE
    USING (id = auth.uid());

-- Allow authenticated users to view faculty profiles from public.profiles
DROP POLICY IF EXISTS "Authenticated users can view faculty public profiles" ON public.profiles;
CREATE POLICY "Authenticated users can view faculty public profiles"
    ON public.profiles
    FOR SELECT
    USING (role IN ('faculty', 'guide_faculty', 'review_panel'));

-- Guide requests policies
DROP POLICY IF EXISTS "Team members and target faculty can view guide requests" ON public.guide_requests;
CREATE POLICY "Team members and target faculty can view guide requests"
    ON public.guide_requests
    FOR SELECT
    USING (
        faculty_id = auth.uid() OR
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = guide_requests.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

DROP POLICY IF EXISTS "Team leaders can create guide requests" ON public.guide_requests;
CREATE POLICY "Team leaders can create guide requests"
    ON public.guide_requests
    FOR INSERT
    WITH CHECK (
        leader_id = auth.uid() AND
        status = 'pending' AND
        EXISTS (
            SELECT 1 FROM public.teams t
            WHERE t.id = guide_requests.team_id
              AND t.leader_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "Team leaders or target faculty can update guide requests" ON public.guide_requests;
CREATE POLICY "Team leaders or target faculty can update guide requests"
    ON public.guide_requests
    FOR UPDATE
    USING (
        faculty_id = auth.uid() OR
        leader_id = auth.uid()
    );

-- ----------------------------------------------------------------------------
-- 21. BATCH 6 RPC FUNCTIONS (SECURITY DEFINER)
-- ----------------------------------------------------------------------------

-- RPC: get_eligible_faculty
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
    WHERE p.role::text IN ('faculty', 'guide_faculty')
      AND (p_department IS NULL OR p_department = 'All' OR COALESCE(fp.department, p.department) ILIKE '%' || p_department || '%')
      AND (
          p_query IS NULL OR length(trim(p_query)) = 0 OR
          p.full_name ILIKE '%' || trim(p_query) || '%' OR
          p.email ILIKE '%' || trim(p_query) || '%' OR
          COALESCE(fp.department, p.department) ILIKE '%' || trim(p_query) || '%'
      );

    RETURN v_result;
END;
$$;

-- RPC: get_team_guide_status
CREATE OR REPLACE FUNCTION public.get_team_guide_status(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_is_leader BOOLEAN := FALSE;
    v_guide_id UUID;
    v_assigned_guide JSONB := NULL;
    v_active_request JSONB := NULL;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Verify caller is active team member
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members
        WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
    ) THEN
        RAISE EXCEPTION 'Unauthorized: User is not an active member of this team.';
    END IF;

    -- Check leadership
    SELECT (leader_id = v_user_id) INTO v_is_leader
    FROM public.teams WHERE id = p_team_id;

    -- Check assigned guide in project
    SELECT guide_id INTO v_guide_id
    FROM public.projects WHERE team_id = p_team_id;

    IF v_guide_id IS NOT NULL THEN
        SELECT jsonb_build_object(
            'id', p.id,
            'full_name', p.full_name,
            'email', p.email,
            'avatar_url', p.avatar_url,
            'department', COALESCE(fp.department, p.department, 'Computer Engineering'),
            'designation', COALESCE(fp.designation, 'Assistant Professor'),
            'cabin_location', fp.cabin_location,
            'max_teams', COALESCE(fp.max_teams, 3),
            'active_teams_count', 0,
            'is_at_capacity', FALSE
        )
        INTO v_assigned_guide
        FROM public.profiles p
        LEFT JOIN public.faculty_profiles fp ON fp.id = p.id
        WHERE p.id = v_guide_id;
    END IF;

    -- Check latest pending or active request
    SELECT jsonb_build_object(
        'id', gr.id,
        'team_id', gr.team_id,
        'team_name', t.name,
        'project_title', pr.title,
        'project_description', pr.description,
        'faculty_id', gr.faculty_id,
        'faculty_name', fp_prof.full_name,
        'faculty_avatar_url', fp_prof.avatar_url,
        'faculty_department', COALESCE(fac.department, fp_prof.department),
        'leader_id', gr.leader_id,
        'leader_name', lp.full_name,
        'leader_avatar_url', lp.avatar_url,
        'status', gr.status,
        'message', gr.message,
        'rejection_remarks', gr.rejection_remarks,
        'created_at', to_char(gr.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(gr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    )
    INTO v_active_request
    FROM public.guide_requests gr
    JOIN public.teams t ON t.id = gr.team_id
    JOIN public.projects pr ON pr.team_id = gr.team_id
    JOIN public.profiles fp_prof ON fp_prof.id = gr.faculty_id
    LEFT JOIN public.faculty_profiles fac ON fac.id = gr.faculty_id
    JOIN public.profiles lp ON lp.id = gr.leader_id
    WHERE gr.team_id = p_team_id
    ORDER BY gr.created_at DESC
    LIMIT 1;

    RETURN jsonb_build_object(
        'team_id', p_team_id,
        'assigned_guide', v_assigned_guide,
        'active_request', v_active_request,
        'is_leader', v_is_leader
    );
END;
$$;

-- RPC: send_guide_request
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
    v_existing_guide UUID;
    v_active_teams INT;
    v_max_teams INT;
    v_request_id UUID;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_team_name TEXT;
    v_project_title TEXT;
    v_project_desc TEXT;
    v_faculty_name TEXT;
    v_faculty_avatar TEXT;
    v_faculty_dept TEXT;
    v_leader_name TEXT;
    v_leader_avatar TEXT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Verify caller is active team leader
    IF NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND leader_id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Only the team leader can send guide requests.';
    END IF;

    -- Verify team does not already have an assigned guide
    SELECT guide_id INTO v_existing_guide
    FROM public.projects WHERE team_id = p_team_id;

    IF v_existing_guide IS NOT NULL THEN
        RAISE EXCEPTION 'Team already has an assigned faculty guide.';
    END IF;

    -- Verify team does not currently have a pending request
    IF EXISTS (
        SELECT 1 FROM public.guide_requests
        WHERE team_id = p_team_id AND status = 'pending'
    ) THEN
        RAISE EXCEPTION 'A guide request is already pending for this team.';
    END IF;

    -- Verify target faculty exists and is faculty or guide_faculty
    IF NOT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE id = p_faculty_id AND role::text IN ('faculty', 'guide_faculty')
    ) THEN
        RAISE EXCEPTION 'Target user is not registered as a faculty guide.';
    END IF;

    -- Check faculty capacity
    SELECT COALESCE(max_teams, 3) INTO v_max_teams
    FROM public.faculty_profiles WHERE id = p_faculty_id;
    IF v_max_teams IS NULL THEN v_max_teams := 3; END IF;

    SELECT COUNT(*) INTO v_active_teams
    FROM public.projects WHERE guide_id = p_faculty_id;

    IF v_active_teams >= v_max_teams THEN
        RAISE EXCEPTION 'Selected faculty is currently at maximum team guidance capacity.';
    END IF;

    -- Insert guide request
    INSERT INTO public.guide_requests (
        team_id,
        faculty_id,
        leader_id,
        status,
        message,
        created_at,
        updated_at
    )
    VALUES (
        p_team_id,
        p_faculty_id,
        v_user_id,
        'pending',
        trim(p_message),
        v_now,
        v_now
    )
    RETURNING id INTO v_request_id;

    -- Fetch details for return
    SELECT name INTO v_team_name FROM public.teams WHERE id = p_team_id;
    SELECT title, description INTO v_project_title, v_project_desc FROM public.projects WHERE team_id = p_team_id;
    SELECT p.full_name, p.avatar_url, COALESCE(fp.department, p.department, 'Computer Engineering')
    INTO v_faculty_name, v_faculty_avatar, v_faculty_dept
    FROM public.profiles p
    LEFT JOIN public.faculty_profiles fp ON fp.id = p.id
    WHERE p.id = p_faculty_id;
    SELECT full_name, avatar_url INTO v_leader_name, v_leader_avatar FROM public.profiles WHERE id = v_user_id;

    RETURN jsonb_build_object(
        'id', v_request_id,
        'team_id', p_team_id,
        'team_name', v_team_name,
        'project_title', v_project_title,
        'project_description', v_project_desc,
        'faculty_id', p_faculty_id,
        'faculty_name', v_faculty_name,
        'faculty_avatar_url', v_faculty_avatar,
        'faculty_department', v_faculty_dept,
        'leader_id', v_user_id,
        'leader_name', v_leader_name,
        'leader_avatar_url', v_leader_avatar,
        'status', 'pending',
        'message', trim(p_message),
        'rejection_remarks', NULL,
        'created_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- RPC: cancel_guide_request
CREATE OR REPLACE FUNCTION public.cancel_guide_request(p_request_id UUID)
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

    UPDATE public.guide_requests
    SET status = 'cancelled', updated_at = timezone('utc'::text, now())
    WHERE id = p_request_id AND leader_id = v_user_id AND status = 'pending';

    IF NOT FOUND THEN
        RAISE EXCEPTION 'Pending guide request not found or unauthorized.';
    END IF;
END;
$$;

-- RPC: get_faculty_guide_requests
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
                'faculty_department', COALESCE(fac.department, fp_prof.department),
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

-- RPC: respond_guide_request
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
    v_req RECORD;
    v_max_teams INT;
    v_active_teams INT;
    v_is_eligible BOOLEAN;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    IF p_action NOT IN ('accept', 'reject') THEN
        RAISE EXCEPTION 'Invalid response action: %', p_action;
    END IF;

    SELECT id, team_id, faculty_id, status
    INTO v_req
    FROM public.guide_requests
    WHERE id = p_request_id;

    IF v_req.id IS NULL THEN
        RAISE EXCEPTION 'Guide request not found.';
    END IF;

    IF v_req.faculty_id <> v_user_id THEN
        RAISE EXCEPTION 'Unauthorized: You are not the faculty recipient of this request.';
    END IF;

    IF v_req.status <> 'pending' THEN
        RAISE EXCEPTION 'Request is no longer pending (current status: %).', v_req.status;
    END IF;

    IF p_action = 'accept' THEN
        -- Check faculty quota & eligibility
        SELECT COALESCE(max_teams, 3), COALESCE(is_eligible, true)
        INTO v_max_teams, v_is_eligible
        FROM public.faculty_profiles WHERE id = v_user_id;
        IF v_max_teams IS NULL THEN v_max_teams := 3; END IF;

        IF v_is_eligible IS FALSE THEN
            RAISE EXCEPTION 'Cannot accept request: You are currently marked as not eligible for new guide assignments.';
        END IF;

        SELECT COUNT(*) INTO v_active_teams
        FROM public.projects WHERE guide_id = v_user_id;

        IF v_active_teams >= v_max_teams THEN
            RAISE EXCEPTION 'Cannot accept request: You have reached your maximum quota of % teams.', v_max_teams;
        END IF;

        -- Check team doesn't already have guide
        IF EXISTS (
            SELECT 1 FROM public.projects
            WHERE team_id = v_req.team_id AND guide_id IS NOT NULL
        ) THEN
            RAISE EXCEPTION 'This team already has an assigned faculty guide.';
        END IF;

        -- Update request status to accepted
        UPDATE public.guide_requests
        SET status = 'accepted', updated_at = v_now
        WHERE id = p_request_id;

        -- Assign guide to team's project
        UPDATE public.projects
        SET guide_id = v_user_id, updated_at = v_now
        WHERE team_id = v_req.team_id;

        -- Reject or cancel any other pending guide requests for this team
        UPDATE public.guide_requests
        SET status = 'cancelled', updated_at = v_now
        WHERE team_id = v_req.team_id AND id <> p_request_id AND status = 'pending';

    ELSIF p_action = 'reject' THEN
        UPDATE public.guide_requests
        SET status = 'rejected',
            rejection_remarks = trim(p_remarks),
            updated_at = v_now
        WHERE id = p_request_id;
    END IF;

    -- Return updated request details
    RETURN (
        SELECT jsonb_build_object(
            'id', gr.id,
            'team_id', gr.team_id,
            'team_name', t.name,
            'project_title', pr.title,
            'project_description', pr.description,
            'faculty_id', gr.faculty_id,
            'faculty_name', fp_prof.full_name,
            'faculty_avatar_url', fp_prof.avatar_url,
            'faculty_department', COALESCE(fac.department, fp_prof.department),
            'leader_id', gr.leader_id,
            'leader_name', lp.full_name,
            'leader_avatar_url', lp.avatar_url,
            'status', gr.status,
            'message', gr.message,
            'rejection_remarks', gr.rejection_remarks,
            'created_at', to_char(gr.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(gr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        )
        FROM public.guide_requests gr
        JOIN public.teams t ON t.id = gr.team_id
        JOIN public.projects pr ON pr.team_id = gr.team_id
        JOIN public.profiles fp_prof ON fp_prof.id = gr.faculty_id
        LEFT JOIN public.faculty_profiles fac ON fac.id = gr.faculty_id
        JOIN public.profiles lp ON lp.id = gr.leader_id
        WHERE gr.id = p_request_id
    );
END;
$$;

-- ----------------------------------------------------------------------------
-- 22. REALTIME CONFIGURATION (BATCH 6)
-- ----------------------------------------------------------------------------
ALTER TABLE public.faculty_profiles REPLICA IDENTITY FULL;
ALTER TABLE public.guide_requests REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'faculty_profiles'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.faculty_profiles;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'guide_requests'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.guide_requests;
    END IF;
END $$;

-- ----------------------------------------------------------------------------
-- 23. PERMISSIONS AND GRANTS (BATCH 6)
-- ----------------------------------------------------------------------------
GRANT ALL ON TABLE public.faculty_profiles TO authenticated, service_role;
GRANT ALL ON TABLE public.guide_requests TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.get_eligible_faculty(TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_team_guide_status(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.send_guide_request(UUID, UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.cancel_guide_request(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_faculty_guide_requests(TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.respond_guide_request(UUID, TEXT, TEXT) TO authenticated, service_role;

-- ----------------------------------------------------------------------------
-- 24. BATCH 7 TABLE: MEETING RECORDS
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.meeting_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    project_id UUID REFERENCES public.projects(id) ON DELETE CASCADE,
    faculty_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    meeting_date TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    notes TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_meeting_records_team ON public.meeting_records(team_id);
CREATE INDEX IF NOT EXISTS idx_meeting_records_faculty ON public.meeting_records(faculty_id);
CREATE INDEX IF NOT EXISTS idx_meeting_records_date ON public.meeting_records(meeting_date DESC);

-- ----------------------------------------------------------------------------
-- 25. BATCH 7 ROW LEVEL SECURITY (RLS) POLICIES
-- ----------------------------------------------------------------------------
ALTER TABLE public.meeting_records ENABLE ROW LEVEL SECURITY;

-- Meeting Records: SELECT policy
-- Visible to assigned faculty guide OR active team members
DROP POLICY IF EXISTS "Team members and assigned guide can view meeting records" ON public.meeting_records;
CREATE POLICY "Team members and assigned guide can view meeting records"
    ON public.meeting_records
    FOR SELECT
    USING (
        faculty_id = auth.uid() OR
        EXISTS (
            SELECT 1 FROM public.projects p
            WHERE p.team_id = meeting_records.team_id
              AND p.guide_id = auth.uid()
        ) OR
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = meeting_records.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        )
    );

-- Meeting Records: INSERT policy (Assigned guide ONLY)
DROP POLICY IF EXISTS "Assigned guide can insert meeting records" ON public.meeting_records;
CREATE POLICY "Assigned guide can insert meeting records"
    ON public.meeting_records
    FOR INSERT
    WITH CHECK (
        faculty_id = auth.uid() AND
        EXISTS (
            SELECT 1 FROM public.projects p
            WHERE p.team_id = meeting_records.team_id
              AND p.guide_id = auth.uid()
        )
    );

-- Meeting Records: UPDATE policy (Assigned guide author ONLY)
DROP POLICY IF EXISTS "Assigned guide can update own meeting records" ON public.meeting_records;
CREATE POLICY "Assigned guide can update own meeting records"
    ON public.meeting_records
    FOR UPDATE
    USING (
        faculty_id = auth.uid() AND
        EXISTS (
            SELECT 1 FROM public.projects p
            WHERE p.team_id = meeting_records.team_id
              AND p.guide_id = auth.uid()
        )
    );

-- Meeting Records: DELETE policy (Assigned guide author ONLY)
DROP POLICY IF EXISTS "Assigned guide can delete own meeting records" ON public.meeting_records;
CREATE POLICY "Assigned guide can delete own meeting records"
    ON public.meeting_records
    FOR DELETE
    USING (
        faculty_id = auth.uid() AND
        EXISTS (
            SELECT 1 FROM public.projects p
            WHERE p.team_id = meeting_records.team_id
              AND p.guide_id = auth.uid()
        )
    );

-- Extend task_cards SELECT policy: Allow assigned faculty guide read-only inspection
DROP POLICY IF EXISTS "Active team members and assigned guide can view task cards" ON public.task_cards;
CREATE POLICY "Active team members and assigned guide can view task cards"
    ON public.task_cards
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = task_cards.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        ) OR
        EXISTS (
            SELECT 1 FROM public.projects p
            WHERE p.team_id = task_cards.team_id
              AND p.guide_id = auth.uid()
        )
    );

-- Extend kanban_boards SELECT policy: Allow assigned faculty guide read-only inspection
DROP POLICY IF EXISTS "Active team members and assigned guide can view kanban board" ON public.kanban_boards;
CREATE POLICY "Active team members and assigned guide can view kanban board"
    ON public.kanban_boards
    FOR SELECT
    USING (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = kanban_boards.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = TRUE
        ) OR
        EXISTS (
            SELECT 1 FROM public.projects p
            WHERE p.team_id = kanban_boards.team_id
              AND p.guide_id = auth.uid()
        )
    );

-- ----------------------------------------------------------------------------
-- 26. BATCH 7 RPC FUNCTIONS (SECURITY DEFINER)
-- ----------------------------------------------------------------------------

-- RPC: get_faculty_dashboard_overview
CREATE OR REPLACE FUNCTION public.get_faculty_dashboard_overview()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_total_assigned INT;
    v_total_active INT;
    v_nearing_completion INT;
    v_total_meetings INT;
    v_assigned_projects JSONB;
    v_recent_meetings JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Total assigned teams
    SELECT COUNT(DISTINCT team_id) INTO v_total_assigned
    FROM public.projects
    WHERE guide_id = v_user_id;

    -- Total active projects
    SELECT COUNT(*) INTO v_total_active
    FROM public.projects
    WHERE guide_id = v_user_id
      AND status IN ('approved', 'in_progress');

    -- Total meetings count
    SELECT COUNT(*) INTO v_total_meetings
    FROM public.meeting_records
    WHERE faculty_id = v_user_id;

    -- Top 5 assigned projects with task statistics
    SELECT COALESCE(
        jsonb_agg(sub.project_data),
        '[]'::jsonb
    )
    INTO v_assigned_projects
    FROM (
        SELECT jsonb_build_object(
            'project_id', pr.id,
            'team_id', pr.team_id,
            'title', pr.title,
            'description', pr.description,
            'status', pr.status,
            'team_name', t.name,
            'leader_id', t.leader_id,
            'leader_name', lp.full_name,
            'leader_email', lp.email,
            'leader_avatar_url', lp.avatar_url,
            'member_count', COALESCE(mc.cnt, 1),
            'todo_count', COALESCE(ts.todo_cnt, 0),
            'in_progress_count', COALESCE(ts.inprogress_cnt, 0),
            'completed_count', COALESCE(ts.completed_cnt, 0),
            'total_tasks', COALESCE(ts.total_cnt, 0),
            'completion_percentage', CASE
                WHEN COALESCE(ts.total_cnt, 0) > 0 THEN ROUND((COALESCE(ts.completed_cnt, 0) * 100.0) / ts.total_cnt)
                ELSE 0
            END,
            'last_activity_at', to_char(pr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'created_at', to_char(pr.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(pr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ) AS project_data,
        CASE
            WHEN COALESCE(ts.total_cnt, 0) > 0 AND ROUND((COALESCE(ts.completed_cnt, 0) * 100.0) / ts.total_cnt) >= 70 THEN 1
            ELSE 0
        END AS is_nearing
        FROM public.projects pr
        JOIN public.teams t ON t.id = pr.team_id
        JOIN public.profiles lp ON lp.id = t.leader_id
        LEFT JOIN (
            SELECT team_id, COUNT(*) AS cnt
            FROM public.team_members
            WHERE is_active = TRUE
            GROUP BY team_id
        ) mc ON mc.team_id = pr.team_id
        LEFT JOIN (
            SELECT team_id,
                   COUNT(*) FILTER (WHERE status = 'todo') AS todo_cnt,
                   COUNT(*) FILTER (WHERE status = 'in_progress') AS inprogress_cnt,
                   COUNT(*) FILTER (WHERE status = 'completed') AS completed_cnt,
                   COUNT(*) AS total_cnt
            FROM public.task_cards
            GROUP BY team_id
        ) ts ON ts.team_id = pr.team_id
        WHERE pr.guide_id = v_user_id
        ORDER BY pr.updated_at DESC
        LIMIT 5
    ) sub;

    -- Count nearing completion across all assigned projects
    SELECT COUNT(*) INTO v_nearing_completion
    FROM public.projects pr
    LEFT JOIN (
        SELECT team_id,
               COUNT(*) FILTER (WHERE status = 'completed') AS completed_cnt,
               COUNT(*) AS total_cnt
        FROM public.task_cards
        GROUP BY team_id
    ) ts ON ts.team_id = pr.team_id
    WHERE pr.guide_id = v_user_id
      AND COALESCE(ts.total_cnt, 0) > 0
      AND ROUND((COALESCE(ts.completed_cnt, 0) * 100.0) / ts.total_cnt) >= 70;

    -- Recent 5 meetings logged by this faculty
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

-- RPC: get_faculty_assigned_projects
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
                'project_id', pr.id,
                'team_id', pr.team_id,
                'title', pr.title,
                'description', pr.description,
                'status', pr.status,
                'team_name', t.name,
                'leader_id', t.leader_id,
                'leader_name', lp.full_name,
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
                    ELSE 0
                END,
                'last_activity_at', to_char(pr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'created_at', to_char(pr.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'updated_at', to_char(pr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
            ) ORDER BY pr.updated_at DESC
        ),
        '[]'::jsonb
    )
    INTO v_result
    FROM public.projects pr
    JOIN public.teams t ON t.id = pr.team_id
    JOIN public.profiles lp ON lp.id = t.leader_id
    LEFT JOIN (
        SELECT team_id, COUNT(*) AS cnt
        FROM public.team_members
        WHERE is_active = TRUE
        GROUP BY team_id
    ) mc ON mc.team_id = pr.team_id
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
    ) tm_agg ON tm_agg.team_id = pr.team_id
    LEFT JOIN (
        SELECT team_id,
               COUNT(*) FILTER (WHERE status = 'todo') AS todo_cnt,
               COUNT(*) FILTER (WHERE status = 'in_progress') AS inprogress_cnt,
               COUNT(*) FILTER (WHERE status = 'completed') AS completed_cnt,
               COUNT(*) AS total_cnt
        FROM public.task_cards
        GROUP BY team_id
    ) ts ON ts.team_id = pr.team_id
    WHERE pr.guide_id = v_user_id
      AND (
          p_query IS NULL OR length(trim(p_query)) = 0 OR
          pr.title ILIKE '%' || trim(p_query) || '%' OR
          pr.description ILIKE '%' || trim(p_query) || '%' OR
          t.name ILIKE '%' || trim(p_query) || '%' OR
          lp.full_name ILIKE '%' || trim(p_query) || '%'
      )
      AND (
          p_status IS NULL OR p_status = 'All' OR
          pr.status ILIKE trim(p_status)
      );

    RETURN v_result;
END;
$$;

-- RPC: get_project_monitoring_details
CREATE OR REPLACE FUNCTION public.get_project_monitoring_details(p_project_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_project RECORD;
    v_is_authorized BOOLEAN := FALSE;
    v_members JSONB;
    v_tasks JSONB;
    v_meetings JSONB;
    v_todo INT;
    v_inprogress INT;
    v_completed INT;
    v_total INT;
    v_pct INT := 0;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT pr.id, pr.team_id, pr.title, pr.description, pr.status, pr.guide_id,
           pr.created_at, pr.updated_at, t.name AS team_name, t.leader_id,
           lp.full_name AS leader_name, lp.email AS leader_email, lp.avatar_url AS leader_avatar_url
    INTO v_project
    FROM public.projects pr
    JOIN public.teams t ON t.id = pr.team_id
    JOIN public.profiles lp ON lp.id = t.leader_id
    WHERE pr.id = p_project_id;

    IF v_project.id IS NULL THEN
        RAISE EXCEPTION 'Project not found';
    END IF;

    -- Security: Caller must be assigned guide OR active team member
    IF v_project.guide_id = v_user_id THEN
        v_is_authorized := TRUE;
    ELSE
        SELECT EXISTS (
            SELECT 1 FROM public.team_members
            WHERE team_id = v_project.team_id
              AND user_id = v_user_id
              AND is_active = TRUE
        ) INTO v_is_authorized;
    END IF;

    IF NOT v_is_authorized THEN
        RAISE EXCEPTION 'Unauthorized: You are not authorized to inspect this project.';
    END IF;

    -- Members list
    SELECT COALESCE(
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
            ) ORDER BY tm.role DESC, p.full_name ASC
        ),
        '[]'::jsonb
    )
    INTO v_members
    FROM public.team_members tm
    JOIN public.profiles p ON p.id = tm.user_id
    WHERE tm.team_id = v_project.team_id AND tm.is_active = TRUE;

    -- Tasks list & counts
    SELECT COUNT(*) FILTER (WHERE status = 'todo'),
           COUNT(*) FILTER (WHERE status = 'in_progress'),
           COUNT(*) FILTER (WHERE status = 'completed'),
           COUNT(*)
    INTO v_todo, v_inprogress, v_completed, v_total
    FROM public.task_cards
    WHERE team_id = v_project.team_id;

    IF v_total > 0 THEN
        v_pct := ROUND((v_completed * 100.0) / v_total);
    END IF;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', tc.id,
                'board_id', tc.board_id,
                'team_id', tc.team_id,
                'title', tc.title,
                'description', tc.description,
                'status', tc.status,
                'priority', tc.priority,
                'assigned_to', tc.assigned_to,
                'assignee_name', ap.full_name,
                'assignee_avatar_url', ap.avatar_url,
                'created_by', tc.created_by,
                'due_date', CASE WHEN tc.due_date IS NOT NULL THEN to_char(tc.due_date, 'YYYY-MM-DD"T"HH24:MI:SS"Z"') ELSE NULL END,
                'created_at', to_char(tc.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
                'updated_at', to_char(tc.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
            ) ORDER BY tc.created_at DESC
        ),
        '[]'::jsonb
    )
    INTO v_tasks
    FROM public.task_cards tc
    LEFT JOIN public.profiles ap ON ap.id = tc.assigned_to
    WHERE tc.team_id = v_project.team_id;

    -- Meeting records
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
    INTO v_meetings
    FROM public.meeting_records mr
    JOIN public.profiles fp ON fp.id = mr.faculty_id
    WHERE mr.team_id = v_project.team_id;

    RETURN jsonb_build_object(
        'project', jsonb_build_object(
            'project_id', v_project.id,
            'team_id', v_project.team_id,
            'title', v_project.title,
            'description', v_project.description,
            'status', v_project.status,
            'team_name', v_project.team_name,
            'leader_id', v_project.leader_id,
            'leader_name', v_project.leader_name,
            'leader_email', v_project.leader_email,
            'leader_avatar_url', v_project.leader_avatar_url,
            'member_count', jsonb_array_length(v_members),
            'members', v_members,
            'todo_count', COALESCE(v_todo, 0),
            'in_progress_count', COALESCE(v_inprogress, 0),
            'completed_count', COALESCE(v_completed, 0),
            'total_tasks', COALESCE(v_total, 0),
            'completion_percentage', v_pct,
            'created_at', to_char(v_project.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(v_project.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        ),
        'task_cards', v_tasks,
        'meeting_records', v_meetings
    );
END;
$$;

-- RPC: get_team_meeting_records
CREATE OR REPLACE FUNCTION public.get_team_meeting_records(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_is_authorized BOOLEAN := FALSE;
    v_result JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Security: Caller must be assigned guide OR active member of team
    IF EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = p_team_id AND guide_id = v_user_id
    ) THEN
        v_is_authorized := TRUE;
    ELSE
        SELECT EXISTS (
            SELECT 1 FROM public.team_members
            WHERE team_id = p_team_id AND user_id = v_user_id AND is_active = TRUE
        ) INTO v_is_authorized;
    END IF;

    IF NOT v_is_authorized THEN
        RAISE EXCEPTION 'Unauthorized: You are not authorized to view meetings for this team.';
    END IF;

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
    INTO v_result
    FROM public.meeting_records mr
    JOIN public.profiles fp ON fp.id = mr.faculty_id
    WHERE mr.team_id = p_team_id;

    RETURN v_result;
END;
$$;

-- RPC: create_meeting_record
CREATE OR REPLACE FUNCTION public.create_meeting_record(
    p_team_id UUID,
    p_meeting_date TIMESTAMPTZ,
    p_notes TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_project_id UUID;
    v_trimmed_notes TEXT := trim(p_notes);
    v_record_id UUID;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_faculty_name TEXT;
    v_faculty_avatar TEXT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    IF length(v_trimmed_notes) = 0 THEN
        RAISE EXCEPTION 'Meeting notes cannot be empty.';
    END IF;

    -- Security: Caller must be assigned guide for this team
    SELECT id INTO v_project_id
    FROM public.projects
    WHERE team_id = p_team_id AND guide_id = v_user_id;

    IF v_project_id IS NULL THEN
        RAISE EXCEPTION 'Unauthorized: Only the assigned faculty guide can record meetings for this team.';
    END IF;

    INSERT INTO public.meeting_records (
        team_id,
        project_id,
        faculty_id,
        meeting_date,
        notes,
        created_at,
        updated_at
    )
    VALUES (
        p_team_id,
        v_project_id,
        v_user_id,
        COALESCE(p_meeting_date, v_now),
        v_trimmed_notes,
        v_now,
        v_now
    )
    RETURNING id INTO v_record_id;

    SELECT full_name, avatar_url INTO v_faculty_name, v_faculty_avatar
    FROM public.profiles WHERE id = v_user_id;

    RETURN jsonb_build_object(
        'id', v_record_id,
        'team_id', p_team_id,
        'project_id', v_project_id,
        'faculty_id', v_user_id,
        'faculty_name', v_faculty_name,
        'faculty_avatar_url', v_faculty_avatar,
        'meeting_date', to_char(COALESCE(p_meeting_date, v_now), 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'notes', v_trimmed_notes,
        'created_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- RPC: update_meeting_record
CREATE OR REPLACE FUNCTION public.update_meeting_record(
    p_record_id UUID,
    p_meeting_date TIMESTAMPTZ,
    p_notes TEXT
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
    v_faculty_id UUID;
    v_trimmed_notes TEXT := trim(p_notes);
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
    v_faculty_name TEXT;
    v_faculty_avatar TEXT;
    v_created_at TIMESTAMPTZ;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    IF length(v_trimmed_notes) = 0 THEN
        RAISE EXCEPTION 'Meeting notes cannot be empty.';
    END IF;

    SELECT team_id, project_id, faculty_id, created_at
    INTO v_team_id, v_project_id, v_faculty_id, v_created_at
    FROM public.meeting_records
    WHERE id = p_record_id;

    IF v_team_id IS NULL THEN
        RAISE EXCEPTION 'Meeting record not found.';
    END IF;

    -- Security: Caller must be the author AND still the assigned guide
    IF v_faculty_id <> v_user_id THEN
        RAISE EXCEPTION 'Unauthorized: Only the faculty author can update this record.';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = v_team_id AND guide_id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Unauthorized: You are no longer the assigned guide for this team.';
    END IF;

    UPDATE public.meeting_records
    SET meeting_date = COALESCE(p_meeting_date, meeting_date),
        notes = v_trimmed_notes,
        updated_at = v_now
    WHERE id = p_record_id;

    SELECT full_name, avatar_url INTO v_faculty_name, v_faculty_avatar
    FROM public.profiles WHERE id = v_user_id;

    RETURN jsonb_build_object(
        'id', p_record_id,
        'team_id', v_team_id,
        'project_id', v_project_id,
        'faculty_id', v_user_id,
        'faculty_name', v_faculty_name,
        'faculty_avatar_url', v_faculty_avatar,
        'meeting_date', to_char(COALESCE(p_meeting_date, v_now), 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'notes', v_trimmed_notes,
        'created_at', to_char(v_created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- RPC: delete_meeting_record
CREATE OR REPLACE FUNCTION public.delete_meeting_record(p_record_id UUID)
RETURNS VOID
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_team_id UUID;
    v_faculty_id UUID;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT team_id, faculty_id
    INTO v_team_id, v_faculty_id
    FROM public.meeting_records
    WHERE id = p_record_id;

    IF v_team_id IS NULL THEN
        RAISE EXCEPTION 'Meeting record not found.';
    END IF;

    -- Security: Caller must be the author AND assigned guide
    IF v_faculty_id <> v_user_id THEN
        RAISE EXCEPTION 'Unauthorized: Only the faculty author can delete this record.';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = v_team_id AND guide_id = v_user_id
    ) THEN
        RAISE EXCEPTION 'Unauthorized: You are no longer the assigned guide for this team.';
    END IF;

    DELETE FROM public.meeting_records WHERE id = p_record_id;
END;
$$;

-- ----------------------------------------------------------------------------
-- 27. REALTIME CONFIGURATION (BATCH 7)
-- ----------------------------------------------------------------------------
ALTER TABLE public.meeting_records REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'meeting_records'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.meeting_records;
    END IF;
END $$;

-- ----------------------------------------------------------------------------
-- 28. PERMISSIONS AND GRANTS (BATCH 7)
-- ----------------------------------------------------------------------------
GRANT ALL ON TABLE public.meeting_records TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.get_faculty_dashboard_overview() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_faculty_assigned_projects(TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_project_monitoring_details(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_team_meeting_records(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.create_meeting_record(UUID, TIMESTAMPTZ, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.update_meeting_record(UUID, TIMESTAMPTZ, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.delete_meeting_record(UUID) TO authenticated, service_role;

-- ============================================================================
-- BATCH 8: HOD DASHBOARD & DEPARTMENT ADMINISTRATION
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 29. TABLES & ALTERATIONS (BATCH 8)
-- ----------------------------------------------------------------------------

-- Table: departments
CREATE TABLE IF NOT EXISTS public.departments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code TEXT NOT NULL UNIQUE,
    name TEXT NOT NULL UNIQUE,
    description TEXT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_departments_active ON public.departments(is_active);
CREATE INDEX IF NOT EXISTS idx_departments_code ON public.departments(code);

-- Table: academic_periods
CREATE TABLE IF NOT EXISTS public.academic_periods (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    department_id UUID REFERENCES public.departments(id) ON DELETE SET NULL,
    name TEXT NOT NULL,
    code TEXT NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    is_active BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT chk_academic_period_dates CHECK (end_date >= start_date)
);

CREATE INDEX IF NOT EXISTS idx_academic_periods_active ON public.academic_periods(is_active);
CREATE INDEX IF NOT EXISTS idx_academic_periods_dept ON public.academic_periods(department_id);

-- Table: admin_audit_logs (Auditable administrative actions)
CREATE TABLE IF NOT EXISTS public.admin_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE CASCADE,
    action TEXT NOT NULL,
    target_type TEXT NOT NULL,
    target_id TEXT,
    details JSONB DEFAULT '{}'::jsonb,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_admin_audit_actor ON public.admin_audit_logs(actor_id);
CREATE INDEX IF NOT EXISTS idx_admin_audit_created ON public.admin_audit_logs(created_at DESC);

-- Alter faculty_profiles: ensure is_eligible column exists
ALTER TABLE public.faculty_profiles ADD COLUMN IF NOT EXISTS is_eligible BOOLEAN NOT NULL DEFAULT TRUE;

-- ----------------------------------------------------------------------------
-- 30. ROW LEVEL SECURITY (BATCH 8)
-- ----------------------------------------------------------------------------
ALTER TABLE public.departments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.academic_periods ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.admin_audit_logs ENABLE ROW LEVEL SECURITY;

-- Helper function to check trusted HOD role from database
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

-- RLS: departments
DROP POLICY IF EXISTS "Authenticated users can view departments" ON public.departments;
CREATE POLICY "Authenticated users can view departments"
ON public.departments FOR SELECT
TO authenticated
USING (true);

DROP POLICY IF EXISTS "HOD can insert departments" ON public.departments;
CREATE POLICY "HOD can insert departments"
ON public.departments FOR INSERT
TO authenticated
WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "HOD can update departments" ON public.departments;
CREATE POLICY "HOD can update departments"
ON public.departments FOR UPDATE
TO authenticated
USING (public.is_hod(auth.uid()))
WITH CHECK (public.is_hod(auth.uid()));

-- RLS: academic_periods
DROP POLICY IF EXISTS "Authenticated users can view academic periods" ON public.academic_periods;
CREATE POLICY "Authenticated users can view academic periods"
ON public.academic_periods FOR SELECT
TO authenticated
USING (true);

DROP POLICY IF EXISTS "HOD can insert academic periods" ON public.academic_periods;
CREATE POLICY "HOD can insert academic periods"
ON public.academic_periods FOR INSERT
TO authenticated
WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "HOD can update academic periods" ON public.academic_periods;
CREATE POLICY "HOD can update academic periods"
ON public.academic_periods FOR UPDATE
TO authenticated
USING (public.is_hod(auth.uid()))
WITH CHECK (public.is_hod(auth.uid()));

-- RLS: admin_audit_logs
DROP POLICY IF EXISTS "HOD can view audit logs" ON public.admin_audit_logs;
CREATE POLICY "HOD can view audit logs"
ON public.admin_audit_logs FOR SELECT
TO authenticated
USING (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "HOD can insert audit logs" ON public.admin_audit_logs;
CREATE POLICY "HOD can insert audit logs"
ON public.admin_audit_logs FOR INSERT
TO authenticated
WITH CHECK (public.is_hod(auth.uid()));

-- Allow HOD to update faculty profiles (capacity, eligibility, designation)
DROP POLICY IF EXISTS "HOD can update faculty profiles" ON public.faculty_profiles;
CREATE POLICY "HOD can update faculty profiles"
ON public.faculty_profiles FOR UPDATE
TO authenticated
USING (public.is_hod(auth.uid()) OR id = auth.uid())
WITH CHECK (public.is_hod(auth.uid()) OR id = auth.uid());

-- ----------------------------------------------------------------------------
-- 31. HOD RPC FUNCTIONS (BATCH 8)
-- ----------------------------------------------------------------------------

-- RPC 1: get_hod_dashboard_overview
CREATE OR REPLACE FUNCTION public.get_hod_dashboard_overview()
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_dept TEXT;
    v_total_students INT := 0;
    v_total_faculty INT := 0;
    v_total_active_teams INT := 0;
    v_total_active_projects INT := 0;
    v_total_assigned_guides INT := 0;
    v_teams_without_guide INT := 0;
    v_active_period_name TEXT := '2025-26 Even Semester';
    v_dept_students INT := 0;
    v_dept_faculty INT := 0;
    v_dept_projects INT := 0;
    v_guide_distribution JSONB := '[]'::jsonb;
    v_recent_activity JSONB := '[]'::jsonb;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    -- Retrieve HOD's department
    SELECT COALESCE(NULLIF(trim(department), ''), 'Computer Engineering')
    INTO v_dept
    FROM public.profiles
    WHERE id = v_user_id;

    IF v_dept IS NULL THEN
        v_dept := 'Computer Engineering';
    END IF;

    -- Overview counts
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

    -- Department specific counts
    SELECT COUNT(*) INTO v_dept_students
    FROM public.profiles
    WHERE role = 'student' AND (department = v_dept OR department IS NULL);

    SELECT COUNT(*) INTO v_dept_faculty
    FROM public.profiles
    WHERE role::text IN ('faculty', 'guide_faculty') AND (department = v_dept OR department IS NULL);

    SELECT COUNT(*) INTO v_dept_projects
    FROM public.projects p
    JOIN public.teams t ON t.id = p.team_id
    JOIN public.profiles lead ON lead.id = t.leader_id
    WHERE (lead.department = v_dept OR lead.department IS NULL);

    -- Active academic period
    SELECT name INTO v_active_period_name
    FROM public.academic_periods
    WHERE is_active = true
    ORDER BY created_at DESC
    LIMIT 1;

    IF v_active_period_name IS NULL THEN
        v_active_period_name := 'Current Academic Term';
    END IF;

    -- Guide distribution
    SELECT COALESCE(jsonb_agg(item), '[]'::jsonb)
    INTO v_guide_distribution
    FROM (
        SELECT jsonb_build_object(
            'faculty_id', p.id,
            'faculty_name', p.full_name,
            'department', COALESCE(fp.department, p.department, 'Computer Engineering'),
            'designation', COALESCE(fp.designation, 'Assistant Professor'),
            'assigned_teams_count', COALESCE(assigned.cnt, 0),
            'max_teams_capacity', COALESCE(fp.max_teams, 3),
            'available_capacity', GREATEST(0, COALESCE(fp.max_teams, 3) - COALESCE(assigned.cnt, 0)),
            'is_at_capacity', (COALESCE(assigned.cnt, 0) >= COALESCE(fp.max_teams, 3)),
            'is_over_capacity', (COALESCE(assigned.cnt, 0) > COALESCE(fp.max_teams, 3)),
            'is_eligible', COALESCE(fp.is_eligible, true)
        ) AS item
        FROM public.profiles p
        JOIN public.faculty_profiles fp ON fp.id = p.id
        LEFT JOIN (
            SELECT guide_id, COUNT(*) AS cnt
            FROM public.projects
            WHERE guide_id IS NOT NULL
            GROUP BY guide_id
        ) assigned ON assigned.guide_id = p.id
        WHERE p.role::text IN ('faculty', 'guide_faculty')
        ORDER BY p.full_name ASC
    ) sub;

    -- Recent activity
    SELECT COALESCE(jsonb_agg(act), '[]'::jsonb)
    INTO v_recent_activity
    FROM (
        SELECT jsonb_build_object(
            'id', t.id::text,
            'activity_type', 'team_created',
            'title', 'New Team Created',
            'description', 'Team "' || t.name || '" was registered.',
            'timestamp', t.created_at
        ) AS act
        FROM public.teams t
        ORDER BY t.created_at DESC
        LIMIT 6
    ) act_sub;

    RETURN jsonb_build_object(
        'total_students', v_total_students,
        'total_faculty', v_total_faculty,
        'total_active_teams', v_total_active_teams,
        'total_active_projects', v_total_active_projects,
        'total_assigned_guides', v_total_assigned_guides,
        'teams_without_guide', v_teams_without_guide,
        'department_name', v_dept,
        'active_academic_period_name', v_active_period_name,
        'registered_students_in_dept', v_dept_students,
        'faculty_in_dept', v_dept_faculty,
        'active_projects_in_dept', v_dept_projects,
        'guide_distribution', v_guide_distribution,
        'recent_activity', v_recent_activity
    );
END;
$$;

-- RPC 2: get_departments
CREATE OR REPLACE FUNCTION public.get_departments(p_query TEXT DEFAULT NULL)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_result JSONB := '[]'::jsonb;
    v_clean_query TEXT := trim(COALESCE(p_query, ''));
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    SELECT COALESCE(jsonb_agg(row_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', d.id,
            'code', d.code,
            'name', d.name,
            'description', d.description,
            'is_active', d.is_active,
            'student_count', COALESCE(std.cnt, 0),
            'faculty_count', COALESCE(fac.cnt, 0),
            'created_at', d.created_at
        ) AS row_data
        FROM public.departments d
        LEFT JOIN (
            SELECT department, COUNT(*) AS cnt
            FROM public.profiles
            WHERE role = 'student'
            GROUP BY department
        ) std ON std.department = d.name
        LEFT JOIN (
            SELECT department, COUNT(*) AS cnt
            FROM public.faculty_profiles
            GROUP BY department
        ) fac ON fac.department = d.name
        WHERE (
            v_clean_query = '' OR
            d.name ILIKE '%' || v_clean_query || '%' OR
            d.code ILIKE '%' || v_clean_query || '%'
        )
        ORDER BY d.name ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC 3: upsert_department
CREATE OR REPLACE FUNCTION public.upsert_department(
    p_id UUID DEFAULT NULL,
    p_code TEXT DEFAULT NULL,
    p_name TEXT DEFAULT NULL,
    p_description TEXT DEFAULT NULL,
    p_is_active BOOLEAN DEFAULT TRUE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_code TEXT := upper(trim(COALESCE(p_code, '')));
    v_name TEXT := trim(COALESCE(p_name, ''));
    v_dept_id UUID := p_id;
    v_action TEXT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    IF v_name = '' THEN
        RAISE EXCEPTION 'Department name is required.';
    END IF;

    IF v_code = '' THEN
        RAISE EXCEPTION 'Department code is required.';
    END IF;

    IF v_dept_id IS NULL THEN
        -- Check duplicate
        IF EXISTS (SELECT 1 FROM public.departments WHERE code = v_code OR name ILIKE v_name) THEN
            RAISE EXCEPTION 'Department with code "%" or name "%" already exists.', v_code, v_name;
        END IF;

        INSERT INTO public.departments (code, name, description, is_active)
        VALUES (v_code, v_name, trim(p_description), COALESCE(p_is_active, true))
        RETURNING id INTO v_dept_id;

        v_action := 'CREATE_DEPARTMENT';
    ELSE
        -- Update existing
        IF EXISTS (SELECT 1 FROM public.departments WHERE (code = v_code OR name ILIKE v_name) AND id <> v_dept_id) THEN
            RAISE EXCEPTION 'Another department with code "%" or name "%" already exists.', v_code, v_name;
        END IF;

        UPDATE public.departments
        SET code = v_code,
            name = v_name,
            description = trim(p_description),
            is_active = COALESCE(p_is_active, true),
            updated_at = timezone('utc'::text, now())
        WHERE id = v_dept_id;

        v_action := 'UPDATE_DEPARTMENT';
    END IF;

    -- Audit record
    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (v_user_id, v_action, 'department', v_dept_id::text, jsonb_build_object('code', v_code, 'name', v_name, 'is_active', p_is_active));

    RETURN (
        SELECT jsonb_build_object(
            'id', d.id,
            'code', d.code,
            'name', d.name,
            'description', d.description,
            'is_active', d.is_active,
            'created_at', d.created_at
        )
        FROM public.departments d
        WHERE d.id = v_dept_id
    );
END;
$$;

-- RPC 4: get_academic_periods
CREATE OR REPLACE FUNCTION public.get_academic_periods(p_department_id UUID DEFAULT NULL)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_result JSONB := '[]'::jsonb;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    SELECT COALESCE(jsonb_agg(period_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', ap.id,
            'department_id', ap.department_id,
            'name', ap.name,
            'code', ap.code,
            'start_date', ap.start_date,
            'end_date', ap.end_date,
            'is_active', ap.is_active,
            'teams_count', (SELECT COUNT(*) FROM public.teams),
            'projects_count', (SELECT COUNT(*) FROM public.projects),
            'created_at', ap.created_at
        ) AS period_data
        FROM public.academic_periods ap
        WHERE (p_department_id IS NULL OR ap.department_id IS NULL OR ap.department_id = p_department_id)
        ORDER BY ap.is_active DESC, ap.start_date DESC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC 5: upsert_academic_period
CREATE OR REPLACE FUNCTION public.upsert_academic_period(
    p_id UUID DEFAULT NULL,
    p_department_id UUID DEFAULT NULL,
    p_name TEXT DEFAULT NULL,
    p_code TEXT DEFAULT NULL,
    p_start_date DATE DEFAULT NULL,
    p_end_date DATE DEFAULT NULL,
    p_is_active BOOLEAN DEFAULT FALSE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    v_user_id UUID := auth.uid();
    v_name TEXT := trim(COALESCE(p_name, ''));
    v_code TEXT := upper(trim(COALESCE(p_code, '')));
    v_period_id UUID := p_id;
    v_action TEXT;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    IF v_name = '' THEN
        RAISE EXCEPTION 'Academic period name is required.';
    END IF;

    IF v_code = '' THEN
        RAISE EXCEPTION 'Academic period code is required.';
    END IF;

    IF p_start_date IS NULL OR p_end_date IS NULL THEN
        RAISE EXCEPTION 'Start date and end date are required.';
    END IF;

    IF p_end_date < p_start_date THEN
        RAISE EXCEPTION 'End date must be on or after start date.';
    END IF;

    -- If activating this period, deactivate all others for this department/scope
    IF p_is_active = TRUE THEN
        UPDATE public.academic_periods
        SET is_active = FALSE
        WHERE (p_department_id IS NULL OR department_id IS NULL OR department_id = p_department_id);
    END IF;

    IF v_period_id IS NULL THEN
        INSERT INTO public.academic_periods (department_id, name, code, start_date, end_date, is_active)
        VALUES (p_department_id, v_name, v_code, p_start_date, p_end_date, COALESCE(p_is_active, false))
        RETURNING id INTO v_period_id;

        v_action := 'CREATE_ACADEMIC_PERIOD';
    ELSE
        UPDATE public.academic_periods
        SET department_id = p_department_id,
            name = v_name,
            code = v_code,
            start_date = p_start_date,
            end_date = p_end_date,
            is_active = COALESCE(p_is_active, is_active),
            updated_at = timezone('utc'::text, now())
        WHERE id = v_period_id;

        v_action := 'UPDATE_ACADEMIC_PERIOD';
    END IF;

    -- Audit record
    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (v_user_id, v_action, 'academic_period', v_period_id::text, jsonb_build_object('name', v_name, 'code', v_code, 'is_active', p_is_active));

    RETURN (
        SELECT jsonb_build_object(
            'id', ap.id,
            'department_id', ap.department_id,
            'name', ap.name,
            'code', ap.code,
            'start_date', ap.start_date,
            'end_date', ap.end_date,
            'is_active', ap.is_active,
            'created_at', ap.created_at
        )
        FROM public.academic_periods ap
        WHERE ap.id = v_period_id
    );
END;
$$;

-- RPC 6: get_faculty_directory_for_hod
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

    IF NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    SELECT COALESCE(jsonb_agg(fac_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', p.id,
            'full_name', p.full_name,
            'email', p.email,
            'avatar_url', p.avatar_url,
            'department', COALESCE(fp.department, p.department, 'Computer Engineering'),
            'designation', COALESCE(fp.designation, 'Assistant Professor'),
            'cabin_location', fp.cabin_location,
            'assigned_teams_count', COALESCE(assigned.cnt, 0),
            'max_teams', COALESCE(fp.max_teams, 3),
            'available_capacity', GREATEST(0, COALESCE(fp.max_teams, 3) - COALESCE(assigned.cnt, 0)),
            'is_at_capacity', (COALESCE(assigned.cnt, 0) >= COALESCE(fp.max_teams, 3)),
            'is_over_capacity', (COALESCE(assigned.cnt, 0) > COALESCE(fp.max_teams, 3)),
            'is_eligible', COALESCE(fp.is_eligible, true)
        ) AS fac_data
        FROM public.profiles p
        JOIN public.faculty_profiles fp ON fp.id = p.id
        LEFT JOIN (
            SELECT guide_id, COUNT(*) AS cnt
            FROM public.projects
            WHERE guide_id IS NOT NULL
            GROUP BY guide_id
        ) assigned ON assigned.guide_id = p.id
        WHERE p.role::text IN ('faculty', 'guide_faculty')
          AND (
              v_clean_query = '' OR
              p.full_name ILIKE '%' || v_clean_query || '%' OR
              p.email ILIKE '%' || v_clean_query || '%'
          )
          AND (
              v_clean_dept = '' OR
              v_clean_dept = 'All' OR
              COALESCE(fp.department, p.department) ILIKE v_clean_dept
          )
        ORDER BY p.full_name ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC 7: update_faculty_guide_capacity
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

    IF NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    IF NOT EXISTS (SELECT 1 FROM public.faculty_profiles WHERE id = p_faculty_id) THEN
        RAISE EXCEPTION 'Faculty profile not found.';
    END IF;

    SELECT COUNT(*) INTO v_assigned_count
    FROM public.projects
    WHERE guide_id = p_faculty_id;

    -- Update faculty profile without deleting existing project assignments
    UPDATE public.faculty_profiles
    SET max_teams = v_new_max,
        is_eligible = COALESCE(p_is_eligible, true),
        designation = COALESCE(NULLIF(trim(p_designation), ''), designation),
        department = COALESCE(NULLIF(trim(p_department), ''), department),
        updated_at = timezone('utc'::text, now())
    WHERE id = p_faculty_id;

    -- If department updated, sync to public.profiles as well
    IF p_department IS NOT NULL AND trim(p_department) <> '' THEN
        UPDATE public.profiles
        SET department = trim(p_department)
        WHERE id = p_faculty_id;
    END IF;

    -- Audit log
    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (
        v_user_id,
        'UPDATE_FACULTY_CAPACITY',
        'faculty_profile',
        p_faculty_id::text,
        jsonb_build_object(
            'new_max_teams', v_new_max,
            'is_eligible', p_is_eligible,
            'assigned_count', v_assigned_count,
            'is_over_capacity', (v_assigned_count > v_new_max)
        )
    );

    RETURN (
        SELECT jsonb_build_object(
            'id', p.id,
            'full_name', p.full_name,
            'email', p.email,
            'avatar_url', p.avatar_url,
            'department', fp.department,
            'designation', fp.designation,
            'cabin_location', fp.cabin_location,
            'assigned_teams_count', v_assigned_count,
            'max_teams', fp.max_teams,
            'available_capacity', GREATEST(0, fp.max_teams - v_assigned_count),
            'is_at_capacity', (v_assigned_count >= fp.max_teams),
            'is_over_capacity', (v_assigned_count > fp.max_teams),
            'is_eligible', fp.is_eligible
        )
        FROM public.profiles p
        JOIN public.faculty_profiles fp ON fp.id = p.id
        WHERE p.id = p_faculty_id
    );
END;
$$;

-- RPC 8: get_user_directory_for_hod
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

    IF NOT public.is_hod(v_user_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    SELECT COALESCE(jsonb_agg(user_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', p.id,
            'name', p.full_name,
            'email', p.email,
            'role', p.role::text,
            'department', COALESCE(p.department, fp.department, 'General'),
            'avatar_url', p.avatar_url,
            'is_profile_confirmed', p.is_profile_confirmed,
            'active_team_name', team_info.name,
            'created_at', p.created_at
        ) AS user_data
        FROM public.profiles p
        LEFT JOIN public.faculty_profiles fp ON fp.id = p.id
        LEFT JOIN (
            SELECT tm.student_id, t.name
            FROM public.team_members tm
            JOIN public.teams t ON t.id = tm.team_id
            WHERE tm.is_active = true
        ) team_info ON team_info.student_id = p.id
        WHERE (
            v_clean_query = '' OR
            p.full_name ILIKE '%' || v_clean_query || '%' OR
            p.email ILIKE '%' || v_clean_query || '%'
        )
        AND (
            v_clean_role = '' OR
            v_clean_role = 'all' OR
            p.role::text = v_clean_role
        )
        AND (
            v_clean_dept = '' OR
            v_clean_dept = 'All' OR
            COALESCE(p.department, fp.department) ILIKE v_clean_dept
        )
        ORDER BY p.full_name ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- ----------------------------------------------------------------------------
-- 32. REALTIME CONFIGURATION (BATCH 8)
-- ----------------------------------------------------------------------------
ALTER TABLE public.departments REPLICA IDENTITY FULL;
ALTER TABLE public.academic_periods REPLICA IDENTITY FULL;
ALTER TABLE public.admin_audit_logs REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'departments'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.departments;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'academic_periods'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.academic_periods;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'admin_audit_logs'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.admin_audit_logs;
    END IF;
END $$;

-- ----------------------------------------------------------------------------
-- 33. PERMISSIONS AND GRANTS (BATCH 8)
-- ----------------------------------------------------------------------------
GRANT ALL ON TABLE public.departments TO authenticated, service_role;
GRANT ALL ON TABLE public.academic_periods TO authenticated, service_role;
GRANT ALL ON TABLE public.admin_audit_logs TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.is_hod(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_hod_dashboard_overview() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_departments(TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.upsert_department(UUID, TEXT, TEXT, TEXT, BOOLEAN) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_academic_periods(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.upsert_academic_period(UUID, UUID, TEXT, TEXT, DATE, DATE, BOOLEAN) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_faculty_directory_for_hod(TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.update_faculty_guide_capacity(UUID, INT, BOOLEAN, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_user_directory_for_hod(TEXT, TEXT, TEXT, TEXT) TO authenticated, service_role;

-- ============================================================================
-- PROJAM — BATCH 9: HOD REVIEW MANAGEMENT & SCHEDULING
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 34. REVIEW MANAGEMENT & SCHEDULING TABLES (BATCH 9)
-- ----------------------------------------------------------------------------

-- Table: review_rounds
CREATE TABLE IF NOT EXISTS public.review_rounds (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    department_id UUID NOT NULL REFERENCES public.departments(id) ON DELETE RESTRICT,
    academic_period_id UUID NOT NULL REFERENCES public.academic_periods(id) ON DELETE RESTRICT,
    name TEXT NOT NULL,
    description TEXT,
    review_number INT NOT NULL CHECK (review_number > 0),
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    status TEXT NOT NULL DEFAULT 'draft' CHECK (status IN ('draft', 'published', 'in_progress', 'completed', 'cancelled')),
    created_by UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT chk_review_dates CHECK (end_date >= start_date),
    CONSTRAINT uq_dept_period_review_num UNIQUE (department_id, academic_period_id, review_number)
);

CREATE INDEX IF NOT EXISTS idx_review_rounds_dept ON public.review_rounds(department_id);
CREATE INDEX IF NOT EXISTS idx_review_rounds_period ON public.review_rounds(academic_period_id);
CREATE INDEX IF NOT EXISTS idx_review_rounds_status ON public.review_rounds(status);

-- Table: evaluation_criteria
CREATE TABLE IF NOT EXISTS public.evaluation_criteria (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_round_id UUID NOT NULL REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    description TEXT,
    max_marks NUMERIC(5,2) NOT NULL CHECK (max_marks > 0),
    display_order INT NOT NULL DEFAULT 1,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_review_criterion_name UNIQUE (review_round_id, name)
);

CREATE INDEX IF NOT EXISTS idx_criteria_review ON public.evaluation_criteria(review_round_id);
CREATE INDEX IF NOT EXISTS idx_criteria_order ON public.evaluation_criteria(review_round_id, display_order);

-- Table: review_panels
CREATE TABLE IF NOT EXISTS public.review_panels (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_round_id UUID NOT NULL REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    description TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_review_panel_name UNIQUE (review_round_id, name)
);

CREATE INDEX IF NOT EXISTS idx_panels_review ON public.review_panels(review_round_id);

-- Table: panel_faculty_assignments
CREATE TABLE IF NOT EXISTS public.panel_faculty_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    panel_id UUID NOT NULL REFERENCES public.review_panels(id) ON DELETE CASCADE,
    faculty_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    role TEXT NOT NULL DEFAULT 'reviewer' CHECK (role IN ('chair', 'reviewer')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_panel_faculty UNIQUE (panel_id, faculty_id)
);

CREATE INDEX IF NOT EXISTS idx_pfa_panel ON public.panel_faculty_assignments(panel_id);
CREATE INDEX IF NOT EXISTS idx_pfa_faculty ON public.panel_faculty_assignments(faculty_id);

-- Table: review_team_schedules
CREATE TABLE IF NOT EXISTS public.review_team_schedules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_round_id UUID NOT NULL REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE RESTRICT,
    panel_id UUID REFERENCES public.review_panels(id) ON DELETE SET NULL,
    scheduled_date DATE NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    location TEXT NOT NULL,
    status TEXT NOT NULL DEFAULT 'scheduled' CHECK (status IN ('scheduled', 'in_progress', 'completed', 'cancelled')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT chk_schedule_times CHECK (end_time > start_time),
    CONSTRAINT uq_review_round_team UNIQUE (review_round_id, team_id)
);

CREATE INDEX IF NOT EXISTS idx_rts_review ON public.review_team_schedules(review_round_id);
CREATE INDEX IF NOT EXISTS idx_rts_team ON public.review_team_schedules(team_id);
CREATE INDEX IF NOT EXISTS idx_rts_panel ON public.review_team_schedules(panel_id);
CREATE INDEX IF NOT EXISTS idx_rts_schedule ON public.review_team_schedules(scheduled_date, start_time);

-- ----------------------------------------------------------------------------
-- 35. SECURITY CONSTRAINTS, VALIDATIONS & TRIGGERS (BATCH 9 & UNIFIED FACULTY ARCHITECTURE)
-- ----------------------------------------------------------------------------

-- NOTE: Guides attend review sessions as observers for their guided teams and as
-- evaluators for non-guided teams. Guide exclusion from evaluation is enforced
-- on marks submission (save_student_evaluation_draft & submit_student_evaluation),
-- so guides are fully permitted to be on the review panel and attend team reviews.
DROP TRIGGER IF EXISTS trg_check_guide_conflict_schedule ON public.review_team_schedules;
DROP TRIGGER IF EXISTS trg_check_guide_conflict_panel_faculty ON public.panel_faculty_assignments;
DROP FUNCTION IF EXISTS public.check_guide_review_panel_conflict();

-- Check: Prevent overlapping faculty assignments across different panels on the same date/time
CREATE OR REPLACE FUNCTION public.check_faculty_schedule_overlap()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_conflict_faculty TEXT;
    v_conflict_date DATE;
    v_conflict_start TIME;
    v_conflict_end TIME;
BEGIN
    IF NEW.panel_id IS NULL THEN
        RETURN NEW;
    END IF;

    -- Check if any faculty in NEW.panel_id is scheduled in another session on the same date with overlapping time
    SELECT prof.full_name, rts.scheduled_date, rts.start_time, rts.end_time
    INTO v_conflict_faculty, v_conflict_date, v_conflict_start, v_conflict_end
    FROM public.panel_faculty_assignments target_pfa
    JOIN public.panel_faculty_assignments other_pfa ON other_pfa.faculty_id = target_pfa.faculty_id
    JOIN public.review_team_schedules rts ON rts.panel_id = other_pfa.panel_id
    JOIN public.profiles prof ON prof.id = target_pfa.faculty_id
    WHERE target_pfa.panel_id = NEW.panel_id
      AND rts.id != COALESCE(NEW.id, '00000000-0000-0000-0000-000000000000'::uuid)
      AND rts.scheduled_date = NEW.scheduled_date
      AND (
          (NEW.start_time, NEW.end_time) OVERLAPS (rts.start_time, rts.end_time)
      )
    LIMIT 1;

    IF v_conflict_faculty IS NOT NULL THEN
        RAISE EXCEPTION 'Schedule Conflict: Reviewer "%" is already assigned to a review session on % from % to %.',
            v_conflict_faculty, v_conflict_date, v_conflict_start, v_conflict_end;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_check_faculty_schedule_overlap ON public.review_team_schedules;
CREATE TRIGGER trg_check_faculty_schedule_overlap
    BEFORE INSERT OR UPDATE OF scheduled_date, start_time, end_time, panel_id ON public.review_team_schedules
    FOR EACH ROW
    EXECUTE FUNCTION public.check_faculty_schedule_overlap();

-- ----------------------------------------------------------------------------
-- 36. REVIEW MANAGEMENT RPCs (BATCH 9)
-- ----------------------------------------------------------------------------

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

    -- Upcoming teams assigned to published reviews
    SELECT COUNT(DISTINCT rts.team_id)
    INTO v_upcoming_teams
    FROM public.review_team_schedules rts
    JOIN public.review_rounds rr ON rr.id = rts.review_round_id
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
            'department_id', rr.department_id,
            'department_name', d.name,
            'department_code', d.code,
            'academic_period_id', rr.academic_period_id,
            'academic_period_name', ap.name,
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
                SELECT COUNT(*) FROM public.review_team_schedules rts WHERE rts.review_round_id = rr.id
            ),
            'assigned_faculty_count', (
                SELECT COUNT(DISTINCT pfa.faculty_id)
                FROM public.panel_faculty_assignments pfa
                JOIN public.review_panels rp ON rp.id = pfa.panel_id
                WHERE rp.review_round_id = rr.id
            ),
            'total_criteria_count', (
                SELECT COUNT(*) FROM public.evaluation_criteria ec WHERE ec.review_round_id = rr.id
            ),
            'total_max_marks', (
                SELECT COALESCE(SUM(ec.max_marks), 0.0) FROM public.evaluation_criteria ec WHERE ec.review_round_id = rr.id
            )
        ) AS round_data
        FROM public.review_rounds rr
        JOIN public.departments d ON d.id = rr.department_id
        JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        WHERE (p_department_id IS NULL OR rr.department_id = p_department_id)
          AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id)
          AND (v_clean_status = '' OR v_clean_status = 'all' OR rr.status = v_clean_status)
          AND (v_clean_query = '' OR rr.name ILIKE '%' || v_clean_query || '%' OR d.name ILIKE '%' || v_clean_query || '%')
        ORDER BY rr.start_date DESC, rr.review_number ASC
    ) sub;

    RETURN v_result;
END;
$$;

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

    -- If department not supplied, pick default or HOD's department
    IF v_dept_id IS NULL THEN
        SELECT COALESCE(p.department_id, (SELECT id FROM public.departments WHERE is_active = true LIMIT 1))
        INTO v_dept_id
        FROM public.profiles p WHERE p.id = v_caller_id;
    END IF;

    -- If academic period not supplied, pick active period
    IF v_period_id IS NULL THEN
        SELECT id INTO v_period_id
        FROM public.academic_periods
        WHERE is_active = true
        LIMIT 1;
    END IF;

    IF v_dept_id IS NULL OR v_period_id IS NULL THEN
        RAISE EXCEPTION 'Department and Academic Period are required.';
    END IF;

    -- If updating, check status lock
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
            description = TRIM(p_description),
            department_id = v_dept_id,
            academic_period_id = v_period_id,
            review_number = p_review_number,
            start_date = p_start_date,
            end_date = p_end_date,
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id
        RETURNING id INTO v_round_id;

        INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
        VALUES (v_caller_id, 'UPDATE_REVIEW_ROUND', 'review_rounds', v_round_id::text,
                jsonb_build_object('name', p_name, 'review_number', p_review_number, 'status', v_current_status));
    ELSE
        -- Insert new review round in draft status
        INSERT INTO public.review_rounds (
            department_id, academic_period_id, name, description, review_number,
            start_date, end_date, status, created_by
        )
        VALUES (
            v_dept_id, v_period_id, TRIM(p_name), TRIM(p_description), p_review_number,
            p_start_date, p_end_date, 'draft', v_caller_id
        )
        RETURNING id INTO v_round_id;

        INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
        VALUES (v_caller_id, 'CREATE_REVIEW_ROUND', 'review_rounds', v_round_id::text,
                jsonb_build_object('name', p_name, 'review_number', p_review_number, 'status', 'draft'));
    END IF;

    SELECT round_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rr.id,
            'department_id', rr.department_id,
            'department_name', d.name,
            'department_code', d.code,
            'academic_period_id', rr.academic_period_id,
            'academic_period_name', ap.name,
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
        JOIN public.departments d ON d.id = rr.department_id
        JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        WHERE rr.id = v_round_id
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Cancel Review Round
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
    v_current_status TEXT;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can cancel review rounds.';
    END IF;

    SELECT status INTO v_current_status FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_current_status IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    IF v_current_status = 'completed' THEN
        RAISE EXCEPTION 'Cannot cancel a completed review round.';
    END IF;

    UPDATE public.review_rounds
    SET status = 'cancelled',
        updated_at = timezone('utc'::text, now())
    WHERE id = p_review_round_id;

    UPDATE public.review_team_schedules
    SET status = 'cancelled',
        updated_at = timezone('utc'::text, now())
    WHERE review_round_id = p_review_round_id;

    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (v_caller_id, 'CANCEL_REVIEW_ROUND', 'review_rounds', p_review_round_id::text,
            jsonb_build_object('reason', p_reason, 'previous_status', v_current_status));

    RETURN jsonb_build_object('success', true, 'status', 'cancelled');
END;
$$;

-- RPC: Evaluation Criteria CRUD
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
            'review_round_id', ec.review_round_id,
            'name', ec.name,
            'description', ec.description,
            'max_marks', ec.max_marks,
            'display_order', ec.display_order,
            'created_at', ec.created_at,
            'updated_at', ec.updated_at
        ) AS crit_data
        FROM public.evaluation_criteria ec
        WHERE ec.review_round_id = p_review_round_id
        ORDER BY ec.display_order ASC, ec.created_at ASC
    ) sub;

    RETURN v_result;
END;
$$;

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
    v_round_status TEXT;
    v_crit_id UUID;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can configure evaluation criteria.';
    END IF;

    IF p_review_round_id IS NULL THEN
        RAISE EXCEPTION 'Review round ID is required.';
    END IF;

    SELECT status INTO v_round_status FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round_status IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    IF v_round_status IN ('in_progress', 'completed') THEN
        RAISE EXCEPTION 'Cannot modify criteria for a review that is %.', v_round_status;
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
            description = TRIM(p_description),
            max_marks = p_max_marks,
            display_order = COALESCE(p_display_order, 1),
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id AND review_round_id = p_review_round_id
        RETURNING id INTO v_crit_id;
    ELSE
        INSERT INTO public.evaluation_criteria (
            review_round_id, name, description, max_marks, display_order
        )
        VALUES (
            p_review_round_id, TRIM(p_name), TRIM(p_description), p_max_marks,
            COALESCE(p_display_order, (
                SELECT COALESCE(MAX(display_order), 0) + 1 FROM public.evaluation_criteria WHERE review_round_id = p_review_round_id
            ))
        )
        RETURNING id INTO v_crit_id;
    END IF;

    SELECT crit_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', ec.id,
            'review_round_id', ec.review_round_id,
            'name', ec.name,
            'description', ec.description,
            'max_marks', ec.max_marks,
            'display_order', ec.display_order,
            'created_at', ec.created_at,
            'updated_at', ec.updated_at
        ) AS crit_data
        FROM public.evaluation_criteria ec
        WHERE ec.id = v_crit_id
    ) sub;

    RETURN v_result;
END;
$$;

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
    v_round_status TEXT;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can delete evaluation criteria.';
    END IF;

    SELECT status INTO v_round_status FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round_status IN ('in_progress', 'completed') THEN
        RAISE EXCEPTION 'Cannot delete criteria for a review that is %.', v_round_status;
    END IF;

    DELETE FROM public.evaluation_criteria
    WHERE id = p_id AND review_round_id = p_review_round_id;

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
    v_round_status TEXT;
    v_idx INT;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can reorder evaluation criteria.';
    END IF;

    SELECT status INTO v_round_status FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round_status IN ('in_progress', 'completed') THEN
        RAISE EXCEPTION 'Cannot reorder criteria for a review that is %.', v_round_status;
    END IF;

    FOR v_idx IN 1 .. array_length(p_criterion_ids, 1) LOOP
        UPDATE public.evaluation_criteria
        SET display_order = v_idx,
            updated_at = timezone('utc'::text, now())
        WHERE id = p_criterion_ids[v_idx] AND review_round_id = p_review_round_id;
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
    v_dept_id UUID;
    v_period_id UUID;
    v_result JSONB;
BEGIN
    SELECT department_id, academic_period_id
    INTO v_dept_id, v_period_id
    FROM public.review_rounds
    WHERE id = p_review_round_id;

    IF v_dept_id IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    SELECT COALESCE(jsonb_agg(team_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'team_id', t.id,
            'team_name', t.name,
            'project_title', p.title,
            'project_id', p.id,
            'leader_name', leader.full_name,
            'leader_email', leader.email,
            'guide_id', p.guide_id,
            'guide_name', guide.full_name,
            'department_id', v_dept_id,
            'is_assigned_to_review', EXISTS (
                SELECT 1 FROM public.review_team_schedules rts
                WHERE rts.review_round_id = p_review_round_id AND rts.team_id = t.id
            )
        ) AS team_data
        FROM public.teams t
        JOIN public.projects p ON p.team_id = t.id
        JOIN public.profiles leader ON leader.id = t.leader_id
        LEFT JOIN public.profiles guide ON guide.id = p.guide_id
        WHERE (v_clean_query = '' OR t.name ILIKE '%' || v_clean_query || '%' OR p.title ILIKE '%' || v_clean_query || '%')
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
            'review_round_id', rts.review_round_id,
            'team_id', rts.team_id,
            'team_name', t.name,
            'project_title', p.title,
            'leader_name', leader.full_name,
            'guide_id', p.guide_id,
            'guide_name', guide.full_name,
            'panel_id', rts.panel_id,
            'panel_name', rp.name,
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
        JOIN public.projects p ON p.team_id = t.id
        JOIN public.profiles leader ON leader.id = t.leader_id
        LEFT JOIN public.profiles guide ON guide.id = p.guide_id
        LEFT JOIN public.review_panels rp ON rp.id = rts.panel_id
        WHERE rts.review_round_id = p_review_round_id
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
    v_round_status TEXT;
    v_guide_id UUID;
    v_schedule_id UUID;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can schedule team reviews.';
    END IF;

    IF p_review_round_id IS NULL OR p_team_id IS NULL THEN
        RAISE EXCEPTION 'Review round ID and Team ID are required.';
    END IF;

    SELECT status INTO v_round_status FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round_status IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    IF v_round_status IN ('completed', 'cancelled') THEN
        RAISE EXCEPTION 'Cannot modify schedules for a review that is %.', v_round_status;
    END IF;

    IF p_scheduled_date IS NULL OR p_start_time IS NULL OR p_end_time IS NULL THEN
        RAISE EXCEPTION 'Scheduled date, start time, and end time are required.';
    END IF;

    IF p_end_time <= p_start_time THEN
        RAISE EXCEPTION 'End time must be later than start time.';
    END IF;

    IF TRIM(COALESCE(p_location, '')) = '' THEN
        RAISE EXCEPTION 'Location or room is required.';
    END IF;

    -- Validate team's own guide is not on assigned panel
    IF p_panel_id IS NOT NULL THEN
        SELECT p.guide_id INTO v_guide_id FROM public.projects p WHERE p.team_id = p_team_id;
        IF v_guide_id IS NOT NULL AND EXISTS (
            SELECT 1 FROM public.panel_faculty_assignments pfa
            WHERE pfa.panel_id = p_panel_id AND pfa.faculty_id = v_guide_id
        ) THEN
            RAISE EXCEPTION 'Conflict: The team''s project guide cannot be a reviewer on their assigned review panel.';
        END IF;
    END IF;

    -- Upsert schedule
    IF p_id IS NOT NULL THEN
        UPDATE public.review_team_schedules
        SET panel_id = p_panel_id,
            scheduled_date = p_scheduled_date,
            start_time = p_start_time,
            end_time = p_end_time,
            location = TRIM(p_location),
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id AND review_round_id = p_review_round_id
        RETURNING id INTO v_schedule_id;
    ELSE
        INSERT INTO public.review_team_schedules (
            review_round_id, team_id, panel_id, scheduled_date, start_time, end_time, location
        )
        VALUES (
            p_review_round_id, p_team_id, p_panel_id, p_scheduled_date, p_start_time, p_end_time, TRIM(p_location)
        )
        ON CONFLICT (review_round_id, team_id) DO UPDATE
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
            'review_round_id', rts.review_round_id,
            'team_id', rts.team_id,
            'team_name', t.name,
            'project_title', p.title,
            'leader_name', leader.full_name,
            'guide_id', p.guide_id,
            'guide_name', guide.full_name,
            'panel_id', rts.panel_id,
            'panel_name', rp.name,
            'scheduled_date', rts.scheduled_date,
            'start_time', rts.start_time,
            'end_time', rts.end_time,
            'location', rts.location,
            'status', rts.status
        ) AS sched_data
        FROM public.review_team_schedules rts
        JOIN public.teams t ON t.id = rts.team_id
        JOIN public.projects p ON p.team_id = t.id
        JOIN public.profiles leader ON leader.id = t.leader_id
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
    v_round_status TEXT;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can remove teams from review rounds.';
    END IF;

    SELECT status INTO v_round_status FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round_status IN ('in_progress', 'completed') THEN
        RAISE EXCEPTION 'Cannot remove teams from a review that is %.', v_round_status;
    END IF;

    DELETE FROM public.review_team_schedules
    WHERE review_round_id = p_review_round_id AND team_id = p_team_id;

    RETURN true;
END;
$$;

-- RPC: Review Panels Management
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
            'review_round_id', rp.review_round_id,
            'name', rp.name,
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
        WHERE rp.review_round_id = p_review_round_id
        ORDER BY rp.name ASC
    ) sub;

    RETURN v_result;
END;
$$;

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
    v_round_status TEXT;
    v_panel_id UUID;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can configure review panels.';
    END IF;

    IF p_review_round_id IS NULL THEN
        RAISE EXCEPTION 'Review round ID is required.';
    END IF;

    SELECT status INTO v_round_status FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round_status IN ('in_progress', 'completed') THEN
        RAISE EXCEPTION 'Cannot modify panels for a review that is %.', v_round_status;
    END IF;

    IF TRIM(COALESCE(p_name, '')) = '' THEN
        RAISE EXCEPTION 'Panel name cannot be empty.';
    END IF;

    IF p_id IS NOT NULL THEN
        UPDATE public.review_panels
        SET name = TRIM(p_name),
            description = TRIM(p_description),
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id AND review_round_id = p_review_round_id
        RETURNING id INTO v_panel_id;
    ELSE
        INSERT INTO public.review_panels (review_round_id, name, description)
        VALUES (p_review_round_id, TRIM(p_name), TRIM(p_description))
        RETURNING id INTO v_panel_id;
    END IF;

    SELECT panel_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rp.id,
            'review_round_id', rp.review_round_id,
            'name', rp.name,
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
    v_round_status TEXT;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can delete review panels.';
    END IF;

    SELECT rr.status INTO v_round_status
    FROM public.review_panels rp
    JOIN public.review_rounds rr ON rr.id = rp.review_round_id
    WHERE rp.id = p_panel_id;

    IF v_round_status IN ('in_progress', 'completed') THEN
        RAISE EXCEPTION 'Cannot delete panels for a review that is %.', v_round_status;
    END IF;

    -- Unlink assigned teams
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
    v_round_id UUID;
    v_round_status TEXT;
    v_is_eligible BOOLEAN;
    v_assignment_id UUID;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can assign faculty to review panels.';
    END IF;

    SELECT rp.review_round_id, rr.status
    INTO v_round_id, v_round_status
    FROM public.review_panels rp
    JOIN public.review_rounds rr ON rr.id = rp.review_round_id
    WHERE rp.id = p_panel_id;

    IF v_round_status IN ('in_progress', 'completed') THEN
        RAISE EXCEPTION 'Cannot modify faculty assignments for a review that is %.', v_round_status;
    END IF;

    -- Check faculty eligibility
    SELECT is_eligible INTO v_is_eligible FROM public.faculty_profiles WHERE id = p_faculty_id;
    IF v_is_eligible IS FALSE THEN
        RAISE EXCEPTION 'Selected faculty member is not marked as eligible for review assignments.';
    END IF;

    -- Check if faculty is guide for any team scheduled on this panel
    IF EXISTS (
        SELECT 1 FROM public.review_team_schedules rts
        JOIN public.projects p ON p.team_id = rts.team_id
        WHERE rts.panel_id = p_panel_id AND p.guide_id = p_faculty_id
    ) THEN
        RAISE EXCEPTION 'Conflict: This faculty member is the assigned guide for a team scheduled with this panel.';
    END IF;

    INSERT INTO public.panel_faculty_assignments (panel_id, faculty_id, role)
    VALUES (p_panel_id, p_faculty_id, COALESCE(p_role, 'reviewer'))
    ON CONFLICT (panel_id, faculty_id) DO UPDATE
    SET role = EXCLUDED.role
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
    v_round_status TEXT;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can remove faculty from review panels.';
    END IF;

    SELECT rr.status INTO v_round_status
    FROM public.review_panels rp
    JOIN public.review_rounds rr ON rr.id = rp.review_round_id
    WHERE rp.id = p_panel_id;

    IF v_round_status IN ('in_progress', 'completed') THEN
        RAISE EXCEPTION 'Cannot modify faculty assignments for a review that is %.', v_round_status;
    END IF;

    DELETE FROM public.panel_faculty_assignments
    WHERE panel_id = p_panel_id AND faculty_id = p_faculty_id;

    RETURN true;
END;
$$;

-- RPC: Validate Review Round for Publication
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
    v_conflict RECORD;
BEGIN
    SELECT * INTO v_round FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round.id IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    -- 1. Criteria check
    SELECT COUNT(*) INTO v_criteria_count FROM public.evaluation_criteria WHERE review_round_id = p_review_round_id;
    IF v_criteria_count = 0 THEN
        v_missing_reqs := v_missing_reqs || '["Configure at least one evaluation criterion"]'::jsonb;
    END IF;

    -- 2. Teams check
    SELECT COUNT(*) INTO v_teams_count FROM public.review_team_schedules WHERE review_round_id = p_review_round_id;
    IF v_teams_count = 0 THEN
        v_missing_reqs := v_missing_reqs || '["Assign at least one team to this review round"]'::jsonb;
    END IF;

    -- 3. Panels check
    SELECT COUNT(*) INTO v_panels_count FROM public.review_panels WHERE review_round_id = p_review_round_id;
    IF v_panels_count = 0 THEN
        v_missing_reqs := v_missing_reqs || '["Create at least one review panel with assigned faculty reviewers"]'::jsonb;
    ELSE
        SELECT COUNT(*) INTO v_panels_without_faculty
        FROM public.review_panels rp
        WHERE rp.review_round_id = p_review_round_id
          AND NOT EXISTS (SELECT 1 FROM public.panel_faculty_assignments pfa WHERE pfa.panel_id = rp.id);
        IF v_panels_without_faculty > 0 THEN
            v_missing_reqs := v_missing_reqs || jsonb_build_array(format('%s review panel(s) have no faculty reviewers assigned', v_panels_without_faculty));
        END IF;
    END IF;

    -- 4. Complete Scheduling check
    SELECT COUNT(*) INTO v_unscheduled_teams_count
    FROM public.review_team_schedules rts
    WHERE rts.review_round_id = p_review_round_id
      AND (rts.panel_id IS NULL OR rts.scheduled_date IS NULL OR rts.start_time IS NULL OR rts.end_time IS NULL OR TRIM(rts.location) = '');
    IF v_unscheduled_teams_count > 0 THEN
        v_missing_reqs := v_missing_reqs || jsonb_build_array(format('%s assigned team(s) lack a review panel, slot, or room location', v_unscheduled_teams_count));
    END IF;

    -- 5. Guide Conflict Check
    FOR v_conflict IN
        SELECT t.name AS team_name, prof.full_name AS guide_name, rp.name AS panel_name
        FROM public.review_team_schedules rts
        JOIN public.projects p ON p.team_id = rts.team_id
        JOIN public.teams t ON t.id = rts.team_id
        JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id AND pfa.faculty_id = p.guide_id
        JOIN public.profiles prof ON prof.id = p.guide_id
        JOIN public.review_panels rp ON rp.id = rts.panel_id
        WHERE rts.review_round_id = p_review_round_id
    LOOP
        v_conflicts := v_conflicts || jsonb_build_array(format('Guide Conflict: Faculty "%s" guides team "%s" and is assigned to their review panel "%s"', v_conflict.guide_name, v_conflict.team_name, v_conflict.panel_name));
    END LOOP;

    RETURN jsonb_build_object(
        'is_valid', (jsonb_array_length(v_missing_reqs) = 0 AND jsonb_array_length(v_conflicts) = 0),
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

    -- Perform comprehensive validation
    v_validation := public.validate_review_round(p_review_round_id);
    v_is_valid := (v_validation->>'is_valid')::boolean;

    IF NOT v_is_valid THEN
        RAISE EXCEPTION 'Cannot publish review round. Requirements or conflicts pending: %', v_validation->>'missing_requirements';
    END IF;

    UPDATE public.review_rounds
    SET status = 'published',
        updated_at = timezone('utc'::text, now())
    WHERE id = p_review_round_id;

    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (v_caller_id, 'PUBLISH_REVIEW_ROUND', 'review_rounds', p_review_round_id::text,
            jsonb_build_object('published_at', now(), 'status', 'published'));

    SELECT round_data INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rr.id,
            'department_id', rr.department_id,
            'department_name', d.name,
            'department_code', d.code,
            'academic_period_id', rr.academic_period_id,
            'academic_period_name', ap.name,
            'name', rr.name,
            'description', rr.description,
            'review_number', rr.review_number,
            'start_date', rr.start_date,
            'end_date', rr.end_date,
            'status', rr.status,
            'updated_at', rr.updated_at
        ) AS round_data
        FROM public.review_rounds rr
        JOIN public.departments d ON d.id = rr.department_id
        JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        WHERE rr.id = p_review_round_id
    ) sub;

    RETURN v_result;
END;
$$;

-- ----------------------------------------------------------------------------
-- 37. ROW LEVEL SECURITY (BATCH 9)
-- ----------------------------------------------------------------------------
ALTER TABLE public.review_rounds ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.evaluation_criteria ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.review_panels ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.panel_faculty_assignments ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.review_team_schedules ENABLE ROW LEVEL SECURITY;

-- Review Rounds Policies
DROP POLICY IF EXISTS "HODs can manage review rounds" ON public.review_rounds;
CREATE POLICY "HODs can manage review rounds"
    ON public.review_rounds FOR ALL
    TO authenticated
    USING (public.is_hod(auth.uid()))
    WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "Users can view published review rounds" ON public.review_rounds;
CREATE POLICY "Users can view published review rounds"
    ON public.review_rounds FOR SELECT
    TO authenticated
    USING (status IN ('published', 'in_progress', 'completed'));

-- Evaluation Criteria Policies
DROP POLICY IF EXISTS "HODs can manage evaluation criteria" ON public.evaluation_criteria;
CREATE POLICY "HODs can manage evaluation criteria"
    ON public.evaluation_criteria FOR ALL
    TO authenticated
    USING (public.is_hod(auth.uid()))
    WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "Users can view criteria for published reviews" ON public.evaluation_criteria;
CREATE POLICY "Users can view criteria for published reviews"
    ON public.evaluation_criteria FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.review_rounds rr
            WHERE rr.id = evaluation_criteria.review_round_id
              AND rr.status IN ('published', 'in_progress', 'completed')
        )
    );

-- Review Panels Policies
DROP POLICY IF EXISTS "HODs can manage review panels" ON public.review_panels;
CREATE POLICY "HODs can manage review panels"
    ON public.review_panels FOR ALL
    TO authenticated
    USING (public.is_hod(auth.uid()))
    WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "Faculty can view panels they are assigned to or for published reviews" ON public.review_panels;
CREATE POLICY "Faculty can view panels they are assigned to or for published reviews"
    ON public.review_panels FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.panel_faculty_assignments pfa
            WHERE pfa.panel_id = review_panels.id AND pfa.faculty_id = auth.uid()
        )
        OR EXISTS (
            SELECT 1 FROM public.review_rounds rr
            WHERE rr.id = review_panels.review_round_id
              AND rr.status IN ('published', 'in_progress', 'completed')
        )
    );

-- Panel Faculty Assignments Policies
DROP POLICY IF EXISTS "HODs can manage panel faculty assignments" ON public.panel_faculty_assignments;
CREATE POLICY "HODs can manage panel faculty assignments"
    ON public.panel_faculty_assignments FOR ALL
    TO authenticated
    USING (public.is_hod(auth.uid()))
    WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "Users can view faculty assignments for published reviews" ON public.panel_faculty_assignments;
CREATE POLICY "Users can view faculty assignments for published reviews"
    ON public.panel_faculty_assignments FOR SELECT
    TO authenticated
    USING (
        faculty_id = auth.uid()
        OR EXISTS (
            SELECT 1 FROM public.review_panels rp
            JOIN public.review_rounds rr ON rr.id = rp.review_round_id
            WHERE rp.id = panel_faculty_assignments.panel_id
              AND rr.status IN ('published', 'in_progress', 'completed')
        )
    );

-- Review Team Schedules Policies
DROP POLICY IF EXISTS "HODs can manage team schedules" ON public.review_team_schedules;
CREATE POLICY "HODs can manage team schedules"
    ON public.review_team_schedules FOR ALL
    TO authenticated
    USING (public.is_hod(auth.uid()))
    WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "Students and Faculty can view their scheduled sessions" ON public.review_team_schedules;
CREATE POLICY "Students and Faculty can view their scheduled sessions"
    ON public.review_team_schedules FOR SELECT
    TO authenticated
    USING (
        -- Students in the team
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.team_id = review_team_schedules.team_id
              AND tm.user_id = auth.uid()
              AND tm.is_active = true
        )
        -- Or guide of the team
        OR EXISTS (
            SELECT 1 FROM public.projects p
            WHERE p.team_id = review_team_schedules.team_id AND p.guide_id = auth.uid()
        )
        -- Or faculty on the panel
        OR EXISTS (
            SELECT 1 FROM public.panel_faculty_assignments pfa
            WHERE pfa.panel_id = review_team_schedules.panel_id AND pfa.faculty_id = auth.uid()
        )
        -- Or published reviews
        OR EXISTS (
            SELECT 1 FROM public.review_rounds rr
            WHERE rr.id = review_team_schedules.review_round_id
              AND rr.status IN ('published', 'in_progress', 'completed')
        )
    );

-- ----------------------------------------------------------------------------
-- 38. REALTIME CONFIGURATION & GRANTS (BATCH 9)
-- ----------------------------------------------------------------------------
ALTER TABLE public.review_rounds REPLICA IDENTITY FULL;
ALTER TABLE public.evaluation_criteria REPLICA IDENTITY FULL;
ALTER TABLE public.review_panels REPLICA IDENTITY FULL;
ALTER TABLE public.panel_faculty_assignments REPLICA IDENTITY FULL;
ALTER TABLE public.review_team_schedules REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'review_rounds'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.review_rounds;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'evaluation_criteria'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.evaluation_criteria;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'review_panels'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.review_panels;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'panel_faculty_assignments'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.panel_faculty_assignments;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'review_team_schedules'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.review_team_schedules;
    END IF;
END $$;

GRANT ALL ON TABLE public.review_rounds TO authenticated, service_role;
GRANT ALL ON TABLE public.evaluation_criteria TO authenticated, service_role;
GRANT ALL ON TABLE public.review_panels TO authenticated, service_role;
GRANT ALL ON TABLE public.panel_faculty_assignments TO authenticated, service_role;
GRANT ALL ON TABLE public.review_team_schedules TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.get_review_dashboard_stats(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_review_rounds(UUID, UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.upsert_review_round(UUID, UUID, UUID, TEXT, TEXT, INT, DATE, DATE) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.cancel_review_round(UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_evaluation_criteria(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.upsert_evaluation_criterion(UUID, UUID, TEXT, TEXT, NUMERIC, INT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.delete_evaluation_criterion(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.reorder_evaluation_criteria(UUID, UUID[]) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_eligible_teams_for_review(UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_review_team_schedules(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.schedule_review_team(UUID, UUID, UUID, UUID, DATE, TIME, TIME, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.remove_team_from_review(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_review_panels(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.upsert_review_panel(UUID, UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.delete_review_panel(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.assign_faculty_to_panel(UUID, UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.remove_faculty_from_panel(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.validate_review_round(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.publish_review_round(UUID) TO authenticated, service_role;

-- ============================================================================
-- PROJAM — BATCH 10: REVIEW PANEL FACULTY & STUDENT EVALUATION SYSTEM
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 39. STUDENT EVALUATION TABLES (BATCH 10)
-- ----------------------------------------------------------------------------

-- Table: student_evaluations
CREATE TABLE IF NOT EXISTS public.student_evaluations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_round_id UUID NOT NULL REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    schedule_id UUID NOT NULL REFERENCES public.review_team_schedules(id) ON DELETE CASCADE,
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE RESTRICT,
    student_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    reviewer_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    status TEXT NOT NULL DEFAULT 'draft' CHECK (status IN ('draft', 'submitted')),
    total_obtained_marks NUMERIC(6,2) NOT NULL DEFAULT 0.0 CHECK (total_obtained_marks >= 0),
    max_possible_marks NUMERIC(6,2) NOT NULL DEFAULT 0.0 CHECK (max_possible_marks >= 0),
    comments TEXT,
    submitted_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_review_student_reviewer UNIQUE (review_round_id, student_id, reviewer_id)
);

CREATE INDEX IF NOT EXISTS idx_student_eval_round ON public.student_evaluations(review_round_id);
CREATE INDEX IF NOT EXISTS idx_student_eval_schedule ON public.student_evaluations(schedule_id);
CREATE INDEX IF NOT EXISTS idx_student_eval_student ON public.student_evaluations(student_id);
CREATE INDEX IF NOT EXISTS idx_student_eval_reviewer ON public.student_evaluations(reviewer_id);
CREATE INDEX IF NOT EXISTS idx_student_eval_status ON public.student_evaluations(status);

-- Table: evaluation_marks (Marks for each criterion)
CREATE TABLE IF NOT EXISTS public.evaluation_marks (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    evaluation_id UUID NOT NULL REFERENCES public.student_evaluations(id) ON DELETE CASCADE,
    criterion_id UUID NOT NULL REFERENCES public.evaluation_criteria(id) ON DELETE RESTRICT,
    marks_obtained NUMERIC(5,2) NOT NULL DEFAULT 0.0 CHECK (marks_obtained >= 0),
    max_marks NUMERIC(5,2) NOT NULL CHECK (max_marks > 0),
    comments TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_eval_criterion UNIQUE (evaluation_id, criterion_id),
    CONSTRAINT chk_marks_not_exceed_max CHECK (marks_obtained <= max_marks)
);

CREATE INDEX IF NOT EXISTS idx_eval_marks_eval ON public.evaluation_marks(evaluation_id);
CREATE INDEX IF NOT EXISTS idx_eval_marks_crit ON public.evaluation_marks(criterion_id);

-- Table: student_evaluation_results (Aggregated / Averaged student score per review round)
CREATE TABLE IF NOT EXISTS public.student_evaluation_results (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_round_id UUID NOT NULL REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE RESTRICT,
    student_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    total_evaluations_count INT NOT NULL DEFAULT 0,
    total_evaluators_count INT NOT NULL DEFAULT 0,
    average_score NUMERIC(6,2) NOT NULL DEFAULT 0.0,
    max_possible_marks NUMERIC(6,2) NOT NULL DEFAULT 0.0,
    percentage NUMERIC(5,2) NOT NULL DEFAULT 0.0,
    is_published BOOLEAN NOT NULL DEFAULT FALSE,
    calculated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_review_round_student_result UNIQUE (review_round_id, student_id)
);

CREATE INDEX IF NOT EXISTS idx_student_results_round ON public.student_evaluation_results(review_round_id);
CREATE INDEX IF NOT EXISTS idx_student_results_student ON public.student_evaluation_results(student_id);
CREATE INDEX IF NOT EXISTS idx_student_results_published ON public.student_evaluation_results(is_published);

-- ----------------------------------------------------------------------------
-- 40. TRIGGERS & CONSTRAINTS (BATCH 10)
-- ----------------------------------------------------------------------------

-- Check: Prevent team guide from evaluating their own team
CREATE OR REPLACE FUNCTION public.check_reviewer_guide_conflict()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_guide_id UUID;
    v_team_name TEXT;
BEGIN
    SELECT p.guide_id, t.name INTO v_guide_id, v_team_name
    FROM public.projects p
    JOIN public.teams t ON t.id = p.team_id
    WHERE p.team_id = NEW.team_id;

    IF v_guide_id IS NOT NULL AND v_guide_id = NEW.reviewer_id THEN
        RAISE EXCEPTION 'Conflict: Faculty is the assigned project guide for team "%" and cannot submit evaluations for this team.', v_team_name;
    END IF;

    -- Enforce immutability: once submitted, reviewer cannot modify evaluation
    IF TG_OP = 'UPDATE' THEN
        IF OLD.status = 'submitted' AND NEW.status != 'submitted' THEN
            RAISE EXCEPTION 'Immutable: A submitted evaluation cannot be reverted to draft.';
        END IF;
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_check_reviewer_guide_conflict ON public.student_evaluations;
CREATE TRIGGER trg_check_reviewer_guide_conflict
    BEFORE INSERT OR UPDATE ON public.student_evaluations
    FOR EACH ROW
    EXECUTE FUNCTION public.check_reviewer_guide_conflict();

-- ----------------------------------------------------------------------------
-- 41. EVALUATION RPCs (BATCH 10)
-- ----------------------------------------------------------------------------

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
    v_total_assigned INT := 0;
    v_upcoming INT := 0;
    v_today INT := 0;
    v_completed_evals INT := 0;
    v_pending_evals INT := 0;
BEGIN
    -- Count distinct review sessions assigned to this faculty
    SELECT
        COUNT(DISTINCT rts.id),
        COUNT(DISTINCT rts.id) FILTER (WHERE rts.scheduled_date > CURRENT_DATE),
        COUNT(DISTINCT rts.id) FILTER (WHERE rts.scheduled_date = CURRENT_DATE)
    INTO
        v_total_assigned,
        v_upcoming,
        v_today
    FROM public.panel_faculty_assignments pfa
    JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
    JOIN public.review_rounds rr ON rr.id = rts.review_round_id
    JOIN public.projects p ON p.team_id = rts.team_id
    WHERE pfa.faculty_id = v_caller_id
      AND rr.status IN ('published', 'in_progress', 'completed')
      AND rts.status != 'cancelled'
      AND (p.guide_id IS NULL OR p.guide_id != v_caller_id);

    -- Count individual student evaluations submitted vs pending
    SELECT
        COUNT(*) FILTER (WHERE se.status = 'submitted'),
        COUNT(*) FILTER (WHERE se.status = 'draft' OR se.id IS NULL)
    INTO
        v_completed_evals,
        v_pending_evals
    FROM public.panel_faculty_assignments pfa
    JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
    JOIN public.review_rounds rr ON rr.id = rts.review_round_id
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

-- RPC: Get Reviewer Sessions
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
            'department_id', rr.department_id,
            'department_name', d.name,
            'academic_period_name', ap.name,
            'scheduled_date', rts.scheduled_date,
            'start_time', rts.start_time,
            'end_time', rts.end_time,
            'location', rts.location,
            'status', rts.status,
            'team_id', t.id,
            'team_name', t.name,
            'project_title', p.title,
            'panel_id', rp.id,
            'panel_name', rp.name,
            'fellow_reviewers_count', (
                SELECT COUNT(*) FROM public.panel_faculty_assignments pfa2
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
            ),
            'guide_id', p.guide_id,
            'guide_name', (SELECT full_name FROM public.profiles WHERE id = p.guide_id),
            'is_guide', (p.guide_id IS NOT NULL AND p.guide_id = v_caller_id),
            'can_evaluate', (p.guide_id IS NULL OR p.guide_id != v_caller_id)
        ) AS session_data
        FROM public.panel_faculty_assignments pfa
        JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
        JOIN public.review_rounds rr ON rr.id = rts.review_round_id
        JOIN public.departments d ON d.id = rr.department_id
        JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        JOIN public.teams t ON t.id = rts.team_id
        JOIN public.projects p ON p.team_id = t.id
        JOIN public.review_panels rp ON rp.id = rts.panel_id
        WHERE pfa.faculty_id = v_caller_id
          AND rr.status IN ('published', 'in_progress', 'completed')
          AND rts.status != 'cancelled'
          AND (
              v_clean_query = '' OR
              t.name ILIKE '%' || v_clean_query || '%' OR
              p.title ILIKE '%' || v_clean_query || '%' OR
              rr.name ILIKE '%' || v_clean_query || '%'
          )
          AND (
              v_clean_status = '' OR
              v_clean_status = 'all' OR
              rts.status = v_clean_status
          )
        ORDER BY rts.scheduled_date ASC, rts.start_time ASC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Get Faculty Review Schedule Status (Time & Date Controlled)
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
    v_now_kolkata TIMESTAMP := (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata');
    v_current_date DATE := v_now_kolkata::DATE;
    v_current_time TIME := v_now_kolkata::TIME;
    v_active_round RECORD;
    v_upcoming_round RECORD;
    v_ended_round RECORD;
    v_total_assigned INT := 0;
    v_is_active BOOLEAN := false;
    v_can_enter BOOLEAN := false;
    v_status_code TEXT := 'NO_REVIEWS'; -- 'ACTIVE', 'UPCOMING', 'ENDED', 'NO_REVIEWS'
    v_status_message TEXT := 'No reviews scheduled';
    v_display_date TEXT := NULL;
    v_round_id UUID := NULL;
    v_round_name TEXT := NULL;
BEGIN
    SELECT COUNT(*) INTO v_total_assigned
    FROM public.panel_faculty_assignments pfa
    JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id
    JOIN public.review_rounds rr ON rr.id = rts.review_round_id
    WHERE pfa.faculty_id = v_caller_id
      AND rr.status IN ('published', 'in_progress', 'completed')
      AND rts.status != 'cancelled';

    -- 1. Check for ACTIVE review session right now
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
    JOIN public.review_rounds rr ON rr.id = rts.review_round_id
    WHERE pfa.faculty_id = v_caller_id
      AND rr.status IN ('published', 'in_progress')
      AND rts.status != 'cancelled'
      AND rts.scheduled_date = v_current_date
      AND v_current_time BETWEEN rts.start_time AND rts.end_time
    ORDER BY rts.start_time ASC
    LIMIT 1;

    IF v_active_round.round_id IS NOT NULL THEN
        v_is_active := true;
        v_can_enter := true;
        v_status_code := 'ACTIVE';
        v_round_id := v_active_round.round_id;
        v_round_name := v_active_round.round_name;
        v_status_message := 'Active Review Session in Progress (' || TO_CHAR(v_active_round.start_time, 'HH12:MI AM') || ' - ' || TO_CHAR(v_active_round.end_time, 'HH12:MI AM') || ')';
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
        JOIN public.review_rounds rr ON rr.id = rts.review_round_id
        WHERE pfa.faculty_id = v_caller_id
          AND rr.status IN ('published', 'in_progress')
          AND rts.status != 'cancelled'
          AND (
              rts.scheduled_date > v_current_date
              OR (rts.scheduled_date = v_current_date AND rts.start_time > v_current_time)
          )
        ORDER BY rts.scheduled_date ASC, rts.start_time ASC
        LIMIT 1;

        IF v_upcoming_round.round_id IS NOT NULL THEN
            v_status_code := 'UPCOMING';
            v_can_enter := false;
            v_round_id := v_upcoming_round.round_id;
            v_round_name := v_upcoming_round.round_name;
            v_display_date := TO_CHAR(v_upcoming_round.scheduled_date, 'DD Mon YYYY');
            v_status_message := 'Review scheduled for ' || TO_CHAR(v_upcoming_round.scheduled_date, 'DD Mon YYYY') || ' at ' || TO_CHAR(v_upcoming_round.start_time, 'HH12:MI AM');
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
            JOIN public.review_rounds rr ON rr.id = rts.review_round_id
            WHERE pfa.faculty_id = v_caller_id
              AND (
                  rts.scheduled_date < v_current_date
                  OR (rts.scheduled_date = v_current_date AND rts.end_time < v_current_time)
              )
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
        'server_timestamp', v_now_kolkata::TEXT,
        'timezone', 'Asia/Kolkata'
    );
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
BEGIN
    SELECT * INTO v_schedule FROM public.review_team_schedules WHERE id = p_schedule_id;
    IF v_schedule.id IS NULL THEN
        RAISE EXCEPTION 'Review session not found.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = v_schedule.review_round_id;
    SELECT * INTO v_team FROM public.teams WHERE id = v_schedule.team_id;
    SELECT * INTO v_project FROM public.projects WHERE team_id = v_schedule.team_id;
    SELECT * INTO v_panel FROM public.review_panels WHERE id = v_schedule.panel_id;

    -- Ensure caller is an assigned reviewer/observer on this panel or HOD
    IF NOT EXISTS (
        SELECT 1 FROM public.panel_faculty_assignments pfa
        WHERE pfa.panel_id = v_schedule.panel_id AND pfa.faculty_id = v_caller_id
    ) AND NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Access denied: You are not an assigned reviewer for this review session.';
    END IF;

    v_is_guide := (v_project.guide_id IS NOT NULL AND v_project.guide_id = v_caller_id);

    -- Team Students with Evaluation Status for this reviewer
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
                SELECT COALESCE(SUM(max_marks), 0.0) FROM public.evaluation_criteria WHERE review_round_id = v_round.id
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

    -- Evaluation Criteria published by HOD
    SELECT COALESCE(jsonb_agg(c_data), '[]'::jsonb)
    INTO v_criteria
    FROM (
        SELECT jsonb_build_object(
            'id', ec.id,
            'name', ec.name,
            'description', ec.description,
            'max_marks', ec.max_marks,
            'display_order', ec.display_order
        ) AS c_data
        FROM public.evaluation_criteria ec
        WHERE ec.review_round_id = v_round.id
        ORDER BY ec.display_order ASC
    ) sub_c;

    -- Panel Faculty Members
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
        'can_evaluate', NOT v_is_guide,
        'panel_id', v_panel.id,
        'panel_name', v_panel.name,
        'panel_faculty', v_fellow_faculty,
        'criteria', v_criteria,
        'students', v_students
    );
END;
$$;

-- RPC: Save Student Evaluation Draft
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
BEGIN
    SELECT * INTO v_schedule FROM public.review_team_schedules WHERE id = p_schedule_id;
    IF v_schedule.id IS NULL THEN
        RAISE EXCEPTION 'Review session not found.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = v_schedule.review_round_id;
    SELECT * INTO v_project FROM public.projects WHERE team_id = v_schedule.team_id;

    -- Verification 1: Caller is assigned to panel
    IF NOT EXISTS (
        SELECT 1 FROM public.panel_faculty_assignments pfa
        WHERE pfa.panel_id = v_schedule.panel_id AND pfa.faculty_id = v_caller_id
    ) THEN
        RAISE EXCEPTION 'Access denied: You are not assigned to evaluate this session.';
    END IF;

    -- Verification 2: Caller is NOT guide
    IF v_project.guide_id = v_caller_id THEN
        RAISE EXCEPTION 'Conflict: The project guide cannot evaluate their own team. Guide observation access only.';
    END IF;

    -- Verification 2b: Active review schedule time window check (Asia/Kolkata timezone)
    DECLARE
        v_now_kolkata TIMESTAMP := (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata');
    BEGIN
        IF v_round.status NOT IN ('published', 'in_progress') THEN
            RAISE EXCEPTION 'Review round is not currently open for evaluations (status: %).', v_round.status;
        END IF;

        IF v_schedule.status = 'cancelled' THEN
            RAISE EXCEPTION 'This review session has been cancelled.';
        END IF;

        IF v_schedule.scheduled_date > v_now_kolkata::DATE OR
           (v_schedule.scheduled_date = v_now_kolkata::DATE AND v_now_kolkata::TIME < v_schedule.start_time) THEN
            RAISE EXCEPTION 'Review session has not started yet. Scheduled for % from % to %.',
                v_schedule.scheduled_date, v_schedule.start_time, v_schedule.end_time;
        END IF;

        IF v_schedule.scheduled_date < v_now_kolkata::DATE OR
           (v_schedule.scheduled_date = v_now_kolkata::DATE AND v_now_kolkata::TIME > v_schedule.end_time) THEN
            RAISE EXCEPTION 'Review session has concluded. Submissions closed at % on %.',
                v_schedule.end_time, v_schedule.scheduled_date;
        END IF;
    END;

    -- Verification 3: Student belongs to team
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members tm
        WHERE tm.team_id = v_schedule.team_id AND tm.user_id = p_student_id AND tm.is_active = true
    ) THEN
        RAISE EXCEPTION 'Student is not an active member of the assigned team.';
    END IF;

    -- Verification 4: Check if already submitted
    SELECT id INTO v_eval_id
    FROM public.student_evaluations
    WHERE review_round_id = v_round.id AND student_id = p_student_id AND reviewer_id = v_caller_id;

    IF v_eval_id IS NOT NULL AND EXISTS (
        SELECT 1 FROM public.student_evaluations WHERE id = v_eval_id AND status = 'submitted'
    ) THEN
        RAISE EXCEPTION 'Immutable: This student evaluation has already been submitted and cannot be modified.';
    END IF;

    -- Calculate total max marks for review round
    SELECT COALESCE(SUM(max_marks), 0.0) INTO v_total_max
    FROM public.evaluation_criteria
    WHERE review_round_id = v_round.id;

    -- Calculate obtained marks from input marks array
    FOR v_mark_item IN SELECT * FROM jsonb_array_elements(p_marks)
    LOOP
        v_crit_id := (v_mark_item->>'criterion_id')::UUID;
        v_crit_marks := COALESCE((v_mark_item->>'marks_obtained')::NUMERIC, 0.0);

        SELECT max_marks INTO v_crit_max
        FROM public.evaluation_criteria
        WHERE id = v_crit_id AND review_round_id = v_round.id;

        IF v_crit_max IS NOT NULL THEN
            IF v_crit_marks < 0 THEN
                RAISE EXCEPTION 'Marks cannot be negative.';
            END IF;
            IF v_crit_marks > v_crit_max THEN
                RAISE EXCEPTION 'Marks (%s) exceed maximum permissible marks (%s).', v_crit_marks, v_crit_max;
            END IF;
            v_total_obtained := v_total_obtained + v_crit_marks;
        END IF;
    END LOOP;

    -- Insert or update evaluation header in 'draft' status
    INSERT INTO public.student_evaluations (
        review_round_id, schedule_id, team_id, student_id, reviewer_id,
        status, total_obtained_marks, max_possible_marks, comments, updated_at
    )
    VALUES (
        v_round.id, v_schedule.id, v_schedule.team_id, p_student_id, v_caller_id,
        'draft', v_total_obtained, v_total_max, p_comments, timezone('utc'::text, now())
    )
    ON CONFLICT (review_round_id, student_id, reviewer_id) DO UPDATE
    SET total_obtained_marks = EXCLUDED.total_obtained_marks,
        max_possible_marks = EXCLUDED.max_possible_marks,
        comments = EXCLUDED.comments,
        updated_at = timezone('utc'::text, now())
    RETURNING id INTO v_eval_id;

    -- Insert/update individual marks
    FOR v_mark_item IN SELECT * FROM jsonb_array_elements(p_marks)
    LOOP
        v_crit_id := (v_mark_item->>'criterion_id')::UUID;
        v_crit_marks := COALESCE((v_mark_item->>'marks_obtained')::NUMERIC, 0.0);

        SELECT max_marks INTO v_crit_max
        FROM public.evaluation_criteria
        WHERE id = v_crit_id AND review_round_id = v_round.id;

        IF v_crit_max IS NOT NULL THEN
            INSERT INTO public.evaluation_marks (
                evaluation_id, criterion_id, marks_obtained, max_marks, comments, updated_at
            )
            VALUES (
                v_eval_id, v_crit_id, v_crit_marks, v_crit_max, v_mark_item->>'comments', timezone('utc'::text, now())
            )
            ON CONFLICT (evaluation_id, criterion_id) DO UPDATE
            SET marks_obtained = EXCLUDED.marks_obtained,
                max_marks = EXCLUDED.max_marks,
                comments = EXCLUDED.comments,
                updated_at = timezone('utc'::text, now());
        END IF;
    END LOOP;

    -- Transition review round status to 'in_progress' if currently 'published'
    IF v_round.status = 'published' THEN
        UPDATE public.review_rounds SET status = 'in_progress', updated_at = timezone('utc'::text, now()) WHERE id = v_round.id;
    END IF;

    RETURN jsonb_build_object(
        'evaluation_id', v_eval_id,
        'status', 'draft',
        'total_obtained_marks', v_total_obtained,
        'max_possible_marks', v_total_max
    );
END;
$$;

-- RPC: Submit Student Evaluation (Final & Atomic)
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
    v_expected_criteria_count INT := 0;
    v_supplied_criteria_count INT := 0;
    v_submission_timestamp TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    SELECT * INTO v_schedule FROM public.review_team_schedules WHERE id = p_schedule_id;
    IF v_schedule.id IS NULL THEN
        RAISE EXCEPTION 'Review session not found.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = v_schedule.review_round_id;
    SELECT * INTO v_project FROM public.projects WHERE team_id = v_schedule.team_id;

    -- Verification 1: Caller is assigned to panel
    IF NOT EXISTS (
        SELECT 1 FROM public.panel_faculty_assignments pfa
        WHERE pfa.panel_id = v_schedule.panel_id AND pfa.faculty_id = v_caller_id
    ) THEN
        RAISE EXCEPTION 'Access denied: You are not assigned to evaluate this session.';
    END IF;

    -- Verification 2: Caller is NOT guide
    IF v_project.guide_id = v_caller_id THEN
        RAISE EXCEPTION 'Conflict: The project guide cannot evaluate their own team. Guide observation access only.';
    END IF;

    -- Verification 2b: Active review schedule time window check (Asia/Kolkata timezone)
    DECLARE
        v_now_kolkata TIMESTAMP := (CURRENT_TIMESTAMP AT TIME ZONE 'Asia/Kolkata');
    BEGIN
        IF v_round.status NOT IN ('published', 'in_progress') THEN
            RAISE EXCEPTION 'Review round is not currently open for evaluations (status: %).', v_round.status;
        END IF;

        IF v_schedule.status = 'cancelled' THEN
            RAISE EXCEPTION 'This review session has been cancelled.';
        END IF;

        IF v_schedule.scheduled_date > v_now_kolkata::DATE OR
           (v_schedule.scheduled_date = v_now_kolkata::DATE AND v_now_kolkata::TIME < v_schedule.start_time) THEN
            RAISE EXCEPTION 'Review session has not started yet. Scheduled for % from % to %.',
                v_schedule.scheduled_date, v_schedule.start_time, v_schedule.end_time;
        END IF;

        IF v_schedule.scheduled_date < v_now_kolkata::DATE OR
           (v_schedule.scheduled_date = v_now_kolkata::DATE AND v_now_kolkata::TIME > v_schedule.end_time) THEN
            RAISE EXCEPTION 'Review session has concluded. Submissions closed at % on %.',
                v_schedule.end_time, v_schedule.scheduled_date;
        END IF;
    END;

    -- Verification 3: Student belongs to team
    IF NOT EXISTS (
        SELECT 1 FROM public.team_members tm
        WHERE tm.team_id = v_schedule.team_id AND tm.user_id = p_student_id AND tm.is_active = true
    ) THEN
        RAISE EXCEPTION 'Student is not an active member of the assigned team.';
    END IF;

    -- Verification 4: Check if already submitted
    SELECT id INTO v_eval_id
    FROM public.student_evaluations
    WHERE review_round_id = v_round.id AND student_id = p_student_id AND reviewer_id = v_caller_id;

    IF v_eval_id IS NOT NULL AND EXISTS (
        SELECT 1 FROM public.student_evaluations WHERE id = v_eval_id AND status = 'submitted'
    ) THEN
        RAISE EXCEPTION 'Immutable: This evaluation has already been submitted and cannot be resubmitted.';
    END IF;

    -- Verification 5: All required criteria must be supplied with non-null marks
    SELECT COUNT(*) INTO v_expected_criteria_count
    FROM public.evaluation_criteria WHERE review_round_id = v_round.id;

    SELECT COUNT(DISTINCT (elem->>'criterion_id')::UUID) INTO v_supplied_criteria_count
    FROM jsonb_array_elements(p_marks) elem
    WHERE elem->>'criterion_id' IS NOT NULL AND elem->>'marks_obtained' IS NOT NULL;

    IF v_supplied_criteria_count < v_expected_criteria_count THEN
        RAISE EXCEPTION 'Incomplete Evaluation: All % required evaluation criteria must have marks assigned before final submission.', v_expected_criteria_count;
    END IF;

    -- Calculate total max marks for review round
    SELECT COALESCE(SUM(max_marks), 0.0) INTO v_total_max
    FROM public.evaluation_criteria
    WHERE review_round_id = v_round.id;

    -- Validate each mark entry
    FOR v_mark_item IN SELECT * FROM jsonb_array_elements(p_marks)
    LOOP
        v_crit_id := (v_mark_item->>'criterion_id')::UUID;
        v_crit_marks := (v_mark_item->>'marks_obtained')::NUMERIC;

        SELECT max_marks INTO v_crit_max
        FROM public.evaluation_criteria
        WHERE id = v_crit_id AND review_round_id = v_round.id;

        IF v_crit_max IS NULL THEN
            RAISE EXCEPTION 'Invalid criterion specified: %', v_crit_id;
        END IF;

        IF v_crit_marks < 0 THEN
            RAISE EXCEPTION 'Marks cannot be negative for criterion %.', v_crit_id;
        END IF;

        IF v_crit_marks > v_crit_max THEN
            RAISE EXCEPTION 'Marks (%s) exceed criterion maximum (%s).', v_crit_marks, v_crit_max;
        END IF;

        v_total_obtained := v_total_obtained + v_crit_marks;
    END LOOP;

    -- Save header with 'submitted' status and submission timestamp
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

    -- Save criterion marks
    FOR v_mark_item IN SELECT * FROM jsonb_array_elements(p_marks)
    LOOP
        v_crit_id := (v_mark_item->>'criterion_id')::UUID;
        v_crit_marks := (v_mark_item->>'marks_obtained')::NUMERIC;

        SELECT max_marks INTO v_crit_max
        FROM public.evaluation_criteria
        WHERE id = v_crit_id AND review_round_id = v_round.id;

        INSERT INTO public.evaluation_marks (
            evaluation_id, criterion_id, marks_obtained, max_marks, comments, updated_at
        )
        VALUES (
            v_eval_id, v_crit_id, v_crit_marks, v_crit_max, v_mark_item->>'comments', v_submission_timestamp
        )
        ON CONFLICT (evaluation_id, criterion_id) DO UPDATE
        SET marks_obtained = EXCLUDED.marks_obtained,
            max_marks = EXCLUDED.max_marks,
            comments = EXCLUDED.comments,
            updated_at = v_submission_timestamp;
    END LOOP;

    -- Audit log
    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (
        v_caller_id, 'SUBMIT_STUDENT_EVALUATION', 'student_evaluations', v_eval_id::text,
        jsonb_build_object(
            'review_round_id', v_round.id,
            'student_id', p_student_id,
            'score', v_total_obtained,
            'max', v_total_max,
            'submitted_at', v_submission_timestamp
        )
    );

    -- Automatically recalculate aggregated result for this student and review round
    PERFORM public.calculate_student_review_result(v_round.id, p_student_id);

    -- Update review round to in_progress if published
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

-- RPC: Calculate Student Review Result (Average across eligible submitted reviewers)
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
    v_total_assigned_panel_reviewers INT := 0;
    v_sum_scores NUMERIC(10,2) := 0.0;
    v_avg_score NUMERIC(6,2) := 0.0;
    v_max_marks NUMERIC(6,2) := 0.0;
    v_percentage NUMERIC(5,2) := 0.0;
    v_result JSONB;
BEGIN
    -- Determine team for student in this review round
    SELECT rts.team_id INTO v_team_id
    FROM public.review_team_schedules rts
    JOIN public.team_members tm ON tm.team_id = rts.team_id
    WHERE rts.review_round_id = p_review_round_id AND tm.user_id = p_student_id
    LIMIT 1;

    IF v_team_id IS NULL THEN
        RETURN jsonb_build_object('success', false, 'message', 'Team schedule not found for student.');
    END IF;

    -- Total max marks from published criteria
    SELECT COALESCE(SUM(max_marks), 0.0) INTO v_max_marks
    FROM public.evaluation_criteria
    WHERE review_round_id = p_review_round_id;

    -- Count assigned reviewers on the team's panel (excluding the team's guide)
    SELECT COUNT(pfa.faculty_id) INTO v_total_assigned_panel_reviewers
    FROM public.review_team_schedules rts
    JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id
    JOIN public.projects p ON p.team_id = rts.team_id
    WHERE rts.review_round_id = p_review_round_id
      AND rts.team_id = v_team_id
      AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id);

    -- Calculate sum and count of valid submitted evaluations
    SELECT
        COUNT(*),
        COALESCE(SUM(se.total_obtained_marks), 0.0)
    INTO
        v_total_evals,
        v_sum_scores
    FROM public.student_evaluations se
    JOIN public.review_team_schedules rts ON rts.id = se.schedule_id
    JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id AND pfa.faculty_id = se.reviewer_id
    JOIN public.projects p ON p.team_id = se.team_id
    WHERE se.review_round_id = p_review_round_id
      AND se.student_id = p_student_id
      AND se.status = 'submitted'
      AND (p.guide_id IS NULL OR p.guide_id != se.reviewer_id);

    IF v_total_evals > 0 THEN
        v_avg_score := ROUND((v_sum_scores / v_total_evals)::NUMERIC, 2);
        IF v_max_marks > 0 THEN
            v_percentage := ROUND(((v_avg_score / v_max_marks) * 100)::NUMERIC, 2);
        END IF;
    END IF;

    INSERT INTO public.student_evaluation_results (
        review_round_id, team_id, student_id, total_evaluations_count, total_evaluators_count,
        average_score, max_possible_marks, percentage, is_published, calculated_at, updated_at
    )
    VALUES (
        p_review_round_id, v_team_id, p_student_id, v_total_evals, v_total_assigned_panel_reviewers,
        v_avg_score, v_max_marks, v_percentage, false, timezone('utc'::text, now()), timezone('utc'::text, now())
    )
    ON CONFLICT (review_round_id, student_id) DO UPDATE
    SET total_evaluations_count = EXCLUDED.total_evaluations_count,
        total_evaluators_count = EXCLUDED.total_evaluators_count,
        average_score = EXCLUDED.average_score,
        max_possible_marks = EXCLUDED.max_possible_marks,
        percentage = EXCLUDED.percentage,
        updated_at = timezone('utc'::text, now());

    RETURN jsonb_build_object(
        'student_id', p_student_id,
        'submitted_evaluations_count', v_total_evals,
        'total_assigned_reviewers', v_total_assigned_panel_reviewers,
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
    v_total_students INT := 0;
    v_submitted_count INT := 0;
    v_draft_count INT := 0;
    v_awaiting_count INT := 0;
    v_student_summaries JSONB;
BEGIN
    SELECT * INTO v_schedule FROM public.review_team_schedules WHERE id = p_schedule_id;
    IF v_schedule.id IS NULL THEN
        RAISE EXCEPTION 'Review session not found.';
    END IF;

    SELECT
        COUNT(*),
        COUNT(*) FILTER (WHERE se.status = 'submitted'),
        COUNT(*) FILTER (WHERE se.status = 'draft'),
        COUNT(*) FILTER (WHERE se.status IS NULL)
    INTO
        v_total_students,
        v_submitted_count,
        v_draft_count,
        v_awaiting_count
    FROM public.team_members tm
    LEFT JOIN public.student_evaluations se
        ON se.schedule_id = v_schedule.id
       AND se.student_id = tm.user_id
       AND se.reviewer_id = v_caller_id
    WHERE tm.team_id = v_schedule.team_id AND tm.is_active = true;

    SELECT COALESCE(jsonb_agg(s_sum), '[]'::jsonb)
    INTO v_student_summaries
    FROM (
        SELECT jsonb_build_object(
            'student_id', prof.id,
            'student_name', prof.full_name,
            'student_email', prof.email,
            'status', COALESCE(se.status, 'not_started'),
            'total_obtained_marks', se.total_obtained_marks,
            'max_possible_marks', COALESCE(se.max_possible_marks, (
                SELECT COALESCE(SUM(max_marks), 0.0) FROM public.evaluation_criteria WHERE review_round_id = v_schedule.review_round_id
            )),
            'submitted_at', se.submitted_at
        ) AS s_sum
        FROM public.team_members tm
        JOIN public.profiles prof ON prof.id = tm.user_id
        LEFT JOIN public.student_evaluations se
            ON se.schedule_id = v_schedule.id
           AND se.student_id = prof.id
           AND se.reviewer_id = v_caller_id
        WHERE tm.team_id = v_schedule.team_id AND tm.is_active = true
        ORDER BY prof.full_name ASC
    ) sub;

    RETURN jsonb_build_object(
        'schedule_id', p_schedule_id,
        'total_students_assigned', v_total_students,
        'students_submitted', v_submitted_count,
        'students_draft', v_draft_count,
        'students_awaiting', v_awaiting_count,
        'students', v_student_summaries
    );
END;
$$;

-- ----------------------------------------------------------------------------
-- 42. ROW LEVEL SECURITY POLICIES (BATCH 10)
-- ----------------------------------------------------------------------------
ALTER TABLE public.student_evaluations ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.evaluation_marks ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.student_evaluation_results ENABLE ROW LEVEL SECURITY;

-- student_evaluations policies
DROP POLICY IF EXISTS "Reviewers can manage their own evaluations" ON public.student_evaluations;
CREATE POLICY "Reviewers can manage their own evaluations"
    ON public.student_evaluations FOR ALL
    TO authenticated
    USING (reviewer_id = auth.uid())
    WITH CHECK (reviewer_id = auth.uid());

DROP POLICY IF EXISTS "HOD can view all evaluations" ON public.student_evaluations;
CREATE POLICY "HOD can view all evaluations"
    ON public.student_evaluations FOR SELECT
    TO authenticated
    USING (public.is_hod(auth.uid()));

-- evaluation_marks policies
DROP POLICY IF EXISTS "Reviewers can manage marks for their own evaluations" ON public.evaluation_marks;
CREATE POLICY "Reviewers can manage marks for their own evaluations"
    ON public.evaluation_marks FOR ALL
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.student_evaluations se
            WHERE se.id = evaluation_marks.evaluation_id AND se.reviewer_id = auth.uid()
        )
    )
    WITH CHECK (
        EXISTS (
            SELECT 1 FROM public.student_evaluations se
            WHERE se.id = evaluation_marks.evaluation_id AND se.reviewer_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "HOD can view all evaluation marks" ON public.evaluation_marks;
CREATE POLICY "HOD can view all evaluation marks"
    ON public.evaluation_marks FOR SELECT
    TO authenticated
    USING (public.is_hod(auth.uid()));

-- student_evaluation_results policies
DROP POLICY IF EXISTS "HOD can manage all evaluation results" ON public.student_evaluation_results;
CREATE POLICY "HOD can manage all evaluation results"
    ON public.student_evaluation_results FOR ALL
    TO authenticated
    USING (public.is_hod(auth.uid()))
    WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "Reviewers can view results for teams they evaluated" ON public.student_evaluation_results;
CREATE POLICY "Reviewers can view results for teams they evaluated"
    ON public.student_evaluation_results FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.student_evaluations se
            WHERE se.review_round_id = student_evaluation_results.review_round_id
              AND se.student_id = student_evaluation_results.student_id
              AND se.reviewer_id = auth.uid()
        )
    );

DROP POLICY IF EXISTS "Students can view only their own published results" ON public.student_evaluation_results;
CREATE POLICY "Students can view only their own published results"
    ON public.student_evaluation_results FOR SELECT
    TO authenticated
    USING (
        student_id = auth.uid() AND is_published = true
    );

-- ----------------------------------------------------------------------------
-- 43. REALTIME CONFIGURATION & GRANTS (BATCH 10)
-- ----------------------------------------------------------------------------
ALTER TABLE public.student_evaluations REPLICA IDENTITY FULL;
ALTER TABLE public.evaluation_marks REPLICA IDENTITY FULL;
ALTER TABLE public.student_evaluation_results REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'student_evaluations'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.student_evaluations;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'evaluation_marks'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.evaluation_marks;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'student_evaluation_results'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.student_evaluation_results;
    END IF;
END $$;

GRANT ALL ON TABLE public.student_evaluations TO authenticated, service_role;
GRANT ALL ON TABLE public.evaluation_marks TO authenticated, service_role;
GRANT ALL ON TABLE public.student_evaluation_results TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.get_reviewer_dashboard_stats(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_reviewer_sessions(UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_faculty_review_schedule_status(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_review_session_details(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.save_student_evaluation_draft(UUID, UUID, JSONB, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.submit_student_evaluation(UUID, UUID, JSONB, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.calculate_student_review_result(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_session_evaluation_summary(UUID, UUID) TO authenticated, service_role;

-- ============================================================================
-- PROJAM — BATCH 11: HOD RESULT MANAGEMENT, VERIFICATION & PUBLICATION
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 44. RESULT SNAPSHOTS & SCHEMA EXTENSIONS (BATCH 11)
-- ----------------------------------------------------------------------------

-- Extend review_rounds table with result management status & timestamps
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'review_rounds' AND column_name = 'result_status'
    ) THEN
        ALTER TABLE public.review_rounds ADD COLUMN result_status TEXT NOT NULL DEFAULT 'in_progress';
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'review_rounds' AND column_name = 'results_finalized_at'
    ) THEN
        ALTER TABLE public.review_rounds ADD COLUMN results_finalized_at TIMESTAMPTZ;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'review_rounds' AND column_name = 'results_finalized_by'
    ) THEN
        ALTER TABLE public.review_rounds ADD COLUMN results_finalized_by UUID REFERENCES public.profiles(id);
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'review_rounds' AND column_name = 'results_published_at'
    ) THEN
        ALTER TABLE public.review_rounds ADD COLUMN results_published_at TIMESTAMPTZ;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM information_schema.columns
        WHERE table_schema = 'public' AND table_name = 'review_rounds' AND column_name = 'results_published_by'
    ) THEN
        ALTER TABLE public.review_rounds ADD COLUMN results_published_by UUID REFERENCES public.profiles(id);
    END IF;
END $$;

-- Table: student_result_snapshots
-- Immutable finalized result snapshots preserved historically
CREATE TABLE IF NOT EXISTS public.student_result_snapshots (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    review_round_id UUID NOT NULL REFERENCES public.review_rounds(id) ON DELETE CASCADE,
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE RESTRICT,
    student_id UUID NOT NULL REFERENCES public.profiles(id) ON DELETE RESTRICT,
    total_evaluators_count INT NOT NULL DEFAULT 0,
    average_score NUMERIC(6,2) NOT NULL DEFAULT 0.0,
    max_possible_marks NUMERIC(6,2) NOT NULL DEFAULT 0.0,
    percentage NUMERIC(5,2) NOT NULL DEFAULT 0.0,
    criterion_breakdown JSONB NOT NULL DEFAULT '[]'::jsonb,
    reviewer_evaluations_snapshot JSONB NOT NULL DEFAULT '[]'::jsonb,
    finalized_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    finalized_by UUID NOT NULL REFERENCES public.profiles(id),
    published_at TIMESTAMPTZ,
    published_by UUID REFERENCES public.profiles(id),
    status TEXT NOT NULL DEFAULT 'finalized' CHECK (status IN ('finalized', 'published')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_round_student_snapshot UNIQUE (review_round_id, student_id)
);

CREATE INDEX IF NOT EXISTS idx_snapshots_round ON public.student_result_snapshots(review_round_id);
CREATE INDEX IF NOT EXISTS idx_snapshots_student ON public.student_result_snapshots(student_id);
CREATE INDEX IF NOT EXISTS idx_snapshots_status ON public.student_result_snapshots(status);
CREATE INDEX IF NOT EXISTS idx_snapshots_published ON public.student_result_snapshots(published_at);

-- ----------------------------------------------------------------------------
-- 45. RESULT CALCULATION, VERIFICATION & PUBLICATION RPCs (BATCH 11)
-- ----------------------------------------------------------------------------

-- RPC: Get HOD Result Dashboard Stats
CREATE OR REPLACE FUNCTION public.get_hod_result_dashboard_stats(
    p_hod_id UUID DEFAULT NULL,
    p_department_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := COALESCE(p_hod_id, auth.uid());
    v_dept_id UUID;
    v_total_rounds INT := 0;
    v_awaiting_eval INT := 0;
    v_ready_verify INT := 0;
    v_awaiting_pub INT := 0;
    v_published INT := 0;
    v_published_students INT := 0;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can access result dashboard statistics.';
    END IF;

    IF p_department_id IS NOT NULL THEN
        v_dept_id := p_department_id;
    ELSE
        SELECT department_id INTO v_dept_id FROM public.faculty_profiles WHERE id = v_caller_id;
    END IF;

    -- Count review rounds by result status
    SELECT
        COUNT(*),
        COUNT(*) FILTER (WHERE rr.result_status = 'published'),
        COUNT(*) FILTER (WHERE rr.result_status = 'finalized'),
        COUNT(*) FILTER (WHERE rr.result_status = 'ready_for_verification'),
        COUNT(*) FILTER (WHERE rr.result_status IN ('pending', 'in_progress'))
    INTO
        v_total_rounds,
        v_published,
        v_awaiting_pub,
        v_ready_verify,
        v_awaiting_eval
    FROM public.review_rounds rr
    WHERE rr.status IN ('published', 'in_progress', 'completed')
      AND (v_dept_id IS NULL OR rr.department_id = v_dept_id);

    -- Count distinct students who have received published results
    SELECT COUNT(DISTINCT srs.student_id)
    INTO v_published_students
    FROM public.student_result_snapshots srs
    JOIN public.review_rounds rr ON rr.id = srs.review_round_id
    WHERE srs.status = 'published'
      AND (v_dept_id IS NULL OR rr.department_id = v_dept_id);

    RETURN jsonb_build_object(
        'total_review_rounds', v_total_rounds,
        'awaiting_evaluation', v_awaiting_eval,
        'ready_for_verification', v_ready_verify,
        'awaiting_publication', v_awaiting_pub,
        'published_reviews', v_published,
        'total_students_with_published_results', v_published_students
    );
END;
$$;

-- RPC: Get HOD Result Review Rounds List
CREATE OR REPLACE FUNCTION public.get_hod_result_rounds(
    p_hod_id UUID DEFAULT NULL,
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
    v_caller_id UUID := COALESCE(p_hod_id, auth.uid());
    v_dept_id UUID;
    v_clean_query TEXT := LOWER(TRIM(COALESCE(p_query, '')));
    v_clean_status TEXT := LOWER(TRIM(COALESCE(p_status, '')));
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can view result management review rounds.';
    END IF;

    IF p_department_id IS NOT NULL THEN
        v_dept_id := p_department_id;
    ELSE
        SELECT department_id INTO v_dept_id FROM public.faculty_profiles WHERE id = v_caller_id;
    END IF;

    SELECT COALESCE(jsonb_agg(round_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', rr.id,
            'name', rr.name,
            'review_number', rr.review_number,
            'department_id', rr.department_id,
            'department_name', d.name,
            'academic_period_id', rr.academic_period_id,
            'academic_period_name', ap.name,
            'start_date', rr.start_date,
            'end_date', rr.end_date,
            'status', rr.status,
            'result_status', rr.result_status,
            'results_finalized_at', rr.results_finalized_at,
            'results_published_at', rr.results_published_at,
            'total_assigned_teams', (
                SELECT COUNT(DISTINCT rts.team_id)
                FROM public.review_team_schedules rts
                WHERE rts.review_round_id = rr.id AND rts.status != 'cancelled'
            ),
            'total_assigned_students', (
                SELECT COUNT(DISTINCT tm.user_id)
                FROM public.review_team_schedules rts
                JOIN public.team_members tm ON tm.team_id = rts.team_id AND tm.is_active = true
                WHERE rts.review_round_id = rr.id AND rts.status != 'cancelled'
            ),
            'expected_evaluations', (
                SELECT COUNT(*)
                FROM public.review_team_schedules rts
                JOIN public.team_members tm ON tm.team_id = rts.team_id AND tm.is_active = true
                JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id
                JOIN public.projects p ON p.team_id = rts.team_id
                WHERE rts.review_round_id = rr.id
                  AND rts.status != 'cancelled'
                  AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
            ),
            'submitted_evaluations', (
                SELECT COUNT(*)
                FROM public.student_evaluations se
                WHERE se.review_round_id = rr.id AND se.status = 'submitted'
            ),
            'pending_evaluations', (
                (
                    SELECT COUNT(*)
                    FROM public.review_team_schedules rts
                    JOIN public.team_members tm ON tm.team_id = rts.team_id AND tm.is_active = true
                    JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id
                    JOIN public.projects p ON p.team_id = rts.team_id
                    WHERE rts.review_round_id = rr.id
                      AND rts.status != 'cancelled'
                      AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
                ) - (
                    SELECT COUNT(*)
                    FROM public.student_evaluations se
                    WHERE se.review_round_id = rr.id AND se.status = 'submitted'
                )
            )
        ) AS round_data
        FROM public.review_rounds rr
        JOIN public.departments d ON d.id = rr.department_id
        JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        WHERE rr.status IN ('published', 'in_progress', 'completed')
          AND (v_dept_id IS NULL OR rr.department_id = v_dept_id)
          AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id)
          AND (
              v_clean_query = '' OR
              rr.name ILIKE '%' || v_clean_query || '%' OR
              d.name ILIKE '%' || v_clean_query || '%' OR
              ap.name ILIKE '%' || v_clean_query || '%'
          )
          AND (
              v_clean_status = '' OR
              v_clean_status = 'all' OR
              rr.result_status = v_clean_status
          )
        ORDER BY rr.start_date DESC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Get Round Evaluation Monitoring
CREATE OR REPLACE FUNCTION public.get_round_evaluation_monitoring(
    p_review_round_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_round RECORD;
    v_expected_evals INT := 0;
    v_submitted_evals INT := 0;
    v_draft_evals INT := 0;
    v_missing_evals INT := 0;
    v_total_teams INT := 0;
    v_total_students INT := 0;
    v_completion_pct NUMERIC(5,2) := 0.0;
    v_teams JSONB;
    v_reviewers JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can monitor round evaluations.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round.id IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    -- Calculate expected evaluations
    SELECT
        COUNT(DISTINCT rts.team_id),
        COUNT(DISTINCT tm.user_id),
        COUNT(*)
    INTO
        v_total_teams,
        v_total_students,
        v_expected_evals
    FROM public.review_team_schedules rts
    JOIN public.team_members tm ON tm.team_id = rts.team_id AND tm.is_active = true
    JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id
    JOIN public.projects p ON p.team_id = rts.team_id
    WHERE rts.review_round_id = p_review_round_id
      AND rts.status != 'cancelled'
      AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id);

    -- Submitted and draft evals
    SELECT
        COUNT(*) FILTER (WHERE se.status = 'submitted'),
        COUNT(*) FILTER (WHERE se.status = 'draft')
    INTO
        v_submitted_evals,
        v_draft_evals
    FROM public.student_evaluations se
    WHERE se.review_round_id = p_review_round_id;

    v_missing_evals := GREATEST(0, v_expected_evals - v_submitted_evals);
    IF v_expected_evals > 0 THEN
        v_completion_pct := ROUND(((v_submitted_evals::NUMERIC / v_expected_evals::NUMERIC) * 100), 2);
    END IF;

    -- Update round result_status to ready_for_verification if all evals complete and currently in_progress
    IF v_expected_evals > 0 AND v_submitted_evals >= v_expected_evals AND v_round.result_status IN ('pending', 'in_progress') THEN
        UPDATE public.review_rounds
        SET result_status = 'ready_for_verification',
            updated_at = timezone('utc'::text, now())
        WHERE id = p_review_round_id;
        v_round.result_status := 'ready_for_verification';
    END IF;

    -- Team-wise progress
    SELECT COALESCE(jsonb_agg(t_item), '[]'::jsonb)
    INTO v_teams
    FROM (
        SELECT jsonb_build_object(
            'schedule_id', rts.id,
            'team_id', t.id,
            'team_name', t.name,
            'project_title', p.title,
            'leader_name', (SELECT full_name FROM public.profiles WHERE id = t.leader_id),
            'student_count', (SELECT COUNT(*) FROM public.team_members tm WHERE tm.team_id = t.id AND tm.is_active = true),
            'panel_id', rp.id,
            'panel_name', rp.name,
            'assigned_reviewers', (
                SELECT COALESCE(jsonb_agg(prof.full_name), '[]'::jsonb)
                FROM public.panel_faculty_assignments pfa
                JOIN public.profiles prof ON prof.id = pfa.faculty_id
                WHERE pfa.panel_id = rp.id AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
            ),
            'expected_evaluations', (
                SELECT COUNT(*)
                FROM public.team_members tm
                JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id
                WHERE tm.team_id = t.id AND tm.is_active = true
                  AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
            ),
            'submitted_evaluations', (
                SELECT COUNT(*)
                FROM public.student_evaluations se
                WHERE se.schedule_id = rts.id AND se.status = 'submitted'
            ),
            'pending_evaluations', (
                (
                    SELECT COUNT(*)
                    FROM public.team_members tm
                    JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id
                    WHERE tm.team_id = t.id AND tm.is_active = true
                      AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
                ) - (
                    SELECT COUNT(*)
                    FROM public.student_evaluations se
                    WHERE se.schedule_id = rts.id AND se.status = 'submitted'
                )
            ),
            'status', (
                CASE
                    WHEN (
                        SELECT COUNT(*)
                        FROM public.student_evaluations se
                        WHERE se.schedule_id = rts.id AND se.status = 'submitted'
                    ) >= (
                        SELECT COUNT(*)
                        FROM public.team_members tm
                        JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id
                        WHERE tm.team_id = t.id AND tm.is_active = true
                          AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
                    ) AND (
                        SELECT COUNT(*)
                        FROM public.team_members tm
                        JOIN public.panel_faculty_assignments pfa ON pfa.panel_id = rts.panel_id
                        WHERE tm.team_id = t.id AND tm.is_active = true
                          AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
                    ) > 0 THEN 'completed'
                    ELSE 'in_progress'
                END
            )
        ) AS t_item
        FROM public.review_team_schedules rts
        JOIN public.teams t ON t.id = rts.team_id
        JOIN public.projects p ON p.team_id = t.id
        JOIN public.review_panels rp ON rp.id = rts.panel_id
        WHERE rts.review_round_id = p_review_round_id
          AND rts.status != 'cancelled'
        ORDER BY t.name ASC
    ) sub_t;

    -- Reviewer-wise progress
    SELECT COALESCE(jsonb_agg(r_item), '[]'::jsonb)
    INTO v_reviewers
    FROM (
        SELECT jsonb_build_object(
            'faculty_id', prof.id,
            'faculty_name', prof.full_name,
            'faculty_email', prof.email,
            'assigned_teams_count', COUNT(DISTINCT rts.team_id),
            'expected_evaluations', COUNT(tm.user_id),
            'submitted_evaluations', (
                SELECT COUNT(*)
                FROM public.student_evaluations se
                WHERE se.review_round_id = p_review_round_id
                  AND se.reviewer_id = prof.id
                  AND se.status = 'submitted'
            ),
            'draft_evaluations', (
                SELECT COUNT(*)
                FROM public.student_evaluations se
                WHERE se.review_round_id = p_review_round_id
                  AND se.reviewer_id = prof.id
                  AND se.status = 'draft'
            ),
            'pending_evaluations', (
                COUNT(tm.user_id) - (
                    SELECT COUNT(*)
                    FROM public.student_evaluations se
                    WHERE se.review_round_id = p_review_round_id
                      AND se.reviewer_id = prof.id
                      AND se.status = 'submitted'
                )
            ),
            'progress_percentage', (
                CASE WHEN COUNT(tm.user_id) > 0 THEN
                    ROUND((((SELECT COUNT(*) FROM public.student_evaluations se WHERE se.review_round_id = p_review_round_id AND se.reviewer_id = prof.id AND se.status = 'submitted')::NUMERIC / COUNT(tm.user_id)::NUMERIC) * 100), 2)
                ELSE 0.0 END
            )
        ) AS r_item
        FROM public.panel_faculty_assignments pfa
        JOIN public.profiles prof ON prof.id = pfa.faculty_id
        JOIN public.review_team_schedules rts ON rts.panel_id = pfa.panel_id AND rts.review_round_id = p_review_round_id
        JOIN public.projects p ON p.team_id = rts.team_id
        JOIN public.team_members tm ON tm.team_id = rts.team_id AND tm.is_active = true
        WHERE (p.guide_id IS NULL OR p.guide_id != prof.id)
          AND rts.status != 'cancelled'
        GROUP BY prof.id, prof.full_name, prof.email
        ORDER BY prof.full_name ASC
    ) sub_r;

    RETURN jsonb_build_object(
        'review_round_id', p_review_round_id,
        'round_name', v_round.name,
        'result_status', v_round.result_status,
        'overall', jsonb_build_object(
            'total_teams', v_total_teams,
            'total_students', v_total_students,
            'expected_evaluations', v_expected_evals,
            'submitted_evaluations', v_submitted_evals,
            'draft_evaluations', v_draft_evals,
            'missing_evaluations', v_missing_evals,
            'completion_percentage', v_completion_pct,
            'is_ready_for_finalization', (v_expected_evals > 0 AND v_submitted_evals >= v_expected_evals)
        ),
        'teams', v_teams,
        'reviewers', v_reviewers
    );
END;
$$;

-- RPC: Get Round Student Results for Verification
CREATE OR REPLACE FUNCTION public.get_round_student_results_for_verification(
    p_review_round_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_round RECORD;
    v_max_possible_marks NUMERIC(6,2) := 0.0;
    v_discrepancy_threshold NUMERIC(5,2); -- 20% of max marks
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can verify student results.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round.id IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    SELECT COALESCE(SUM(max_marks), 0.0) INTO v_max_possible_marks
    FROM public.evaluation_criteria
    WHERE review_round_id = p_review_round_id;

    v_discrepancy_threshold := ROUND((v_max_possible_marks * 0.20)::NUMERIC, 2);

    SELECT COALESCE(jsonb_agg(s_res), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'student_id', prof.id,
            'student_name', prof.full_name,
            'student_email', prof.email,
            'avatar_url', prof.avatar_url,
            'team_id', t.id,
            'team_name', t.name,
            'project_title', p.title,
            'is_leader', (t.leader_id = prof.id),
            'expected_reviewers_count', (
                SELECT COUNT(pfa.faculty_id)
                FROM public.panel_faculty_assignments pfa
                WHERE pfa.panel_id = rts.panel_id
                  AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
            ),
            'submitted_evaluations_count', (
                SELECT COUNT(*)
                FROM public.student_evaluations se
                WHERE se.review_round_id = p_review_round_id
                  AND se.student_id = prof.id
                  AND se.status = 'submitted'
            ),
            'calculated_average_score', (
                SELECT ROUND(AVG(se.total_obtained_marks)::NUMERIC, 2)
                FROM public.student_evaluations se
                WHERE se.review_round_id = p_review_round_id
                  AND se.student_id = prof.id
                  AND se.status = 'submitted'
            ),
            'max_possible_marks', v_max_possible_marks,
            'percentage', (
                CASE WHEN v_max_possible_marks > 0 THEN
                    ROUND(((COALESCE((SELECT AVG(se.total_obtained_marks) FROM public.student_evaluations se WHERE se.review_round_id = p_review_round_id AND se.student_id = prof.id AND se.status = 'submitted'), 0.0)::NUMERIC / v_max_possible_marks) * 100), 2)
                ELSE 0.0 END
            ),
            'has_score_discrepancy', (
                (
                    SELECT (MAX(se.total_obtained_marks) - MIN(se.total_obtained_marks))
                    FROM public.student_evaluations se
                    WHERE se.review_round_id = p_review_round_id
                      AND se.student_id = prof.id
                      AND se.status = 'submitted'
                ) > v_discrepancy_threshold
            ),
            'score_spread', (
                SELECT COALESCE(ROUND((MAX(se.total_obtained_marks) - MIN(se.total_obtained_marks))::NUMERIC, 2), 0.0)
                FROM public.student_evaluations se
                WHERE se.review_round_id = p_review_round_id
                  AND se.student_id = prof.id
                  AND se.status = 'submitted'
            ),
            'status', (
                CASE
                    WHEN (
                        SELECT COUNT(*)
                        FROM public.student_evaluations se
                        WHERE se.review_round_id = p_review_round_id
                          AND se.student_id = prof.id
                          AND se.status = 'submitted'
                    ) >= (
                        SELECT COUNT(pfa.faculty_id)
                        FROM public.panel_faculty_assignments pfa
                        WHERE pfa.panel_id = rts.panel_id
                          AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
                    ) AND (
                        SELECT COUNT(pfa.faculty_id)
                        FROM public.panel_faculty_assignments pfa
                        WHERE pfa.panel_id = rts.panel_id
                          AND (p.guide_id IS NULL OR p.guide_id != pfa.faculty_id)
                    ) > 0 THEN 'ready'
                    ELSE 'pending'
                END
            )
        ) AS s_res
        FROM public.review_team_schedules rts
        JOIN public.teams t ON t.id = rts.team_id
        JOIN public.projects p ON p.team_id = t.id
        JOIN public.team_members tm ON tm.team_id = t.id AND tm.is_active = true
        JOIN public.profiles prof ON prof.id = tm.user_id
        WHERE rts.review_round_id = p_review_round_id
          AND rts.status != 'cancelled'
        ORDER BY t.name ASC, (CASE WHEN t.leader_id = prof.id THEN 1 ELSE 2 END), prof.full_name ASC
    ) sub;

    RETURN jsonb_build_object(
        'review_round_id', p_review_round_id,
        'round_name', v_round.name,
        'result_status', v_round.result_status,
        'discrepancy_threshold', v_discrepancy_threshold,
        'students', v_result
    );
END;
$$;

-- RPC: Get Student Result Verification Detail
CREATE OR REPLACE FUNCTION public.get_student_result_verification_detail(
    p_review_round_id UUID,
    p_student_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_round RECORD;
    v_student RECORD;
    v_team RECORD;
    v_project RECORD;
    v_max_marks NUMERIC(6,2);
    v_avg_score NUMERIC(6,2);
    v_pct NUMERIC(5,2);
    v_crit_averages JSONB;
    v_reviewer_submissions JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can view detailed verification breakdown.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = p_review_round_id;
    SELECT * INTO v_student FROM public.profiles WHERE id = p_student_id;

    SELECT t.*, p.title AS proj_title INTO v_team
    FROM public.teams t
    JOIN public.team_members tm ON tm.team_id = t.id AND tm.user_id = p_student_id
    JOIN public.projects p ON p.team_id = t.id
    LIMIT 1;

    SELECT COALESCE(SUM(max_marks), 0.0) INTO v_max_marks
    FROM public.evaluation_criteria
    WHERE review_round_id = p_review_round_id;

    SELECT
        ROUND(AVG(se.total_obtained_marks)::NUMERIC, 2)
    INTO v_avg_score
    FROM public.student_evaluations se
    WHERE se.review_round_id = p_review_round_id
      AND se.student_id = p_student_id
      AND se.status = 'submitted';

    IF v_max_marks > 0 AND v_avg_score IS NOT NULL THEN
        v_pct := ROUND(((v_avg_score / v_max_marks) * 100)::NUMERIC, 2);
    ELSE
        v_pct := 0.0;
    END IF;

    -- Criterion-wise average marks
    SELECT COALESCE(jsonb_agg(c_avg), '[]'::jsonb)
    INTO v_crit_averages
    FROM (
        SELECT jsonb_build_object(
            'criterion_id', ec.id,
            'criterion_name', ec.name,
            'description', ec.description,
            'max_marks', ec.max_marks,
            'display_order', ec.display_order,
            'average_marks', COALESCE(ROUND(AVG(em.marks_obtained)::NUMERIC, 2), 0.0)
        ) AS c_avg
        FROM public.evaluation_criteria ec
        LEFT JOIN public.evaluation_marks em ON em.criterion_id = ec.id
        LEFT JOIN public.student_evaluations se ON se.id = em.evaluation_id
             AND se.review_round_id = p_review_round_id
             AND se.student_id = p_student_id
             AND se.status = 'submitted'
        WHERE ec.review_round_id = p_review_round_id
        GROUP BY ec.id, ec.name, ec.description, ec.max_marks, ec.display_order
        ORDER BY ec.display_order ASC
    ) sub_c;

    -- Granular reviewer score breakdown
    SELECT COALESCE(jsonb_agg(r_sub), '[]'::jsonb)
    INTO v_reviewer_submissions
    FROM (
        SELECT jsonb_build_object(
            'evaluation_id', se.id,
            'reviewer_id', prof.id,
            'reviewer_name', prof.full_name,
            'reviewer_email', prof.email,
            'total_obtained_marks', se.total_obtained_marks,
            'max_possible_marks', se.max_possible_marks,
            'comments', se.comments,
            'submitted_at', se.submitted_at,
            'marks', (
                SELECT COALESCE(jsonb_agg(jsonb_build_object(
                    'criterion_id', em.criterion_id,
                    'criterion_name', ec.name,
                    'marks_obtained', em.marks_obtained,
                    'max_marks', em.max_marks,
                    'comments', em.comments
                ) ORDER BY ec.display_order ASC), '[]'::jsonb)
                FROM public.evaluation_marks em
                JOIN public.evaluation_criteria ec ON ec.id = em.criterion_id
                WHERE em.evaluation_id = se.id
            )
        ) AS r_sub
        FROM public.student_evaluations se
        JOIN public.profiles prof ON prof.id = se.reviewer_id
        WHERE se.review_round_id = p_review_round_id
          AND se.student_id = p_student_id
          AND se.status = 'submitted'
        ORDER BY prof.full_name ASC
    ) sub_r;

    RETURN jsonb_build_object(
        'student_id', p_student_id,
        'student_name', v_student.full_name,
        'student_email', v_student.email,
        'team_name', v_team.name,
        'project_title', v_team.proj_title,
        'review_round_id', p_review_round_id,
        'round_name', v_round.name,
        'average_score', COALESCE(v_avg_score, 0.0),
        'max_possible_marks', v_max_marks,
        'percentage', v_pct,
        'criteria_averages', v_crit_averages,
        'reviewer_evaluations', v_reviewer_submissions
    );
END;
$$;

-- RPC: Finalize Review Round Results (Atomic Snapshot Creation)
CREATE OR REPLACE FUNCTION public.finalize_review_round_results(
    p_review_round_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_round RECORD;
    v_monitoring JSONB;
    v_is_ready BOOLEAN;
    v_max_marks NUMERIC(6,2);
    v_student RECORD;
    v_student_avg NUMERIC(6,2);
    v_student_pct NUMERIC(5,2);
    v_eval_count INT;
    v_crit_breakdown JSONB;
    v_reviewer_snapshots JSONB;
    v_finalized_count INT := 0;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can finalize review round results.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round.id IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    IF v_round.result_status = 'published' THEN
        RAISE EXCEPTION 'Results for this review round have already been published and cannot be refinalized.';
    END IF;

    -- Step 1: Verify evaluation completeness
    v_monitoring := public.get_round_evaluation_monitoring(p_review_round_id);
    v_is_ready := (v_monitoring->'overall'->>'is_ready_for_finalization')::BOOLEAN;

    IF NOT v_is_ready THEN
        RAISE EXCEPTION 'Cannot finalize results: % evaluation(s) are still pending or missing.',
            v_monitoring->'overall'->>'missing_evaluations';
    END IF;

    SELECT COALESCE(SUM(max_marks), 0.0) INTO v_max_marks
    FROM public.evaluation_criteria
    WHERE review_round_id = p_review_round_id;

    -- Step 2 & 3: Iterate each scheduled student and create immutable snapshot
    FOR v_student IN
        SELECT DISTINCT tm.user_id AS student_id, rts.team_id
        FROM public.review_team_schedules rts
        JOIN public.team_members tm ON tm.team_id = rts.team_id AND tm.is_active = true
        WHERE rts.review_round_id = p_review_round_id
          AND rts.status != 'cancelled'
    LOOP
        -- Calculate average score and count
        SELECT
            COUNT(*),
            ROUND(AVG(se.total_obtained_marks)::NUMERIC, 2)
        INTO
            v_eval_count,
            v_student_avg
        FROM public.student_evaluations se
        WHERE se.review_round_id = p_review_round_id
          AND se.student_id = v_student.student_id
          AND se.status = 'submitted';

        IF v_max_marks > 0 AND v_student_avg IS NOT NULL THEN
            v_student_pct := ROUND(((v_student_avg / v_max_marks) * 100)::NUMERIC, 2);
        ELSE
            v_student_pct := 0.0;
        END IF;

        -- Criterion-wise averages snapshot
        SELECT COALESCE(jsonb_agg(c_snap), '[]'::jsonb)
        INTO v_crit_breakdown
        FROM (
            SELECT jsonb_build_object(
                'criterion_id', ec.id,
                'criterion_name', ec.name,
                'description', ec.description,
                'max_marks', ec.max_marks,
                'display_order', ec.display_order,
                'obtained_marks', COALESCE(ROUND(AVG(em.marks_obtained)::NUMERIC, 2), 0.0)
            ) AS c_snap
            FROM public.evaluation_criteria ec
            LEFT JOIN public.evaluation_marks em ON em.criterion_id = ec.id
            LEFT JOIN public.student_evaluations se ON se.id = em.evaluation_id
                 AND se.review_round_id = p_review_round_id
                 AND se.student_id = v_student.student_id
                 AND se.status = 'submitted'
            WHERE ec.review_round_id = p_review_round_id
            GROUP BY ec.id, ec.name, ec.description, ec.max_marks, ec.display_order
            ORDER BY ec.display_order ASC
        ) sub_cb;

        -- Reviewer evaluations snapshot
        SELECT COALESCE(jsonb_agg(r_snap), '[]'::jsonb)
        INTO v_reviewer_snapshots
        FROM (
            SELECT jsonb_build_object(
                'reviewer_id', se.reviewer_id,
                'reviewer_name', prof.full_name,
                'total_obtained_marks', se.total_obtained_marks,
                'max_possible_marks', se.max_possible_marks,
                'submitted_at', se.submitted_at
            ) AS r_snap
            FROM public.student_evaluations se
            JOIN public.profiles prof ON prof.id = se.reviewer_id
            WHERE se.review_round_id = p_review_round_id
              AND se.student_id = v_student.student_id
              AND se.status = 'submitted'
        ) sub_rs;

        -- Upsert finalized result snapshot
        INSERT INTO public.student_result_snapshots (
            review_round_id, team_id, student_id, total_evaluators_count,
            average_score, max_possible_marks, percentage,
            criterion_breakdown, reviewer_evaluations_snapshot,
            finalized_at, finalized_by, status
        )
        VALUES (
            p_review_round_id, v_student.team_id, v_student.student_id, v_eval_count,
            COALESCE(v_student_avg, 0.0), v_max_marks, v_student_pct,
            v_crit_breakdown, v_reviewer_snapshots,
            v_now, v_caller_id, 'finalized'
        )
        ON CONFLICT (review_round_id, student_id) DO UPDATE
        SET total_evaluators_count = EXCLUDED.total_evaluators_count,
            average_score = EXCLUDED.average_score,
            max_possible_marks = EXCLUDED.max_possible_marks,
            percentage = EXCLUDED.percentage,
            criterion_breakdown = EXCLUDED.criterion_breakdown,
            reviewer_evaluations_snapshot = EXCLUDED.reviewer_evaluations_snapshot,
            finalized_at = v_now,
            finalized_by = v_caller_id,
            status = 'finalized',
            updated_at = v_now;

        v_finalized_count := v_finalized_count + 1;
    END LOOP;

    -- Update review_rounds table
    UPDATE public.review_rounds
    SET result_status = 'finalized',
        results_finalized_at = v_now,
        results_finalized_by = v_caller_id,
        updated_at = v_now
    WHERE id = p_review_round_id;

    -- Audit log
    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (
        v_caller_id, 'FINALIZE_REVIEW_RESULTS', 'review_rounds', p_review_round_id::text,
        jsonb_build_object(
            'finalized_students_count', v_finalized_count,
            'max_possible_marks', v_max_marks,
            'finalized_at', v_now
        )
    );

    RETURN jsonb_build_object(
        'success', true,
        'review_round_id', p_review_round_id,
        'result_status', 'finalized',
        'finalized_students_count', v_finalized_count,
        'finalized_at', v_now
    );
END;
$$;

-- RPC: Publish Review Round Results (Atomic Publication)
CREATE OR REPLACE FUNCTION public.publish_review_round_results(
    p_review_round_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_round RECORD;
    v_snapshot_count INT := 0;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Unauthorized: Only HOD can publish review results.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = p_review_round_id;
    IF v_round.id IS NULL THEN
        RAISE EXCEPTION 'Review round not found.';
    END IF;

    IF v_round.result_status = 'published' THEN
        RAISE EXCEPTION 'Review results are already published.';
    END IF;

    IF v_round.result_status != 'finalized' THEN
        RAISE EXCEPTION 'Review results must be finalized and verified before publishing.';
    END IF;

    SELECT COUNT(*) INTO v_snapshot_count
    FROM public.student_result_snapshots
    WHERE review_round_id = p_review_round_id;

    IF v_snapshot_count = 0 THEN
        RAISE EXCEPTION 'No finalized result snapshots exist to publish.';
    END IF;

    -- Atomically mark all snapshots as published
    UPDATE public.student_result_snapshots
    SET status = 'published',
        published_at = v_now,
        published_by = v_caller_id,
        updated_at = v_now
    WHERE review_round_id = p_review_round_id;

    -- Update legacy/aggregated table
    UPDATE public.student_evaluation_results
    SET is_published = true,
        updated_at = v_now
    WHERE review_round_id = p_review_round_id;

    -- Update review_rounds
    UPDATE public.review_rounds
    SET result_status = 'published',
        status = 'completed',
        results_published_at = v_now,
        results_published_by = v_caller_id,
        updated_at = v_now
    WHERE id = p_review_round_id;

    -- Audit log
    INSERT INTO public.admin_audit_logs (actor_id, action, target_type, target_id, details)
    VALUES (
        v_caller_id, 'PUBLISH_REVIEW_RESULTS', 'review_rounds', p_review_round_id::text,
        jsonb_build_object(
            'published_results_count', v_snapshot_count,
            'published_at', v_now
        )
    );

    RETURN jsonb_build_object(
        'success', true,
        'review_round_id', p_review_round_id,
        'result_status', 'published',
        'published_results_count', v_snapshot_count,
        'published_at', v_now
    );
END;
$$;

-- RPC: Get Student Published Results (Student Portal Overview)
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
    v_result JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(res_item), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'result_id', srs.id,
            'review_round_id', rr.id,
            'review_name', rr.name,
            'review_number', rr.review_number,
            'academic_period_name', ap.name,
            'department_name', d.name,
            'published_at', srs.published_at,
            'total_obtained_marks', srs.average_score,
            'max_possible_marks', srs.max_possible_marks,
            'percentage', srs.percentage,
            'status', 'published'
        ) AS res_item
        FROM public.student_result_snapshots srs
        JOIN public.review_rounds rr ON rr.id = srs.review_round_id
        JOIN public.departments d ON d.id = rr.department_id
        JOIN public.academic_periods ap ON ap.id = rr.academic_period_id
        WHERE srs.student_id = v_caller_id
          AND srs.status = 'published'
        ORDER BY srs.published_at DESC
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC: Get Student Published Result Detail (Student Portal Detail View)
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
    v_snapshot RECORD;
    v_round RECORD;
    v_period RECORD;
BEGIN
    SELECT * INTO v_snapshot
    FROM public.student_result_snapshots
    WHERE id = p_result_id AND student_id = v_caller_id AND status = 'published';

    IF v_snapshot.id IS NULL THEN
        RAISE EXCEPTION 'Published result not found or access denied.';
    END IF;

    SELECT * INTO v_round FROM public.review_rounds WHERE id = v_snapshot.review_round_id;
    SELECT * INTO v_period FROM public.academic_periods WHERE id = v_round.academic_period_id;

    RETURN jsonb_build_object(
        'result_id', v_snapshot.id,
        'review_round_id', v_round.id,
        'review_name', v_round.name,
        'review_number', v_round.review_number,
        'academic_period_name', v_period.name,
        'published_at', v_snapshot.published_at,
        'total_obtained_marks', v_snapshot.average_score,
        'max_possible_marks', v_snapshot.max_possible_marks,
        'percentage', v_snapshot.percentage,
        'status', 'published',
        'criterion_breakdown', v_snapshot.criterion_breakdown
    );
END;
$$;

-- ----------------------------------------------------------------------------
-- 46. ROW LEVEL SECURITY POLICIES (BATCH 11)
-- ----------------------------------------------------------------------------
ALTER TABLE public.student_result_snapshots ENABLE ROW LEVEL SECURITY;

-- student_result_snapshots policies
DROP POLICY IF EXISTS "HOD can manage all result snapshots" ON public.student_result_snapshots;
CREATE POLICY "HOD can manage all result snapshots"
    ON public.student_result_snapshots FOR ALL
    TO authenticated
    USING (public.is_hod(auth.uid()))
    WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "Students can view only their own published snapshots" ON public.student_result_snapshots;
CREATE POLICY "Students can view only their own published snapshots"
    ON public.student_result_snapshots FOR SELECT
    TO authenticated
    USING (
        student_id = auth.uid() AND status = 'published'
    );

DROP POLICY IF EXISTS "Reviewers can view snapshots for teams they evaluated" ON public.student_result_snapshots;
CREATE POLICY "Reviewers can view snapshots for teams they evaluated"
    ON public.student_result_snapshots FOR SELECT
    TO authenticated
    USING (
        EXISTS (
            SELECT 1 FROM public.student_evaluations se
            WHERE se.review_round_id = student_result_snapshots.review_round_id
              AND se.student_id = student_result_snapshots.student_id
              AND se.reviewer_id = auth.uid()
        )
    );

-- ----------------------------------------------------------------------------
-- 47. REALTIME CONFIGURATION & GRANTS (BATCH 11)
-- ----------------------------------------------------------------------------
ALTER TABLE public.student_result_snapshots REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'student_result_snapshots'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.student_result_snapshots;
    END IF;
END $$;

GRANT ALL ON TABLE public.student_result_snapshots TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.get_hod_result_dashboard_stats(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_hod_result_rounds(UUID, UUID, UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_round_evaluation_monitoring(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_round_student_results_for_verification(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_student_result_verification_detail(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.finalize_review_round_results(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.publish_review_round_results(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_student_published_results(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_student_published_result_detail(UUID, UUID) TO authenticated, service_role;

-- ============================================================================
-- SECTION 48: BATCH 12 - CENTRALIZED NOTIFICATIONS & ANNOUNCEMENTS TABLES
-- ============================================================================

-- 1. Notifications Table
CREATE TABLE IF NOT EXISTS public.notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    title TEXT NOT NULL,
    message TEXT NOT NULL,
    category TEXT NOT NULL CHECK (category IN (
        'team_invitation', 'team_activity', 'chat', 'guide_update',
        'meeting_update', 'review_schedule', 'evaluation_update',
        'announcement', 'system'
    )),
    entity_type TEXT,
    entity_id TEXT,
    sender_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    sender_name TEXT,
    is_read BOOLEAN NOT NULL DEFAULT false,
    read_at TIMESTAMPTZ,
    is_archived BOOLEAN NOT NULL DEFAULT false,
    event_key TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_notifications_user_id ON public.notifications(user_id);
CREATE INDEX IF NOT EXISTS idx_notifications_user_unread ON public.notifications(user_id, is_read) WHERE is_read = false;
CREATE INDEX IF NOT EXISTS idx_notifications_category ON public.notifications(category);
CREATE INDEX IF NOT EXISTS idx_notifications_created_at ON public.notifications(created_at DESC);
CREATE UNIQUE INDEX IF NOT EXISTS uq_notification_event_user ON public.notifications(event_key, user_id) WHERE event_key IS NOT NULL;

-- 2. Announcements Table
CREATE TABLE IF NOT EXISTS public.announcements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    title TEXT NOT NULL,
    message TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'general' CHECK (category IN ('general', 'academic', 'review', 'submission', 'urgent')),
    target_audience TEXT NOT NULL DEFAULT 'all' CHECK (target_audience IN ('all', 'students', 'guides', 'reviewers', 'department', 'period')),
    department_id UUID REFERENCES public.departments(id) ON DELETE CASCADE,
    academic_period_id UUID REFERENCES public.academic_periods(id) ON DELETE SET NULL,
    status TEXT NOT NULL DEFAULT 'draft' CHECK (status IN ('draft', 'published', 'archived')),
    created_by UUID NOT NULL REFERENCES auth.users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    published_at TIMESTAMPTZ,
    expires_at TIMESTAMPTZ
);

CREATE INDEX IF NOT EXISTS idx_announcements_status ON public.announcements(status);
CREATE INDEX IF NOT EXISTS idx_announcements_target ON public.announcements(target_audience);
CREATE INDEX IF NOT EXISTS idx_announcements_dept ON public.announcements(department_id);
CREATE INDEX IF NOT EXISTS idx_announcements_period ON public.announcements(academic_period_id);
CREATE INDEX IF NOT EXISTS idx_announcements_published_at ON public.announcements(published_at DESC);

-- 3. Announcement Reads Tracking Table
CREATE TABLE IF NOT EXISTS public.announcement_reads (
    announcement_id UUID NOT NULL REFERENCES public.announcements(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    read_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    PRIMARY KEY (announcement_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_announcement_reads_user ON public.announcement_reads(user_id);

-- 4. User Notification Preferences Table
CREATE TABLE IF NOT EXISTS public.notification_preferences (
    user_id UUID PRIMARY KEY REFERENCES auth.users(id) ON DELETE CASCADE,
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

-- 5. User Device Tokens Table (for future/optional push notifications)
CREATE TABLE IF NOT EXISTS public.user_device_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    fcm_token TEXT NOT NULL UNIQUE,
    device_type TEXT NOT NULL DEFAULT 'android',
    last_seen_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE INDEX IF NOT EXISTS idx_user_device_tokens_user ON public.user_device_tokens(user_id);

-- ============================================================================
-- SECTION 49: BATCH 12 - EVENT NOTIFICATION TRIGGERS & HELPERS
-- ============================================================================

-- Internal notification creation helper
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
    -- 1. Do not notify a user about their own action
    IF p_user_id IS NULL OR (p_sender_id IS NOT NULL AND p_user_id = p_sender_id) THEN
        RETURN false;
    END IF;

    -- 2. Check notification preferences (mandatory 'system' is never suppressed)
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

    -- 3. Check duplicate event prevention
    IF p_event_key IS NOT NULL THEN
        IF EXISTS (
            SELECT 1 FROM public.notifications
            WHERE user_id = p_user_id AND event_key = p_event_key
        ) THEN
            RETURN false;
        END IF;
    END IF;

    -- 4. Insert notification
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

-- Trigger Function 1: Team Invitations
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
    SELECT name, created_by INTO v_team_name, v_leader_id FROM public.teams WHERE id = NEW.team_id;

    IF TG_OP = 'INSERT' AND NEW.status = 'pending' THEN
        SELECT full_name INTO v_inviter_name FROM public.profiles WHERE id = NEW.invited_by;
        PERFORM public.create_notification_internal(
            NEW.invited_user_id,
            'Team Invitation Received',
            COALESCE(v_inviter_name, 'A team leader') || ' invited you to join team "' || COALESCE(v_team_name, 'Project Team') || '".',
            'team_invitation',
            'team',
            NEW.team_id::text,
            NEW.invited_by,
            v_inviter_name,
            'team_inv_pend:' || NEW.id::text || ':' || NEW.invited_user_id::text
        );
    ELSIF TG_OP = 'UPDATE' AND OLD.status = 'pending' AND NEW.status = 'accepted' THEN
        SELECT full_name INTO v_member_name FROM public.profiles WHERE id = NEW.invited_user_id;
        IF v_leader_id IS NOT NULL THEN
            PERFORM public.create_notification_internal(
                v_leader_id,
                'Invitation Accepted',
                COALESCE(v_member_name, 'A student') || ' accepted the invite and joined "' || COALESCE(v_team_name, 'your team') || '".',
                'team_activity',
                'team',
                NEW.team_id::text,
                NEW.invited_user_id,
                v_member_name,
                'team_inv_acc:' || NEW.id::text || ':' || v_leader_id::text
            );
        END IF;
    ELSIF TG_OP = 'UPDATE' AND OLD.status = 'pending' AND NEW.status = 'rejected' THEN
        SELECT full_name INTO v_member_name FROM public.profiles WHERE id = NEW.invited_user_id;
        IF v_leader_id IS NOT NULL THEN
            PERFORM public.create_notification_internal(
                v_leader_id,
                'Invitation Declined',
                COALESCE(v_member_name, 'An invited student') || ' declined the invitation to join "' || COALESCE(v_team_name, 'your team') || '".',
                'team_activity',
                'team',
                NEW.team_id::text,
                NEW.invited_user_id,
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

-- Trigger Function 2: Guide Requests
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
    SELECT full_name INTO v_leader_name FROM public.profiles WHERE id = NEW.requested_by;

    IF TG_OP = 'INSERT' AND NEW.status = 'pending' THEN
        PERFORM public.create_notification_internal(
            NEW.faculty_id,
            'New Guide Request',
            'Team "' || COALESCE(v_team_name, 'Project Team') || '" has requested you as their project guide.',
            'guide_update',
            'guide_request',
            NEW.id::text,
            NEW.requested_by,
            v_leader_name,
            'guide_req_sub:' || NEW.id::text || ':' || NEW.faculty_id::text
        );
    ELSIF TG_OP = 'UPDATE' AND OLD.status = 'pending' AND NEW.status = 'accepted' THEN
        FOR v_member IN SELECT student_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.student_id,
                'Guide Request Accepted',
                'Prof. ' || COALESCE(v_faculty_name, 'Faculty') || ' has accepted your team''s project guide request!',
                'guide_update',
                'team',
                NEW.team_id::text,
                NEW.faculty_id,
                v_faculty_name,
                'guide_req_acc:' || NEW.id::text || ':' || v_member.student_id::text
            );
        END LOOP;
    ELSIF TG_OP = 'UPDATE' AND OLD.status = 'pending' AND NEW.status = 'rejected' THEN
        FOR v_member IN SELECT student_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.student_id,
                'Guide Request Declined',
                'Prof. ' || COALESCE(v_faculty_name, 'Faculty') || ' declined the guide request. Remarks: ' || COALESCE(NEW.rejection_remarks, 'None provided.'),
                'guide_update',
                'guide_request',
                NEW.id::text,
                NEW.faculty_id,
                v_faculty_name,
                'guide_req_rej:' || NEW.id::text || ':' || v_member.student_id::text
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

-- Trigger Function 3: Meeting Records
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
        FOR v_member IN SELECT student_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.student_id,
                'New Meeting Record Logged',
                'Prof. ' || COALESCE(v_faculty_name, 'Guide') || ' logged a project guidance meeting on ' || NEW.meeting_date::text || '.',
                'meeting_update',
                'meeting',
                NEW.id::text,
                NEW.faculty_id,
                v_faculty_name,
                'meeting_ins:' || NEW.id::text || ':' || v_member.student_id::text
            );
        END LOOP;
    ELSIF TG_OP = 'UPDATE' THEN
        FOR v_member IN SELECT student_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.student_id,
                'Meeting Record Updated',
                'Meeting record on ' || NEW.meeting_date::text || ' was updated by Prof. ' || COALESCE(v_faculty_name, 'Guide') || '.',
                'meeting_update',
                'meeting',
                NEW.id::text,
                NEW.faculty_id,
                v_faculty_name,
                'meeting_upd:' || NEW.id::text || ':' || v_member.student_id::text || ':' || floor(extract(epoch from now()))::text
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

-- Trigger Function 4: Chat Messages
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
            SELECT student_id FROM public.team_members
            WHERE team_id = v_team_id AND student_id != NEW.sender_id
        LOOP
            PERFORM public.create_notification_internal(
                v_member.student_id,
                'New Team Message',
                COALESCE(v_sender_name, 'Teammate') || ': ' || substring(NEW.message, 1, 60),
                'chat',
                'chat',
                NEW.conversation_id::text,
                NEW.sender_id,
                v_sender_name,
                'chat_msg:' || NEW.id::text || ':' || v_member.student_id::text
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

-- Trigger Function 5: Review Schedules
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
        FOR v_member IN SELECT student_id FROM public.team_members WHERE team_id = NEW.team_id LOOP
            PERFORM public.create_notification_internal(
                v_member.student_id,
                'Review Session Scheduled',
                COALESCE(v_round_name, 'Review Round') || ' scheduled for ' || NEW.scheduled_date::text || ' at ' || NEW.start_time::text || ' in ' || COALESCE(NEW.location, 'TBD') || '.',
                'review_schedule',
                'review_round',
                NEW.review_round_id::text,
                NULL,
                'Review Committee',
                'rev_sched:' || NEW.id::text || ':' || v_member.student_id::text || ':' || NEW.scheduled_date::text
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

-- Trigger Function 6: Panel Assignments
CREATE OR REPLACE FUNCTION public.trg_notify_panel_assignments_func()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
BEGIN
    IF TG_OP = 'INSERT' THEN
        PERFORM public.create_notification_internal(
            NEW.faculty_id,
            'Review Panel Assignment',
            'You have been designated as a panel reviewer for scheduled project evaluation sessions.',
            'review_schedule',
            'panel',
            NEW.panel_id::text,
            NULL,
            'HOD Office',
            'panel_assign:' || NEW.panel_id::text || ':' || NEW.faculty_id::text
        );
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_panel_assignments ON public.panel_faculty_assignments;
CREATE TRIGGER trg_notify_panel_assignments
    AFTER INSERT ON public.panel_faculty_assignments
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_panel_assignments_func();

-- Trigger Function 7: Student Evaluation Submission
CREATE OR REPLACE FUNCTION public.trg_notify_student_evaluations_func()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_round_name TEXT;
BEGIN
    SELECT name INTO v_round_name FROM public.review_rounds WHERE id = NEW.review_round_id;

    IF TG_OP = 'UPDATE' AND OLD.status != 'submitted' AND NEW.status = 'submitted' THEN
        PERFORM public.create_notification_internal(
            NEW.student_id,
            'Evaluation Completed',
            'A review panelist has submitted their evaluation for ' || COALESCE(v_round_name, 'your review round') || '.',
            'evaluation_update',
            'evaluation',
            NEW.review_round_id::text,
            NULL,
            'Review Panel',
            'eval_sub:' || NEW.id::text || ':' || NEW.student_id::text
        );
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_student_evaluations ON public.student_evaluations;
CREATE TRIGGER trg_notify_student_evaluations
    AFTER UPDATE OF status ON public.student_evaluations
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_student_evaluations_func();

-- Trigger Function 8: Result Snapshot Publication
CREATE OR REPLACE FUNCTION public.trg_notify_result_snapshots_func()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_round_name TEXT;
BEGIN
    SELECT name INTO v_round_name FROM public.review_rounds WHERE id = NEW.review_round_id;

    IF (TG_OP = 'INSERT' AND NEW.status = 'published') OR
       (TG_OP = 'UPDATE' AND OLD.status != 'published' AND NEW.status = 'published') THEN
        PERFORM public.create_notification_internal(
            NEW.student_id,
            'Review Results Published',
            'Official results for ' || COALESCE(v_round_name, 'Review Round') || ' are now available in your Student Results Portal.',
            'evaluation_update',
            'result',
            NEW.id::text,
            NULL,
            'HOD Office',
            'res_pub:' || NEW.id::text || ':' || NEW.student_id::text
        );
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_notify_result_snapshots ON public.student_result_snapshots;
CREATE TRIGGER trg_notify_result_snapshots
    AFTER INSERT OR UPDATE OF status ON public.student_result_snapshots
    FOR EACH ROW
    EXECUTE FUNCTION public.trg_notify_result_snapshots_func();

-- ============================================================================
-- SECTION 50: BATCH 12 - NOTIFICATIONS & ANNOUNCEMENTS RPCS
-- ============================================================================

-- RPC 1: Get Notifications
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
        RAISE EXCEPTION 'Not authenticated.';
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
            'read_at', n.read_at,
            'is_archived', n.is_archived,
            'created_at', n.created_at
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

-- RPC 2: Get Unread Notification Count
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

-- RPC 3: Mark Notification As Read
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

-- RPC 4: Mark All Notifications As Read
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

-- RPC 5: Archive Notification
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

-- RPC 6: Get Notification Preferences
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
        'updated_at', v_prefs.updated_at
    );
END;
$$;

-- RPC 7: Update Notification Preferences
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

-- RPC 8: Get Announcements Feed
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
    v_dept_id UUID;
    v_result JSONB;
BEGIN
    SELECT role, department_id INTO v_user_role, v_dept_id FROM public.profiles WHERE id = v_caller_id;

    SELECT COALESCE(jsonb_agg(ann_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', a.id,
            'title', a.title,
            'message', a.message,
            'category', a.category,
            'target_audience', a.target_audience,
            'department_id', a.department_id,
            'department_name', d.name,
            'academic_period_id', a.academic_period_id,
            'academic_period_name', ap.name,
            'status', a.status,
            'created_by', a.created_by,
            'author_name', prof.full_name,
            'created_at', a.created_at,
            'published_at', a.published_at,
            'expires_at', a.expires_at,
            'is_read', EXISTS (
                SELECT 1 FROM public.announcement_reads ar
                WHERE ar.announcement_id = a.id AND ar.user_id = v_caller_id
            )
        ) AS ann_data
        FROM public.announcements a
        LEFT JOIN public.departments d ON d.id = a.department_id
        LEFT JOIN public.academic_periods ap ON ap.id = a.academic_period_id
        LEFT JOIN public.profiles prof ON prof.id = a.created_by
        WHERE a.status = 'published'
          AND (a.expires_at IS NULL OR a.expires_at > timezone('utc'::text, now()))
          AND (p_category IS NULL OR p_category = 'all' OR a.category = p_category)
          AND (
              a.target_audience = 'all'
              OR (a.target_audience = 'students' AND v_user_role = 'student')
              OR (a.target_audience = 'guides' AND v_user_role = 'guide_faculty')
              OR (a.target_audience = 'reviewers' AND v_user_role = 'review_panel')
              OR (a.target_audience = 'department' AND (a.department_id IS NULL OR a.department_id = v_dept_id))
          )
        ORDER BY a.published_at DESC
        LIMIT 50
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC 9: Mark Announcement As Read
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

-- RPC 10: Get HOD Announcements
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
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    SELECT COALESCE(jsonb_agg(ann_data), '[]'::jsonb)
    INTO v_result
    FROM (
        SELECT jsonb_build_object(
            'id', a.id,
            'title', a.title,
            'message', a.message,
            'category', a.category,
            'target_audience', a.target_audience,
            'department_id', a.department_id,
            'department_name', d.name,
            'academic_period_id', a.academic_period_id,
            'academic_period_name', ap.name,
            'status', a.status,
            'created_by', a.created_by,
            'author_name', prof.full_name,
            'created_at', a.created_at,
            'published_at', a.published_at,
            'expires_at', a.expires_at,
            'is_read', true
        ) AS ann_data
        FROM public.announcements a
        LEFT JOIN public.departments d ON d.id = a.department_id
        LEFT JOIN public.academic_periods ap ON ap.id = a.academic_period_id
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

-- RPC 11: Upsert Announcement (Create / Edit)
CREATE OR REPLACE FUNCTION public.upsert_announcement(
    p_id UUID DEFAULT NULL,
    p_title TEXT DEFAULT NULL,
    p_message TEXT DEFAULT NULL,
    p_category TEXT DEFAULT 'general',
    p_target_audience TEXT DEFAULT 'all',
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL,
    p_expires_at TIMESTAMPTZ DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_ann_id UUID;
    v_dept_id UUID := p_department_id;
    v_current_status TEXT;
    v_result JSONB;
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    IF TRIM(COALESCE(p_title, '')) = '' THEN
        RAISE EXCEPTION 'Announcement title is required.';
    END IF;

    IF TRIM(COALESCE(p_message, '')) = '' THEN
        RAISE EXCEPTION 'Announcement body message is required.';
    END IF;

    IF v_dept_id IS NULL THEN
        SELECT department_id INTO v_dept_id FROM public.profiles WHERE id = v_caller_id;
    END IF;

    IF p_id IS NOT NULL THEN
        SELECT status INTO v_current_status FROM public.announcements WHERE id = p_id;
        IF v_current_status IS NULL THEN
            RAISE EXCEPTION 'Announcement not found.';
        END IF;

        UPDATE public.announcements
        SET title = TRIM(p_title),
            message = TRIM(p_message),
            category = p_category,
            target_audience = p_target_audience,
            department_id = v_dept_id,
            academic_period_id = p_academic_period_id,
            expires_at = p_expires_at,
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id
        RETURNING id INTO v_ann_id;
    ELSE
        INSERT INTO public.announcements (
            title, message, category, target_audience,
            department_id, academic_period_id, status, created_by,
            expires_at
        ) VALUES (
            TRIM(p_title), TRIM(p_message), p_category, p_target_audience,
            v_dept_id, p_academic_period_id, 'draft', v_caller_id,
            p_expires_at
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
            'department_id', a.department_id,
            'status', a.status,
            'created_by', a.created_by,
            'created_at', a.created_at,
            'published_at', a.published_at,
            'expires_at', a.expires_at
        ) AS ann_data
        FROM public.announcements a
        WHERE a.id = v_ann_id
    ) sub;

    RETURN v_result;
END;
$$;

-- RPC 12: Publish Announcement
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
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    SELECT * INTO v_ann FROM public.announcements WHERE id = p_announcement_id;
    IF v_ann.id IS NULL THEN
        RAISE EXCEPTION 'Announcement not found.';
    END IF;

    UPDATE public.announcements
    SET status = 'published',
        published_at = timezone('utc'::text, now()),
        updated_at = timezone('utc'::text, now())
    WHERE id = p_announcement_id;

    -- Target resolution based on audience
    FOR v_recipient IN
        SELECT DISTINCT p.id
        FROM public.profiles p
        WHERE p.id != v_caller_id
          AND (
              v_ann.target_audience = 'all'
              OR (v_ann.target_audience = 'students' AND p.role = 'student')
              OR (v_ann.target_audience = 'guides' AND p.role = 'guide_faculty')
              OR (v_ann.target_audience = 'reviewers' AND p.role = 'review_panel')
              OR (v_ann.target_audience = 'department' AND (
                  v_ann.department_id IS NULL OR p.department_id = v_ann.department_id
              ))
          )
    LOOP
        PERFORM public.create_notification_internal(
            v_recipient.id,
            'Announcement: ' || v_ann.title,
            substring(v_ann.message, 1, 100),
            'announcement',
            'announcement',
            v_ann.id::text,
            v_caller_id,
            'HOD Office',
            'ann_pub:' || v_ann.id::text || ':' || v_recipient.id::text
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

-- RPC 13: Archive Announcement
CREATE OR REPLACE FUNCTION public.archive_announcement(p_announcement_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
BEGIN
    IF NOT public.is_hod(v_caller_id) THEN
        RAISE EXCEPTION 'Access denied: HOD authorization required.';
    END IF;

    UPDATE public.announcements
    SET status = 'archived',
        updated_at = timezone('utc'::text, now())
    WHERE id = p_announcement_id;

    RETURN jsonb_build_object('success', true);
END;
$$;

-- ============================================================================
-- SECTION 51: BATCH 12 - RLS POLICIES, REALTIME & GRANTS
-- ============================================================================

ALTER TABLE public.notifications ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.announcements ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.announcement_reads ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.notification_preferences ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.user_device_tokens ENABLE ROW LEVEL SECURITY;

-- Notifications RLS
DROP POLICY IF EXISTS "Users can view and manage only their own notifications" ON public.notifications;
CREATE POLICY "Users can view and manage only their own notifications"
    ON public.notifications FOR ALL
    TO authenticated
    USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

-- Announcements RLS
DROP POLICY IF EXISTS "HODs can manage announcements for their department" ON public.announcements;
CREATE POLICY "HODs can manage announcements for their department"
    ON public.announcements FOR ALL
    TO authenticated
    USING (public.is_hod(auth.uid()))
    WITH CHECK (public.is_hod(auth.uid()));

DROP POLICY IF EXISTS "Authenticated users view active published announcements" ON public.announcements;
CREATE POLICY "Authenticated users view active published announcements"
    ON public.announcements FOR SELECT
    TO authenticated
    USING (
        status = 'published' AND
        (expires_at IS NULL OR expires_at > timezone('utc'::text, now()))
    );

-- Announcement Reads RLS
DROP POLICY IF EXISTS "Users manage their own announcement reads" ON public.announcement_reads;
CREATE POLICY "Users manage their own announcement reads"
    ON public.announcement_reads FOR ALL
    TO authenticated
    USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

-- Notification Preferences RLS
DROP POLICY IF EXISTS "Users manage their own notification preferences" ON public.notification_preferences;
CREATE POLICY "Users manage their own notification preferences"
    ON public.notification_preferences FOR ALL
    TO authenticated
    USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

-- User Device Tokens RLS
DROP POLICY IF EXISTS "Users manage their own device tokens" ON public.user_device_tokens;
CREATE POLICY "Users manage their own device tokens"
    ON public.user_device_tokens FOR ALL
    TO authenticated
    USING (user_id = auth.uid())
    WITH CHECK (user_id = auth.uid());

-- Realtime Replica Identity and Publication
ALTER TABLE public.notifications REPLICA IDENTITY FULL;
ALTER TABLE public.announcements REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'notifications'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.notifications;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'announcements'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.announcements;
    END IF;
END $$;

-- Table Grants
GRANT ALL ON TABLE public.notifications TO authenticated, service_role;
GRANT ALL ON TABLE public.announcements TO authenticated, service_role;
GRANT ALL ON TABLE public.announcement_reads TO authenticated, service_role;
GRANT ALL ON TABLE public.notification_preferences TO authenticated, service_role;
GRANT ALL ON TABLE public.user_device_tokens TO authenticated, service_role;

-- Function Grants
GRANT EXECUTE ON FUNCTION public.create_notification_internal(UUID, TEXT, TEXT, TEXT, TEXT, TEXT, UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_notifications(TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_unread_notification_count() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.mark_notification_as_read(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.mark_all_notifications_as_read() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.archive_notification(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_notification_preferences() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.update_notification_preferences(BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN, BOOLEAN) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_announcements_feed(TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.mark_announcement_as_read(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_hod_announcements(TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.upsert_announcement(UUID, TEXT, TEXT, TEXT, TEXT, UUID, UUID, TIMESTAMPTZ) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.publish_announcement(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.archive_announcement(UUID) TO authenticated, service_role;

-- ============================================================================
-- SECTION 52: BATCH 13 - GITHUB INTEGRATION SCHEMAS & SECURE TOKEN STORAGE
-- ============================================================================

-- 1. Create private schema for token isolation
CREATE SCHEMA IF NOT EXISTS private;
REVOKE ALL ON SCHEMA private FROM public, anon, authenticated;
GRANT USAGE ON SCHEMA private TO service_role;

-- 2. Private GitHub User Tokens Table (Accessible ONLY by service_role, NEVER by clients)
CREATE TABLE IF NOT EXISTS private.github_user_tokens (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE UNIQUE,
    github_username TEXT NOT NULL,
    access_token TEXT NOT NULL,
    scope TEXT DEFAULT 'repo',
    token_type TEXT DEFAULT 'bearer',
    created_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now())
);

REVOKE ALL ON TABLE private.github_user_tokens FROM public, anon, authenticated;
GRANT ALL ON TABLE private.github_user_tokens TO service_role;

-- 3. Public Project GitHub Repositories Table (Non-sensitive metadata only)
CREATE TABLE IF NOT EXISTS public.project_github_repositories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE UNIQUE,
    project_id UUID REFERENCES public.projects(id) ON DELETE SET NULL,
    repo_name TEXT NOT NULL,
    repo_owner TEXT NOT NULL,
    repo_full_name TEXT NOT NULL,
    repo_url TEXT NOT NULL,
    description TEXT,
    default_branch TEXT NOT NULL DEFAULT 'main',
    is_private BOOLEAN NOT NULL DEFAULT false,
    status TEXT NOT NULL DEFAULT 'CONNECTED' CHECK (status IN ('CONNECTED', 'DISCONNECTED', 'ERROR')),
    connected_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    connected_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now())
);

-- 4. Public Project GitHub Activity Cache Table (Commits, PRs, Branches for offline/resilience)
CREATE TABLE IF NOT EXISTS public.project_github_activity_cache (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE UNIQUE,
    project_id UUID REFERENCES public.projects(id) ON DELETE SET NULL,
    activity_data JSONB NOT NULL DEFAULT '{}'::jsonb,
    last_fetched_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now())
);

-- ============================================================================
-- SECTION 53: BATCH 13 - RLS POLICIES FOR GITHUB REPOSITORIES & ACTIVITY
-- ============================================================================

ALTER TABLE public.project_github_repositories ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.project_github_activity_cache ENABLE ROW LEVEL SECURITY;

-- Helper function: Check if caller is authorized for team GitHub repository
CREATE OR REPLACE FUNCTION public.can_view_team_github_repo(p_team_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
SET search_path = public, pg_temp
AS $$
    SELECT EXISTS (
        -- 1. Caller is team creator / leader
        SELECT 1 FROM public.teams t WHERE t.id = p_team_id AND t.leader_id = auth.uid()
        UNION ALL
        -- 2. Caller is a member of the team
        SELECT 1 FROM public.team_members tm WHERE tm.team_id = p_team_id AND tm.user_id = auth.uid()
        UNION ALL
        -- 3. Caller is the assigned faculty guide
        SELECT 1 FROM public.projects p WHERE p.team_id = p_team_id AND p.guide_id = auth.uid()
        UNION ALL
        -- 4. Caller is a faculty, reviewer, or HOD (all faculty/reviewers/HOD can view, but non-team students cannot)
        SELECT 1 FROM public.profiles prof WHERE prof.id = auth.uid() AND prof.role::text IN ('guide_faculty', 'review_panel', 'hod')
    );
$$;

-- Helper function: Check if caller is team leader (can manage repo)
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

-- RLS: project_github_repositories
DROP POLICY IF EXISTS "Team members and guide can view connected repository" ON public.project_github_repositories;
CREATE POLICY "Team members and guide can view connected repository"
    ON public.project_github_repositories FOR SELECT
    TO authenticated
    USING (public.can_view_team_github_repo(team_id));

DROP POLICY IF EXISTS "Team leader can manage connected repository" ON public.project_github_repositories;
CREATE POLICY "Team leader can manage connected repository"
    ON public.project_github_repositories FOR ALL
    TO authenticated
    USING (public.can_manage_team_github_repo(team_id))
    WITH CHECK (public.can_manage_team_github_repo(team_id));

-- RLS: project_github_activity_cache
DROP POLICY IF EXISTS "Authorized users can view repository activity cache" ON public.project_github_activity_cache;
CREATE POLICY "Authorized users can view repository activity cache"
    ON public.project_github_activity_cache FOR SELECT
    TO authenticated
    USING (public.can_view_team_github_repo(team_id));

DROP POLICY IF EXISTS "Authorized users can refresh repository activity cache" ON public.project_github_activity_cache;
CREATE POLICY "Authorized users can refresh repository activity cache"
    ON public.project_github_activity_cache FOR ALL
    TO authenticated
    USING (public.can_view_team_github_repo(team_id))
    WITH CHECK (public.can_view_team_github_repo(team_id));

-- ============================================================================
-- SECTION 54: BATCH 13 - GITHUB INTEGRATION RPCS
-- ============================================================================

-- RPC 1: Get Project GitHub Repository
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
        'connected_at', v_repo.connected_at,
        'updated_at', v_repo.updated_at
    );
END;
$$;

-- RPC 2: Link Project GitHub Repository (Team Leader Only)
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
        'connected_at', v_repo.connected_at,
        'updated_at', v_repo.updated_at
    );
END;
$$;

-- RPC 3: Disconnect Project GitHub Repository (Team Leader Only)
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

-- RPC 4: Get GitHub Repository Activity
CREATE OR REPLACE FUNCTION public.get_github_repository_activity(
    p_team_id UUID,
    p_force_refresh BOOLEAN DEFAULT FALSE
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_cache RECORD;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF NOT public.can_view_team_github_repo(p_team_id) THEN
        RAISE EXCEPTION 'Access denied: You are not authorized to view this team activity.';
    END IF;

    SELECT * INTO v_cache FROM public.project_github_activity_cache WHERE team_id = p_team_id;

    IF v_cache.id IS NOT NULL AND v_cache.activity_data IS NOT NULL THEN
        RETURN v_cache.activity_data;
    END IF;

    RETURN jsonb_build_object(
        'commits', '[]'::jsonb,
        'pull_requests', '[]'::jsonb,
        'branches', '[]'::jsonb,
        'last_fetched_at', timezone('utc'::text, now())
    );
END;
$$;

-- RPC 5: Update GitHub Repository Activity Cache
CREATE OR REPLACE FUNCTION public.update_github_repository_activity_cache(
    p_team_id UUID,
    p_activity JSONB
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_caller_id UUID := auth.uid();
    v_proj_id UUID;
BEGIN
    IF v_caller_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated.';
    END IF;

    IF NOT public.can_view_team_github_repo(p_team_id) THEN
        RAISE EXCEPTION 'Access denied.';
    END IF;

    SELECT project_id INTO v_proj_id FROM public.project_github_repositories WHERE team_id = p_team_id;

    INSERT INTO public.project_github_activity_cache (
        team_id, project_id, activity_data, last_fetched_at, updated_at
    ) VALUES (
        p_team_id, v_proj_id, p_activity, timezone('utc'::text, now()), timezone('utc'::text, now())
    )
    ON CONFLICT (team_id) DO UPDATE SET
        activity_data = EXCLUDED.activity_data,
        last_fetched_at = timezone('utc'::text, now()),
        updated_at = timezone('utc'::text, now());

    RETURN jsonb_build_object('success', true);
END;
$$;

-- ============================================================================
-- SECTION 55: BATCH 13 - REALTIME, GRANTS & REPLICA IDENTITY
-- ============================================================================

ALTER TABLE public.project_github_repositories REPLICA IDENTITY FULL;
ALTER TABLE public.project_github_activity_cache REPLICA IDENTITY FULL;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'project_github_repositories'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.project_github_repositories;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'project_github_activity_cache'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.project_github_activity_cache;
    END IF;
END $$;

-- Table Grants
GRANT ALL ON TABLE public.project_github_repositories TO authenticated, service_role;
GRANT ALL ON TABLE public.project_github_activity_cache TO authenticated, service_role;

-- Function Grants
GRANT EXECUTE ON FUNCTION public.can_view_team_github_repo(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.can_manage_team_github_repo(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_project_github_repository(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.link_project_github_repository(UUID, UUID, TEXT, TEXT, TEXT, TEXT, TEXT, BOOLEAN) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.disconnect_project_github_repository(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_github_repository_activity(UUID, BOOLEAN) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.update_github_repository_activity_cache(UUID, JSONB) TO authenticated, service_role;

-- ============================================================================
-- SECTION 56: BATCH 14 - PROJECT DELIVERABLES, DOCUMENTS & SUBMISSION MANAGEMENT
-- ============================================================================

-- 1. Storage Bucket Configuration for Project Documents
INSERT INTO storage.buckets (id, name, public, file_size_limit, allowed_mime_types)
VALUES (
    'project-documents',
    'project-documents',
    false,
    52428800,
    ARRAY[
        'application/pdf',
        'application/msword',
        'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
        'application/vnd.ms-powerpoint',
        'application/vnd.openxmlformats-officedocument.presentationml.presentation',
        'application/vnd.ms-excel',
        'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
        'application/zip',
        'application/x-zip-compressed',
        'text/plain',
        'image/png',
        'image/jpeg'
    ]
)
ON CONFLICT (id) DO UPDATE SET
    public = false,
    file_size_limit = 52428800;

-- 2. Storage Objects RLS Policies
DROP POLICY IF EXISTS "project_docs_storage_select" ON storage.objects;
CREATE POLICY "project_docs_storage_select" ON storage.objects
FOR SELECT TO authenticated
USING (
    bucket_id = 'project-documents' AND (
        EXISTS (
            SELECT 1 FROM public.team_members tm
            WHERE tm.user_id = auth.uid()
        )
        OR EXISTS (
            SELECT 1 FROM public.profiles prof
            WHERE prof.id = auth.uid() AND prof.role::text IN ('guide_faculty', 'review_panel', 'hod')
        )
        OR EXISTS (
            SELECT 1 FROM public.projects p
            WHERE p.guide_id = auth.uid()
        )
    )
);

DROP POLICY IF EXISTS "project_docs_storage_insert" ON storage.objects;
CREATE POLICY "project_docs_storage_insert" ON storage.objects
FOR INSERT TO authenticated
WITH CHECK (
    bucket_id = 'project-documents'
);

DROP POLICY IF EXISTS "project_docs_storage_delete" ON storage.objects;
CREATE POLICY "project_docs_storage_delete" ON storage.objects
FOR DELETE TO authenticated
USING (
    bucket_id = 'project-documents' AND (
        owner = auth.uid()
        OR EXISTS (
            SELECT 1 FROM public.teams t
            WHERE t.leader_id = auth.uid()
        )
    )
);

-- 3. Core Tables
CREATE TABLE IF NOT EXISTS public.project_documents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    project_id UUID REFERENCES public.projects(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    category TEXT NOT NULL DEFAULT 'other',
    description TEXT,
    current_version_id UUID,
    current_version_number INT NOT NULL DEFAULT 1,
    file_name TEXT NOT NULL,
    file_size_bytes BIGINT NOT NULL DEFAULT 0,
    file_type TEXT NOT NULL DEFAULT 'pdf',
    storage_path TEXT NOT NULL,
    created_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE TABLE IF NOT EXISTS public.project_document_versions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    document_id UUID NOT NULL REFERENCES public.project_documents(id) ON DELETE CASCADE,
    version_number INT NOT NULL,
    file_name TEXT NOT NULL,
    file_size_bytes BIGINT NOT NULL DEFAULT 0,
    file_type TEXT NOT NULL DEFAULT 'pdf',
    storage_path TEXT NOT NULL,
    uploaded_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    changelog TEXT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE TABLE IF NOT EXISTS public.project_deliverables (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    department_id UUID REFERENCES public.departments(id) ON DELETE SET NULL,
    academic_period_id UUID REFERENCES public.academic_periods(id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    description TEXT,
    submission_instructions TEXT,
    due_date TIMESTAMPTZ NOT NULL,
    required_category TEXT NOT NULL DEFAULT 'project_report',
    allowed_formats TEXT[] NOT NULL DEFAULT ARRAY['pdf', 'docx', 'pptx', 'zip'],
    max_file_size_mb INT NOT NULL DEFAULT 25,
    is_required BOOLEAN NOT NULL DEFAULT true,
    allow_late_submissions BOOLEAN NOT NULL DEFAULT true,
    status TEXT NOT NULL DEFAULT 'published',
    created_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE TABLE IF NOT EXISTS public.project_submissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    deliverable_id UUID NOT NULL REFERENCES public.project_deliverables(id) ON DELETE CASCADE,
    team_id UUID NOT NULL REFERENCES public.teams(id) ON DELETE CASCADE,
    project_id UUID REFERENCES public.projects(id) ON DELETE SET NULL,
    document_id UUID NOT NULL REFERENCES public.project_documents(id) ON DELETE CASCADE,
    document_version_id UUID NOT NULL REFERENCES public.project_document_versions(id) ON DELETE CASCADE,
    submitted_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    is_late BOOLEAN NOT NULL DEFAULT false,
    status TEXT NOT NULL DEFAULT 'submitted',
    current_review_feedback TEXT,
    reviewed_by UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    reviewed_at TIMESTAMPTZ,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now()),
    CONSTRAINT uq_deliverable_team UNIQUE (deliverable_id, team_id)
);

CREATE TABLE IF NOT EXISTS public.submission_reviews (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    submission_id UUID NOT NULL REFERENCES public.project_submissions(id) ON DELETE CASCADE,
    reviewer_id UUID NOT NULL REFERENCES auth.users(id) ON DELETE CASCADE,
    action TEXT NOT NULL,
    feedback TEXT,
    document_version_id UUID REFERENCES public.project_document_versions(id) ON DELETE SET NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

CREATE TABLE IF NOT EXISTS public.deliverable_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    entity_type TEXT NOT NULL,
    entity_id UUID NOT NULL,
    action TEXT NOT NULL,
    actor_id UUID REFERENCES auth.users(id) ON DELETE SET NULL,
    metadata JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT timezone('utc'::text, now())
);

-- Indexes
CREATE INDEX IF NOT EXISTS idx_project_docs_team ON public.project_documents(team_id);
CREATE INDEX IF NOT EXISTS idx_doc_versions_doc ON public.project_document_versions(document_id);
CREATE INDEX IF NOT EXISTS idx_deliverables_period ON public.project_deliverables(academic_period_id, status);
CREATE INDEX IF NOT EXISTS idx_submissions_team ON public.project_submissions(team_id);
CREATE INDEX IF NOT EXISTS idx_submissions_deliverable ON public.project_submissions(deliverable_id);
CREATE INDEX IF NOT EXISTS idx_submission_reviews_sub ON public.submission_reviews(submission_id);

-- Enable RLS
ALTER TABLE public.project_documents ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.project_document_versions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.project_deliverables ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.project_submissions ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.submission_reviews ENABLE ROW LEVEL SECURITY;
ALTER TABLE public.deliverable_audit_logs ENABLE ROW LEVEL SECURITY;

-- 4. Helper Security Functions
CREATE OR REPLACE FUNCTION public.can_access_team_documents(p_team_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.team_members tm
        WHERE tm.team_id = p_team_id AND tm.user_id = auth.uid()
    )
    OR EXISTS (
        SELECT 1 FROM public.teams t
        WHERE t.id = p_team_id AND t.leader_id = auth.uid()
    )
    OR EXISTS (
        SELECT 1 FROM public.projects p
        WHERE p.team_id = p_team_id AND p.guide_id = auth.uid()
    )
    OR EXISTS (
        SELECT 1 FROM public.profiles prof
        WHERE prof.id = auth.uid() AND prof.role::text IN ('guide_faculty', 'review_panel', 'hod')
    );
$$;

CREATE OR REPLACE FUNCTION public.can_manage_team_documents(p_team_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
SECURITY DEFINER
STABLE
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.teams t
        WHERE t.id = p_team_id AND t.leader_id = auth.uid()
    )
    OR EXISTS (
        SELECT 1 FROM public.team_members tm
        WHERE tm.team_id = p_team_id AND tm.user_id = auth.uid()
    );
$$;

-- 5. RLS Policies
DROP POLICY IF EXISTS "project_docs_select_policy" ON public.project_documents;
CREATE POLICY "project_docs_select_policy" ON public.project_documents
FOR SELECT TO authenticated
USING (public.can_access_team_documents(team_id));

DROP POLICY IF EXISTS "project_docs_insert_policy" ON public.project_documents;
CREATE POLICY "project_docs_insert_policy" ON public.project_documents
FOR INSERT TO authenticated
WITH CHECK (public.can_manage_team_documents(team_id));

DROP POLICY IF EXISTS "project_docs_delete_policy" ON public.project_documents;
CREATE POLICY "project_docs_delete_policy" ON public.project_documents
FOR DELETE TO authenticated
USING (
    EXISTS (
        SELECT 1 FROM public.teams t
        WHERE t.id = team_id AND t.leader_id = auth.uid()
    )
);

DROP POLICY IF EXISTS "doc_versions_select_policy" ON public.project_document_versions;
CREATE POLICY "doc_versions_select_policy" ON public.project_document_versions
FOR SELECT TO authenticated
USING (
    EXISTS (
        SELECT 1 FROM public.project_documents pd
        WHERE pd.id = document_id AND public.can_access_team_documents(pd.team_id)
    )
);

DROP POLICY IF EXISTS "doc_versions_insert_policy" ON public.project_document_versions;
CREATE POLICY "doc_versions_insert_policy" ON public.project_document_versions
FOR INSERT TO authenticated
WITH CHECK (
    EXISTS (
        SELECT 1 FROM public.project_documents pd
        WHERE pd.id = document_id AND public.can_manage_team_documents(pd.team_id)
    )
);

DROP POLICY IF EXISTS "deliverables_select_policy" ON public.project_deliverables;
CREATE POLICY "deliverables_select_policy" ON public.project_deliverables
FOR SELECT TO authenticated
USING (true);

DROP POLICY IF EXISTS "deliverables_all_hod_policy" ON public.project_deliverables;
CREATE POLICY "deliverables_all_hod_policy" ON public.project_deliverables
FOR ALL TO authenticated
USING (
    EXISTS (
        SELECT 1 FROM public.profiles prof
        WHERE prof.id = auth.uid() AND prof.role::text = 'hod'
    )
);

DROP POLICY IF EXISTS "submissions_select_policy" ON public.project_submissions;
CREATE POLICY "submissions_select_policy" ON public.project_submissions
FOR SELECT TO authenticated
USING (public.can_access_team_documents(team_id));

DROP POLICY IF EXISTS "submissions_insert_policy" ON public.project_submissions;
CREATE POLICY "submissions_insert_policy" ON public.project_submissions
FOR INSERT TO authenticated
WITH CHECK (
    EXISTS (
        SELECT 1 FROM public.teams t
        WHERE t.id = team_id AND t.leader_id = auth.uid()
    )
);

DROP POLICY IF EXISTS "reviews_select_policy" ON public.submission_reviews;
CREATE POLICY "reviews_select_policy" ON public.submission_reviews
FOR SELECT TO authenticated
USING (
    EXISTS (
        SELECT 1 FROM public.project_submissions ps
        WHERE ps.id = submission_id AND public.can_access_team_documents(ps.team_id)
    )
);

-- 6. RPC Functions
CREATE OR REPLACE FUNCTION public.get_team_project_documents(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_docs JSONB;
BEGIN
    IF NOT public.can_access_team_documents(p_team_id) THEN
        RAISE EXCEPTION 'Access denied to team documents';
    END IF;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', d.id,
                'team_id', d.team_id,
                'project_id', d.project_id,
                'title', d.title,
                'category', d.category,
                'description', d.description,
                'current_version_id', d.current_version_id,
                'current_version_number', d.current_version_number,
                'file_name', d.file_name,
                'file_size_bytes', d.file_size_bytes,
                'file_type', d.file_type,
                'storage_path', d.storage_path,
                'created_by', d.created_by,
                'creator_name', COALESCE(p.full_name, 'Team Member'),
                'created_at', d.created_at,
                'updated_at', d.updated_at,
                'versions', (
                    SELECT COALESCE(
                        jsonb_agg(
                            jsonb_build_object(
                                'id', v.id,
                                'document_id', v.document_id,
                                'version_number', v.version_number,
                                'file_name', v.file_name,
                                'file_size_bytes', v.file_size_bytes,
                                'file_type', v.file_type,
                                'storage_path', v.storage_path,
                                'uploaded_by', v.uploaded_by,
                                'uploader_name', COALESCE(up.full_name, 'Team Member'),
                                'changelog', v.changelog,
                                'created_at', v.created_at
                            ) ORDER BY v.version_number DESC
                        ), '[]'::jsonb
                    )
                    FROM public.project_document_versions v
                    LEFT JOIN public.profiles up ON up.id = v.uploaded_by
                    WHERE v.document_id = d.id
                )
            ) ORDER BY d.created_at DESC
        ), '[]'::jsonb
    ) INTO v_docs
    FROM public.project_documents d
    LEFT JOIN public.profiles p ON p.id = d.created_by
    WHERE d.team_id = p_team_id;

    RETURN v_docs;
END;
$$;

CREATE OR REPLACE FUNCTION public.create_project_document(
    p_team_id UUID,
    p_project_id UUID,
    p_title TEXT,
    p_category TEXT,
    p_description TEXT,
    p_file_name TEXT,
    p_file_size_bytes BIGINT,
    p_file_type TEXT,
    p_storage_path TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_doc_id UUID;
    v_version_id UUID;
    v_doc JSONB;
BEGIN
    IF NOT public.can_manage_team_documents(p_team_id) THEN
        RAISE EXCEPTION 'Access denied. Only team members can upload documents.';
    END IF;

    INSERT INTO public.project_documents (
        team_id, project_id, title, category, description,
        file_name, file_size_bytes, file_type, storage_path,
        created_by, current_version_number
    ) VALUES (
        p_team_id, p_project_id, p_title, p_category, p_description,
        p_file_name, p_file_size_bytes, p_file_type, p_storage_path,
        auth.uid(), 1
    ) RETURNING id INTO v_doc_id;

    INSERT INTO public.project_document_versions (
        document_id, version_number, file_name, file_size_bytes,
        file_type, storage_path, uploaded_by, changelog
    ) VALUES (
        v_doc_id, 1, p_file_name, p_file_size_bytes,
        p_file_type, p_storage_path, auth.uid(), 'Initial document version'
    ) RETURNING id INTO v_version_id;

    UPDATE public.project_documents
    SET current_version_id = v_version_id
    WHERE id = v_doc_id;

    -- Audit log
    INSERT INTO public.deliverable_audit_logs (entity_type, entity_id, action, actor_id, metadata)
    VALUES ('document', v_doc_id, 'created', auth.uid(), jsonb_build_object('title', p_title, 'file_name', p_file_name));

    SELECT jsonb_build_object(
        'id', d.id,
        'team_id', d.team_id,
        'project_id', d.project_id,
        'title', d.title,
        'category', d.category,
        'description', d.description,
        'current_version_id', d.current_version_id,
        'current_version_number', d.current_version_number,
        'file_name', d.file_name,
        'file_size_bytes', d.file_size_bytes,
        'file_type', d.file_type,
        'storage_path', d.storage_path,
        'created_by', d.created_by,
        'creator_name', COALESCE(p.full_name, 'Team Member'),
        'created_at', d.created_at,
        'updated_at', d.updated_at,
        'versions', jsonb_build_array(
            jsonb_build_object(
                'id', v_version_id,
                'document_id', d.id,
                'version_number', 1,
                'file_name', p_file_name,
                'file_size_bytes', p_file_size_bytes,
                'file_type', p_file_type,
                'storage_path', p_storage_path,
                'uploaded_by', auth.uid(),
                'uploader_name', COALESCE(p.full_name, 'Team Member'),
                'changelog', 'Initial document version',
                'created_at', d.created_at
            )
        )
    ) INTO v_doc
    FROM public.project_documents d
    LEFT JOIN public.profiles p ON p.id = d.created_by
    WHERE d.id = v_doc_id;

    RETURN v_doc;
END;
$$;

CREATE OR REPLACE FUNCTION public.create_document_version(
    p_document_id UUID,
    p_file_name TEXT,
    p_file_size_bytes BIGINT,
    p_file_type TEXT,
    p_storage_path TEXT,
    p_changelog TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_team_id UUID;
    v_next_version INT;
    v_version_id UUID;
    v_version JSONB;
BEGIN
    SELECT team_id, current_version_number + 1 INTO v_team_id, v_next_version
    FROM public.project_documents
    WHERE id = p_document_id;

    IF v_team_id IS NULL THEN
        RAISE EXCEPTION 'Document not found';
    END IF;

    IF NOT public.can_manage_team_documents(v_team_id) THEN
        RAISE EXCEPTION 'Access denied to upload new version';
    END IF;

    INSERT INTO public.project_document_versions (
        document_id, version_number, file_name, file_size_bytes,
        file_type, storage_path, uploaded_by, changelog
    ) VALUES (
        p_document_id, v_next_version, p_file_name, p_file_size_bytes,
        p_file_type, p_storage_path, auth.uid(), p_changelog
    ) RETURNING id INTO v_version_id;

    UPDATE public.project_documents
    SET current_version_id = v_version_id,
        current_version_number = v_next_version,
        file_name = p_file_name,
        file_size_bytes = p_file_size_bytes,
        file_type = p_file_type,
        storage_path = p_storage_path,
        updated_at = timezone('utc'::text, now())
    WHERE id = p_document_id;

    -- Audit log
    INSERT INTO public.deliverable_audit_logs (entity_type, entity_id, action, actor_id, metadata)
    VALUES ('version', v_version_id, 'created', auth.uid(), jsonb_build_object('version', v_next_version, 'changelog', p_changelog));

    SELECT jsonb_build_object(
        'id', v.id,
        'document_id', v.document_id,
        'version_number', v.version_number,
        'file_name', v.file_name,
        'file_size_bytes', v.file_size_bytes,
        'file_type', v.file_type,
        'storage_path', v.storage_path,
        'uploaded_by', v.uploaded_by,
        'uploader_name', COALESCE(p.full_name, 'Team Member'),
        'changelog', v.changelog,
        'created_at', v.created_at
    ) INTO v_version
    FROM public.project_document_versions v
    LEFT JOIN public.profiles p ON p.id = v.uploaded_by
    WHERE v.id = v_version_id;

    RETURN v_version;
END;
$$;

CREATE OR REPLACE FUNCTION public.delete_project_document(p_document_id UUID)
RETURNS BOOLEAN
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_team_id UUID;
    v_is_leader BOOLEAN;
BEGIN
    SELECT team_id INTO v_team_id
    FROM public.project_documents
    WHERE id = p_document_id;

    IF v_team_id IS NULL THEN
        RAISE EXCEPTION 'Document not found';
    END IF;

    SELECT (t.leader_id = auth.uid()) INTO v_is_leader
    FROM public.teams t
    WHERE t.id = v_team_id;

    IF NOT COALESCE(v_is_leader, false) THEN
        RAISE EXCEPTION 'Only the team leader can delete project documents';
    END IF;

    DELETE FROM public.project_documents WHERE id = p_document_id;

    INSERT INTO public.deliverable_audit_logs (entity_type, entity_id, action, actor_id)
    VALUES ('document', p_document_id, 'deleted', auth.uid());

    RETURN TRUE;
END;
$$;

CREATE OR REPLACE FUNCTION public.get_team_deliverables(p_team_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_dept_id UUID;
    v_period_id UUID;
    v_deliverables JSONB;
BEGIN
    IF NOT public.can_access_team_documents(p_team_id) THEN
        RAISE EXCEPTION 'Access denied';
    END IF;

    -- Infer team department and academic period from project or team
    SELECT p.department_id, p.academic_period_id INTO v_dept_id, v_period_id
    FROM public.teams t
    LEFT JOIN public.projects p ON p.team_id = t.id
    WHERE t.id = p_team_id;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', pd.id,
                'department_id', pd.department_id,
                'department_name', dept.name,
                'academic_period_id', pd.academic_period_id,
                'academic_period_name', ap.name,
                'title', pd.title,
                'description', pd.description,
                'submission_instructions', pd.submission_instructions,
                'due_date', pd.due_date,
                'required_category', pd.required_category,
                'allowed_formats', pd.allowed_formats,
                'max_file_size_mb', pd.max_file_size_mb,
                'is_required', pd.is_required,
                'allow_late_submissions', pd.allow_late_submissions,
                'status', pd.status,
                'created_by', pd.created_by,
                'created_at', pd.created_at,
                'updated_at', pd.updated_at,
                'submission', (
                    SELECT jsonb_build_object(
                        'id', s.id,
                        'deliverable_id', s.deliverable_id,
                        'deliverable_title', pd.title,
                        'team_id', s.team_id,
                        'team_name', t.name,
                        'project_id', s.project_id,
                        'project_title', prj.title,
                        'document_id', s.document_id,
                        'document_title', doc.title,
                        'document_version_id', s.document_version_id,
                        'version_number', ver.version_number,
                        'file_name', ver.file_name,
                        'file_size_bytes', ver.file_size_bytes,
                        'file_type', ver.file_type,
                        'storage_path', ver.storage_path,
                        'submitted_by', s.submitted_by,
                        'submitter_name', COALESCE(sp.full_name, 'Team Leader'),
                        'submitted_at', s.submitted_at,
                        'is_late', s.is_late,
                        'status', s.status,
                        'current_review_feedback', s.current_review_feedback,
                        'reviewed_by', s.reviewed_by,
                        'reviewer_name', COALESCE(rp.full_name, 'Faculty Guide'),
                        'reviewed_at', s.reviewed_at,
                        'updated_at', s.updated_at
                    )
                    FROM public.project_submissions s
                    JOIN public.teams t ON t.id = s.team_id
                    LEFT JOIN public.projects prj ON prj.id = s.project_id
                    JOIN public.project_documents doc ON doc.id = s.document_id
                    JOIN public.project_document_versions ver ON ver.id = s.document_version_id
                    LEFT JOIN public.profiles sp ON sp.id = s.submitted_by
                    LEFT JOIN public.profiles rp ON rp.id = s.reviewed_by
                    WHERE s.deliverable_id = pd.id AND s.team_id = p_team_id
                )
            ) ORDER BY pd.due_date ASC
        ), '[]'::jsonb
    ) INTO v_deliverables
    FROM public.project_deliverables pd
    LEFT JOIN public.departments dept ON dept.id = pd.department_id
    LEFT JOIN public.academic_periods ap ON ap.id = pd.academic_period_id
    WHERE pd.status = 'published'
      AND (pd.department_id IS NULL OR pd.department_id = v_dept_id)
      AND (pd.academic_period_id IS NULL OR pd.academic_period_id = v_period_id);

    RETURN v_deliverables;
END;
$$;

CREATE OR REPLACE FUNCTION public.submit_project_deliverable(
    p_deliverable_id UUID,
    p_team_id UUID,
    p_project_id UUID,
    p_document_id UUID,
    p_document_version_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_is_leader BOOLEAN;
    v_due_date TIMESTAMPTZ;
    v_allow_late BOOLEAN;
    v_is_late BOOLEAN := false;
    v_submission_id UUID;
    v_submission JSONB;
BEGIN
    -- Verify team leader
    SELECT (t.leader_id = auth.uid()) INTO v_is_leader
    FROM public.teams t
    WHERE t.id = p_team_id;

    IF NOT COALESCE(v_is_leader, false) THEN
        RAISE EXCEPTION 'Only the team leader can officially submit project deliverables';
    END IF;

    -- Check deliverable status and late allowance
    SELECT due_date, allow_late_submissions INTO v_due_date, v_allow_late
    FROM public.project_deliverables
    WHERE id = p_deliverable_id;

    IF v_due_date IS NULL THEN
        RAISE EXCEPTION 'Deliverable not found';
    END IF;

    IF now() > v_due_date THEN
        IF NOT v_allow_late THEN
            RAISE EXCEPTION 'Submission deadline has passed and late submissions are not allowed for this deliverable.';
        END IF;
        v_is_late := true;
    END IF;

    INSERT INTO public.project_submissions (
        deliverable_id, team_id, project_id, document_id, document_version_id,
        submitted_by, submitted_at, is_late, status, updated_at
    ) VALUES (
        p_deliverable_id, p_team_id, p_project_id, p_document_id, p_document_version_id,
        auth.uid(), timezone('utc'::text, now()), v_is_late, 'submitted', timezone('utc'::text, now())
    )
    ON CONFLICT (deliverable_id, team_id) DO UPDATE SET
        document_id = EXCLUDED.document_id,
        document_version_id = EXCLUDED.document_version_id,
        submitted_by = auth.uid(),
        submitted_at = timezone('utc'::text, now()),
        is_late = v_is_late,
        status = 'submitted',
        updated_at = timezone('utc'::text, now())
    RETURNING id INTO v_submission_id;

    -- Audit log
    INSERT INTO public.deliverable_audit_logs (entity_type, entity_id, action, actor_id, metadata)
    VALUES ('submission', v_submission_id, 'submitted', auth.uid(), jsonb_build_object('is_late', v_is_late));

    SELECT jsonb_build_object(
        'id', s.id,
        'deliverable_id', s.deliverable_id,
        'deliverable_title', pd.title,
        'team_id', s.team_id,
        'team_name', t.name,
        'project_id', s.project_id,
        'project_title', prj.title,
        'document_id', s.document_id,
        'document_title', doc.title,
        'document_version_id', s.document_version_id,
        'version_number', ver.version_number,
        'file_name', ver.file_name,
        'file_size_bytes', ver.file_size_bytes,
        'file_type', ver.file_type,
        'storage_path', ver.storage_path,
        'submitted_by', s.submitted_by,
        'submitter_name', COALESCE(sp.full_name, 'Team Leader'),
        'submitted_at', s.submitted_at,
        'is_late', s.is_late,
        'status', s.status,
        'current_review_feedback', s.current_review_feedback,
        'reviewed_by', s.reviewed_by,
        'reviewer_name', COALESCE(rp.full_name, 'Faculty Guide'),
        'reviewed_at', s.reviewed_at,
        'updated_at', s.updated_at
    ) INTO v_submission
    FROM public.project_submissions s
    JOIN public.project_deliverables pd ON pd.id = s.deliverable_id
    JOIN public.teams t ON t.id = s.team_id
    LEFT JOIN public.projects prj ON prj.id = s.project_id
    JOIN public.project_documents doc ON doc.id = s.document_id
    JOIN public.project_document_versions ver ON ver.id = s.document_version_id
    LEFT JOIN public.profiles sp ON sp.id = s.submitted_by
    LEFT JOIN public.profiles rp ON rp.id = s.reviewed_by
    WHERE s.id = v_submission_id;

    RETURN v_submission;
END;
$$;

CREATE OR REPLACE FUNCTION public.get_submission_history(p_submission_id UUID)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_history JSONB;
BEGIN
    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', sr.id,
                'submission_id', sr.submission_id,
                'reviewer_id', sr.reviewer_id,
                'reviewer_name', COALESCE(p.full_name, 'Faculty Guide'),
                'action', sr.action,
                'feedback', sr.feedback,
                'document_version_id', sr.document_version_id,
                'created_at', sr.created_at
            ) ORDER BY sr.created_at DESC
        ), '[]'::jsonb
    ) INTO v_history
    FROM public.submission_reviews sr
    LEFT JOIN public.profiles p ON p.id = sr.reviewer_id
    WHERE sr.submission_id = p_submission_id;

    RETURN v_history;
END;
$$;

CREATE OR REPLACE FUNCTION public.get_guide_submissions(
    p_faculty_id UUID,
    p_status_filter TEXT,
    p_team_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_submissions JSONB;
BEGIN
    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', s.id,
                'deliverable_id', s.deliverable_id,
                'deliverable_title', pd.title,
                'team_id', s.team_id,
                'team_name', t.name,
                'project_id', s.project_id,
                'project_title', prj.title,
                'document_id', s.document_id,
                'document_title', doc.title,
                'document_version_id', s.document_version_id,
                'version_number', ver.version_number,
                'file_name', ver.file_name,
                'file_size_bytes', ver.file_size_bytes,
                'file_type', ver.file_type,
                'storage_path', ver.storage_path,
                'submitted_by', s.submitted_by,
                'submitter_name', COALESCE(sp.full_name, 'Team Leader'),
                'submitted_at', s.submitted_at,
                'is_late', s.is_late,
                'status', s.status,
                'current_review_feedback', s.current_review_feedback,
                'reviewed_by', s.reviewed_by,
                'reviewer_name', COALESCE(rp.full_name, 'Faculty Guide'),
                'reviewed_at', s.reviewed_at,
                'updated_at', s.updated_at
            ) ORDER BY s.submitted_at DESC
        ), '[]'::jsonb
    ) INTO v_submissions
    FROM public.project_submissions s
    JOIN public.project_deliverables pd ON pd.id = s.deliverable_id
    JOIN public.teams t ON t.id = s.team_id
    JOIN public.projects prj ON (prj.id = s.project_id OR prj.team_id = t.id) AND prj.guide_id = p_faculty_id
    JOIN public.project_documents doc ON doc.id = s.document_id
    JOIN public.project_document_versions ver ON ver.id = s.document_version_id
    LEFT JOIN public.profiles sp ON sp.id = s.submitted_by
    LEFT JOIN public.profiles rp ON rp.id = s.reviewed_by
    WHERE (p_team_id IS NULL OR s.team_id = p_team_id)
      AND (p_status_filter IS NULL OR p_status_filter = 'all' OR s.status = p_status_filter);

    RETURN v_submissions;
END;
$$;

CREATE OR REPLACE FUNCTION public.review_project_submission(
    p_submission_id UUID,
    p_action TEXT,
    p_feedback TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_team_id UUID;
    v_version_id UUID;
    v_new_status TEXT;
    v_submission JSONB;
BEGIN
    SELECT team_id, document_version_id INTO v_team_id, v_version_id
    FROM public.project_submissions
    WHERE id = p_submission_id;

    IF v_team_id IS NULL THEN
        RAISE EXCEPTION 'Submission not found';
    END IF;

    -- Determine new submission status
    v_new_status := CASE p_action
        WHEN 'accept' THEN 'accepted'
        WHEN 'reject' THEN 'rejected'
        WHEN 'request_revision' THEN 'revision_requested'
        WHEN 'mark_under_review' THEN 'under_review'
        ELSE 'submitted'
    END;

    UPDATE public.project_submissions
    SET status = v_new_status,
        current_review_feedback = p_feedback,
        reviewed_by = auth.uid(),
        reviewed_at = timezone('utc'::text, now()),
        updated_at = timezone('utc'::text, now())
    WHERE id = p_submission_id;

    INSERT INTO public.submission_reviews (
        submission_id, reviewer_id, action, feedback, document_version_id
    ) VALUES (
        p_submission_id, auth.uid(), p_action, p_feedback, v_version_id
    );

    -- Audit log
    INSERT INTO public.deliverable_audit_logs (entity_type, entity_id, action, actor_id, metadata)
    VALUES ('review', p_submission_id, p_action, auth.uid(), jsonb_build_object('feedback', p_feedback));

    SELECT jsonb_build_object(
        'id', s.id,
        'deliverable_id', s.deliverable_id,
        'deliverable_title', pd.title,
        'team_id', s.team_id,
        'team_name', t.name,
        'project_id', s.project_id,
        'project_title', prj.title,
        'document_id', s.document_id,
        'document_title', doc.title,
        'document_version_id', s.document_version_id,
        'version_number', ver.version_number,
        'file_name', ver.file_name,
        'file_size_bytes', ver.file_size_bytes,
        'file_type', ver.file_type,
        'storage_path', ver.storage_path,
        'submitted_by', s.submitted_by,
        'submitter_name', COALESCE(sp.full_name, 'Team Leader'),
        'submitted_at', s.submitted_at,
        'is_late', s.is_late,
        'status', s.status,
        'current_review_feedback', s.current_review_feedback,
        'reviewed_by', s.reviewed_by,
        'reviewer_name', COALESCE(rp.full_name, 'Faculty Guide'),
        'reviewed_at', s.reviewed_at,
        'updated_at', s.updated_at
    ) INTO v_submission
    FROM public.project_submissions s
    JOIN public.project_deliverables pd ON pd.id = s.deliverable_id
    JOIN public.teams t ON t.id = s.team_id
    LEFT JOIN public.projects prj ON prj.id = s.project_id
    JOIN public.project_documents doc ON doc.id = s.document_id
    JOIN public.project_document_versions ver ON ver.id = s.document_version_id
    LEFT JOIN public.profiles sp ON sp.id = s.submitted_by
    LEFT JOIN public.profiles rp ON rp.id = s.reviewed_by
    WHERE s.id = p_submission_id;

    RETURN v_submission;
END;
$$;

CREATE OR REPLACE FUNCTION public.get_hod_deliverables(
    p_status_filter TEXT,
    p_query TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_deliverables JSONB;
BEGIN
    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', pd.id,
                'department_id', pd.department_id,
                'department_name', dept.name,
                'academic_period_id', pd.academic_period_id,
                'academic_period_name', ap.name,
                'title', pd.title,
                'description', pd.description,
                'submission_instructions', pd.submission_instructions,
                'due_date', pd.due_date,
                'required_category', pd.required_category,
                'allowed_formats', pd.allowed_formats,
                'max_file_size_mb', pd.max_file_size_mb,
                'is_required', pd.is_required,
                'allow_late_submissions', pd.allow_late_submissions,
                'status', pd.status,
                'created_by', pd.created_by,
                'created_at', pd.created_at,
                'updated_at', pd.updated_at
            ) ORDER BY pd.due_date ASC
        ), '[]'::jsonb
    ) INTO v_deliverables
    FROM public.project_deliverables pd
    LEFT JOIN public.departments dept ON dept.id = pd.department_id
    LEFT JOIN public.academic_periods ap ON ap.id = pd.academic_period_id
    WHERE (p_status_filter IS NULL OR p_status_filter = 'all' OR pd.status = p_status_filter)
      AND (p_query IS NULL OR p_query = '' OR pd.title ILIKE '%' || p_query || '%');

    RETURN v_deliverables;
END;
$$;

CREATE OR REPLACE FUNCTION public.upsert_project_deliverable(
    p_id UUID,
    p_department_id UUID,
    p_academic_period_id UUID,
    p_title TEXT,
    p_description TEXT,
    p_submission_instructions TEXT,
    p_due_date TIMESTAMPTZ,
    p_required_category TEXT,
    p_allowed_formats TEXT[],
    p_max_file_size_mb INT,
    p_is_required BOOLEAN,
    p_allow_late_submissions BOOLEAN,
    p_status TEXT
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
AS $$
DECLARE
    v_id UUID;
    v_res JSONB;
BEGIN
    IF p_id IS NULL THEN
        INSERT INTO public.project_deliverables (
            department_id, academic_period_id, title, description,
            submission_instructions, due_date, required_category,
            allowed_formats, max_file_size_mb, is_required,
            allow_late_submissions, status, created_by
        ) VALUES (
            p_department_id, p_academic_period_id, p_title, p_description,
            p_submission_instructions, p_due_date, p_required_category,
            p_allowed_formats, p_max_file_size_mb, p_is_required,
            p_allow_late_submissions, p_status, auth.uid()
        ) RETURNING id INTO v_id;
    ELSE
        UPDATE public.project_deliverables
        SET title = p_title,
            description = p_description,
            submission_instructions = p_submission_instructions,
            due_date = p_due_date,
            required_category = p_required_category,
            allowed_formats = p_allowed_formats,
            max_file_size_mb = p_max_file_size_mb,
            is_required = p_is_required,
            allow_late_submissions = p_allow_late_submissions,
            status = p_status,
            updated_at = timezone('utc'::text, now())
        WHERE id = p_id
        RETURNING id INTO v_id;
    END IF;

    SELECT jsonb_build_object(
        'id', pd.id,
        'department_id', pd.department_id,
        'department_name', dept.name,
        'academic_period_id', pd.academic_period_id,
        'academic_period_name', ap.name,
        'title', pd.title,
        'description', pd.description,
        'submission_instructions', pd.submission_instructions,
        'due_date', pd.due_date,
        'required_category', pd.required_category,
        'allowed_formats', pd.allowed_formats,
        'max_file_size_mb', pd.max_file_size_mb,
        'is_required', pd.is_required,
        'allow_late_submissions', pd.allow_late_submissions,
        'status', pd.status,
        'created_by', pd.created_by,
        'created_at', pd.created_at,
        'updated_at', pd.updated_at
    ) INTO v_res
    FROM public.project_deliverables pd
    LEFT JOIN public.departments dept ON dept.id = pd.department_id
    LEFT JOIN public.academic_periods ap ON ap.id = pd.academic_period_id
    WHERE pd.id = v_id;

    RETURN v_res;
END;
$$;

-- 7. Realtime Publications
DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'project_documents'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.project_documents;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'project_document_versions'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.project_document_versions;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'project_deliverables'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.project_deliverables;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'project_submissions'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.project_submissions;
    END IF;

    IF NOT EXISTS (
        SELECT 1 FROM pg_publication_tables
        WHERE pubname = 'supabase_realtime' AND schemaname = 'public' AND tablename = 'submission_reviews'
    ) THEN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.submission_reviews;
    END IF;
END $$;

-- 8. Table & Function Grants
GRANT ALL ON TABLE public.project_documents TO authenticated, service_role;
GRANT ALL ON TABLE public.project_document_versions TO authenticated, service_role;
GRANT ALL ON TABLE public.project_deliverables TO authenticated, service_role;
GRANT ALL ON TABLE public.project_submissions TO authenticated, service_role;
GRANT ALL ON TABLE public.submission_reviews TO authenticated, service_role;
GRANT ALL ON TABLE public.deliverable_audit_logs TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.can_access_team_documents(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.can_manage_team_documents(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_team_project_documents(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.create_project_document(UUID, UUID, TEXT, TEXT, TEXT, TEXT, BIGINT, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.create_document_version(UUID, TEXT, BIGINT, TEXT, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.delete_project_document(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_team_deliverables(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.submit_project_deliverable(UUID, UUID, UUID, UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_submission_history(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_guide_submissions(UUID, TEXT, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.review_project_submission(UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_hod_deliverables(TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.upsert_project_deliverable(UUID, UUID, UUID, TEXT, TEXT, TEXT, TIMESTAMPTZ, TEXT, TEXT[], INT, BOOLEAN, BOOLEAN, TEXT) TO authenticated, service_role;

-- ============================================================================
-- SECTION 57: BATCH 15 - HOD ANALYTICS, REPORTS, AUDIT LOGS & DATA EXPORT
-- ============================================================================

-- Function 1: HOD Analytics Overview KPI Aggregations
CREATE OR REPLACE FUNCTION public.get_hod_analytics_overview(
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_dept_name TEXT := 'All Departments';
    v_period_name TEXT := 'Active Academic Periods';
    v_total_students INT := 0;
    v_total_faculty INT := 0;
    v_active_teams INT := 0;
    v_active_projects INT := 0;
    v_without_guide INT := 0;
    v_with_guide INT := 0;
    v_completed_projects INT := 0;
    v_pending_guide_reqs INT := 0;
    v_active_review_rounds INT := 0;
    v_completed_review_rounds INT := 0;
    v_pending_evals INT := 0;
    v_published_results INT := 0;
    v_pending_submissions INT := 0;
    v_overdue_submissions INT := 0;
BEGIN
    IF p_department_id IS NOT NULL THEN
        SELECT name INTO v_dept_name FROM public.departments WHERE id = p_department_id;
    END IF;

    IF p_academic_period_id IS NOT NULL THEN
        SELECT name INTO v_period_name FROM public.academic_periods WHERE id = p_academic_period_id;
    END IF;

    -- Students & Faculty counts from public.profiles
    SELECT COUNT(*) INTO v_total_students
    FROM public.profiles p
    WHERE p.role::text = 'student'
      AND (p_department_id IS NULL OR p.department = v_dept_name);

    SELECT COUNT(*) INTO v_total_faculty
    FROM public.profiles p
    WHERE p.role::text IN ('guide_faculty', 'review_panel', 'hod')
      AND (p_department_id IS NULL OR p.department = v_dept_name);

    -- Teams & Projects counts
    SELECT COUNT(*) INTO v_active_teams
    FROM public.teams t
    WHERE t.status = 'ACTIVE'
      AND (p_department_id IS NULL OR t.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR t.academic_period_id = p_academic_period_id);

    SELECT COUNT(*) INTO v_active_projects
    FROM public.projects p
    JOIN public.teams t ON t.id = p.team_id
    WHERE p.status = 'in_progress'
      AND (p_department_id IS NULL OR t.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR t.academic_period_id = p_academic_period_id);

    SELECT COUNT(*) INTO v_completed_projects
    FROM public.projects p
    JOIN public.teams t ON t.id = p.team_id
    WHERE p.status = 'completed'
      AND (p_department_id IS NULL OR t.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR t.academic_period_id = p_academic_period_id);

    -- Guide allocations
    SELECT COUNT(*) INTO v_with_guide
    FROM public.projects p
    JOIN public.teams t ON t.id = p.team_id
    WHERE p.guide_id IS NOT NULL
      AND (p_department_id IS NULL OR t.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR t.academic_period_id = p_academic_period_id);

    SELECT COUNT(*) INTO v_without_guide
    FROM public.projects p
    JOIN public.teams t ON t.id = p.team_id
    WHERE p.guide_id IS NULL
      AND (p_department_id IS NULL OR t.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR t.academic_period_id = p_academic_period_id);

    SELECT COUNT(*) INTO v_pending_guide_reqs
    FROM public.guide_requests gr
    JOIN public.teams t ON t.id = gr.team_id
    WHERE gr.status = 'PENDING'
      AND (p_department_id IS NULL OR t.department_id = p_department_id);

    -- Review Rounds & Evals
    SELECT COUNT(*) INTO v_active_review_rounds
    FROM public.review_rounds rr
    WHERE rr.status IN ('in_progress', 'scheduled')
      AND (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id);

    SELECT COUNT(*) INTO v_completed_review_rounds
    FROM public.review_rounds rr
    WHERE rr.status = 'completed'
      AND (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id);

    SELECT COUNT(*) INTO v_pending_evals
    FROM public.review_evaluations re
    JOIN public.review_rounds rr ON rr.id = re.review_round_id
    WHERE re.status = 'draft'
      AND (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id);

    SELECT COUNT(*) INTO v_published_results
    FROM public.published_student_results psr
    JOIN public.review_rounds rr ON rr.id = psr.review_round_id
    WHERE (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id);

    -- Deliverables
    SELECT COUNT(*) INTO v_pending_submissions
    FROM public.project_submissions ps
    WHERE ps.status IN ('submitted', 'under_review')
      AND (p_department_id IS NULL OR ps.department_id = p_department_id);

    SELECT COUNT(*) INTO v_overdue_submissions
    FROM public.project_deliverables pd
    WHERE pd.status = 'published'
      AND pd.due_date < NOW()
      AND (p_department_id IS NULL OR pd.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR pd.academic_period_id = p_academic_period_id);

    RETURN jsonb_build_object(
        'total_students', v_total_students,
        'total_faculty', v_total_faculty,
        'active_teams', v_active_teams,
        'active_projects', v_active_projects,
        'projects_without_guide', v_without_guide,
        'projects_with_guide', v_with_guide,
        'completed_projects', v_completed_projects,
        'pending_guide_requests', v_pending_guide_reqs,
        'active_review_rounds', v_active_review_rounds,
        'completed_review_rounds', v_completed_review_rounds,
        'pending_evaluations', v_pending_evals,
        'published_results', v_published_results,
        'pending_deliverable_submissions', v_pending_submissions,
        'overdue_submissions', v_overdue_submissions,
        'department_name', COALESCE(v_dept_name, 'All Departments'),
        'academic_period_name', COALESCE(v_period_name, 'Active Periods')
    );
END;
$$;

-- Function 2: Project Progress Analytics
CREATE OR REPLACE FUNCTION public.get_project_progress_analytics(
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL,
    p_status TEXT DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_results JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(
        jsonb_build_object(
            'project_id', p.id,
            'project_title', p.title,
            'team_id', t.id,
            'team_name', t.name,
            'guide_name', u.full_name,
            'academic_period_name', ap.name,
            'status', p.status,
            'completed_tasks_count', COALESCE((
                SELECT COUNT(*) FROM public.task_cards tc
                WHERE tc.team_id = t.id AND tc.status = 'done'
            ), 0),
            'total_tasks_count', COALESCE((
                SELECT COUNT(*) FROM public.task_cards tc
                WHERE tc.team_id = t.id
            ), 0),
            'deliverable_status', COALESCE((
                SELECT ps.status FROM public.project_submissions ps
                WHERE ps.project_id = p.id
                ORDER BY ps.created_at DESC LIMIT 1
            ), 'pending'),
            'last_activity_date', TO_CHAR(p.updated_at, 'YYYY-MM-DD HH24:MI'),
            'is_stalled', (p.updated_at < NOW() - INTERVAL '7 days' AND p.status = 'in_progress'),
            'has_overdue_tasks', EXISTS (
                SELECT 1 FROM public.task_cards tc
                WHERE tc.team_id = t.id AND tc.status != 'done' AND tc.due_date < NOW()
            )
        )
    ), '[]'::jsonb)
    INTO v_results
    FROM public.projects p
    JOIN public.teams t ON t.id = p.team_id
    LEFT JOIN public.profiles u ON u.id = p.guide_id
    LEFT JOIN public.academic_periods ap ON ap.id = t.academic_period_id
    WHERE (p_department_id IS NULL OR t.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR t.academic_period_id = p_academic_period_id)
      AND (p_status IS NULL OR p.status = p_status);

    RETURN v_results;
END;
$$;

-- Function 3: Faculty Workload Analytics
CREATE OR REPLACE FUNCTION public.get_faculty_workload_analytics(
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_results JSONB;
BEGIN
    SELECT COALESCE(jsonb_agg(
        jsonb_build_object(
            'faculty_id', fp.id,
            'faculty_name', u.full_name,
            'department', fp.department,
            'designation', fp.designation,
            'assigned_teams_count', COALESCE((
                SELECT COUNT(*) FROM public.projects pr
                WHERE pr.guide_id = fp.id
            ), 0),
            'max_teams_capacity', fp.max_teams,
            'available_capacity', GREATEST(0, fp.max_teams - COALESCE((
                SELECT COUNT(*) FROM public.projects pr
                WHERE pr.guide_id = fp.id
            ), 0)),
            'pending_guide_requests_count', COALESCE((
                SELECT COUNT(*) FROM public.guide_requests gr
                WHERE gr.faculty_id = fp.id AND gr.status = 'PENDING'
            ), 0),
            'recorded_meetings_count', COALESCE((
                SELECT COUNT(*) FROM public.meeting_records mr
                WHERE mr.faculty_id = fp.id
            ), 0),
            'review_responsibilities_count', COALESCE((
                SELECT COUNT(*) FROM public.review_panel_members rpm
                WHERE rpm.faculty_id = fp.id
            ), 0),
            'pending_review_evaluations_count', COALESCE((
                SELECT COUNT(*) FROM public.review_evaluations re
                WHERE re.evaluator_id = fp.id AND re.status = 'draft'
            ), 0)
        )
    ), '[]'::jsonb)
    INTO v_results
    FROM public.faculty_profiles fp
    JOIN public.profiles u ON u.id = fp.id
    WHERE (p_department_id IS NULL OR fp.department = (SELECT name FROM public.departments WHERE id = p_department_id));

    RETURN v_results;
END;
$$;

-- Function 4: Review Analytics
CREATE OR REPLACE FUNCTION public.get_review_analytics(
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL,
    p_round_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_total_rounds INT := 0;
    v_active_rounds INT := 0;
    v_completed_rounds INT := 0;
    v_total_scheduled_teams INT := 0;
    v_total_completed_evals INT := 0;
    v_total_pending_evals INT := 0;
    v_total_published_results INT := 0;
    v_total_unpublished_results INT := 0;
    v_breakdowns JSONB := '[]'::jsonb;
BEGIN
    SELECT COUNT(*) INTO v_total_rounds
    FROM public.review_rounds rr
    WHERE (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id);

    SELECT COUNT(*) INTO v_active_rounds
    FROM public.review_rounds rr
    WHERE rr.status IN ('scheduled', 'in_progress')
      AND (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id);

    SELECT COUNT(*) INTO v_completed_rounds
    FROM public.review_rounds rr
    WHERE rr.status = 'completed'
      AND (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id);

    SELECT
        COALESCE(SUM((SELECT COUNT(*) FROM public.team_review_schedules trs WHERE trs.review_round_id = rr.id)), 0),
        COALESCE(SUM((SELECT COUNT(*) FROM public.review_evaluations re WHERE re.review_round_id = rr.id AND re.status = 'submitted')), 0),
        COALESCE(SUM((SELECT COUNT(*) FROM public.review_evaluations re WHERE re.review_round_id = rr.id AND re.status = 'draft')), 0),
        COALESCE(SUM((SELECT COUNT(*) FROM public.published_student_results psr WHERE psr.review_round_id = rr.id)), 0)
    INTO
        v_total_scheduled_teams,
        v_total_completed_evals,
        v_total_pending_evals,
        v_total_published_results
    FROM public.review_rounds rr
    WHERE (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id);

    v_total_unpublished_results := GREATEST(0, v_total_completed_evals - v_total_published_results);

    SELECT COALESCE(jsonb_agg(
        jsonb_build_object(
            'round_id', rr.id,
            'round_title', rr.title,
            'status', rr.status,
            'scheduled_teams_count', COALESCE((
                SELECT COUNT(*) FROM public.team_review_schedules trs
                WHERE trs.review_round_id = rr.id
            ), 0),
            'completed_evaluations_count', COALESCE((
                SELECT COUNT(*) FROM public.review_evaluations re
                WHERE re.review_round_id = rr.id AND re.status = 'submitted'
            ), 0),
            'pending_evaluations_count', COALESCE((
                SELECT COUNT(*) FROM public.review_evaluations re
                WHERE re.review_round_id = rr.id AND re.status = 'draft'
            ), 0),
            'published_results_count', COALESCE((
                SELECT COUNT(*) FROM public.published_student_results psr
                WHERE psr.review_round_id = rr.id
            ), 0),
            'average_score', (
                SELECT ROUND(AVG(re.total_score)::numeric, 1)
                FROM public.review_evaluations re
                WHERE re.review_round_id = rr.id AND re.status = 'submitted'
            )
        )
    ), '[]'::jsonb)
    INTO v_breakdowns
    FROM public.review_rounds rr
    WHERE (p_department_id IS NULL OR rr.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR rr.academic_period_id = p_academic_period_id)
      AND (p_round_id IS NULL OR rr.id = p_round_id);

    RETURN jsonb_build_object(
        'total_rounds', v_total_rounds,
        'active_rounds', v_active_rounds,
        'completed_rounds', v_completed_rounds,
        'total_scheduled_teams', v_total_scheduled_teams,
        'total_completed_evaluations', v_total_completed_evals,
        'total_pending_evaluations', v_total_pending_evals,
        'total_published_results', v_total_published_results,
        'total_unpublished_results', v_total_unpublished_results,
        'round_breakdowns', v_breakdowns
    );
END;
$$;

-- Function 5: Deliverable Analytics
CREATE OR REPLACE FUNCTION public.get_deliverable_analytics(
    p_department_id UUID DEFAULT NULL,
    p_academic_period_id UUID DEFAULT NULL
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_total_req INT := 0;
    v_submitted INT := 0;
    v_pending INT := 0;
    v_late INT := 0;
    v_revision INT := 0;
    v_accepted INT := 0;
    v_rejected INT := 0;
    v_overdue_list JSONB := '[]'::jsonb;
BEGIN
    SELECT COUNT(*) INTO v_total_req
    FROM public.project_deliverables pd
    WHERE (p_department_id IS NULL OR pd.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR pd.academic_period_id = p_academic_period_id);

    SELECT
        COUNT(*) FILTER (WHERE ps.status = 'submitted'),
        COUNT(*) FILTER (WHERE ps.status = 'revision_requested'),
        COUNT(*) FILTER (WHERE ps.status = 'accepted'),
        COUNT(*) FILTER (WHERE ps.status = 'rejected')
    INTO v_submitted, v_revision, v_accepted, v_rejected
    FROM public.project_submissions ps
    JOIN public.project_deliverables pd ON pd.id = ps.deliverable_id
    WHERE (p_department_id IS NULL OR pd.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR pd.academic_period_id = p_academic_period_id);

    -- Overdue list
    SELECT COALESCE(jsonb_agg(
        jsonb_build_object(
            'submission_id', ps.id,
            'deliverable_id', pd.id,
            'deliverable_title', pd.title,
            'team_id', t.id,
            'team_name', t.name,
            'project_title', p.title,
            'guide_name', u.full_name,
            'deadline', TO_CHAR(pd.due_date, 'YYYY-MM-DD HH24:MI'),
            'current_status', 'overdue',
            'submitted_at', TO_CHAR(ps.submitted_at, 'YYYY-MM-DD HH24:MI')
        )
    ), '[]'::jsonb)
    INTO v_overdue_list
    FROM public.project_deliverables pd
    CROSS JOIN public.teams t
    JOIN public.projects p ON p.team_id = t.id
    LEFT JOIN public.profiles u ON u.id = p.guide_id
    LEFT JOIN public.project_submissions ps ON ps.deliverable_id = pd.id AND ps.team_id = t.id
    WHERE pd.due_date < NOW()
      AND (ps.id IS NULL OR ps.status IN ('rejected', 'revision_requested'))
      AND (p_department_id IS NULL OR pd.department_id = p_department_id)
      AND (p_academic_period_id IS NULL OR pd.academic_period_id = p_academic_period_id);

    v_late := jsonb_array_length(v_overdue_list);

    RETURN jsonb_build_object(
        'total_required_deliverables', v_total_req,
        'submitted_count', v_submitted,
        'pending_count', v_pending,
        'late_count', v_late,
        'revision_requested_count', v_revision,
        'accepted_count', v_accepted,
        'rejected_count', v_rejected,
        'overdue_submissions', v_overdue_list
    );
END;
$$;

-- Function 6: Audit Logs Query
CREATE OR REPLACE FUNCTION public.get_audit_logs(
    p_query TEXT DEFAULT NULL,
    p_action TEXT DEFAULT NULL,
    p_entity TEXT DEFAULT NULL,
    p_page INT DEFAULT 1,
    p_page_size INT DEFAULT 30
)
RETURNS JSONB
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
DECLARE
    v_offset INT;
    v_results JSONB;
BEGIN
    v_offset := GREATEST(0, (p_page - 1) * p_page_size);

    SELECT COALESCE(jsonb_agg(
        jsonb_build_object(
            'id', al.id,
            'actor_id', al.actor_id,
            'actor_name', COALESCE(u.full_name, 'Administrator'),
            'actor_role', COALESCE(u.role::text, 'HOD'),
            'action', al.action,
            'target_type', al.target_type,
            'target_id', al.target_id,
            'details', al.details::text,
            'created_at', TO_CHAR(al.created_at, 'YYYY-MM-DD HH24:MI')
        )
    ), '[]'::jsonb)
    INTO v_results
    FROM (
        SELECT id, actor_id, action, target_type, target_id, details, created_at
        FROM public.admin_audit_logs
        WHERE (p_action IS NULL OR action ILIKE '%' || p_action || '%')
          AND (p_entity IS NULL OR target_type ILIKE '%' || p_entity || '%')
          AND (p_query IS NULL OR action ILIKE '%' || p_query || '%' OR target_type ILIKE '%' || p_query || '%' OR details::text ILIKE '%' || p_query || '%')
        ORDER BY created_at DESC
        LIMIT p_page_size
        OFFSET v_offset
    ) al
    LEFT JOIN public.profiles u ON u.id = al.actor_id;

    RETURN v_results;
END;
$$;

-- Grants for Batch 15 RPCs
GRANT EXECUTE ON FUNCTION public.get_hod_analytics_overview(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_project_progress_analytics(UUID, UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_faculty_workload_analytics(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_review_analytics(UUID, UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_deliverable_analytics(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_audit_logs(TEXT, TEXT, TEXT, INT, INT) TO authenticated, service_role;


