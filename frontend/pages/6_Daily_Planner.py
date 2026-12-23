from datetime import date
import streamlit as st

from components.ui_helpers import apply_custom_css, get_client, render_sidebar_status, show_api_error
from services.api_client import ApiClientError

st.set_page_config(page_title="Daily Planner | CareerPilot AI", page_icon="🗓️", layout="wide")
apply_custom_css()
client = get_client()
render_sidebar_status(client)

CATEGORIES = [
    "APPLYING",
    "CODING_PRACTICE",
    "SYSTEM_DESIGN",
    "RESUME_TAILORING",
    "INTERVIEW_PREP",
    "NETWORKING",
    "SKILL_BUILDING",
]
PRIORITIES = ["LOW", "MEDIUM", "HIGH"]

st.title("Daily Job Preparation Planner")
st.caption("Organize your daily job search & study blocks, or let AI generate a prioritized schedule.")

selected_date = st.date_input("Select Plan Date", value=date.today())
date_str = selected_date.isoformat()

col_left, col_right = st.columns([2, 1])

with col_right:
    st.subheader("🤖 AI Plan Generator")
    with st.form("ai_plan_form"):
        avail_hours = st.slider("Available Hours Today", 1, 12, 3)
        focus_goal = st.text_input("Focus Goal", placeholder="e.g. Backend interviews & 2 job apps")
        if st.form_submit_button("Generate AI Daily Plan", type="primary", use_container_width=True):
            with st.spinner("Building your personalized daily plan..."):
                try:
                    tasks_created = client.generate_ai_plan(
                        {
                            "taskDate": date_str,
                            "availableHours": avail_hours,
                            "focusGoal": focus_goal.strip() or None,
                        }
                    )
                    st.success(f"Generated {len(tasks_created)} tasks for {date_str}!")
                    st.rerun()
                except ApiClientError as err:
                    show_api_error(err)

    st.divider()
    st.subheader("➕ Add Manual Task")
    with st.form("manual_task_form", clear_on_submit=True):
        t_title = st.text_input("Task Title *", placeholder="e.g. Practice 2 LeetCode Mediums")
        t_cat = st.selectbox("Category", CATEGORIES, index=1)
        t_prio = st.selectbox("Priority", PRIORITIES, index=1)
        t_mins = st.number_input("Estimated Minutes", min_value=5, max_value=480, value=45, step=5)
        t_desc = st.text_area("Details", height=70)
        if st.form_submit_button("Add Task", use_container_width=True):
            if not t_title.strip():
                st.error("Task title is required.")
            else:
                try:
                    client.create_planner_task(
                        {
                            "title": t_title.strip(),
                            "description": t_desc.strip() or None,
                            "taskDate": date_str,
                            "category": t_cat,
                            "priority": t_prio,
                            "estimatedMinutes": int(t_mins),
                        }
                    )
                    st.success("Task added!")
                    st.rerun()
                except ApiClientError as err:
                    show_api_error(err)

with col_left:
    st.subheader(f"Schedule for {date_str}")
    try:
        tasks = client.list_planner_tasks(date_str)
    except ApiClientError as err:
        show_api_error(err)
        st.stop()

    if not tasks:
        st.info("No tasks scheduled for this date. Add one manually or click **Generate AI Daily Plan**.")
    else:
        total_mins = sum(int(t["estimatedMinutes"]) for t in tasks)
        done_count = sum(1 for t in tasks if t["completed"])
        done_mins = sum(int(t["estimatedMinutes"]) for t in tasks if t["completed"])

        m1, m2, m3 = st.columns(3)
        m1.metric("Completion", f"{done_count}/{len(tasks)}")
        m2.metric("Planned Time", f"{total_mins} min")
        m3.metric("Completed Time", f"{done_mins} min")
        st.progress(done_count / len(tasks))

        for t in tasks:
            with st.container(border=True):
                c_chk, c_body, c_del = st.columns([0.5, 5, 0.7])
                checked = c_chk.checkbox(
                    "Done",
                    value=bool(t["completed"]),
                    key=f"chk_{t['id']}",
                    label_visibility="collapsed",
                )
                if checked != bool(t["completed"]):
                    try:
                        client.toggle_planner_task(t["id"])
                        st.rerun()
                    except ApiClientError as err:
                        show_api_error(err)

                title_md = f"~~{t['title']}~~" if t["completed"] else f"**{t['title']}**"
                ai_tag = " • `AI`" if t.get("aiGenerated") else ""
                c_body.markdown(
                    f"{title_md}  \n"
                    f"`{t['category']}` • Priority: **{t['priority']}** • {t['estimatedMinutes']} min{ai_tag}"
                )
                if t.get("description"):
                    c_body.caption(t["description"])

                if c_del.button("🗑️", key=f"del_t_{t['id']}", help="Delete task"):
                    try:
                        client.delete_planner_task(t["id"])
                        st.rerun()
                    except ApiClientError as err:
                        show_api_error(err)

