# System Zarządzania i Automatyzacji Przetargów (Tender Management Portal)

Zintegrowana platforma webowa do automatycznego monitorowania ogłoszeń przetargowych z zewnętrznych źródeł API (GET/POST) oraz stron internetowych (Web Scraper), wielokryterialnej oceny punktowej (*Scoring*), analizy przetargów i audytu jakości danych przez **AI (Gemini / OpenAI / Anthropic / OpenAI-Compatible)**, śledzenia zmian i terminów w obserwowanych postępowaniach, współpracy w grupach użytkowników, harmonogramowania zadań (*Cron*) oraz eksportu i wysyłki raportów Excel (`.xlsx`).

---

## 1. Główne Funkcjonalności

* **Agnostyczny silnik źródeł danych (0% hardkodowania portali):**
  * Obsługa **API GET**, **API POST** (edytor JSON z walidacją i formatowaniem) oraz **Web Scrapera** (BeautifulSoup4 + własne selektory CSS, z obsługą HTTP 429).
  * **Dynamiczne zmienne daty** w URL i payloadzie (np. `{TODAY}`, `{YESTERDAY}`, `{TODAY-1D_START}`, `{TODAY_END}`, `{TODAY-7D_COMPACT}`), automatycznie rozwiązywane w strefie `Europe/Warsaw`.
  * **Szablon linku (`linkTemplate`)** budujący klikalne adresy na podstawie pól JSON (np. `{objectId}`, `{tenderId}`, `{id}`) oraz opcjonalny **szablon szczegółów po ID (`detailUrlTemplate`)** do bezpośredniego sprawdzania aktualizacji pojedynczego przetargu.
  * Testowanie połączenia bez zapisu do bazy (diagnostyka HTTP z eksportem do Markdown) oraz notatki robocze przypisane do endpointów.
  * Opcja **„Przerwij przy błędzie endpointu”** w Wyszukiwarce i profilach Automatyzacji — przy awarii dowolnego źródła nie zapisuje częściowych wyników i nie tworzy pustego raportu.
* **Scoring wielokategorialny, zapytania logiczne i Keyword Highlighter:**
  * Własne wagi punktowe (`1–100 pkt`), wykluczenia o najwyższym priorytecie, obsługa wieloznaczników (`*` / wildcard), tryby dopasowania `OR` / `AND` per kategoria oraz **złożone zapytania logiczne kategorii** z nawiasami (np. `(IT;OR OR Chmura;OR) AND Bezpieczeństwo;AND`).
  * Konfigurowalne **kolory kategorii** i kontrast tekstu wykorzystywane przez **Keyword Highlighter** (kolorowe podświetlanie trafień i legenda w szczegółach przetargów).
* **Moduł AI — Integracje AI i Analiza AI:**
  * Obsługa dostawców **Google Gemini**, **OpenAI**, **Anthropic (Claude)** oraz dowolnego API **OpenAI-Compatible** (np. Ollama, vLLM, OpenRouter), z testowaniem połączenia, pobieraniem listy modeli i maskowaniem kluczy API.
  * Zakładka **Analiza AI** z dwoma trybami: **Analiza przetargów** (`TENDER_ANALYSIS`) oraz **Audyt jakości endpointów** (`ENDPOINT_AUDIT`), gotowymi presetami, estymacją tokenów przed uruchomieniem i twardą walidacją anty-halucynacyjną po `tender_id`.
  * Hybrydowe dodawanie wskazanych przetargów do Obserwowanych (opcjonalny *auto-observe* dla rekomendacji `HIGH` + ręczne zatwierdzanie z listy).
  * Szczegółowe raportowanie zużycia tokenów (**Wejście**, **Wyjście**, **Myślenie/Reasoning**, **Cache**, **Razem**), twarde **limity zużycia AI** egzekwowane na backendzie (`HTTP 429` — dzienny limit analiz i miesięczny limit tokenów per użytkownik oraz miesięczny limit tokenów per konfiguracja AI), historia analiz oraz **eksport wyniku do Markdown (`.md`)**.
* **Moduł „Obserwowane” (dwuetapowe śledzenie zmian i terminów):**
  * Dedykowana zakładka z licznikiem na żywo w pasku bocznym dla postępowań oznaczonych jako `INTERESTED`.
  * Odliczanie czasu do terminu składania ofert **w godzinach** z możliwością ręcznej korekty daty i szybkim linkiem.
  * Niezawodna detekcja aktualizacji: bezpośrednie odpytywanie po `detailUrlTemplate`, fallback z rozszerzonym oknem czasowym do 30 dni, cykliczny harmonogram sprawdzania aktywnych obserwowanych (z buforem 24h po terminie), ręczne sprawdzanie pojedynczego przetargu oraz **wizualne porównanie wersji (Diff „Przed / Po”)**.
  * Tworzenie gotowych raportów w zakładce **Raporty** z wybranych oryginałów i aktualizacji.
* **Izolacja przestrzeni roboczej, Grupy i Przesyłanie (Sharing):**
  * Deduplikowany katalog przetargów (`tenders`) połączony z niezależną przestrzenią roboczą każdego użytkownika (`user_tenders` — własne statusy, punktacja, nieprzeczytane aktualizacje), prywatnymi profilami automatyzacji, historią analiz AI oraz własną numeracją raportów (`#1`, `#2`, ...).
  * Hierarchia **grup i podgrup** oraz zakładka **Przesłane** umożliwiająca udostępnianie przetargów i raportów (z notatką) członkom wspólnej grupy/podgrupy, z deduplikacją, licznikami nieprzeczytanych i per-user przełącznikami powiadomień.
* **Automatyzacja, Powiadomienia, Statystyki i Raporty Excel:**
  * Wieloprofilowy harmonogram **CRON** (wybrane dni/godziny lub interwały minutowe), obsługa wielu kont **SMTP** (bez zwracania haseł w `GET`) oraz dzwonek powiadomień o uruchomieniach automatyzacji i przesłanych elementach.
  * Eksport wybranych pobrań do datowanego pliku `.xlsx` (OpenPyXL: klikalne hiperłącza, źródło endpointu, oczyszczone szczegóły, autofiltr i zamrożony nagłówek) oraz ręczna lub automatyczna wysyłka e-mail.
  * Zakładka **Statystyki** z filtrami zakresu dat, KPI oraz wykresami statusów, przedziałów punktowych, osi czasu i trafień kategorii/endpointów.
* **Backendowy RBAC, Backup JSON i Motyw UI:**
  * Autoryzacja **JWT** i przechowywany w PostgreSQL system ról i uprawnień (**RBAC** per rola) z 3 przełącznikami na zasób (**Używanie**, **Podgląd zakładki**, **Zarządzanie**) + widocznością globalną (*Wszystkie widoczne*) lub przypisywaniem konkretnych zasobów (**Endpointy**, **Słowa kluczowe**, **SMTP**, **Integracje AI**) do ról.
  * **Backup JSON** (eksport i import w trybie `MERGE` lub `REPLACE` z przemapowaniem ID) oraz przełącznik motywu **jasny / ciemny**.

---

## 2. Architektura i Struktura Projektu

System składa się z 4 współpracujących kontenerów uruchamianych przez **Docker Compose**:

* **`frontend`** (`port 5173 -> 80`) – aplikacja kliencka SPA (React 19 + Vite 8 + Tailwind CSS 4 + Lucide + Axios) serwowana przez Nginx.
* **`java-backend`** (`port 8080`) – główny serwer aplikacyjny REST API (Java 21 + Spring Boot 4.1 + Spring Security JWT + Hibernate JPA + Flyway `V1–V2`).
* **`ingestion-worker`** (`port 8000`) – mikroserwis Python (FastAPI + BeautifulSoup4 + Pandas + OpenPyXL + Requests) realizujący Web Scraping HTML, generowanie arkuszy `.xlsx`, wysyłkę SMTP oraz wywołania dostawców LLM dla modułu Analiza AI. Wszystkie endpointy workera są chronione nagłówkiem `X-API-KEY`.
* **`postgres`** (`port 5432`) – relacyjna baza danych PostgreSQL 16 (17 tabel domenowych: role i granty RBAC, użytkownicy, grupy, przetargi i ich aktualizacje, `user_tenders`, `shared_tenders`, endpointy, kategorie słów kluczowych, konta SMTP, konfiguracje i analizy AI, profile automatyzacji, raporty i powiadomienia).

### Struktura repozytorium

```text
przetargi-app/
├── docker-compose.yml
├── backend/java-backend/
│   └── src/
│       ├── main/java/com/przetargi/java_backend/
│       │   ├── config/          # Spring Security, JWT, GlobalExceptionHandler, DataInitializer
│       │   ├── controller/      # Kontrolery REST (Auth, Endpoints, Keywords, Search, Tenders, Automation, AI Config/Analysis, Groups, Shares, Users, Roles/Permissions, Backup)
│       │   ├── dto/             # Rekordy i klasy DTO żądań/odpowiedzi
│       │   ├── entity/          # 17 encji JPA oraz enumy domenowe
│       │   ├── exception/       # Wyjątki domenowe (np. AiUsageLimitExceededException -> HTTP 429)
│       │   ├── repository/      # Repozytoria Spring Data JPA i UserTenderSpecifications
│       │   └── service/         # Serwisy domenowe (scoring, zapytania kategorii, daty, źródła, aktualizacje obserwowanych, raporty/SMTP, AI, RBAC, grupy, przesyłanie, backup)
│       ├── main/resources/db/migration/
│       │   ├── V1__init_schema.sql      # Skonsolidowany pełny schemat bazy + role systemowe
│       │   └── V2__cleanup_legacy.sql   # Sprzątanie historycznych kolumn/tabel przy baseline
│       └── test/java/com/przetargi/java_backend/service/  # Testy jednostkowe JUnit 5 / Mockito
├── frontend/src/
│   ├── api.js                   # Klient Axios z interceptorami JWT i obsługą wymuszonego wylogowania
│   ├── rolesStore.js            # Store uprawnień RBAC synchronizowany z /api/permissions/me
│   ├── services/                # Moduły API (ai, aiAnalysis, automation, endpoints, groups, keywords, roles, shares, tenders, users)
│   ├── hooks/                   # Custom hooki (useUserPermissions, useSort, usePagination, usePolling, useConfirmDialog, useTheme)
│   └── components/              # Widoki główne i podkomponenty (ai/, analytics/, automation/, common/, endpoints/, groups/, keywords/, observed/, reports/, tenders/, users/)
└── ingestion-worker/
    ├── main.py                  # FastAPI + globalna weryfikacja X-API-KEY (/scrape, /excel/export, /excel/email, /api/internal/ai/analyze)
    ├── models.py                # Schematy Pydantic
    ├── scraper.py               # Pobieranie HTML i parsowanie BS4 / Pandas
    ├── excel_export.py          # Generowanie i stylowanie arkuszy .xlsx (bezpośrednio OpenPyXL)
    ├── email_sender.py          # Wysyłka załączników Excel przez SMTP
    ├── ai_analyzer.py           # Integracja z Gemini / OpenAI / Anthropic / OpenAI-Compatible + statystyki endpointów i tokenów
    └── Dockerfile
```

---

## 3. Zmienne Środowiskowe

Konfiguracja środowiskowa przekazywana jest w pliku `docker-compose.yml` oraz `backend/java-backend/src/main/resources/application.properties`:

### Kontener Bazy Danych (`postgres`)
| Zmienna | Wartość domyślna | Opis |
| :--- | :--- | :--- |
| `POSTGRES_DB` | `tender_db` | Nazwa bazy danych tworzonej przy starcie kontenera |
| `POSTGRES_USER` | `tender_user` | Nazwa użytkownika bazy danych |
| `POSTGRES_PASSWORD` | `secretpassword` | Hasło użytkownika bazy danych |

### Kontener Workera Python (`ingestion-worker`)
| Zmienna | Wartość domyślna | Opis |
| :--- | :--- | :--- |
| `INTERNAL_API_KEY` | `super_tajny_klucz_python_ingestion_2026` | Wspólny klucz weryfikowany w nagłówku `X-API-KEY` na wszystkich endpointach workera |

### Kontener Backendu (`java-backend`)
| Zmienna | Wartość domyślna | Opis |
| :--- | :--- | :--- |
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://postgres:5432/tender_db` | Adres połączenia JDBC z bazą PostgreSQL w sieci Docker |
| `SPRING_DATASOURCE_USERNAME` | `tender_user` | Login do bazy danych |
| `SPRING_DATASOURCE_PASSWORD` | `secretpassword` | Hasło do bazy danych |
| `SCRAPER_SERVICE_URL` | `http://ingestion-worker:8000` | Wewnętrzny adres URL mikroserwisu Python (mapowany na `app.worker.url`) |
| `INTERNAL_API_KEY` | `super_tajny_klucz_python_ingestion_2026` | Klucz wysyłany w nagłówku `X-API-KEY` przy wszystkich wywołaniach `ingestion-worker` |
| `JWT_SECRET` | *(wartość domyślna w `application.properties`)* | Klucz tajny HMAC-SHA256 (min. 32 znaki) do podpisywania tokenów JWT |
| `APP_JWT_EXPIRATION_MS` | `86400000` *(24h)* | Czas ważności tokenu autoryzacyjnego JWT w milisekundach |

---

## 4. Dane Dostępowe do Konta Administracyjnego

Podczas pierwszego uruchomienia systemu komponent `DataInitializer` automatycznie tworzy domyślne konto administratora (baza startuje bez predefiniowanych przetargów ani źródeł, z dwiema rolami systemowymi: `Administrator` i `Użytkownik`):

* **Adres aplikacji:** `http://localhost:5173`
* **Login:** `admin`
* **Hasło:** `admin123`
* **Rola:** `ROLE_ADMIN` / rola systemowa **Administrator** (pełny dostęp do wszystkich zakładek, zarządzania użytkownikami, rolami, grupami oraz Backupem JSON)

---

## 5. Instrukcja Uruchomienia Testowego

### Wymagania wstępne
* Zainstalowany i uruchomiony **Docker Desktop** (z obsługą `docker compose`).
* Wolne porty lokalne: `5173` (Frontend), `8080` (Backend Java), `8000` (Worker Python), `5432` (PostgreSQL).

### Krok 1: Uruchomienie środowiska
W głównym katalogu repozytorium wykonaj w terminalu:

```bash
docker compose up --build -d
```

*(Opcjonalnie: aby całkowicie wyczyścić wolumen bazy danych i wystartować od zera, wykonaj `docker compose down -v`, a następnie `docker compose up --build -d`.)*

### Krok 2: Weryfikacja stanu kontenerów
Sprawdź, czy wszystkie 4 serwisy mają status `Up` / `Running`:

```bash
docker compose ps
```

### Krok 3: Scenariusz testowy w przeglądarce
1. Otwórz **`http://localhost:5173`** i zaloguj się na konto **`admin`** / **`admin123`**.
2. **Endpointy** – dodaj źródło danych (lub zaimportuj gotową konfigurację przyciskiem **Backup JSON** w górnym pasku), np.:
   * **Nazwa:** `e-Zamówienia BZP`
   * **URL:** `https://ezamowienia.gov.pl/mo-board/api/v1/notice?NoticeType=ContractNotice&PublicationDateFrom={TODAY-1D_START}&PublicationDateTo={TODAY_END}&PageSize=50`
   * **Tryb:** `API GET`
   * **Szablon linku:** `https://ezamowienia.gov.pl/mo-client-board/bzp/notice-details/id/{objectId}`
   * *(Opcjonalnie)* **Szablon URL aktualizacji po ID:** np. `https://ezamowienia.gov.pl/mo-board/api/v1/notice?TenderId={externalId}`
   * Kliknij **Testuj**, aby zweryfikować połączenie i podejrzeć wywołany adres po podstawieniu zmiennych daty.
3. **Słowa kluczowe** – utwórz kategorię (np. `IT`), wybierz kolor podświetlenia i dodaj słowa kluczowe (np. `oprogramowanie*, serwer*, chmur*, szkolenie`). Kliknij na poszczególne słowa, aby ustawić wagę (`1–100 pkt`), wildcard (`*`) lub wykluczenie.
4. **Wyszukiwarka** – zaznacz endpointy i kategorie (lub przełącz na tryb **Zapytanie tekstowe** z `OR`/`AND` i nawiasami), opcjonalnie włącz **Przerwij przy błędzie endpointu** i uruchom pobieranie. System zapisze wyłącznie ogłoszenia z wynikiem `> 0 pkt` i utworzy raport.
5. **Przetargi i Obserwowane** – otwórz przetarg, aby zobaczyć podświetlone słowa kluczowe i klikalny link. Zmień status z `NEW` na `INTERESTED`, przejdź do **Obserwowanych** i przetestuj licznik godzin do terminu, sprawdzanie aktualizacji (zbiorcze lub dla pojedynczego przetargu), porównanie wersji (**Diff**) oraz tworzenie raportu z wybranych kart.
6. **Integracje AI i Analiza AI** – w zakładce **Integracje AI** dodaj klucz API (np. Gemini / OpenAI / Anthropic / OpenAI-Compatible), pobierz dostępne modele i opcjonalnie ustaw miesięczny limit tokenów. Następnie wejdź w **Analiza AI**, wybierz raport i preset (*Analiza przetargów* lub *Audyt endpointów*), uruchom analizę, sprawdź rozbicie zużycia tokenów, dodaj wskazane przetargi do Obserwowanych i wyeksportuj wynik do pliku `.md`.
7. **Automatyzacja, SMTP i Raporty** – w zakładce **SMTP** dodaj serwer pocztowy, w **Automatyzacji** skonfiguruj profil CRON, a w **Raportach** pobierz plik `.xlsx`, wyślij raport e-mailem lub udostępnij go członkom grupy.
8. **Użytkownicy, Role i Grupy** – utwórz dodatkowego użytkownika i własną rolę z wybraną matrycą uprawnień (`Używanie` / `Podgląd` / `Zarządzanie`), przypisz konkretne zasoby przyciskiem **Dostęp**, dodaj użytkowników do wspólnej **Grupy** i przetestuj przesyłanie przetargów/raportów oraz izolację przestrzeni roboczej.

---

## 6. Testy Jednostkowe, Lint i Lokalny Build

### Backend (Java 21 / Maven)
```bash
cd backend/java-backend
./mvnw clean compile test-compile
./mvnw test "-Dtest=*ServiceTest"
```
*(Na Windows PowerShell użyj `.\mvnw.cmd` zamiast `./mvnw`.)*

### Frontend (React 19 / Vite 8 / ESLint)
```bash
cd frontend
npm install
npm run lint
npm run build
```

### Worker Python (`ingestion-worker`)
```bash
python -m py_compile ingestion-worker/main.py ingestion-worker/models.py ingestion-worker/scraper.py ingestion-worker/excel_export.py ingestion-worker/email_sender.py ingestion-worker/ai_analyzer.py
```
