import streamlit as st

from components.ui_helpers import apply_custom_css, get_client, render_pills, render_sidebar_status, show_api_error
from services.api_client import ApiClientError

st.set_page_config(page_title="Resume Analyzer | CareerPilot AI", page_icon="📄", layout="wide")
apply_custom_css()
client = get_client()
render_sidebar_status(client)

st.title("Resume Upload & AI Analysis")
st.caption("Upload your PDF, DOCX, or TXT resume (or paste text) and get an ATS score + AI feedback.")

tab_upload, tab_paste = st.tabs(["Upload Resume File", "Paste Resume Text"])

with tab_upload:
    with st.form("upload_resume_form"):
        r_title = st.text_input("Resume Label", placeholder="e.g. Backend Engineer Resume v3")
        uploaded = st.file_uploader("Choose PDF, DOCX, or TXT file (max 5MB)", type=["pdf", "docx", "txt", "md"])
        submit_file = st.form_submit_button("Upload Resume", type="primary")
        if submit_file:
            if not uploaded:
                st.error("Please select a file to upload.")
            else:
                try:
                    res = client.upload_resume(uploaded.getvalue(), uploaded.name, uploaded.type, r_title)
                    st.success(f"Uploaded **{res['title']}** ({len(res['extractedText'])} characters extracted).")
                    st.rerun()
                except ApiClientError as err:
                    show_api_error(err)

with tab_paste:
    with st.form("paste_resume_form"):
        p_title = st.text_input("Resume Title *", placeholder="e.g. Full-Stack Resume Draft")
        p_text = st.text_area("Paste Resume Content *", height=200, placeholder="Paste your resume text here...")
        submit_text = st.form_submit_button("Save Resume Text", type="primary")
        if submit_text:
            if not p_title.strip() or len(p_text.strip()) < 30:
                st.error("Please provide a title and at least 30 characters of resume text.")
            else:
                try:
                    res = client.create_resume_text(p_title.strip(), p_text.strip())
                    st.success(f"Saved **{res['title']}**.")
                    st.rerun()
                except ApiClientError as err:
                    show_api_error(err)

st.divider()
st.subheader("Saved Resumes & AI Diagnostics")

try:
    resumes = client.list_resumes()
except ApiClientError as err:
    show_api_error(err)
    st.stop()

if not resumes:
    st.info("No resumes stored yet. Upload or paste one above to get started.")
    st.stop()

resume_map = {f"#{r['id']} — {r['title']} (ATS: {r['atsScore'] if r.get('atsScore') is not None else 'Not analyzed'})": r for r in resumes}
selected_label = st.selectbox("Select Resume", list(resume_map.keys()))
selected = resume_map[selected_label]

c1, c2, c3 = st.columns([2, 1, 1])
target_role = c1.text_input("Target Role for AI Evaluation (optional)", placeholder="e.g. Senior Java Backend Engineer")
if c2.button("🤖 Analyze with AI", type="primary", use_container_width=True):
    with st.spinner("Analyzing resume with AI..."):
        try:
            client.analyze_resume(selected["id"], target_role)
            st.success("AI analysis complete!")
            st.rerun()
        except ApiClientError as err:
            show_api_error(err)

if c3.button("🗑️ Delete Resume", use_container_width=True):
    try:
        client.delete_resume(selected["id"])
        st.success("Resume deleted.")
        st.rerun()
    except ApiClientError as err:
        show_api_error(err)

if selected.get("atsScore") is not None:
    st.markdown("### AI Analysis Results")
    sc1, sc2 = st.columns([1, 3])
    sc1.metric("ATS Readiness Score", f"{selected['atsScore']}/100")
    sc1.progress(min(max(int(selected["atsScore"]), 0), 100) / 100)
    sc2.info(selected.get("aiSummary") or "No summary.")

    st.markdown("**Extracted Skills**")
    render_pills(selected.get("extractedSkills", []))

    col_s, col_w, col_imp = st.columns(3)
    with col_s:
        st.markdown("#### ✅ Strengths")
        for item in selected.get("strengths", []):
            st.markdown(f"- {item}")
    with col_w:
        st.markdown("#### ⚠️ Weaknesses")
        for item in selected.get("weaknesses", []):
            st.markdown(f"- {item}")
    with col_imp:
        st.markdown("#### 💡 Actionable Suggestions")
        for item in selected.get("suggestions", []):
            st.markdown(f"- {item}")
else:
    st.info("Click **Analyze with AI** above to evaluate ATS readiness and extract skills.")

with st.expander("View Extracted Resume Text"):
    st.text_area("Extracted Content", value=selected.get("extractedText", ""), height=240, disabled=True)

