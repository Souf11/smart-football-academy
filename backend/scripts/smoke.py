"""Exercise local Compose using real Keycloak tokens; Python standard library only.

Deletes only resources and ephemeral identities created by this run. Labeled
smoke-* video metadata, manual metrics and inbox fixtures remain: their APIs
intentionally expose no DELETE. No real files, AI jobs or messages are produced.
"""
import base64
import json
from pathlib import Path
import secrets
import time
from urllib.error import HTTPError, URLError
from urllib.parse import urlencode, urlsplit
from urllib.request import Request, urlopen

# Explicit IPv4 avoids a slow IPv6 connection fallback on Windows.
API = "http://127.0.0.1:19080"
KC = "http://127.0.0.1:19090"
REALM = "smart-football-realm"
ADMIN_API = f"{KC}/admin/realms/{REALM}"
CHECKS = 0


def check(condition, description):
    global CHECKS
    if not condition:
        raise AssertionError(description)
    CHECKS += 1


def http(method, path, data=None, token=None, expected=200, form=False):
    url = path if path.startswith("http") else API + path
    headers = {"Accept": "application/json"}
    if token:
        headers["Authorization"] = "Bearer " + token
    body = None
    if data is not None:
        headers["Content-Type"] = "application/x-www-form-urlencoded" if form else "application/json"
        body = (urlencode(data) if form else json.dumps(data)).encode()
    try:
        response = urlopen(Request(url, body, headers, method=method), timeout=10)
    except HTTPError as error:
        response = error
    with response:
        status, raw = response.status, response.read()
    check(status == expected, f"{method} {urlsplit(url).path}: expected {expected}, received {status}")
    return json.loads(raw) if raw else None


def wait_ready():
    pending = [f"{KC}/realms/{REALM}/.well-known/openid-configuration"]
    pending += [f"http://127.0.0.1:{port}/actuator/health" for port in range(19080, 19087)]
    deadline = time.monotonic() + 600
    print("Waiting for local Keycloak, gateway and six backend services...")
    while pending and time.monotonic() < deadline:
        for url in pending[:]:
            try:
                with urlopen(url, timeout=3) as response:
                    value = json.load(response)
                if value.get("status") == "UP" or "issuer" in value:
                    pending.remove(url)
            except (OSError, URLError, ValueError):
                pass
        if pending:
            time.sleep(2)
    check(not pending, "Services did not become ready: " + ", ".join(urlsplit(url).netloc for url in pending))


def access_token(username, password, client="sfa-backend-dev", realm=REALM):
    return http("POST", f"{KC}/realms/{realm}/protocol/openid-connect/token",
                {"grant_type": "password", "client_id": client, "username": username, "password": password},
                form=True)["access_token"]


def claims(token):
    part = token.split(".")[1]
    return json.loads(base64.urlsafe_b64decode(part + "=" * (-len(part) % 4)))


def items(page):
    return page.get("content", page.get("items", []))


def main():
    wait_ready()
    env = dict(line.split("=", 1) for line in (Path(__file__).resolve().parents[1] / ".env").read_text().splitlines()
               if line.strip() and not line.lstrip().startswith("#") and "=" in line)
    kc_admin = access_token(env["KEYCLOAK_ADMIN"], env["KEYCLOAK_ADMIN_PASSWORD"], "admin-cli", "master")
    tag = "smoke-" + secrets.token_hex(5)
    users, resources, clients, retained = [], [], [], []
    admin = None

    def user(role, attributes=None):
        nonlocal kc_admin
        kc_admin = access_token(env["KEYCLOAK_ADMIN"], env["KEYCLOAK_ADMIN_PASSWORD"], "admin-cli", "master")
        username, password = tag + "-" + role.lower(), secrets.token_urlsafe(24)
        http("POST", ADMIN_API + "/users", {"username": username, "enabled": True,
             "firstName": "Smoke", "lastName": "Fixture", "email": username + "@example.invalid", "emailVerified": True,
             "attributes": attributes or {}, "credentials": [{"type": "password", "value": password, "temporary": False}]}, kc_admin, 201)
        identity = http("GET", ADMIN_API + "/users?" + urlencode({"username": username, "exact": "true"}), token=kc_admin)[0]
        users.append(identity["id"])
        role_data = http("GET", ADMIN_API + "/roles/" + role, token=kc_admin)
        http("POST", ADMIN_API + f"/users/{identity['id']}/role-mappings/realm", [role_data], kc_admin, 204)
        return access_token(username, password), identity["id"], username, password

    def create(route, body, token=None):
        result = http("POST", "/api/v1/" + route, body, token or admin, 201)
        resources.append("/api/v1/" + route + "/" + result["id"])
        return result

    def listed(route, token, identity):
        page = http("GET", "/api/v1/" + route, token=token)
        check(any(value["id"] == identity for value in items(page)), "Created fixture missing from " + route)

    try:
        profile = http("GET", ADMIN_API + "/users/profile", token=kc_admin)
        if profile.get("unmanagedAttributePolicy") != "ADMIN_EDIT":
            profile["unmanagedAttributePolicy"] = "ADMIN_EDIT"
            http("PUT", ADMIN_API + "/users/profile", profile, kc_admin)
        check(http("GET", ADMIN_API + "/users/profile", token=kc_admin).get("unmanagedAttributePolicy") == "ADMIN_EDIT",
              "Membership attributes must be administrator-managed")
        admin, _, admin_name, admin_password = user("ADMIN")
        check(bool(claims(admin).get("sub")), "Subject claim missing; enable Keycloak basic client scope")
        check("sfa-backend" in claims(admin).get("aud", []), "Backend audience mapper missing")
        academy = create("academies", {"name": tag, "city": "Casablanca"})
        academy_body = {"name": tag + " updated", "city": "Rabat"}
        http("PUT", resources[-1], academy_body, admin)
        listed("academies", admin, academy["id"])
        team_body = {"academyId": academy["id"], "name": tag + " A", "category": "U15", "season": "2026-2027"}
        team_a = create("teams", team_body)["id"]
        http("PUT", resources[-1], dict(team_body, name=tag + " A updated"), admin)
        team_b = create("teams", dict(team_body, name=tag + " B"))["id"]
        listed("teams?academyId=" + academy["id"], admin, team_a)
        player_body = {"teamId": team_a, "firstName": tag, "lastName": "Fixture", "dateOfBirth": "2012-04-12",
                       "position": "MIDFIELDER", "dominantFoot": "RIGHT"}
        player_a = create("players", player_body)["id"]
        http("PUT", resources[-1], dict(player_body, position="FORWARD"), admin)
        player_b = create("players", dict(player_body, teamId=team_b))["id"]
        listed("players?teamId=" + team_a, admin, player_a)
        coach, _, _, _ = user("COACH", {"team_ids": [team_a]})
        analyst, _, _, _ = user("ANALYST", {"team_ids": [team_a]})
        parent, parent_id, _, _ = user("PARENT", {"player_ids": [player_a]})
        check(claims(coach).get("team_ids") == [team_a], "Trusted team claim mapper missing")
        check(claims(parent).get("player_ids") == [player_a], "Trusted player claim mapper missing")
        for route in ("training-sessions", "matches"):
            body = {"teamId": team_a, "title": tag, "startsAt": "2027-01-10T10:00:00Z", "durationMinutes": 90,
                    "location": "Smoke fixture", "opponent": tag + " opponent" if route == "matches" else None}
            activity = create(route, body, coach)
            http("GET", resources[-1], token=coach)
            http("PUT", resources[-1], dict(body, durationMinutes=60), coach)
            listed(route + "?teamId=" + team_a, coach, activity["id"])
            http("POST", "/api/v1/" + route, dict(body, teamId=team_b), coach, 403)
        video = http("POST", "/api/v1/videos", {"teamId": team_a, "title": tag, "objectKey": tag + "/fake.mp4"}, coach, 201)
        retained.append("video")
        listed("videos?teamId=" + team_a, coach, video["id"])
        metric = {"teamId": team_a, "metric": tag, "value": 12.5, "recordedAt": "2026-10-30T12:00:00Z"}
        value = http("POST", "/api/v1/analytics", metric, analyst, 201)
        retained.append("metric")
        listed("analytics?teamId=" + team_a, analyst, value["id"])
        http("POST", "/api/v1/analytics", metric, coach, 403)
        notification = http("POST", "/api/v1/notifications", {"recipientSubject": parent_id, "title": tag, "message": "Synthetic smoke fixture"}, admin, 201)
        retained.append("notification")
        listed("notifications", parent, notification["id"])
        check(not any(value["id"] == notification["id"] for value in items(http("GET", "/api/v1/notifications", token=coach))),
              "Inbox must be scoped to authenticated subject")
        for route in ("teams/" + team_b, "players/" + player_b, "players?teamId=" + team_b,
                      "videos?teamId=" + team_b, "analytics?teamId=" + team_b):
            http("GET", "/api/v1/" + route, token=coach, expected=403)
        http("GET", "http://127.0.0.1:19082/api/v1/players/" + player_b, token=coach, expected=403)
        http("GET", "/api/v1/players/" + player_a, token=parent)
        for route in ("players/" + player_b, "players?teamId=" + team_a):
            http("GET", "/api/v1/" + route, token=parent, expected=403)
        for route in ("academies", "teams", "players", "training-sessions", "matches", "notifications",
                      "videos?teamId=" + team_a, "analytics?teamId=" + team_a):
            http("GET", "/api/v1/" + route, expected=401)
            http("GET", "/api/v1/" + route + ("&" if "?" in route else "?") + "size=101", token=admin, expected=400)
        for route in ("academies", "teams", "players", "training-sessions", "matches", "videos", "analytics", "notifications"):
            http("POST", "/api/v1/" + route, {}, admin, 400)
        bad_client = tag + "-noaud"
        kc_admin = access_token(env["KEYCLOAK_ADMIN"], env["KEYCLOAK_ADMIN_PASSWORD"], "admin-cli", "master")
        http("POST", ADMIN_API + "/clients", {"clientId": bad_client, "publicClient": True, "directAccessGrantsEnabled": True,
             "standardFlowEnabled": False, "defaultClientScopes": ["basic", "profile", "email", "roles"]}, kc_admin, 201)
        clients.append(http("GET", ADMIN_API + "/clients?" + urlencode({"clientId": bad_client}), token=kc_admin)[0]["id"])
        wrong_audience = access_token(admin_name, admin_password, bad_client)
        check("sfa-backend" not in claims(wrong_audience).get("aud", []), "Negative token unexpectedly has backend audience")
        http("GET", "/api/v1/teams", token=wrong_audience, expected=401)
        http("GET", "http://127.0.0.1:19082/api/v1/players", token=wrong_audience, expected=401)
        print(f"PASS: {CHECKS} checks; all gateway routes, signed JWT audience, team/player scope, validation and inbox isolation.")
    finally:
        failures = 0
        # Master-realm admin tokens are short-lived; cleanup may follow a slow run.
        try:
            kc_admin = access_token(env["KEYCLOAK_ADMIN"], env["KEYCLOAK_ADMIN_PASSWORD"], "admin-cli", "master")
        except (AssertionError, OSError, ValueError):
            pass
        cleanup = [(API + path, admin) for path in reversed(resources)]
        cleanup += [(ADMIN_API + "/users/" + identity, kc_admin) for identity in users]
        cleanup += [(ADMIN_API + "/clients/" + identity, kc_admin) for identity in clients]
        for path, token in cleanup:
            try:
                http("DELETE", path, token=token, expected=204)
            except (AssertionError, OSError, ValueError):
                failures += 1
        print(f"Cleanup: {len(cleanup) - failures}/{len(cleanup)} created resources and identities removed; {len(retained)} labeled metadata/inbox fixtures retained.")
        if failures:
            raise AssertionError(f"Cleanup failed for {failures} created resources or identities")


if __name__ == "__main__":
    main()
