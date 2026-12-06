# SmartCampus

**Hybrid Smart Campus Platform** combining a native Android mobile app, a React Web Admin & Teacher Portal, and an isolated Python OR-Tools CP-SAT scheduling & workload optimization microservice.

Built for university campus operations (ENU): real-time room booking & floor maps, automated conflict-free timetable generation, academic workload calculation, and an AI campus assistant.

---

## Live Deployment

- **Web Portal (Admin & Teacher):** https://smart-campus-777.web.app
- **Scheduler API Health Check:** https://smartcampus-scheduler-api.onrender.com/health

> Note: The Python microservice runs on Render's free tier and automatically wakes up on the first request (~30–50s cold start). The Web Portal displays a live wake-up indicator while connecting.

---

## Hybrid Architecture

SmartCampus intentionally separates **real-time operational state** from **heavy combinatorial optimization**:

```
+-----------------------+        Real-time Sync        +-------------------------------+
|   Android App         | <--------------------------> |   Firebase                    |
|   Kotlin + Compose    |                              |   - Auth & App Check          |
+-----------------------+                              |   - Cloud Firestore + Rules   |
                                                       |   - Hosting (Web Portal)      |
+-----------------------+        Real-time Sync        |   - Firebase AI Logic         |
|   Web Portal          | <--------------------------> +-------------------------------+
|   React + TypeScript  |
+-----------------------+
            |
            | HTTPS REST (Excel import/export, CP-SAT solve, credit recalculation)
            v
+-----------------------+
|   Scheduler API       |   Render.com (Python 3.11)
|   FastAPI + OR-Tools  |   2-stage CP-SAT solver + openpyxl
+-----------------------+
```

**Why Firebase + Render?**
- **Firebase (Auth, Firestore, Hosting)** handles low-latency real-time synchronization across Android and Web clients, atomic slot-locking transactions (`bookings` / `room_slots`), and role-based security rules (`ADMIN`, `TEACHER`, `STUDENT`).
- **Render (FastAPI + OR-Tools CP-SAT)** isolates CPU/memory-intensive Excel parsing, university credit-norm calculations, `.xlsx` report generation, and constraint-programming timetable optimization outside client devices and serverless timeouts.

---

## Tech Stack

- **Android (`app/`):** Kotlin, Jetpack Compose, Material 3, Firebase Auth, Cloud Firestore, Firebase App Check, Firebase AI Logic (`gemini-3.5-flash-lite` streaming), CameraX + ML Kit QR Check-In/Check-Out.
- **Web Portal (`admin-web/`):** React 19, TypeScript, Vite, Tailwind CSS, Firebase Web SDK (`onSnapshot` real-time sync), Lucide Icons.
- **Optimization Microservice (`scheduler-api/`):** Python 3.11, FastAPI, Google OR-Tools (CP-SAT 2-stage solver), Pydantic, `openpyxl`.
- **Infrastructure & Security:** Firebase Hosting, Render Blueprint (`render.yaml`), Firestore Security Rules (`firestore.rules`).

---

## Key Features

1. **Real-Time Interactive Campus Map & Booking (Android)**
   - Live floor plans across 3 buildings (`MAIN`, `FIT`, `LIBRARY`) synced with Firestore `rooms` and `permanent_schedules`.
   - Distinct room states: **Free**, **Personal Booking**, **Open Booking (Ашық бронь)**, **Scheduled Class**, and **Under Maintenance** (`isActive == false`).
   - Atomic Firestore transactions enforcing hourly slot locks, student weekly quotas, teacher 1–3 hour limits, and QR door check-in/check-out.

2. **Conflict-Free Timetable Generation (OR-Tools CP-SAT)**
   - Parses multi-sheet department Excel workbooks (`openpyxl`) into staff, workload items, and weekly sessions.
   - 2-stage CP-SAT decomposition: minimizes teacher/student schedule gaps first, then assigns optimal rooms (matching capacity, computer labs, and minimizing building switches).
   - Publishes semester timetables directly to Firestore `permanent_schedules`.

3. **Teacher Portal & Workload Acknowledgment (Web + Android)**
   - Email-based invite activation (`teacher_invites/{email}`) upgrades accounts safely to `TEACHER` under Firestore security rules.
   - Teachers view personal schedules, credit breakdowns, and submit acknowledgments (`CONFIRMED` / `CHANGE_REQUESTED`) with live `onSnapshot` updates in the Admin Portal and a "Mark Resolved" (`RESOLVED`) workflow for department staff.

4. **Privacy-Safe Campus AI Assistant (Android)**
   - Deterministic room search engine checks live `bookings`, `permanent_schedules`, and `isActive` status before formatting compact, PII-free context for Gemini streaming responses with deep-link room cards.

---

## Repository Structure

```
SmartCampus/
├── app/                # Native Android application (Kotlin + Jetpack Compose)
├── admin-web/          # React + TypeScript Admin & Teacher Web Portal
├── scheduler-api/      # FastAPI + OR-Tools CP-SAT microservice & Excel engine
├── firestore.rules     # Role-based Firestore security rules & booking invariants
├── firebase.json       # Firebase Hosting & Firestore configuration
└── render.yaml         # Render.com deployment blueprint for scheduler-api
```

---

## Local Development

### 1. Scheduler API (`scheduler-api/`)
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
cp .env.example .env.local   # Add Firebase config & VITE_SCHEDULER_API_URL
npm install
npm run dev
```

### 3. Android App (`app/`)
Open the root directory in Android Studio, add `app/google-services.json`, and run on an Android device or emulator (`.\gradlew.bat assembleDebug testDebugUnitTest`).
