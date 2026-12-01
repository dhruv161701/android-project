-- ============================================================================
-- FIX TRUNCATE AND CROSS-DEVICE TEAM INVITATIONS SCRIPT
-- Run this script in the Supabase SQL Editor to restore profiles and fix invites
-- ============================================================================

-- 0. ENSURE SCHEMA COMPATIBILITY
ALTER TABLE public.team_members ADD COLUMN IF NOT EXISTS updated_at TIMESTAMPTZ DEFAULT timezone('utc'::text, now());

-- 1. RESTORE PUBLIC.PROFILES FROM AUTH.USERS
INSERT INTO public.profiles (id, email, full_name, avatar_url, role, is_confirmed, department)
SELECT
    u.id,
    u.email,
    COALESCE(u.raw_user_meta_data->>'full_name', u.raw_user_meta_data->>'name', split_part(u.email, '@', 1)),
    COALESCE(u.raw_user_meta_data->>'avatar_url', u.raw_user_meta_data->>'picture'),
    CASE
        WHEN lower(u.email) LIKE '%hod%' THEN 'hod'::public.user_role
        WHEN lower(u.email) LIKE '%faculty%' OR lower(u.email) LIKE '%marwadiuniversity.ac.in%' THEN 'faculty'::public.user_role
        ELSE 'student'::public.user_role
    END,
    TRUE,
    'Computer Engineering'
FROM auth.users u
ON CONFLICT (id) DO UPDATE
SET email = EXCLUDED.email,
    full_name = COALESCE(public.profiles.full_name, EXCLUDED.full_name),
    avatar_url = COALESCE(public.profiles.avatar_url, EXCLUDED.avatar_url),
    is_confirmed = TRUE;

-- 2. RESTORE FACULTY PROFILES FOR FACULTY AND HOD
INSERT INTO public.faculty_profiles (id, department, designation, cabin_location, max_teams, is_eligible)
SELECT
    p.id,
    'Computer Engineering',
    CASE WHEN p.role::text = 'hod' THEN 'Head of Department' ELSE 'Assistant Professor' END,
    'Staff Room 302',
    3,
    TRUE
FROM public.profiles p
WHERE p.role::text IN ('faculty', 'hod', 'guide_faculty')
ON CONFLICT (id) DO NOTHING;

-- 3. SEARCH ELIGIBLE STUDENTS (Self-healing from auth.users)
DROP FUNCTION IF EXISTS public.search_eligible_students(TEXT, UUID);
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

-- 4. CREATE TEAM AND PROJECT (Atomic Transaction)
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

    -- Self-heal creator profile if missing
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

-- 5. SEND TEAM INVITATION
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

-- 6. GET MY RECEIVED INVITATIONS (Left joins ensure no invitations are lost)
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

-- 7. ACCEPT TEAM INVITATION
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

-- 8. RLS POLICIES FOR TEAM_INVITATIONS
ALTER TABLE public.team_invitations ENABLE ROW LEVEL SECURITY;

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

-- 9. PERMISSIONS
GRANT ALL ON TABLE public.team_invitations TO authenticated, service_role;
GRANT ALL ON TABLE public.profiles TO authenticated, service_role;
GRANT ALL ON TABLE public.teams TO authenticated, service_role;
GRANT ALL ON TABLE public.team_members TO authenticated, service_role;
GRANT ALL ON TABLE public.projects TO authenticated, service_role;

GRANT EXECUTE ON FUNCTION public.search_eligible_students(TEXT, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.create_team_and_project(TEXT, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.send_team_invitation(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_my_received_invitations() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.accept_team_invitation(UUID) TO authenticated, service_role;

-- ============================================================================
-- 10. NOTIFICATION TRIGGERS REPAIR (Fixing "created_by", "requested_by", "student_id")
-- ============================================================================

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
-- 11. CROSS-DEVICE FACULTY & GUIDE RPCS
-- ============================================================================

-- 11a. Send Guide Request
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
    v_team_name TEXT;
    v_project_title TEXT;
    v_project_desc TEXT;
    v_faculty_name TEXT;
    v_faculty_email TEXT;
    v_faculty_dept TEXT;
    v_faculty_desig TEXT;
    v_leader_name TEXT;
    v_leader_email TEXT;
    v_members_count INT := 1;
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    -- Self-heal sender profile
    INSERT INTO public.profiles (id, email, full_name, role)
    SELECT u.id, u.email, COALESCE(u.raw_user_meta_data->>'full_name', u.raw_user_meta_data->>'name', split_part(u.email, '@', 1)), 'student'::public.user_role
    FROM auth.users u WHERE u.id = v_user_id
    ON CONFLICT (id) DO NOTHING;

    -- Verify leader
    IF NOT EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND (leader_id = v_user_id OR EXISTS (
            SELECT 1 FROM public.team_members WHERE team_id = p_team_id AND user_id = v_user_id AND role = 'leader' AND is_active = TRUE
        ))
    ) THEN
        RAISE EXCEPTION 'Only the team leader can send a guide request.';
    END IF;

    -- Verify team does not already have an assigned guide
    IF EXISTS (
        SELECT 1 FROM public.projects
        WHERE team_id = p_team_id AND guide_id IS NOT NULL
    ) OR EXISTS (
        SELECT 1 FROM public.teams
        WHERE id = p_team_id AND guide_id IS NOT NULL
    ) THEN
        RAISE EXCEPTION 'This team already has an assigned faculty guide.';
    END IF;

    -- Verify team does not already have an active pending guide request
    IF EXISTS (
        SELECT 1 FROM public.guide_requests
        WHERE team_id = p_team_id AND status = 'pending'
    ) THEN
        RAISE EXCEPTION 'A pending guide request already exists for this team. Please cancel it before sending a new request.';
    END IF;

    SELECT name INTO v_team_name FROM public.teams WHERE id = p_team_id;
    SELECT title, description INTO v_project_title, v_project_desc FROM public.projects WHERE team_id = p_team_id;

    SELECT full_name, email INTO v_leader_name, v_leader_email FROM public.profiles WHERE id = v_user_id;
    SELECT full_name, email, department INTO v_faculty_name, v_faculty_email, v_faculty_dept FROM public.profiles WHERE id = p_faculty_id;
    SELECT designation INTO v_faculty_desig FROM public.faculty_profiles WHERE id = p_faculty_id;
    SELECT COUNT(*) INTO v_members_count FROM public.team_members WHERE team_id = p_team_id AND is_active = TRUE;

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
    RETURNING id INTO v_req_id;

    RETURN jsonb_build_object(
        'id', v_req_id,
        'team_id', p_team_id,
        'team_name', COALESCE(v_team_name, 'Project Team'),
        'project_title', COALESCE(v_project_title, ''),
        'project_description', COALESCE(v_project_desc, ''),
        'leader_id', v_user_id,
        'leader_name', COALESCE(v_leader_name, 'Student Leader'),
        'leader_email', COALESCE(v_leader_email, ''),
        'members_count', COALESCE(v_members_count, 1),
        'faculty_id', p_faculty_id,
        'faculty_name', COALESCE(v_faculty_name, 'Faculty Member'),
        'faculty_email', COALESCE(v_faculty_email, ''),
        'faculty_department', COALESCE(v_faculty_dept, 'Computer Engineering'),
        'faculty_designation', COALESCE(v_faculty_desig, 'Assistant Professor'),
        'sender_id', v_user_id,
        'status', 'pending',
        'message', trim(p_message),
        'created_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(v_now, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    );
END;
$$;

-- 11b. Get Faculty Guide Requests (For faculty dashboard on any device)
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
    v_user_email TEXT;
    v_result JSONB;
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT email INTO v_user_email FROM public.profiles WHERE id = v_user_id;
    IF v_user_email IS NULL THEN
        SELECT email INTO v_user_email FROM auth.users WHERE id = v_user_id;
    END IF;

    SELECT COALESCE(
        jsonb_agg(
            jsonb_build_object(
                'id', gr.id,
                'team_id', gr.team_id,
                'team_name', COALESCE(t.name, 'Project Team'),
                'project_title', COALESCE(pr.title, ''),
                'project_description', COALESCE(pr.description, ''),
                'faculty_id', gr.faculty_id,
                'faculty_name', COALESCE(fp_prof.full_name, 'Faculty Member'),
                'faculty_email', COALESCE(fp_prof.email, ''),
                'faculty_avatar_url', fp_prof.avatar_url,
                'faculty_department', COALESCE(fac.department, fp_prof.department, 'Computer Engineering'),
                'faculty_designation', COALESCE(fac.designation, 'Assistant Professor'),
                'leader_id', gr.leader_id,
                'leader_name', COALESCE(lp.full_name, 'Student Leader'),
                'leader_email', COALESCE(lp.email, ''),
                'leader_avatar_url', lp.avatar_url,
                'members_count', COALESCE(mc.cnt, 1),
                'sender_id', gr.leader_id,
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
    LEFT JOIN public.projects pr ON pr.team_id = gr.team_id
    LEFT JOIN public.profiles fp_prof ON fp_prof.id = gr.faculty_id
    LEFT JOIN public.faculty_profiles fac ON fac.id = gr.faculty_id
    LEFT JOIN public.profiles lp ON lp.id = gr.leader_id
    LEFT JOIN (
        SELECT team_id, COUNT(*) AS cnt
        FROM public.team_members
        WHERE is_active = TRUE
        GROUP BY team_id
    ) mc ON mc.team_id = gr.team_id
    WHERE (gr.faculty_id = v_user_id
       OR (v_user_email IS NOT NULL AND lower(COALESCE(fp_prof.email, '')) = lower(v_user_email)))
      AND (p_status IS NULL OR p_status = 'all' OR gr.status = p_status);

    RETURN v_result;
END;
$$;

-- 11c. Respond to Guide Request (Accept / Reject)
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
    v_now TIMESTAMPTZ := timezone('utc'::text, now());
BEGIN
    IF v_user_id IS NULL THEN
        RAISE EXCEPTION 'Not authenticated';
    END IF;

    SELECT * INTO v_req FROM public.guide_requests WHERE id = p_request_id;
    IF v_req.id IS NULL THEN
        RAISE EXCEPTION 'Guide request not found';
    END IF;

    IF v_req.faculty_id <> v_user_id THEN
        RAISE EXCEPTION 'Unauthorized response to guide request';
    END IF;

    IF lower(p_action) = 'accept' THEN
        UPDATE public.guide_requests
        SET status = 'accepted', updated_at = v_now
        WHERE id = p_request_id;

        -- Assign guide to projects
        INSERT INTO public.projects (team_id, title, description, guide_id, status, progress_percentage, created_at, updated_at)
        VALUES (
            v_req.team_id,
            COALESCE((SELECT name FROM public.teams WHERE id = v_req.team_id), 'Capstone Project'),
            '',
            v_user_id,
            'in_progress',
            0,
            v_now,
            v_now
        )
        ON CONFLICT (team_id) DO UPDATE
        SET guide_id = v_user_id,
            status = 'in_progress',
            updated_at = v_now;

        -- Record guide_id on teams table
        UPDATE public.teams
        SET guide_id = v_user_id,
            updated_at = v_now
        WHERE id = v_req.team_id;

        -- Cancel any other pending requests for this team
        UPDATE public.guide_requests
        SET status = 'cancelled', updated_at = v_now
        WHERE team_id = v_req.team_id AND id <> p_request_id AND status = 'pending';
    ELSE
        UPDATE public.guide_requests
        SET status = 'rejected', rejection_remarks = trim(p_remarks), updated_at = v_now
        WHERE id = p_request_id;
    END IF;

    RETURN (
        SELECT jsonb_build_object(
            'id', gr.id,
            'team_id', gr.team_id,
            'team_name', COALESCE(t.name, 'Project Team'),
            'project_title', COALESCE(pr.title, ''),
            'project_description', COALESCE(pr.description, ''),
            'faculty_id', gr.faculty_id,
            'faculty_name', COALESCE(fp_prof.full_name, 'Faculty Member'),
            'faculty_email', COALESCE(fp_prof.email, ''),
            'faculty_avatar_url', fp_prof.avatar_url,
            'faculty_department', COALESCE(fac.department, fp_prof.department, 'Computer Engineering'),
            'faculty_designation', COALESCE(fac.designation, 'Assistant Professor'),
            'leader_id', gr.leader_id,
            'leader_name', COALESCE(lp.full_name, 'Student Leader'),
            'leader_email', COALESCE(lp.email, ''),
            'leader_avatar_url', lp.avatar_url,
            'members_count', COALESCE(mc.cnt, 1),
            'sender_id', gr.leader_id,
            'status', gr.status,
            'message', gr.message,
            'rejection_remarks', gr.rejection_remarks,
            'created_at', to_char(gr.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
            'updated_at', to_char(gr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
        )
        FROM public.guide_requests gr
        JOIN public.teams t ON t.id = gr.team_id
        LEFT JOIN public.projects pr ON pr.team_id = gr.team_id
        LEFT JOIN public.profiles fp_prof ON fp_prof.id = gr.faculty_id
        LEFT JOIN public.faculty_profiles fac ON fac.id = gr.faculty_id
        LEFT JOIN public.profiles lp ON lp.id = gr.leader_id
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

-- 11d. Get Team Guide Status
DROP FUNCTION IF EXISTS public.get_team_guide_status(UUID);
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

    SELECT (leader_id = v_user_id) INTO v_is_leader
    FROM public.teams WHERE id = p_team_id;

    -- Look up guide in projects or teams
    SELECT guide_id INTO v_guide_id
    FROM public.projects WHERE team_id = p_team_id AND guide_id IS NOT NULL;

    IF v_guide_id IS NULL THEN
        SELECT guide_id INTO v_guide_id
        FROM public.teams WHERE id = p_team_id AND guide_id IS NOT NULL;
    END IF;

    IF v_guide_id IS NOT NULL THEN
        SELECT jsonb_build_object(
            'id', p.id,
            'full_name', COALESCE(p.full_name, 'Faculty Guide'),
            'email', COALESCE(p.email, ''),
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

    SELECT jsonb_build_object(
        'id', gr.id,
        'team_id', gr.team_id,
        'team_name', COALESCE(t.name, 'Project Team'),
        'project_title', COALESCE(pr.title, ''),
        'project_description', COALESCE(pr.description, ''),
        'faculty_id', gr.faculty_id,
        'faculty_name', COALESCE(fp_prof.full_name, 'Faculty Member'),
        'faculty_email', COALESCE(fp_prof.email, ''),
        'faculty_avatar_url', fp_prof.avatar_url,
        'faculty_department', COALESCE(fac.department, fp_prof.department, 'Computer Engineering'),
        'faculty_designation', COALESCE(fac.designation, 'Assistant Professor'),
        'leader_id', gr.leader_id,
        'leader_name', COALESCE(lp.full_name, 'Student Leader'),
        'leader_email', COALESCE(lp.email, ''),
        'leader_avatar_url', lp.avatar_url,
        'members_count', COALESCE(mc.cnt, 1),
        'sender_id', gr.leader_id,
        'status', gr.status,
        'message', gr.message,
        'rejection_remarks', gr.rejection_remarks,
        'created_at', to_char(gr.created_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"'),
        'updated_at', to_char(gr.updated_at, 'YYYY-MM-DD"T"HH24:MI:SS"Z"')
    )
    INTO v_active_request
    FROM public.guide_requests gr
    JOIN public.teams t ON t.id = gr.team_id
    LEFT JOIN public.projects pr ON pr.team_id = gr.team_id
    LEFT JOIN public.profiles fp_prof ON fp_prof.id = gr.faculty_id
    LEFT JOIN public.faculty_profiles fac ON fac.id = gr.faculty_id
    LEFT JOIN public.profiles lp ON lp.id = gr.leader_id
    LEFT JOIN (
        SELECT team_id, COUNT(*) AS cnt
        FROM public.team_members
        WHERE is_active = TRUE
        GROUP BY team_id
    ) mc ON mc.team_id = gr.team_id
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

-- ============================================================================
-- 12. GUIDE_REQUESTS RLS AND PERMISSIONS
-- ============================================================================

ALTER TABLE public.guide_requests ENABLE ROW LEVEL SECURITY;

DROP POLICY IF EXISTS "Users can view their guide requests" ON public.guide_requests;
CREATE POLICY "Users can view their guide requests" ON public.guide_requests FOR SELECT TO authenticated USING (TRUE);

DROP POLICY IF EXISTS "Users can manage guide requests" ON public.guide_requests;
CREATE POLICY "Users can manage guide requests" ON public.guide_requests FOR ALL TO authenticated USING (TRUE) WITH CHECK (TRUE);

GRANT ALL ON TABLE public.guide_requests TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.send_guide_request(UUID, UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.send_guide_request(UUID, UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.cancel_guide_request(UUID) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_faculty_guide_requests(TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_faculty_guide_requests() TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.respond_guide_request(UUID, TEXT, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.respond_guide_request(UUID, TEXT) TO authenticated, service_role;
GRANT EXECUTE ON FUNCTION public.get_team_guide_status(UUID) TO authenticated, service_role;

