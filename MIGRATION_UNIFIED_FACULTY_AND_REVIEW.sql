-- ============================================================================
-- PROJAM — ARCHITECTURE CORRECTION: UNIFIED FACULTY & REVIEW SYSTEM
-- Idempotent Migration Script
-- ============================================================================
-- PREREQUISITE:
-- Before running this script, ensure 'faculty' enum value is committed by running:
--   ALTER TYPE public.user_role ADD VALUE IF NOT EXISTS 'faculty';
-- (Run that line on its own first and click Run).
-- ============================================================================

-- 1. Temporarily drop role transition trigger so migration update can safely run
DROP TRIGGER IF EXISTS trigger_check_role_transition ON public.profiles;

-- 2. Migrate existing development profiles to their designated roles
UPDATE public.profiles
SET role = 'hod'::public.user_role,
    is_confirmed = TRUE
WHERE email = 'projex1610@gmail.com';

UPDATE public.profiles
SET role = 'faculty'::public.user_role,
    is_confirmed = TRUE
WHERE role::text IN ('guide_faculty', 'review_panel')
   OR email LIKE '%@marwadiuniversity.ac.in'
   OR email LIKE '%@marwadieducation.edu.in'
   OR email = 'dhruvkumar.javiya143026@marwadiuniversity.ac.in';

INSERT INTO public.faculty_profiles (id, department, designation, cabin_location, max_teams, is_eligible)
SELECT id, COALESCE(department, 'Computer Engineering'), 'Assistant Professor', 'Staff Room 302', 3, TRUE
FROM public.profiles
WHERE role::text = 'faculty'
ON CONFLICT (id) DO UPDATE
SET is_eligible = TRUE,
    department = COALESCE(EXCLUDED.department, public.faculty_profiles.department),
    updated_at = timezone('utc'::text, now());

-- 3. Update Authenticated users can view faculty public profiles policy to include 'faculty'
DROP POLICY IF EXISTS "Authenticated users can view faculty public profiles" ON public.profiles;
CREATE POLICY "Authenticated users can view faculty public profiles"
    ON public.profiles
    FOR SELECT
    USING (role::text IN ('faculty', 'guide_faculty', 'review_panel'));

-- 4. Recreate role transition integrity trigger supporting unconfirmed onboarding & unified 'faculty'
CREATE OR REPLACE FUNCTION public.check_profile_role_transition()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.role = NEW.role THEN
        RETURN NEW;
    END IF;

    -- Only prevent switching if the account was previously confirmed as a student
    IF OLD.role = 'student' AND NEW.role <> 'student' AND OLD.is_confirmed = TRUE THEN
        -- Allow university faculty domain emails
        IF NEW.email NOT LIKE '%@marwadiuniversity.ac.in' AND NEW.email NOT LIKE '%@marwadieducation.edu.in' THEN
            RAISE EXCEPTION 'A confirmed student account cannot switch to faculty or HOD.';
        END IF;
    END IF;

    IF OLD.role = 'hod' AND NEW.role <> 'hod' AND OLD.is_confirmed = TRUE THEN
        RAISE EXCEPTION 'A confirmed HOD account cannot switch to student or faculty.';
    END IF;

    IF OLD.role::text IN ('faculty', 'guide_faculty', 'review_panel') AND NEW.role::text NOT IN ('faculty', 'guide_faculty', 'review_panel') AND OLD.is_confirmed = TRUE THEN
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

-- 4b. RPC for development & onboarding to set user's initial role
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

    SELECT role::text, COALESCE(is_confirmed, false)
    INTO v_current_role, v_is_confirmed
    FROM public.profiles
    WHERE id = v_user_id;

    -- If already confirmed as student, cannot switch to faculty or HOD
    IF v_is_confirmed AND v_current_role = 'student' AND v_clean_role <> 'student' THEN
        RAISE EXCEPTION 'A confirmed student account cannot switch to faculty or HOD.';
    END IF;

    UPDATE public.profiles
    SET role = v_clean_role::public.user_role,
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

-- 5. Update handle_faculty_profile() to support unified 'faculty'
CREATE OR REPLACE FUNCTION public.handle_faculty_profile()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
BEGIN
    IF NEW.role::text IN ('faculty', 'guide_faculty') THEN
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

-- 5. Drop legacy guide conflict triggers that incorrectly blocked guides from being on review panels
DROP TRIGGER IF EXISTS trg_check_guide_conflict_schedule ON public.review_team_schedules;
DROP TRIGGER IF EXISTS trg_check_guide_conflict_panel_faculty ON public.panel_faculty_assignments;
DROP FUNCTION IF EXISTS public.check_guide_review_panel_conflict();

-- 6. Update handle_new_user() trigger function to use unified 'faculty' role
CREATE OR REPLACE FUNCTION public.handle_new_user()
RETURNS TRIGGER
LANGUAGE plpgsql
SECURITY DEFINER
SET search_path = public
AS $$
DECLARE
    extracted_name TEXT;
    extracted_avatar TEXT;
    assigned_role public.user_role;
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
        assigned_role := 'faculty'::public.user_role;
    ELSE
        assigned_role := 'student'::public.user_role;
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
END;
$$;

-- 7. Helper function: is_faculty
CREATE OR REPLACE FUNCTION public.is_faculty(p_user_id UUID)
RETURNS BOOLEAN
LANGUAGE sql
STABLE
SECURITY DEFINER
SET search_path = public, pg_temp
AS $$
    SELECT EXISTS (
        SELECT 1 FROM public.profiles
        WHERE id = p_user_id AND role IN ('faculty', 'guide_faculty', 'review_panel')
    );
$$;

-- 5. RPC: Get Faculty Review Schedule Status (Time & Date Controlled using Asia/Kolkata timezone)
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

-- 6. Update get_reviewer_sessions: Include guided teams with is_guide & can_evaluate flags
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
            'guide_id', p.guide_id,
            'guide_name', (SELECT full_name FROM public.profiles WHERE id = p.guide_id),
            'is_guide', (p.guide_id IS NOT NULL AND p.guide_id = v_caller_id),
            'can_evaluate', (p.guide_id IS NULL OR p.guide_id != v_caller_id),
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
            )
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

-- 7. Update get_review_session_details: Allow guides to view in observation mode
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

-- 8. Update get_eligible_faculty to support unified 'faculty' role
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
          fp.designation ILIKE '%' || trim(p_query) || '%' OR
          fp.cabin_location ILIKE '%' || trim(p_query) || '%'
      );

    RETURN v_result;
END;
$$;

-- 9. Update send_guide_request to support unified 'faculty' role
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
        'created_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- 10. Grants
GRANT EXECUTE ON FUNCTION public.get_faculty_review_schedule_status(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_reviewer_sessions(UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_review_session_details(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.is_faculty(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_eligible_faculty(TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.send_guide_request(UUID, UUID, TEXT) TO authenticated, service_role;
