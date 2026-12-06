[Русский](README.md) | [Қазақша](README.kk.md) | [English](README.en.md)

# SmartCampus

**ЕҰУ ақылды кампусының гибридті платформасы:** нативті Android-қосымша, әдіскер мен оқытушының веб-порталы және кесте мен оқу жүктемесін оңтайландыратын оқшауланған Python-микросервис.

## Тікелей деплой (Live)

- **Веб-портал (Admin & Teacher):** https://smart-campus-777.web.app
- **Cloud API Health (Render):** https://smartcampus-scheduler-api.onrender.com/health

> Ескертпе: микросервис Render тегін тарифінде жұмыс істейді және алғашқы сұраныста ~30–50 секунд ішінде оянады. Веб-порталда ояту индикаторы көрсетіледі.

## Гибридті архитектура

- **Firebase (Auth, Cloud Firestore, Hosting, App Check, AI Logic):** Android және Web арасындағы real-time синхрондауды, аудиторияларды брондаудың атомарлы транзакцияларын (`bookings` / `room_slots`), рөлдік қауіпсіздік ережелерін (`ADMIN`, `TEACHER`, `STUDENT`) және AI-ассистентті (`gemini-3.5-flash-lite`) қамтамасыз етеді.
- **Render (FastAPI, OR-Tools CP-SAT, openpyxl):** кафедраның Excel кітаптарын талдауды, ПОҚ кредиттік жүктемесін есептеуді, екі кезеңді қақтығыссыз кесте құруды (CP-SAT) және ресми `.xlsx` есептерін экспорттауды оқшаулайды.

## Негізгі модульдер мен стек

| Модуль | Мақсаты | Технологиялар стегі |
| :--- | :--- | :--- |
| `app/` | Аудиториялардың интерактивті картасы, брондау, QR check-in/out, ПОҚ кабинеті, AI-чат | Kotlin, Jetpack Compose, Material 3, Firebase SDK, CameraX, ML Kit |
| `admin-web/` | Excel импорты, ПОҚ мөлшерлемесін есептеу, CP-SAT іске қосу, аудиториялар мен жүктемені келісу | React, TypeScript, Vite, Tailwind CSS, Firebase Web SDK (`onSnapshot`) |
| `scheduler-api/` | `.xlsx` парсингі/экспорты, кредиттерді қайта есептеу, екі кезеңді CP-SAT шешушісі | Python 3.11, FastAPI, Google OR-Tools (CP-SAT), Pydantic, `openpyxl` |

## Жергілікті іске қосу (Local Setup)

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
cp .env.example .env.local   # Firebase кілттері мен VITE_SCHEDULER_API_URL көрсетіңіз
npm install
npm run dev
```

### 3. Android-қосымша (`app/`)
Жобаның түбірлік қалтасын Android Studio-да ашып, `app/google-services.json` файлын қосыңыз, содан кейін жинақтау мен тесттерді іске қосыңыз:
```powershell
.\gradlew.bat assembleDebug testDebugUnitTest
```
