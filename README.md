[Русский](README.md) | [Қазақша](README.kk.md) | [English](README.en.md)

# SmartCampus

**Гибридная платформа умного кампуса ЕНУ:** нативное Android-приложение, веб-портал методиста и преподавателя, а также изолированный Python-микросервис оптимизации расписания и педнагрузки.

## Живой деплой

- **Веб-портал (Admin & Teacher):** https://smart-campus-777.web.app
- **Cloud API Health (Render):** https://smartcampus-scheduler-api.onrender.com/health

> Примечание: микросервис работает на бесплатном тарифе Render и просыпается за ~30–50 секунд при первом запросе. В веб-портале отображается индикатор пробуждения.

## Гибридная архитектура

- **Firebase (Auth, Cloud Firestore, Hosting, App Check, AI Logic):** обеспечивает real-time синхронизацию между Android и Web, атомарные транзакции бронирования аудиторий (`bookings` / `room_slots`), ролевую модель безопасности (`ADMIN`, `TEACHER`, `STUDENT`) и AI-ассистента (`gemini-3.5-flash-lite`).
- **Render (FastAPI, OR-Tools CP-SAT, openpyxl):** изолирует тяжёлый разбор Excel-книг кафедры, расчёт кредитной нагрузки ППС, двухэтапное бесконфликтное составление расписания (CP-SAT) и экспорт официальных `.xlsx` отчётов.

## Ключевые модули и стек

| Модуль | Назначение | Стек технологий |
| :--- | :--- | :--- |
| `app/` | Интерактивная карта аудиторий, бронирование, QR check-in/out, кабинет ППС, AI-чат | Kotlin, Jetpack Compose, Material 3, Firebase SDK, CameraX, ML Kit |
| `admin-web/` | Импорт Excel, расчёт ставок ППС, запуск CP-SAT, управление аудиториями и согласованием нагрузки | React, TypeScript, Vite, Tailwind CSS, Firebase Web SDK (`onSnapshot`) |
| `scheduler-api/` | Парсинг/экспорт `.xlsx`, пересчёт кредитов, двухэтапный CP-SAT солвер | Python 3.11, FastAPI, Google OR-Tools (CP-SAT), Pydantic, `openpyxl` |

## Локальный запуск

### 1. Python-микросервис (`scheduler-api/`)
```powershell
cd scheduler-api
python -m venv .venv
.\.venv\Scripts\Activate.ps1
pip install -r requirements.txt
uvicorn main:app --host 127.0.0.1 --port 8000 --reload
```

### 2. Веб-портал (`admin-web/`)
```powershell
cd admin-web
cp .env.example .env.local   # Укажите ключи Firebase и VITE_SCHEDULER_API_URL
npm install
npm run dev
```

### 3. Android-приложение (`app/`)
Откройте корень проекта в Android Studio, добавьте `app/google-services.json` и запустите сборку и тесты:
```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```
