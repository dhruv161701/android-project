-- ============================================================================
-- FIX KANBAN SYNC, EVALUATION CRITERIA & REVIEW PANEL IN SUPABASE
-- Run this script in the Supabase SQL Editor.
-- ============================================================================

-- 1. KANBAN SCHEMA COMPATIBILITY & TABLES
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

-- Enable Realtime on task_cards if not already enabled
DO $$
BEGIN
    BEGIN
        ALTER PUBLICATION supabase_realtime ADD TABLE public.task_cards;
    EXCEPTION WHEN duplicate_object THEN
        -- already added
    END;
END;
$$;

-- 2. GET TEAM MEMBERS RPC (Returns actual active members for task assignments)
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

-- 3. GET TEAM KANBAN BOARD RPC (Permits students, assigned guides, and HOD)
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

-- 4. CREATE KANBAN TASK RPC (Permits student & faculty guide creation)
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

-- 5. UPDATE KANBAN TASK RPC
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

-- 6. UPDATE TASK STATUS RPC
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

-- 7. DELETE KANBAN TASK RPC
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

-- 8. FIX EVALUATION CRITERIA IN GET_REVIEW_SESSION_DETAILS RPC
DROP FUNCTION IF EXISTS public.get_review_session_details(UUID, UUID);
DROP FUNCTION IF EXISTS public.get_review_session_details(UUID);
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
        'students', v_students,
        'criteria', v_criteria
    );
END;
$$;

-- 9. PERMISSIONS & RLS POLICIES
ALTER TABLE public.kanban_boards ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Authenticated users can manage kanban boards" ON public.kanban_boards;
CREATE POLICY "Authenticated users can manage kanban boards" ON public.kanban_boards FOR ALL TO authenticated USING (TRUE) WITH CHECK (TRUE);

ALTER TABLE public.kanban_columns ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Authenticated users can manage kanban columns" ON public.kanban_columns;
CREATE POLICY "Authenticated users can manage kanban columns" ON public.kanban_columns FOR ALL TO authenticated USING (TRUE) WITH CHECK (TRUE);

ALTER TABLE public.task_cards ENABLE ROW LEVEL SECURITY;
DROP POLICY IF EXISTS "Authenticated users can view task cards" ON public.task_cards;
CREATE POLICY "Authenticated users can view task cards" ON public.task_cards FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Authenticated users can manage task cards" ON public.task_cards;
CREATE POLICY "Authenticated users can manage task cards" ON public.task_cards FOR ALL TO authenticated USING (TRUE) WITH CHECK (TRUE);

GRANT ALL ON TABLE public.kanban_boards TO authenticated, service_role;
GRANT ALL ON TABLE public.kanban_columns TO authenticated, service_role;
GRANT ALL ON TABLE public.task_cards TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_team_members(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_team_kanban_board(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.create_kanban_task(UUID, TEXT, TEXT, UUID, TEXT, TIMESTAMPTZ, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.update_kanban_task(UUID, TEXT, TEXT, UUID, TEXT, TIMESTAMPTZ, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.update_task_status(UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.delete_kanban_task(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_review_session_details(UUID, UUID) TO authenticated, service_role;
