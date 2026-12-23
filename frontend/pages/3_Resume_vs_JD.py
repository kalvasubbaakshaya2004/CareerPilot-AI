import streamlit as st

from components.ui_helpers import apply_custom_css, get_client, render_pills, render_sidebar_status, show_api_error
from services.api_client import ApiClientError

st.set_page_config(page_title="Resume vs JD | CareerPilot AI", page_icon="🎯", layout="wide")
apply_custom_css()
client = get_client()
render_sidebar_status(client)

st.title("Resume vs Job Description Comparison")
st.caption("Evaluate how well your resume matches a target job description and discover missing keywords.")

try:
    resumes = client.list_resumes()
    jobs = client.list_jobs()
    comparisons = client.list_comparisons()
except ApiClientError as err:
    show_api_error(err)
    st.stop()

if not resumes:
    st.warning("Please upload or paste at least one resume in **Resume Analyzer** first.")
    st.stop()

with st.form("compare_form"):
    resume_opts = {f"#{r['id']} — {r['title']}": r["id"] for r in resumes}
    selected_resume_label = st.selectbox("Select Resume *", list(resume_opts.keys()))

    job_opts = {"-- Paste custom JD below --": None}
    for j in jobs:
        job_opts[f"#{j['id']} — {j['company']} | {j['roleTitle']}"] = j

    selected_job_label = st.selectbox("Link Saved Job Application (optional)", list(job_opts.keys()))
    linked_job = job_opts[selected_job_label]

    c1, c2 = st.columns(2)
    target_role = c1.text_input(
        "Target Role",
        value=linked_job["roleTitle"] if linked_job else "",
        placeholder="e.g. Senior Backend Engineer",
    )
    target_company = c2.text_input(
        "Target Company",
        value=linked_job["company"] if linked_job else "",
        placeholder="e.g. Google",
    )

    default_jd = (linked_job.get("jobDescription") or "") if linked_job else ""
    jd_text = st.text_area(
        "Job Description *",
        value=default_jd,
        height=180,
        placeholder="Paste the job description here (auto-filled if saved on the linked job)...",
    )

    run_compare = st.form_submit_button("🔍 Compare Resume vs JD", type="primary")
    if run_compare:
        if len(jd_text.strip()) < 20:
            st.error("Please provide a job description (at least 20 characters).")
        else:
            payload = {
                "resumeId": resume_opts[selected_resume_label],
                "jobApplicationId": linked_job["id"] if linked_job else None,
                "targetRole": target_role.strip() or None,
                "targetCompany": target_company.strip() or None,
                "jobDescription": jd_text.strip(),
            }
            with st.spinner("Comparing resume against job description..."):
                try:
                    client.compare_resume_jd(payload)
                    st.success("Comparison generated and saved!")
                    st.rerun()
                except ApiClientError as err:
                    show_api_error(err)

st.divider()
st.subheader("Comparison Results & History")

if not comparisons:
    st.info("No comparisons yet. Run your first comparison above!")
    st.stop()

comp_map = {
    f"#{c['id']} — {c.get('targetRole') or 'Role'} @ {c.get('targetCompany') or 'Company'} ({c['matchScore']}% match)": c
    for c in comparisons
}
sel_comp = comp_map[st.selectbox("Select Comparison Report", list(comp_map.keys()))]

m1, m2 = st.columns([1, 3])
m1.metric("Match Score", f"{sel_comp['matchScore']}%")
m1.progress(min(max(int(sel_comp["matchScore"]), 0), 100) / 100)
m2.info(sel_comp.get("summary") or "No summary.")

col_m, col_miss, col_kw = st.columns(3)
with col_m:
    st.markdown("#### ✅ Matched Skills")
    render_pills(sel_comp.get("matchedSkills", []), variant="green")
with col_miss:
    st.markdown("#### ❌ Missing Skills")
    render_pills(sel_comp.get("missingSkills", []), variant="red")
with col_kw:
    st.markdown("#### 🔑 Keyword Gaps")
    render_pills(sel_comp.get("keywordGaps", []), variant="amber")

col_adv, col_cl = st.columns(2)
with col_adv:
    st.markdown("#### ✍️ Tailoring Advice")
    for tip in sel_comp.get("tailoringAdvice", []):
        st.markdown(f"- {tip}")
with col_cl:
    st.markdown("#### 📝 Cover Letter Talking Points")
    st.write(sel_comp.get("coverLetterPoints") or "N/A")

