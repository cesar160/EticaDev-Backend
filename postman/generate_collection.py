"""Genera la colección y el entorno de Postman para la API de ÉticaDev."""
import json
from pathlib import Path

BASE = "http://localhost:8080/api/v1"
OUT = Path(__file__).parent

STATUS = 'pm.test("respuesta 2xx", function () { pm.expect(pm.response.code).to.be.within(200, 299); });'


def headers(body=False, idempotency=False, extra=None):
    result = []
    if body:
        result.append({"key": "Content-Type", "value": "application/json"})
    if idempotency:
        result.append({"key": "Idempotency-Key", "value": "{{$guid}}"})
    for key, value in (extra or {}).items():
        result.append({"key": key, "value": value})
    return result


def request(name, method, path, body=None, auth=True, idempotency=False, script=None, extra_headers=None, expect=None):
    item = {
        "name": name,
        "request": {
            "method": method,
            "header": headers(body is not None, idempotency, extra_headers),
            "url": BASE + path,
        },
    }
    if not auth:
        item["request"]["auth"] = {"type": "noauth"}
    if body is not None:
        item["request"]["body"] = {
            "mode": "raw",
            "raw": json.dumps(body, ensure_ascii=False, indent=2),
            "options": {"raw": {"language": "json"}},
        }
    if expect is not None:
        lines = [f'pm.test("estado {expect}", function () {{ pm.expect(pm.response.code).to.equal({expect}); }});']
    else:
        lines = [STATUS] if script is None else [STATUS] + script
    item["event"] = [{"listen": "test", "script": {"type": "text/javascript", "exec": lines}}]
    return item


def quiz_answers(total, correct):
    # El generador local responde: par -> "a", impar -> "b"
    answers = []
    for i in range(total):
        expected = "a" if i % 2 == 0 else "b"
        answers.append(expected if i < correct else ("b" if expected == "a" else "a"))
    return [
        {"type": "QUIZ_CHOICE", "itemId": f"q{i}", "optionId": option}
        for i, option in enumerate(answers)
    ]


capture_email = [
    'if (pm.response.code === 201) { pm.environment.set("demoEmail", pm.response.json().email); }'
]
capture_tokens = [
    'if (pm.response.code === 200) {',
    '  var j = pm.response.json();',
    '  pm.environment.set("accessToken", j.accessToken);',
    '  pm.environment.set("refreshToken", j.refreshToken);',
    '}',
]
capture_attempt = ['if (pm.response.code === 200) { pm.environment.set("attemptId", pm.response.json().attemptId); }']
capture_assessment = [
    'if (pm.response.code === 201) { pm.environment.set("assessmentToken", pm.response.json().assessmentToken); }'
]
capture_game = [
    'if (pm.response.code === 201) { pm.environment.set("gameSessionId", pm.response.json().id); }'
]

folders = []

folders.append({"name": "00 - Setup (ejecutar primero)", "item": [
    request("GET /app/rules (público)", "GET", "/app/rules", auth=False),
    request("GET /legal/documents/current (público)", "GET", "/legal/documents/current?type=TERMS", auth=False),
    request("GET /legal/documents/{id} (público)", "GET", "/legal/documents/{{termsVersionId}}", auth=False),
    request("POST /auth/register", "POST", "/auth/register", auth=False, body={
        "name": "Usuario Postman",
        "email": "postman-{{$guid}}@ejemplo.com",
        "age": 20,
        "password": "DemoPass2026!",
        "legal": {
            "termsVersionId": "{{termsVersionId}}",
            "termsAccepted": True,
            "privacyNoticeVersionId": "{{privacyNoticeVersionId}}",
            "privacyNoticeAcknowledged": True,
            "optionalConsents": [],
        },
    }, script=capture_email),
    request("POST /auth/login (guarda tokens)", "POST", "/auth/login", auth=False, body={
        "email": "{{demoEmail}}",
        "password": "DemoPass2026!",
    }, script=capture_tokens),
    request("POST /auth/refresh (rota tokens)", "POST", "/auth/refresh", auth=False, body={
        "refreshToken": "{{refreshToken}}",
    }, script=capture_tokens),
    request("GET /levels (guarda levelId)", "GET", "/levels", script=[
        'var items = pm.response.json().items;',
        'if (items.length) { pm.environment.set("levelId", items[0].id); }',
    ]),
    request("GET /levels/{id} (guarda lessonId1..4)", "GET", "/levels/{{levelId}}", script=[
        'var lessons = pm.response.json().lessons;',
        'for (var i = 0; i < Math.min(4, lessons.length); i++) {',
        '  pm.environment.set("lessonId" + (i + 1), lessons[i].id);',
        '}',
        'if (lessons.length) { pm.environment.set("lessonId", lessons[0].id); }',
    ]),
]})

folders.append({"name": "01 - Cuenta y documentos legales", "item": [
    request("GET /users/me", "GET", "/users/me"),
    request("PATCH /users/me (solo nombre)", "PATCH", "/users/me", body={"name": "Usuario Postman"}),
    request("GET /legal/documents/current", "GET", "/legal/documents/current?type=PRIVACY_NOTICE", auth=False),
]})

content = [
    request("GET /home", "GET", "/home"),
    request("GET /levels", "GET", "/levels"),
    request("GET /levels/{levelId}", "GET", "/levels/{{levelId}}"),
    request("GET /lessons/{lessonId}", "GET", "/lessons/{{lessonId}}"),
    request("GET /users/me/progress", "GET", "/users/me/progress"),
]
folders.append({"name": "02 - Contenido y progreso", "item": content})

evaluations = []
for i in range(1, 5):
    evaluations.append(request(f"Lección {i}: preparar sesión", "POST",
                               f"/lessons/{{{{lessonId{i}}}}}/assessment-session",
                               idempotency=True, script=capture_assessment))
    evaluations.append(request(f"Lección {i}: enviar 4/5", "POST", "/evaluations/submit",
                               idempotency=True, body={
                                   "assessmentToken": "{{assessmentToken}}",
                                   "answers": quiz_answers(5, 4),
                               }, script=capture_attempt))
evaluations.append(request("Desafío: preparar sesión", "POST", "/levels/{{levelId}}/challenge-session",
                           idempotency=True, script=capture_assessment))
evaluations.append(request("Desafío: enviar 6/8", "POST", "/evaluations/submit",
                           idempotency=True, body={
                               "assessmentToken": "{{assessmentToken}}",
                               "answers": quiz_answers(8, 6),
                           }, script=capture_attempt))
evaluations.append(request("GET /evaluations/attempts", "GET", "/evaluations/attempts"))
evaluations.append(request("GET /evaluations/attempts/{id}", "GET", "/evaluations/attempts/{{attemptId}}"))
folders.append({"name": "03 - Evaluaciones (preparar y enviar)", "item": evaluations})

games = [
    request("GET /games/options", "GET", "/games/options"),
    request("POST /games/sessions (quiz general)", "POST", "/games/sessions", idempotency=True,
            body={"gameType": "QUIZ", "mode": "GENERAL"}, script=capture_game),
    request("GET /games/sessions/{id}", "GET", "/games/sessions/{{gameSessionId}}"),
]
for i, option in enumerate(["a", "b", "a", "b", "b"]):
    games.append(request(f" Acción QUIZ_CHOICE q{i}", "POST",
                         "/games/sessions/{{gameSessionId}}/actions", idempotency=True,
                         body={"action": {"type": "QUIZ_CHOICE", "itemId": f"q{i}", "optionId": option}}))
games += [
    request("POST /games/sessions (para abandonar)", "POST", "/games/sessions", idempotency=True,
            body={"gameType": "QUIZ", "mode": "GENERAL"}, script=[
                'if (pm.response.code === 201) { pm.environment.set("gameSessionId2", pm.response.json().id); }',
            ]),
    request("POST /games/sessions/{id}/abandon", "POST",
            "/games/sessions/{{gameSessionId2}}/abandon"),
    request("GET /users/me/games/sessions", "GET", "/users/me/games/sessions"),
    request("GET /users/me/energy", "GET", "/users/me/energy"),
    request("GET /users/me/xp/events", "GET", "/users/me/xp/events"),
    request("GET /badges", "GET", "/badges"),
    request("GET /badges/{badgeId}", "GET", "/badges/BDG_01"),
]
folders.append({"name": "04 - Juegos y gamificación", "item": games})

privacy = [
    request("GET /users/me/privacy/records", "GET", "/users/me/privacy/records"),
    request("GET /users/me/consents", "GET", "/users/me/consents"),
    request("POST /arco/requests (acceso)", "POST", "/arco/requests", idempotency=True,
            body={"right": "ACCESS", "reasonCode": "CONSULTA_DATOS"}, script=[
                'if (pm.response.code === 202) { pm.environment.set("arcoRequestId", pm.response.json().requestId); }',
            ]),
    request("GET /arco/requests", "GET", "/arco/requests"),
    request("GET /arco/requests/{id}", "GET", "/arco/requests/{{arcoRequestId}}"),
]
folders.append({"name": "05 - Privacidad y ARCO", "item": privacy})

errors = [
    request("POST /auth/register menor de edad → 400", "POST", "/auth/register", auth=False, body={
        "name": "Menor", "email": "menor-{{$guid}}@ejemplo.com", "age": 17, "password": "DemoPass2026!",
        "legal": {
            "termsVersionId": "{{termsVersionId}}", "termsAccepted": True,
            "privacyNoticeVersionId": "{{privacyNoticeVersionId}}", "privacyNoticeAcknowledged": True,
            "optionalConsents": [],
        },
    }, expect=400),
    request("GET /users/me sin token → 401", "GET", "/users/me", auth=False, expect=401),
    request("GET /legal/current tipo inválido → 400", "GET", "/legal/documents/current?type=INVALIDO", auth=False,
            expect=400),
    request("PUT /consents/marketing → 404", "PUT", "/users/me/consents/marketing", body={"granted": True},
            expect=404),
    request("POST /games/sessions (idempotencia fija, 1ª)", "POST", "/games/sessions",
            body={"gameType": "QUIZ", "mode": "GENERAL"},
            extra_headers={"Idempotency-Key": "clave-fija-demo-1234567890"}),
    request("POST /games/sessions (misma clave, otra carga → 409)", "POST", "/games/sessions",
            body={"gameType": "WORD_SEARCH", "mode": "GENERAL"},
            extra_headers={"Idempotency-Key": "clave-fija-demo-1234567890"}, expect=409),
]
folders.append({"name": "06 - Errores esperados", "item": errors})

cleanup = [
    request("POST /users/me/deletion-request", "POST", "/users/me/deletion-request", idempotency=True,
            body={"currentPassword": "DemoPass2026!", "acknowledgedConsequences": True}),
    request("PUT /users/me/password", "PUT", "/users/me/password", body={
        "currentPassword": "DemoPass2026!", "newPassword": "DemoPassNueva2026!",
    }),
    request("POST /auth/logout", "POST", "/auth/logout"),
]
folders.append({"name": "99 - Limpieza (ejecutar al final)", "item": cleanup})

collection = {
    "info": {
        "name": "ÉticaDev API — Pruebas locales",
        "description": "Colección para probar los 35 paths del contrato v1 en local. Ejecutar las carpetas en orden.",
        "schema": "https://schema.getpostman.com/json/collection/v2.1.0/collection.json",
    },
    "auth": {"type": "bearer", "bearer": [
        {"key": "token", "value": "{{accessToken}}", "type": "string"},
    ]},
    "item": folders,
}

environment = {
    "name": "ÉticaDev Local",
    "values": [
        {"key": "baseUrl", "value": BASE, "enabled": True},
        {"key": "termsVersionId", "value": "00000000-0000-4000-8000-000000000080", "enabled": True},
        {"key": "privacyNoticeVersionId", "value": "00000000-0000-4000-8000-000000000090", "enabled": True},
        {"key": "demoEmail", "value": "", "enabled": True},
        {"key": "accessToken", "value": "", "enabled": True},
        {"key": "refreshToken", "value": "", "enabled": True},
        {"key": "levelId", "value": "", "enabled": True},
        {"key": "lessonId", "value": "", "enabled": True},
        {"key": "lessonId1", "value": "", "enabled": True},
        {"key": "lessonId2", "value": "", "enabled": True},
        {"key": "lessonId3", "value": "", "enabled": True},
        {"key": "lessonId4", "value": "", "enabled": True},
        {"key": "assessmentToken", "value": "", "enabled": True},
        {"key": "attemptId", "value": "", "enabled": True},
        {"key": "gameSessionId", "value": "", "enabled": True},
        {"key": "gameSessionId2", "value": "", "enabled": True},
        {"key": "arcoRequestId", "value": "", "enabled": True},
    ],
}

(OUT / "EticaDev.postman_collection.json").write_text(
    json.dumps(collection, ensure_ascii=False, indent=2), encoding="utf-8")
(OUT / "EticaDev.postman_environment.json").write_text(
    json.dumps(environment, ensure_ascii=False, indent=2), encoding="utf-8")
print("Generados: EticaDev.postman_collection.json y EticaDev.postman_environment.json")
