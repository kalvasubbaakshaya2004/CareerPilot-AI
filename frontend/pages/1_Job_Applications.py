from datetime import date
import pandas as pd
import streamlit as st

from components.ui_helpers import apply_custom_css, get_client, render_sidebar_status, show_api_error
from services.api_client import ApiClientError

st.set_page_config(page_title="Job Applications | CareerPilot AI", page_icon="💼", layout="wide")
apply_custom_css()
client = get_client()
render_sidebar_status(client)

STATUSES = ["WISHLIST", "APPLIED", "SCREENING", "INTERVIEW", "OFFER", "REJECTED", "WITHDRAWN"]
WORK_MODES = ["REMOTE", "HYBRID", "ONSITE"]
PRIORITIES = ["LOW", "MEDIUM", "HIGH"]

st.title("Job Application Tracker")
st.caption("Manage your job pipeline from wishlist to offer.")

with st.expander("➕ Add New Job Application", expanded=False):
    with st.form("add_job_form", clear_on_submit=True):
        c1, c2, c3 = st.columns(3)
        company = c1.text_input("Company *", placeholder="e.g. Stripe")
        role_title = c2.text_input("Role Title *", placeholder="e.g. Backend Software Engineer")
        status = c3.selectbox("Status", STATUSES, index=1)

        c4, c5, c6 = st.columns(3)
        location = c4.text_input("Location", placeholder="e.g. Bengaluru / Remote")
        work_mode = c5.selectbox("Work Mode", WORK_MODES, index=0)
        priority = c6.selectbox("Priority", PRIORITIES, index=1)

        c7, c8, c9 = st.columns(3)
        salary_range = c7.text_input("Salary Range", placeholder="e.g. $130k - $160k")
        applied_date = c8.date_input("Applied Date", value=date.today())
        deadline_date = c9.date_input("Deadline Date (optional)", value=None)

        job_url = st.text_input("Job Posting URL", placeholder="https://...")
        job_description = st.text_area("Job Description (used for Resume vs JD & AI Interview Prep)", height=120)
        notes = st.text_area("Notes", height=70)

        submitted = st.form_submit_button("Save Application", type="primary")
        if submitted:
            if not company.strip() or not role_title.strip():
                st.error("Company and Role Title are required.")
            else:
                payload = {
                    "company": company.strip(),
                    "roleTitle": role_title.strip(),
                    "jobUrl": job_url.strip() or None,
                    "location": location.strip() or None,
                    "workMode": work_mode,
                    "salaryRange": salary_range.strip() or None,
                    "status": status,
                    "priority": priority,
                    "appliedDate": applied_date.isoformat() if applied_date else None,
                    "deadlineDate": deadline_date.isoformat() if deadline_date else None,
                    "jobDescription": job_description.strip() or None,
                    "notes": notes.strip() or None,
                }
                try:
                    client.create_job(payload)
                    st.success(f"Added **{role_title}** at **{company}**!")
                    st.rerun()
                except ApiClientError as err:
                    show_api_error(err)

f1, f2 = st.columns([1, 2])
filter_status = f1.selectbox("Filter by Status", ["ALL"] + STATUSES)
search_query = f2.text_input("Search Company or Role", placeholder="Type to search...")

try:
    jobs = client.list_jobs(status=filter_status, search=search_query)
    stats = client.get_job_stats()
except ApiClientError as err:
    show_api_error(err)
    st.stop()

m1, m2, m3, m4 = st.columns(4)
m1.metric("Total Tracked", stats.get("total", 0))
m2.metric("Active", stats.get("activeApplications", 0))
m3.metric("Interviews", stats.get("interviews", 0))
m4.metric("Offers", stats.get("offers", 0))

if not jobs:
    st.info("No matching job applications found.")
    st.stop()

df = pd.DataFrame(
    [
        {
            "ID": j["id"],
            "Company": j["company"],
            "Role": j["roleTitle"],
            "Status": j["status"],
            "Priority": j["priority"],
            "Mode": j["workMode"],
            "Location": j.get("location") or "-",
            "Applied": j.get("appliedDate") or "-",
            "Deadline": j.get("deadlineDate") or "-",
        }
        for j in jobs
    ]
)
st.dataframe(df, use_container_width=True, hide_index=True)

st.subheader("Manage Individual Application")
job_map = {f"#{j['id']} — {j['company']} | {j['roleTitle']} ({j['status']})": j for j in jobs}
selected_label = st.selectbox("Select Application", list(job_map.keys()))
selected_job = job_map[selected_label]

col_a, col_b, col_c = st.columns([2, 1, 1])
new_status = col_a.selectbox(
    "Quick Status Update",
    STATUSES,
    index=STATUSES.index(selected_job["status"]),
    key=f"qs_{selected_job['id']}",
)
if col_b.button("Update Status", key=f"btn_st_{selected_job['id']}", use_container_width=True):
    try:
        client.update_job_status(selected_job["id"], new_status)
        st.success("Status updated!")
        st.rerun()
    except ApiClientError as err:
        show_api_error(err)

if col_c.button("Delete Application", key=f"btn_del_{selected_job['id']}", type="secondary", use_container_width=True):
    try:
        client.delete_job(selected_job["id"])
        st.success("Deleted application.")
        st.rerun()
    except ApiClientError as err:
        show_api_error(err)

with st.expander("✏️ Edit Selected Application Details"):
    with st.form(f"edit_job_{selected_job['id']}"):
        ec1, ec2, ec3 = st.columns(3)
        e_company = ec1.text_input("Company *", value=selected_job["company"])
        e_role = ec2.text_input("Role Title *", value=selected_job["roleTitle"])
        e_status = ec3.selectbox("Status", STATUSES, index=STATUSES.index(selected_job["status"]))

        ec4, ec5, ec6 = st.columns(3)
        e_loc = ec4.text_input("Location", value=selected_job.get("location") or "")
        e_mode = ec5.selectbox("Work Mode", WORK_MODES, index=WORK_MODES.index(selected_job["workMode"]))
        e_prio = ec6.selectbox("Priority", PRIORITIES, index=PRIORITIES.index(selected_job["priority"]))

        e_salary = st.text_input("Salary Range", value=selected_job.get("salaryRange") or "")
        e_url = st.text_input("Job URL", value=selected_job.get("jobUrl") or "")
        e_jd = st.text_area("Job Description", value=selected_job.get("jobDescription") or "", height=130)
        e_notes = st.text_area("Notes", value=selected_job.get("notes") or "", height=80)

        if st.form_submit_button("Save Changes", type="primary"):
            payload = {
                "company": e_company.strip(),
                "roleTitle": e_role.strip(),
                "jobUrl": e_url.strip() or None,
                "location": e_loc.strip() or None,
                "workMode": e_mode,
                "salaryRange": e_salary.strip() or None,
                "status": e_status,
                "priority": e_prio,
                "appliedDate": selected_job.get("appliedDate"),
                "deadlineDate": selected_job.get("deadlineDate"),
                "jobDescription": e_jd.strip() or None,
                "notes": e_notes.strip() or None,
            }
            try:
                client.update_job(selected_job["id"], payload)
                st.success("Application updated!")
                st.rerun()
            except ApiClientError as err:
                show_api_error(err)

