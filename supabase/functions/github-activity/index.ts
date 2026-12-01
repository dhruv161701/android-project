// Supabase Edge Function: github-activity
// Proxy to fetch commits, pull requests, and branches for a connected project repository.
// Rate limiting is mitigated by caching in public.project_github_activity_cache.

import { serve } from "https://deno.land/std@0.168.0/http/server.ts";
import { createClient } from "https://esm.sh/@supabase/supabase-js@2";

const corsHeaders = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Headers": "authorization, x-client-info, apikey, content-type",
};

serve(async (req) => {
  if (req.method === "OPTIONS") {
    return new Response("ok", { headers: corsHeaders });
  }

  try {
    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const supabaseServiceKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";

    const authHeader = req.headers.get("Authorization");
    if (!authHeader) {
      return new Response(JSON.stringify({ error: "Missing authorization header" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const supabaseAdmin = createClient(supabaseUrl, supabaseServiceKey);
    const token = authHeader.replace("Bearer ", "");
    const { data: { user }, error: userError } = await supabaseAdmin.auth.getUser(token);

    if (userError || !user) {
      return new Response(JSON.stringify({ error: "Unauthorized user" }), {
        status: 401,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    const { team_id, force_refresh } = await req.json();
    if (!team_id) {
      return new Response(JSON.stringify({ error: "Missing team_id" }), {
        status: 400,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    // 1. Fetch connected repository
    const { data: repo, error: repoError } = await supabaseAdmin
      .from("project_github_repositories")
      .select("*")
      .eq("team_id", team_id)
      .eq("status", "CONNECTED")
      .maybeSingle();

    if (repoError || !repo) {
      return new Response(JSON.stringify({ error: "No active repository connected for this team" }), {
        status: 404,
        headers: { ...corsHeaders, "Content-Type": "application/json" },
      });
    }

    // 2. Check cached activity unless force_refresh is requested
    if (!force_refresh) {
      const { data: cache } = await supabaseAdmin
        .from("project_github_activity_cache")
        .select("*")
        .eq("team_id", team_id)
        .maybeSingle();

      if (cache && cache.activity_data) {
        return new Response(JSON.stringify(cache.activity_data), {
          status: 200,
          headers: { ...corsHeaders, "Content-Type": "application/json" },
        });
      }
    }

    // 3. Obtain token for API request if available
    const { data: tokenRecord } = await supabaseAdmin
      .from("github_user_tokens")
      .select("access_token")
      .eq("user_id", repo.connected_by || user.id)
      .maybeSingle();

    const ghHeaders: Record<string, string> = {
      "Accept": "application/vnd.github.v3+json",
      "User-Agent": "Projam-Mobile-App",
    };
    if (tokenRecord?.access_token) {
      ghHeaders["Authorization"] = `Bearer ${tokenRecord.access_token}`;
    }

    const repoOwner = repo.repo_owner;
    const repoName = repo.repo_name;

    // Fetch commits
    const commitsRes = await fetch(`https://api.github.com/repos/${repoOwner}/${repoName}/commits?per_page=15`, { headers: ghHeaders });
    const commitsRaw = commitsRes.ok ? await commitsRes.json() : [];

    const commits = Array.isArray(commitsRaw) ? commitsRaw.map((c: any) => ({
      sha: c.sha,
      message: c.commit?.message?.split("\n")[0] || "No commit message",
      author_name: c.commit?.author?.name || c.author?.login || "Unknown",
      author_date: c.commit?.author?.date || "",
      url: c.html_url || "",
    })) : [];

    // Fetch PRs
    const prsRes = await fetch(`https://api.github.com/repos/${repoOwner}/${repoName}/pulls?state=all&per_page=10`, { headers: ghHeaders });
    const prsRaw = prsRes.ok ? await prsRes.json() : [];

    const pullRequests = Array.isArray(prsRaw) ? prsRaw.map((pr: any) => ({
      number: pr.number,
      title: pr.title || "",
      author_name: pr.user?.login || "Unknown",
      state: pr.merged_at ? "merged" : pr.state,
      created_at: pr.created_at || "",
      merged_at: pr.merged_at || null,
      url: pr.html_url || "",
    })) : [];

    // Fetch branches
    const branchesRes = await fetch(`https://api.github.com/repos/${repoOwner}/${repoName}/branches?per_page=10`, { headers: ghHeaders });
    const branchesRaw = branchesRes.ok ? await branchesRes.json() : [];

    const branches = Array.isArray(branchesRaw) ? branchesRaw.map((b: any) => ({
      name: b.name,
      is_default: b.name === repo.default_branch,
      sha: b.commit?.sha?.substring(0, 7) || "",
    })) : [];

    const activityData = {
      commits,
      pull_requests: pullRequests,
      branches,
      last_fetched_at: new Date().toISOString(),
    };

    // Update cache
    await supabaseAdmin
      .from("project_github_activity_cache")
      .upsert({
        team_id,
        project_id: repo.project_id,
        activity_data: activityData,
        last_fetched_at: new Date().toISOString(),
      }, { onConflict: "team_id" });

    return new Response(JSON.stringify(activityData), {
      status: 200,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  } catch (err: any) {
    return new Response(JSON.stringify({ error: err.message || "Internal server error" }), {
      status: 500,
      headers: { ...corsHeaders, "Content-Type": "application/json" },
    });
  }
});
