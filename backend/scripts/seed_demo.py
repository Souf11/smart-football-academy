"""Seed realistic demo data and multi-role Keycloak accounts for Smart Football Academy.

Run from the repository root after `docker compose --env-file backend/.env -f backend/compose.yaml up -d`:
    python backend/scripts/seed_demo.py
"""

from __future__ import annotations

import json
import os
import subprocess
import urllib.error
import urllib.parse
import urllib.request
import uuid
from pathlib import Path

BACKEND_DIR = Path(__file__).resolve().parents[1]
ENV_PATH = BACKEND_DIR / ".env"
COMPOSE_FILE = BACKEND_DIR / "compose.yaml"
REALM = "smart-football-realm"

DEFAULT_ACADEMY_ID = "a922fee3-de62-4ade-8c83-8350dc791f94"
BRANCH_ATLAS = "48eab01b-3c22-451c-91f0-860a1da5a333"
TEAM_U17 = "8cef2937-4848-484f-bf08-40aee3297e24"
PLAYER_AMINE = "652e3290-7605-4a97-a512-2aee43354020"
PLAYER_YOUSSEF = "054705ca-a14f-415f-be2a-85dcaeb849a6"
SEASON_ID = "963d202a-8113-4810-bee0-7e1a268acede"


def read_env(key: str, default: str | None = None) -> str:
    if ENV_PATH.exists():
        for line in ENV_PATH.read_text(encoding="utf-8").splitlines():
            if line.startswith(f"{key}="):
                return line.split("=", 1)[1].strip()
    if key in os.environ:
        return os.environ[key]
    if default is not None:
        return default
    raise RuntimeError(f"Missing {key} in {ENV_PATH}")


KC_BASE = read_env("KEYCLOAK_PUBLIC_URL", "http://localhost:8081").rstrip("/")


def kc_token() -> str:
    data = urllib.parse.urlencode(
        {
            "client_id": "admin-cli",
            "grant_type": "password",
            "username": "admin",
            "password": read_env("KEYCLOAK_ADMIN_PASSWORD"),
        }
    ).encode()
    req = urllib.request.Request(f"{KC_BASE}/realms/master/protocol/openid-connect/token", data=data)
    with urllib.request.urlopen(req) as resp:
        return json.loads(resp.read())["access_token"]


def kc_req(token: str, method: str, path: str, body=None):
    data = json.dumps(body).encode() if body is not None else None
    req = urllib.request.Request(
        f"{KC_BASE}/admin/realms/{REALM}{path}",
        data=data,
        method=method,
        headers={"Authorization": f"Bearer {token}", "Content-Type": "application/json"},
    )
    try:
        with urllib.request.urlopen(req) as resp:
            raw = resp.read()
            return json.loads(raw) if raw else None
    except urllib.error.HTTPError as exc:
        detail = exc.read().decode("utf-8", "replace")
        raise RuntimeError(f"Keycloak {method} {path} -> {exc.code}: {detail}") from exc


def ensure_user(
    token: str,
    username: str,
    password: str,
    first_name: str,
    last_name: str,
    email: str,
    roles: list[str],
    attrs: dict[str, list[str]],
) -> str:
    found = kc_req(token, "GET", f"/users?username={urllib.parse.quote(username)}&exact=true")
    if found:
        uid = found[0]["id"]
        user = found[0]
        user.update(
            {
                "firstName": first_name,
                "lastName": last_name,
                "email": email,
                "emailVerified": True,
                "enabled": True,
                "attributes": attrs,
            }
        )
        kc_req(token, "PUT", f"/users/{uid}", user)
    else:
        kc_req(
            token,
            "POST",
            "/users",
            {
                "username": username,
                "firstName": first_name,
                "lastName": last_name,
                "email": email,
                "emailVerified": True,
                "enabled": True,
                "attributes": attrs,
                "credentials": [{"type": "password", "value": password, "temporary": False}],
            },
        )
        found = kc_req(token, "GET", f"/users?username={urllib.parse.quote(username)}&exact=true")
        uid = found[0]["id"]

    kc_req(
        token,
        "PUT",
        f"/users/{uid}/reset-password",
        {"type": "password", "value": password, "temporary": False},
    )

    all_roles = {r["name"]: r for r in kc_req(token, "GET", "/roles")}
    to_assign = [all_roles[r] for r in roles if r in all_roles]
    if to_assign:
        kc_req(token, "POST", f"/users/{uid}/role-mappings/realm", to_assign)
    return uid


def psql(db: str, academy_id: str, sql: str) -> None:
    full_sql = f"SET app.academy_id = '{academy_id}';\n{sql}\n"
    proc = subprocess.run(
        [
            "docker",
            "compose",
            "--env-file",
            str(ENV_PATH),
            "-f",
            str(COMPOSE_FILE),
            "exec",
            "-T",
            "postgres",
            "psql",
            "-U",
            "postgres",
            "-d",
            db,
            "-v",
            "ON_ERROR_STOP=1",
        ],
        input=full_sql.encode("utf-8"),
        capture_output=True,
    )
    if proc.returncode != 0:
        raise RuntimeError(f"psql {db} failed:\n{proc.stderr.decode('utf-8', 'replace')}")


def main() -> None:
    academy_id = os.environ.get("SFA_ACADEMY_ID", DEFAULT_ACADEMY_ID)
    token = kc_token()

    branch_nord = str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.branch.nord"))
    team_u15 = str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.team.u15"))
    team_u19 = str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.team.u19"))
    team_u13 = str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.team.u13"))
    all_teams = [TEAM_U17, team_u15, team_u19, team_u13]

    accounts = [
        ("admin.demo", "Sfa!Nadia2027", "Nadia", "El Fassi", "admin.demo@smartfootball.ma", ["ADMIN"],
         {"academy_id": [academy_id]}),
        ("directeur.demo", "Sfa!Hassan2027", "Hassan", "Berrada", "directeur.demo@smartfootball.ma", ["TECHNICAL_DIRECTOR"],
         {"academy_id": [academy_id], "team_ids": all_teams}),
        ("coach.atlas", "Sfa!Karim2027", "Karim", "Idrissi", "coach.atlas@smartfootball.ma", ["COACH"],
         {"academy_id": [academy_id], "team_ids": [TEAM_U17, team_u15]}),
        ("analyst.demo", "Sfa!Salma2027", "Salma", "Chraibi", "analyst.demo@smartfootball.ma", ["ANALYST"],
         {"academy_id": [academy_id], "team_ids": all_teams}),
        ("medecin.demo", "Sfa!Omar2027#", "Dr. Omar", "Kettani", "medecin.demo@smartfootball.ma", ["MEDICAL"],
         {"academy_id": [academy_id]}),
        ("parent.benali", "Sfa!Samira2027", "Samira", "Benali", "parent.benali@smartfootball.ma", ["PARENT"],
         {"academy_id": [academy_id], "player_ids": [PLAYER_AMINE]}),
        ("player.amine", "Sfa!Amine2027#", "Amine", "Benali", "player.amine@smartfootball.ma", ["PLAYER"],
         {"academy_id": [academy_id], "player_ids": [PLAYER_AMINE], "team_ids": [TEAM_U17]}),
    ]
    uids = {}
    for uname, pw, fn, ln, email, roles, attrs in accounts:
        uids[uname] = ensure_user(token, uname, pw, fn, ln, email, roles, attrs)
        print(f"Keycloak OK: {uname} ({','.join(roles)})")

    coach_karim = str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.coach.karim"))
    coach_hassan = str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.coach.hassan"))
    coach_rachid = str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.coach.rachid"))

    players = [
        # U17 Atlas
        (PLAYER_AMINE, "Amine", "Benali", "2010-05-12", TEAM_U17, "U17", 9, "Attaquant", "Droitier", "complet", "APPROVED", True, True, uids["player.amine"]),
        (PLAYER_YOUSSEF, "Youssef", "Amrani", "2010-08-21", TEAM_U17, "U17", 8, "Milieu", "Droitier", "documents_manquants", "PENDING", False, True, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.1")), "Adam", "El Mansouri", "2010-02-14", TEAM_U17, "U17", 1, "Gardien", "Droitier", "complet", "APPROVED", True, True, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.2")), "Hamza", "Ziani", "2010-04-03", TEAM_U17, "U17", 4, "Défenseur", "Gaucher", "complet", "APPROVED", True, True, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.3")), "Rayan", "Bouzid", "2010-06-19", TEAM_U17, "U17", 6, "Milieu", "Droitier", "complet", "APPROVED", True, True, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.4")), "Ilyas", "Naciri", "2010-09-28", TEAM_U17, "U17", 10, "Attaquant", "Gaucher", "complet", "APPROVED", True, False, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.5")), "Mehdi", "Ouazzani", "2010-11-05", TEAM_U17, "U17", 11, "Attaquant", "Droitier", "complet", "APPROVED", True, True, None),
        # U15 Atlas
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u15.1")), "Ayoub", "Lahlou", "2012-03-11", team_u15, "U15", 1, "Gardien", "Droitier", "complet", "APPROVED", True, True, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u15.2")), "Sofiane", "Tazi", "2012-07-22", team_u15, "U15", 5, "Défenseur", "Droitier", "complet", "APPROVED", True, False, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u15.3")), "Nabil", "Khalfi", "2012-09-09", team_u15, "U15", 8, "Milieu", "Gaucher", "complet", "APPROVED", True, True, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u15.4")), "Ziyad", "Fathi", "2012-10-30", team_u15, "U15", 9, "Attaquant", "Droitier", "complet", "APPROVED", True, True, None),
        # U19 Espoirs
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u19.1")), "Zakaria", "Moussaoui", "2008-01-17", team_u19, "U19", 1, "Gardien", "Droitier", "complet", "APPROVED", True, True, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u19.2")), "Tarik", "Alaoui", "2008-05-25", team_u19, "U19", 3, "Défenseur", "Gaucher", "complet", "APPROVED", True, True, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u19.3")), "Bilal", "Saadi", "2008-08-12", team_u19, "U19", 7, "Milieu", "Droitier", "complet", "APPROVED", True, False, None),
        # U13 Nord
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u13.1")), "Walid", "Mansour", "2014-04-18", team_u13, "U13", 10, "Milieu", "Droitier", "complet", "APPROVED", True, True, None),
        (str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u13.2")), "Anas", "Chafik", "2014-09-03", team_u13, "U13", 9, "Attaquant", "Gaucher", "documents_manquants", "PENDING", False, False, None),
    ]

    academy_sql = [
        f"""INSERT INTO tenant_registry (academy_id) VALUES ('{academy_id}') ON CONFLICT DO NOTHING;""",
        f"""INSERT INTO academy_seasons (id, academy_id, version, created_at, updated_at, name, starts_on, ends_on, active)
            VALUES ('{SEASON_ID}', '{academy_id}', 0, now(), now(), '2026-2027', '2026-09-01', '2027-06-30', true)
            ON CONFLICT (id) DO NOTHING;""",
        f"""INSERT INTO branches (id, academy_id, version, created_at, updated_at, name, city, address)
            VALUES
              ('{BRANCH_ATLAS}', '{academy_id}', 0, now(), now(), 'Centre Atlas', 'Casablanca', 'Bd Mohammed V'),
              ('{branch_nord}', '{academy_id}', 0, now(), now(), 'Complexe Nord', 'Rabat', 'Avenue Annakhil, Hay Riad')
            ON CONFLICT (id) DO NOTHING;""",
        f"""INSERT INTO coaches (id, academy_id, version, created_at, updated_at, branch_id, subject, first_name, last_name, email, qualification)
            VALUES
              ('{coach_karim}', '{academy_id}', 0, now(), now(), '{BRANCH_ATLAS}', '{uids["coach.atlas"]}', 'Karim', 'Idrissi', 'coach.atlas@smartfootball.ma', 'UEFA A'),
              ('{coach_hassan}', '{academy_id}', 0, now(), now(), '{BRANCH_ATLAS}', '{uids["directeur.demo"]}', 'Hassan', 'Berrada', 'directeur.demo@smartfootball.ma', 'UEFA Pro'),
              ('{coach_rachid}', '{academy_id}', 0, now(), now(), '{branch_nord}', 'coach-rachid-nord', 'Rachid', 'El Amrani', 'rachid.elamrani@smartfootball.ma', 'CAF B')
            ON CONFLICT (id) DO NOTHING;""",
        f"""INSERT INTO teams (id, academy_id, version, created_at, updated_at, branch_id, coach_id, name, category, season)
            VALUES
              ('{TEAM_U17}', '{academy_id}', 0, now(), now(), '{BRANCH_ATLAS}', '{coach_karim}', 'U17 Atlas', 'U17', '2026-2027'),
              ('{team_u15}', '{academy_id}', 0, now(), now(), '{BRANCH_ATLAS}', '{coach_karim}', 'U15 Atlas', 'U15', '2026-2027'),
              ('{team_u19}', '{academy_id}', 0, now(), now(), '{BRANCH_ATLAS}', '{coach_hassan}', 'U19 Espoirs', 'U19', '2026-2027'),
              ('{team_u13}', '{academy_id}', 0, now(), now(), '{branch_nord}', '{coach_rachid}', 'U13 Nord', 'U13', '2026-2027')
            ON CONFLICT (id) DO NOTHING;""",
        f"""UPDATE teams SET coach_id = '{coach_karim}' WHERE id = '{TEAM_U17}' AND coach_id IS NULL;""",
    ]

    for pid, fn, ln, dob, tid, cat, num, pos, foot, dst, est, app, paid, subj in players:
        subj_sql = "NULL" if subj is None else f"'{subj}'"
        academy_sql.append(
            f"""INSERT INTO players (id, academy_id, version, created_at, updated_at, first_name, last_name, birth_date, subject, team_id, category, jersey_number, position, foot, dossier_status, enrollment_status, admin_approved, fee_paid)
                VALUES ('{pid}', '{academy_id}', 0, now(), now(), '{fn}', '{ln}', '{dob}', {subj_sql}, '{tid}', '{cat}', {num}, '{pos}', '{foot}', '{dst}', '{est}', {str(app).lower()}, {str(paid).lower()})
                ON CONFLICT (id) DO NOTHING;"""
        )
        academy_sql.append(
            f"""INSERT INTO player_consents (id, academy_id, version, created_at, updated_at, player_id, purpose, granted, recorded_by, recorded_at, policy_version)
                VALUES
                  ('{uuid.uuid5(uuid.NAMESPACE_DNS, pid + ".vc")}', '{academy_id}', 0, now(), now(), '{pid}', 'VIDEO_CAPTURE', true, 'seed-demo', now(), '1.0'),
                  ('{uuid.uuid5(uuid.NAMESPACE_DNS, pid + ".ai")}', '{academy_id}', 0, now(), now(), '{pid}', 'AI_ANALYSIS', true, 'seed-demo', now(), '1.0')
                ON CONFLICT (id) DO NOTHING;"""
        )
    psql("academy_db", academy_id, "\n".join(academy_sql))

    trainings = [
        ("sfa.tr.0", TEAM_U17, "Séance Tactique U17", "Centre Atlas", "2027-01-01 18:00:00+00", "2027-01-01 19:30:00+00", "SCHEDULED"),
        ("sfa.tr.1", TEAM_U17, "Travail de pressing haut", "Centre Atlas", "2027-01-03 10:00:00+00", "2027-01-03 11:30:00+00", "SCHEDULED"),
        ("sfa.tr.2", TEAM_U17, "Finition & transitions", "Centre Atlas", "2026-12-29 18:00:00+00", "2026-12-29 19:30:00+00", "COMPLETED"),
        ("sfa.tr.3", team_u15, "Possession & jeu court", "Centre Atlas", "2027-01-04 17:30:00+00", "2027-01-04 19:00:00+00", "SCHEDULED"),
        ("sfa.tr.4", team_u19, "Préparation physique & vitesse", "Centre Atlas", "2027-01-05 18:00:00+00", "2027-01-05 19:45:00+00", "SCHEDULED"),
        ("sfa.tr.5", team_u13, "Motricité & conduite de balle", "Complexe Nord", "2027-01-06 16:00:00+00", "2027-01-06 17:15:00+00", "SCHEDULED"),
    ]
    matches = [
        ("sfa.m.0", TEAM_U17, "Championnat Régional U17", "U17 Atlas", "Raja U17", "Centre Atlas", True, "2027-01-15 15:00:00+00", "2027-01-15 17:00:00+00", "SCHEDULED", None, None, "4-3-3"),
        ("sfa.m.1", TEAM_U17, "Championnat Régional U17", "U17 Atlas", "Wydad U17", "Stade Larbi Zaouli", True, "2026-12-20 15:00:00+00", "2026-12-20 17:00:00+00", "COMPLETED", 3, 1, "4-3-3"),
        ("sfa.m.2", TEAM_U17, "Coupe Jeunes Casablanca", "FUS Rabat U17", "U17 Atlas", "Complexe FUS", False, "2027-01-22 14:30:00+00", "2027-01-22 16:30:00+00", "SCHEDULED", None, None, "4-2-3-1"),
        ("sfa.m.3", team_u15, "Championnat Régional U15", "U15 Atlas", "DHJ U15", "Centre Atlas", True, "2026-12-27 11:00:00+00", "2026-12-27 12:30:00+00", "COMPLETED", 2, 2, "4-3-3"),
        ("sfa.m.4", team_u19, "Championnat Espoirs U19", "U19 Espoirs", "AS FAR U19", "Centre Atlas", True, "2027-01-17 15:30:00+00", "2027-01-17 17:30:00+00", "SCHEDULED", None, None, "4-4-2"),
        ("sfa.m.5", team_u13, "Tournoi Hiver U13", "U13 Nord", "Kénitra AC U13", "Complexe Nord", True, "2027-01-10 10:00:00+00", "2027-01-10 11:30:00+00", "SCHEDULED", None, None, "3-3-2"),
    ]
    tm_sql = [f"INSERT INTO tenant_registry (academy_id) VALUES ('{academy_id}') ON CONFLICT DO NOTHING;"]
    for k, tid, title, loc, s, e, st in trainings:
        tm_sql.append(
            f"""INSERT INTO training_sessions (id, academy_id, version, created_at, updated_at, team_id, title, location, starts_at, ends_at, status)
                VALUES ('{uuid.uuid5(uuid.NAMESPACE_DNS, k)}', '{academy_id}', 0, now(), now(), '{tid}', '{title}', '{loc}', '{s}', '{e}', '{st}')
                ON CONFLICT (id) DO NOTHING;"""
        )
    for k, tid, comp, home, away, venue, is_home, s, e, st, sh, sa, form in matches:
        sh_sql = "NULL" if sh is None else str(sh)
        sa_sql = "NULL" if sa is None else str(sa)
        tm_sql.append(
            f"""INSERT INTO match_fixtures (id, academy_id, version, created_at, updated_at, team_id, competition, home_team, away_team, venue, home, starts_at, ends_at, status, convocation_published, score_home, score_away, formation)
                VALUES ('{uuid.uuid5(uuid.NAMESPACE_DNS, k)}', '{academy_id}', 0, now(), now(), '{tid}', '{comp}', '{home}', '{away}', '{venue}', {str(is_home).lower()}, '{s}', '{e}', '{st}', true, {sh_sql}, {sa_sql}, '{form}')
                ON CONFLICT (id) DO NOTHING;"""
        )
    psql("training_match_db", academy_id, "\n".join(tm_sql))

    payments_data = [
        ("sfa.pay.0", PLAYER_AMINE, "Cotisation Janvier 2027", 500, "2027-01-01", "PENDING", None, None),
        ("sfa.pay.1", PLAYER_AMINE, "Cotisation Décembre 2026", 500, "2026-12-01", "PAID", "CASH", "2026-12-03 10:00:00+00"),
        ("sfa.pay.2", PLAYER_YOUSSEF, "Cotisation Janvier 2027", 500, "2027-01-01", "PAID", "TRANSFER", "2027-01-02 09:00:00+00"),
        ("sfa.pay.3", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.1")), "Cotisation Janvier 2027", 600, "2027-01-01", "PAID", "CARD", "2027-01-01 14:20:00+00"),
        ("sfa.pay.4", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.2")), "Cotisation Janvier 2027", 600, "2027-01-01", "PAID", "CASH", "2027-01-01 16:00:00+00"),
        ("sfa.pay.5", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.3")), "Pack Équipement Saison", 950, "2026-12-15", "PAID", "TRANSFER", "2026-12-14 11:00:00+00"),
        ("sfa.pay.6", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.4")), "Cotisation Décembre 2026", 600, "2026-12-05", "OVERDUE", None, None),
        ("sfa.pay.7", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u17.5")), "Cotisation Janvier 2027", 600, "2027-01-10", "PENDING", None, None),
        ("sfa.pay.8", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u15.1")), "Cotisation Janvier 2027", 500, "2027-01-01", "PAID", "CASH", "2027-01-02 08:30:00+00"),
        ("sfa.pay.9", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u15.2")), "Cotisation Décembre 2026", 500, "2026-12-05", "OVERDUE", None, None),
        ("sfa.pay.10", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u15.3")), "Stage Hiver 2027", 1200, "2027-01-15", "PENDING", None, None),
        ("sfa.pay.11", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u19.1")), "Cotisation Janvier 2027", 750, "2027-01-01", "PAID", "CARD", "2027-01-01 12:00:00+00"),
        ("sfa.pay.12", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u19.3")), "Cotisation Décembre 2026", 750, "2026-12-01", "OVERDUE", None, None),
        ("sfa.pay.13", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u13.1")), "Cotisation Janvier 2027", 450, "2027-01-05", "PAID", "TRANSFER", "2027-01-02 10:15:00+00"),
        ("sfa.pay.14", str(uuid.uuid5(uuid.NAMESPACE_DNS, "sfa.p.u13.2")), "Inscription Annuelle", 800, "2027-01-20", "PENDING", None, None),
    ]
    pay_sql = [f"INSERT INTO tenant_registry (academy_id) VALUES ('{academy_id}') ON CONFLICT DO NOTHING;"]
    for k, pid, label, amt, due, st, mode, paid_at in payments_data:
        pay_id = str(uuid.uuid5(uuid.NAMESPACE_DNS, k))
        mode_sql = "NULL" if mode is None else f"'{mode}'"
        paid_sql = "NULL" if paid_at is None else f"'{paid_at}'"
        pay_sql.append(
            f"""INSERT INTO payments (id, academy_id, version, created_at, updated_at, player_id, client_reference, plan_label, amount, currency, due_date, status, mode, paid_at, online_pending)
                VALUES ('{pay_id}', '{academy_id}', 0, now(), now(), '{pid}', '{pay_id}', '{label}', {amt:.2f}, 'MAD', '{due}', '{st}', {mode_sql}, {paid_sql}, false)
                ON CONFLICT (id) DO NOTHING;"""
        )
    psql("payment_db", academy_id, "\n".join(pay_sql))

    announcements = [
        ("sfa.a.0", TEAM_U17, "Reprise entraînement", "Séance vendredi à 18h"),
        ("sfa.a.1", TEAM_U17, "Convocation match vs Raja U17", "Rendez-vous le 15 janvier à 13h45 au Centre Atlas en tenue officielle."),
        ("sfa.a.2", TEAM_U17, "Nouveau rapport vidéo disponible", "L'analyse vidéo du match a été publiée. Consultez l'onglet Analyse vidéo."),
        ("sfa.a.3", team_u15, "Séance décalée à mardi", "La séance de lundi est déplacée à mardi 17h30 sur le terrain synthétique."),
        ("sfa.a.4", team_u19, "Bilan physique trimestriel", "Les tests VMA et sprints auront lieu jeudi à 18h. Apportez vos chaussures adaptées."),
        ("sfa.a.5", team_u13, "Tournoi Hiver U13", "Merci aux parents de confirmer la présence avant vendredi midi."),
    ]
    ann_sql = [f"INSERT INTO tenant_registry (academy_id) VALUES ('{academy_id}') ON CONFLICT DO NOTHING;"]
    for k, tid, title, body in announcements:
        aid = str(uuid.uuid5(uuid.NAMESPACE_DNS, k))
        b = body.replace("'", "''")
        ann_sql.append(
            f"""INSERT INTO announcements (id, academy_id, version, created_at, updated_at, operation_id, team_id, author_subject, title, body, requested_channels, kind)
                VALUES ('{aid}', '{academy_id}', 0, now(), now(), '{aid}', '{tid}', '{uids["directeur.demo"]}', '{title}', '{b}', 'IN_APP', 'TEAM_ANNOUNCEMENT')
                ON CONFLICT (id) DO NOTHING;"""
        )
    psql("notification_db", academy_id, "\n".join(ann_sql))

    print("Demo seed complete! Accounts:")
    for uname, pw, *_rest, roles, _attrs in accounts:
        print(f"  - {uname:16s} / {pw:16s}  ({', '.join(roles)})")


if __name__ == "__main__":
    main()
