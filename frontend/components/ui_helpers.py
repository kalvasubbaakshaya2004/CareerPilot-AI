import streamlit as st
from services.api_client import ApiClientError, CareerPilotClient


def apply_custom_css() -> None:
    st.markdown(
        """
        <style>
        .block-container {
            padding-top: 1.5rem;
            padding-bottom: 2rem;
        }
        .pill {
            display: inline-block;
            padding: 0.2rem 0.6rem;
            margin: 0.15rem 0.2rem 0.15rem 0;
            border-radius: 999px;
            font-size: 0.8rem;
            font-weight: 600;
            background-color: #eef2ff;
            color: #3730a3;
            border: 1px solid #c7d2fe;
        }
        .pill-green {
            background-color: #ecfdf5;
            color: #065f46;
            border-color: #a7f3d0;
        }
        .pill-red {
            background-color: #fef2f2;
            color: #991b1b;
            border-color: #fecaca;
        }
        .pill-amber {
            background-color: #fffbeb;
            color: #92400e;
            border-color: #fde68a;
        }
        </style>
        """,
        unsafe_allow_html=True,
    )


def render_pills(items: list[str], variant: str = "default") -> None:
    if not items:
        st.caption("None")
        return
    cls = {
        "green": "pill pill-green",
        "red": "pill pill-red",
        "amber": "pill pill-amber",
    }.get(variant, "pill")
    html = "".join(f'<span class="{cls}">{item}</span>' for item in items)
    st.markdown(html, unsafe_allow_html=True)


def show_api_error(err: ApiClientError) -> None:
    st.error(err.message)
    if err.field_errors:
        for field, msg in err.field_errors.items():
            st.warning(f"**{field}**: {msg}")


def get_client() -> CareerPilotClient:
    return CareerPilotClient()


def render_sidebar_status(client: CareerPilotClient) -> None:
    with st.sidebar:
        st.markdown("### CareerPilot AI")
        st.caption("Personal Career Manager")
        try:
            health = client.health()
            if health and health.get("status") == "UP":
                st.success("Backend API: Connected")
            else:
                st.warning("Backend API: Degraded")
        except ApiClientError:
            st.error("Backend API: Offline")
            st.caption("Start Spring Boot via `scripts/start-backend.ps1`.")

