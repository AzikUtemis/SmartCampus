[Русский](README.md) | [Қазақша](README.kk.md) | [English](README.en.md)

# SmartCampus

**Hybrid Smart Campus Platform for ENU:** native Android app, React Web Admin & Teacher Portal, and an isolated Python OR-Tools CP-SAT scheduling & workload optimization microservice.

## Live Deployment

- **Web Portal (Admin & Teacher):** https://smart-campus-777.web.app
- **Cloud API Health (Render):** https://smartcampus-scheduler-api.onrender.com/health

> Note: the microservice runs on Render's free tier and wakes up in ~30–50 seconds on the first request. The Web Portal displays a live wake-up indicator while connecting.

## Hybrid Architecture

- **Firebase (Auth, Cloud Firestore, Hosting, App Check, AI Logic):** handles real-time synchronization between Android and Web, atomic room-booking transactions (`bookings` / `room_slots`), role-based security rules (`ADMIN`, `TEACHER`, `STUDENT`), and the AI campus assistant (`gemini-3.5-flash-lite`).
- **Render (FastAPI, OR-Tools CP-SAT, openpyxl):** isolates heavy multi-sheet Excel parsing, faculty credit-norm calculations, two-stage conflict-free CP-SAT timetable generation, and official `.xlsx` report exports.

## Key Modules & Tech Stack

| Module | Purpose | Tech Stack |
| :--- | :--- | :--- |
| `app/` | Interactive campus room map, booking, QR check-in/out, Teacher workspace, AI chat | Kotlin, Jetpack Compose, Material 3, Firebase SDK, CameraX, ML Kit |
| `admin-web/` | Excel import, faculty FTE/credit balancing, CP-SAT solver UI, room catalog, workload acks | React, TypeScript, Vite, Tailwind CSS, Firebase Web SDK (`onSnapshot`) |
| `scheduler-api/` | `.xlsx` parsing/export, credit recalculation, two-stage CP-SAT solver | Python 3.11, FastAPI, Google OR-Tools (CP-SAT), Pydantic, `openpyxl` |

## Local Setup

### 1. Python Microservice (`scheduler-api/`)
```powershell
cd scheduler-api
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
uvicorn main:app --host 127.0.0.1 --port 8000 --reload
```

### 2. Web Portal (`admin-web/`)
```powershell
cd admin-web
cp .env.example .env.local   # Configure Firebase keys & VITE_SCHEDULER_API_URL
npm install
npm run dev
```

### 3. Android App (`app/`)
Open the repository root in Android Studio, add `app/google-services.json`, and run the debug build & unit tests:
```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```
