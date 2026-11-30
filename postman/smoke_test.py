"""Prueba de humo del backend local (equivalente a ejecutar la colección de Postman)."""
import json
import uuid
import urllib.error
import urllib.request

BASE = "http://localhost:8080/api/v1"
TERMS = "00000000-0000-4000-8000-000000000080"
PRIVACY = "00000000-0000-4000-8000-000000000090"
PASSWORD = "DemoPass2026!"

token = None
checked = []


def call(method, path, body=None, auth=True, idempotency=False):
    headers = {"Content-Type": "application/json"}
    if token and auth:
        headers["Authorization"] = "Bearer " + token
    if idempotency:
        headers["Idempotency-Key"] = str(uuid.uuid4())
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(BASE + path, data=data, headers=headers, method=method)
    try:
        with urllib.request.urlopen(req, timeout=30) as resp:
            return resp.status, json.loads(resp.read().decode() or "{}")
    except urllib.error.HTTPError as e:
        return e.code, json.loads(e.read().decode() or "{}")


def check(label, status, expected=200, body=None):
    ok = status == expected
    checked.append((label, status, ok))
    print(f"{'OK ' if ok else 'FAIL'} {label}: {status}")
    if not ok:
        print("   ", json.dumps(body, ensure_ascii=False)[:500])
    return ok


def quiz_answers(total, correct):
    out = []
    for i in range(total):
        expected = "a" if i % 2 == 0 else "b"
        value = expected if i < correct else ("b" if expected == "a" else "a")
        out.append({"type": "QUIZ_CHOICE", "itemId": f"q{i}", "optionId": value})
    return out


s, b = call("GET", "/app/rules", auth=False)
check("GET /app/rules", s)
s, b = call("GET", "/legal/documents/current?type=TERMS", auth=False)
check("GET /legal/documents/current", s)

email = f"smoke-{uuid.uuid4()}@ejemplo.com"
s, b = call("POST", "/auth/register", auth=False, body={
    "name": "Smoke Test", "email": email, "age": 20, "password": PASSWORD,
    "legal": {"termsVersionId": TERMS, "termsAccepted": True,
              "privacyNoticeVersionId": PRIVACY, "privacyNoticeAcknowledged": True,
              "optionalConsents": []},
})
check("POST /auth/register", s, 201)
s, b = call("POST", "/auth/login", auth=False, body={"email": email, "password": PASSWORD})
check("POST /auth/login", s)
token = b.get("accessToken")

s, b = call("GET", "/home")
check("GET /home", s)
s, levels = call("GET", "/levels")
check("GET /levels", s)
level_id = levels["items"][0]["id"]
s, detail = call("GET", f"/levels/{level_id}")
check("GET /levels/{id}", s)
lesson_ids = [l["id"] for l in detail["lessons"][:4]]
s, b = call("GET", f"/lessons/{lesson_ids[0]}")
check("GET /lessons/{id}", s)

for i, lesson_id in enumerate(lesson_ids, 1):
    s, session = call("POST", f"/lessons/{lesson_id}/assessment-session", idempotency=True)
    check(f"Lección {i}: preparar", s, 201)
    s, res = call("POST", "/evaluations/submit", idempotency=True, body={
        "assessmentToken": session["assessmentToken"], "answers": quiz_answers(5, 4),
    })
    check(f"Lección {i}: enviar 4/5", s)
    if not res.get("passed"):
        print("   no aprobó:", res)

s, session = call("POST", f"/levels/{level_id}/challenge-session", idempotency=True)
check("Desafío: preparar", s, 201)
s, res = call("POST", "/evaluations/submit", idempotency=True, body={
    "assessmentToken": session["assessmentToken"], "answers": quiz_answers(8, 6),
})
check("Desafío: enviar 6/8", s)
check("Desafío aprobado", 200 if res.get("passed") else 500)

s, b = call("GET", "/evaluations/attempts")
check("GET /evaluations/attempts", s)
s, b = call("GET", "/games/options")
check("GET /games/options", s)
s, game = call("POST", "/games/sessions", idempotency=True, body={"gameType": "QUIZ", "mode": "GENERAL"})
check("POST /games/sessions", s, 201)
for item in quiz_answers(5, 4):
    s, b = call("POST", f"/games/sessions/{game['id']}/actions", idempotency=True, body={"action": item})
    check(f"acción {item['itemId']}", s)
s, b = call("GET", f"/games/sessions/{game['id']}")
check("GET /games/sessions/{id} completada", 200 if b.get("status") == "COMPLETED" else 500)
s, b = call("GET", "/users/me/energy")
check("GET /users/me/energy", s)
s, b = call("GET", "/users/me/xp/events")
check("GET /users/me/xp/events", s)
s, b = call("GET", "/badges")
check("GET /badges", s)
s, b = call("GET", "/users/me/privacy/records")
check("GET /users/me/privacy/records", s)
s, b = call("POST", "/arco/requests", idempotency=True, body={"right": "ACCESS", "reasonCode": "SMOKE"})
check("POST /arco/requests", s, 202)

fallidos = [c for c in checked if not c[2]]
print(f"\nTotal comprobaciones: {len(checked)} | fallidas: {len(fallidos)}")
raise SystemExit(1 if fallidos else 0)
