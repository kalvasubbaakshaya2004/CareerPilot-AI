import pandas as pd
import plotly.express as px
import streamlit as st

from components.ui_helpers import apply_custom_css, get_client, render_sidebar_status, show_api_error
from services.api_client import ApiClientError

st.set_page_config(
    page_title="CareerPilot AI – Personal Career Manager",
    page_icon="🧭",
    layout="wide",
)

apply_custom_css()
client = get_client()
render_sidebar_status(client)

st.title("CareerPilot AI – Personal Career Manager")
st.caption("Track applications, optimize resumes with AI, practice interviews, grow skills, and plan your daily job prep.")

try:
    overview = client.get_dashboard()
except ApiClientError as err:
    show_api_error(err)
    st.info("Once the Spring Boot backend and MySQL are running, refresh this dashboard to view your live career metrics.")
    st.stop()

job_stats = overview.get("jobStats", {})
ai_status = overview.get("aiStatus", {})

if ai_status.get("configured"):
    fallbacks = ai_status.get("fallbackProviders") or []
    fallback_suffix = f" | Fallbacks: {', '.join(f.upper() for f in fallbacks)}" if fallbacks else ""
    st.success(f"GenAI Ready — Provider: **{ai_status.get('provider', '').upper()}** | Model: `{ai_status.get('model')}`{fallback_suffix}")
else:
    st.warning(
        f"GenAI API Key Not Configured (Primary provider: `{ai_status.get('provider')}`). "
        "Add `GROQ_API_KEY`, `OPENROUTER_API_KEY`, or `GEMINI_API_KEY` (free tier) to `.env` and restart the backend to enable AI features."
    )

col1, col2, col3, col4, col5, col6 = st.columns(6)
col1.metric("Total Jobs", job_stats.get("total", 0))
col2.metric("Active Pipeline", job_stats.get("activeApplications", 0))
col3.metric("Interviews", job_stats.get("interviews", 0))
col4.metric("Avg ATS Score", f"{overview.get('averageAtsScore', 0)}/100")
col5.metric("Learning Hours", f"{overview.get('totalLearningHours', 0)}h")
col6.metric(
    "Today's Tasks",
    f"{overview.get('todayCompletedCount', 0)}/{overview.get('todayTaskCount', 0)}",
)

st.divider()

left_col, right_col = st.columns([3, 2])

with left_col:
    st.subheader("Application Pipeline")
    by_status = job_stats.get("byStatus", {})
    if any(by_status.values()):
        df_status = pd.DataFrame(
            [{"Status": k, "Applications": v} for k, v in by_status.items()]
        )
        fig = px.bar(
            df_status,
            x="Status",
            y="Applications",
            color="Status",
            text="Applications",
        )
        fig.update_layout(showlegend=False, height=340, margin=dict(t=20, b=20, l=20, r=20))
        st.plotly_chart(fig, use_container_width=True)
    else:
        st.info("No job applications tracked yet. Open **Job Applications** in the sidebar to add your first one.")

with right_col:
    st.subheader("Upcoming Deadlines (Next 14 Days)")
    deadlines = overview.get("upcomingDeadlines", [])
    if deadlines:
        df_deadlines = pd.DataFrame(
            [
                {
                    "Company": d.get("company"),
                    "Role": d.get("roleTitle"),
                    "Status": d.get("status"),
                    "Deadline": d.get("deadlineDate"),
                }
                for d in deadlines
            ]
        )
        st.dataframe(df_deadlines, use_container_width=True, hide_index=True)
    else:
        st.info("No upcoming application deadlines in the next 14 days.")

st.divider()
st.subheader("Workspace Summary")
c1, c2, c3 = st.columns(3)
c1.info(f"**Resumes Stored:** {overview.get('resumeCount', 0)}  \n**JD Comparisons:** {overview.get('comparisonCount', 0)}")
c2.info(f"**Interview Sessions:** {overview.get('interviewSessionCount', 0)}  \nPractice technical & behavioral questions.")
c3.info(f"**Tracked Skills:** {overview.get('skillCount', 0)}  \nKeep logging daily learning hours!")

