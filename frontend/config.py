import os
from pathlib import Path
from dotenv import load_dotenv

ROOT_ENV = Path(__file__).resolve().parent.parent / ".env"
if ROOT_ENV.exists():
    load_dotenv(ROOT_ENV)
else:
    load_dotenv()

BACKEND_URL = os.getenv("BACKEND_URL", "http://localhost:8080").rstrip("/")
REQUEST_TIMEOUT = int(os.getenv("API_TIMEOUT_SECONDS", "50"))
AI_REQUEST_TIMEOUT = int(os.getenv("AI_TIMEOUT_SECONDS", "150"))



