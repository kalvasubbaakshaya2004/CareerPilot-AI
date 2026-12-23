from datetime import date
import pandas as pd
import plotly.express as px
import streamlit as st

from components.ui_helpers import apply_custom_css, get_client, render_sidebar_status, show_api_error
from services.api_client import ApiClientError

st.set_page_config(page_title="Skills Tracker | CareerPilot AI", page_icon="📚", layout="wide")
apply_custom_css()
client = get_client()
render_sidebar_status(client)

CATEGORIES = ["LANGUAGE", "FRAMEWORK", "DATABASE", "CLOUD_DEVOPS", "SYSTEM_DESIGN", "SOFT_SKILL", "OTHER"]
SKILL_STATUSES = ["NOT_STARTED", "LEARNING", "PRACTICING", "PROFICIENT"]

st.title("Skills & Learning Progress Tracker")
st.caption("Track proficiency levels, log study sessions, and generate free AI learning roadmaps.")

with st.expander("➕ Add New Skill to Track", expanded=False):
    with st.form("add_skill_form", clear_on_submit=True):
        c1, c2, c3 = st.columns(3)
        name = c1.text_input("Skill Name *", placeholder="e.g. Apache Kafka")
        category = c2.selectbox("Category", CATEGORIES, index=1)
        status = c3.selectbox("Status", SKILL_STATUSES, index=1)

        c4, c5, c6 = st.columns(3)
        current_lvl = c4.slider("Current Level (1-5)", 1, 5, 2)
        target_lvl = c5.slider("Target Level (1-5)", 1, 5, 4)
        target_hrs = c6.number_input("Target Hours", min_value=1.0, max_value=500.0, value=20.0, step=1.0)

        resources = st.text_input("Favorite Resources / Links", placeholder="Docs, YouTube playlists, courses...")
        if st.form_submit_button("Save Skill", type="primary"):
            if not name.strip():
                st.error("Skill name is required.")
            else:
                payload = {
                    "name": name.strip(),
                    "category": category,
                    "currentLevel": current_lvl,
                    "targetLevel": max(target_lvl, current_lvl),
                    "status": status,
                    "targetHours": target_hrs,
                    "resources": resources.strip() or None,
                }
                try:
                    client.create_skill(payload)
                    st.success(f"Added skill **{name}**!")
                    st.rerun()
                except ApiClientError as err:
                    show_api_error(err)

filter_cat = st.selectbox("Filter by Category", ["ALL"] + CATEGORIES)

try:
    skills = client.list_skills(category=filter_cat)
except ApiClientError as err:
    show_api_error(err)
    st.stop()

if not skills:
    st.info("No skills added yet. Add a skill above to track your learning progress.")
    st.stop()

total_hours = sum(float(s["hoursLogged"]) for s in skills)
proficient_count = sum(1 for s in skills if s["status"] == "PROFICIENT")
m1, m2, m3 = st.columns(3)
m1.metric("Tracked Skills", len(skills))
m2.metric("Total Hours Logged", f"{total_hours:.1f}h")
m3.metric("Proficient Skills", proficient_count)

df_chart = pd.DataFrame(
    [
        {
            "Skill": s["name"],
            "Hours Logged": float(s["hoursLogged"]),
            "Category": s["category"],
        }
        for s in skills
    ]
)
fig = px.bar(df_chart, x="Skill", y="Hours Logged", color="Category", text="Hours Logged")
fig.update_layout(height=280, margin=dict(t=20, b=20, l=20, r=20))
st.plotly_chart(fig, use_container_width=True)

st.divider()
skill_map = {f"{s['name']} ({s['category']} | Lvl {s['currentLevel']}/{s['targetLevel']})": s for s in skills}
sel_skill = skill_map[st.selectbox("Select Skill to Manage or Log Study Hours", list(skill_map.keys()))]

col_info, col_log = st.columns([3, 2])

with col_info:
    st.subheader(sel_skill["name"])
    logged = float(sel_skill["hoursLogged"])
    target_h = float(sel_skill["targetHours"]) or 1.0
    st.progress(min(logged / target_h, 1.0), text=f"Hours: {logged:.1f}h / {target_h:.1f}h")
    st.progress(sel_skill["currentLevel"] / 5.0, text=f"Proficiency: {sel_skill['currentLevel']}/5 (Target: {sel_skill['targetLevel']}/5)")

    b1, b2 = st.columns(2)
    if b1.button("🤖 Generate AI Learning Roadmap", type="primary", use_container_width=True):
        with st.spinner("Generating roadmap..."):
            try:
                client.generate_skill_roadmap(sel_skill["id"])
                st.success("AI roadmap updated!")
                st.rerun()
            except ApiClientError as err:
                show_api_error(err)
    if b2.button("🗑️ Delete Skill", use_container_width=True):
        try:
            client.delete_skill(sel_skill["id"])
            st.success("Skill deleted.")
            st.rerun()
        except ApiClientError as err:
            show_api_error(err)

    if sel_skill.get("aiRoadmap"):
        st.markdown("#### AI Learning Roadmap")
        st.markdown(sel_skill["aiRoadmap"])

with col_log:
    st.markdown("#### Log Study Session")
    with st.form(f"log_form_{sel_skill['id']}", clear_on_submit=True):
        hours_spent = st.number_input("Hours Spent", min_value=0.25, max_value=16.0, value=1.0, step=0.25)
        topic = st.text_input("Topic Studied *", placeholder="e.g. Consumer Groups & Partitions")
        log_date = st.date_input("Date", value=date.today())
        log_notes = st.text_area("Notes", height=70)
        if st.form_submit_button("Add Study Log", type="primary"):
            if not topic.strip():
                st.error("Topic is required.")
            else:
                try:
                    client.add_skill_log(
                        sel_skill["id"],
                        {
                            "hoursSpent": hours_spent,
                            "topic": topic.strip(),
                            "notes": log_notes.strip() or None,
                            "loggedDate": log_date.isoformat(),
                        },
                    )
                    st.success("Study session logged!")
                    st.rerun()
                except ApiClientError as err:
                    show_api_error(err)

    try:
        logs = client.list_skill_logs(sel_skill["id"])
        if logs:
            st.markdown("#### Recent Logs")
            for lg in logs[:6]:
                st.caption(f"**{lg['loggedDate']}** • {lg['hoursSpent']}h — {lg['topic']}")
    except ApiClientError as err:
        show_api_error(err)

