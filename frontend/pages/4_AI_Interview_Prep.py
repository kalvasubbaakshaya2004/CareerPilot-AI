import streamlit as st

from components.ui_helpers import apply_custom_css, get_client, render_sidebar_status, show_api_error
from services.api_client import ApiClientError

st.set_page_config(page_title="AI Interview Prep | CareerPilot AI", page_icon="🎤", layout="wide")
apply_custom_css()
client = get_client()
render_sidebar_status(client)

st.title("AI Interview Preparation")
st.caption("Generate role-specific interview questions, practice your answers, and receive AI scoring & coaching.")

try:
    jobs = client.list_jobs()
    sessions = client.list_interview_sessions()
except ApiClientError as err:
    show_api_error(err)
    st.stop()

with st.expander("➕ Start New Interview Prep Session", expanded=len(sessions) == 0):
    with st.form("create_session_form"):
        job_opts = {"-- Custom Role (Not linked) --": None}
        for j in jobs:
            job_opts[f"#{j['id']} — {j['company']} | {j['roleTitle']}"] = j

        sel_job_label = st.selectbox("Link Job Application (optional)", list(job_opts.keys()))
        linked_job = job_opts[sel_job_label]

        c1, c2, c3, c4 = st.columns(4)
        target_role = c1.text_input(
            "Target Role *",
            value=linked_job["roleTitle"] if linked_job else "",
            placeholder="e.g. Java Backend Engineer",
        )
        company = c2.text_input(
            "Company",
            value=linked_job["company"] if linked_job else "",
            placeholder="e.g. Atlassian",
        )
        difficulty = c3.selectbox("Difficulty", ["JUNIOR", "MID", "SENIOR"], index=1)
        focus_area = c4.selectbox("Focus Area", ["MIXED", "TECHNICAL", "BEHAVIORAL", "SYSTEM_DESIGN"], index=0)

        jd_context = st.text_area(
            "Job Description / Focus Topics (optional)",
            value=(linked_job.get("jobDescription") or "") if linked_job else "",
            height=100,
        )

        if st.form_submit_button("Generate Interview Questions", type="primary"):
            if not target_role.strip():
                st.error("Target Role is required.")
            else:
                payload = {
                    "jobApplicationId": linked_job["id"] if linked_job else None,
                    "targetRole": target_role.strip(),
                    "company": company.strip() or None,
                    "difficulty": difficulty,
                    "focusArea": focus_area,
                    "jobDescription": jd_context.strip() or None,
                }
                with st.spinner("Generating tailored interview questions..."):
                    try:
                        client.create_interview_session(payload)
                        st.success("Interview session created!")
                        st.rerun()
                    except ApiClientError as err:
                        show_api_error(err)

st.divider()
if not sessions:
    st.info("No interview sessions yet. Create one above to begin practicing.")
    st.stop()

sess_map = {
    f"#{s['id']} — {s['targetRole']} @ {s.get('company') or 'General'} ({s['difficulty']} | {s['focusArea']})": s
    for s in sessions
}
col_s1, col_s2 = st.columns([4, 1])
sel_sess_label = col_s1.selectbox("Active Prep Session", list(sess_map.keys()))
session = sess_map[sel_sess_label]

if col_s2.button("🗑️ Delete Session", use_container_width=True):
    try:
        client.delete_interview_session(session["id"])
        st.success("Session deleted.")
        st.rerun()
    except ApiClientError as err:
        show_api_error(err)

questions = session.get("questions", [])
answered_count = sum(1 for q in questions if q.get("aiScore") is not None)
st.progress(answered_count / len(questions) if questions else 0, text=f"Progress: {answered_count}/{len(questions)} questions answered")

for q in questions:
    score_badge = f" — Score: {q['aiScore']}/10" if q.get("aiScore") is not None else " — Unanswered"
    with st.expander(f"Q{q['questionOrder']} [{q.get('category', 'GENERAL')}]{score_badge}", expanded=(q.get("aiScore") is None)):
        st.markdown(f"**{q['questionText']}**")
        if q.get("guidance"):
            st.caption(f"Hint: {q['guidance']}")

        answer_text = st.text_area(
            "Your Answer",
            value=q.get("userAnswer") or "",
            height=130,
            key=f"ans_{q['id']}",
            placeholder="Write your structured answer here (min 10 characters)...",
        )
        if st.button("🤖 Evaluate Answer with AI", key=f"eval_{q['id']}", type="primary"):
            if len(answer_text.strip()) < 10:
                st.error("Please enter at least 10 characters for your answer.")
            else:
                with st.spinner("Evaluating your answer..."):
                    try:
                        client.evaluate_answer(q["id"], answer_text.strip())
                        st.success("Answer evaluated!")
                        st.rerun()
                    except ApiClientError as err:
                        show_api_error(err)

        if q.get("aiScore") is not None:
            st.divider()
            sc_col, fb_col = st.columns([1, 3])
            sc_col.metric("AI Score", f"{q['aiScore']}/10")
            fb_col.info(q.get("aiFeedback") or "")

            c_str, c_imp = st.columns(2)
            with c_str:
                st.markdown("**Strengths**")
                for s_item in q.get("strengths", []):
                    st.markdown(f"- {s_item}")
            with c_imp:
                st.markdown("**Improvements**")
                for imp_item in q.get("improvements", []):
                    st.markdown(f"- {imp_item}")

            if q.get("sampleAnswer"):
                with st.expander("View High-Scoring Sample Answer"):
                    st.write(q["sampleAnswer"])

