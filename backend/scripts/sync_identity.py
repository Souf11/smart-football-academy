"""Apply managed local Keycloak configuration without replacing the realm or human users.

Only this development helper uses the local bootstrap administrator. Application
assignment requests use sfa-identity-admin client credentials instead.
"""
import argparse
import copy
import json
import os
import time
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.parse import quote, urlencode, urlsplit
from urllib.request import Request, urlopen


BASE = Path(__file__).resolve().parents[1]
CLIENT_IDS = {"sfa-backend-dev", "sfa-frontend", "sfa-mobile", "sfa-identity-admin"}
SERVICE_ROLES = ("view-users", "manage-users", "query-users")


def wait_ready(base_url, realm):
    url = base_url.rstrip("/") + "/realms/" + quote(realm, safe="") + "/.well-known/openid-configuration"
    deadline = time.monotonic() + 180
    print("Waiting for local Keycloak realm discovery...")
    while time.monotonic() < deadline:
        try:
            with urlopen(url, timeout=2) as response:
                if response.status == 200 and json.load(response).get("issuer"):
                    return
        except (OSError, URLError, ValueError):
            pass
        time.sleep(2)
    raise RuntimeError("Local Keycloak did not become ready within 180 seconds.")


def load_settings():
    path = BASE / ".env"
    if not path.exists():
        raise RuntimeError("Run python scripts/init_local.py first.")
    values = {}
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.strip() and not line.lstrip().startswith("#") and "=" in line:
            name, value = line.split("=", 1)
            values[name.strip()] = value.strip()
    values.update(os.environ)
    for name in ("KEYCLOAK_ADMIN", "KEYCLOAK_ADMIN_PASSWORD", "IDENTITY_ADMIN_CLIENT_SECRET"):
        if not values.get(name) or values[name].startswith("replace-"):
            raise RuntimeError(f"{name} must be configured in the ignored backend/.env.")
    return values


class Keycloak:
    def __init__(self, base_url, settings):
        self.base = base_url.rstrip("/")
        self.token = None
        self.token = self.request("POST", "/realms/master/protocol/openid-connect/token", {
            "grant_type": "password", "client_id": "admin-cli",
            "username": settings["KEYCLOAK_ADMIN"],
            "password": settings["KEYCLOAK_ADMIN_PASSWORD"],
        }, form=True)["access_token"]

    def request(self, method, path, data=None, form=False, allow_missing=False):
        headers = {"Accept": "application/json"}
        if self.token:
            headers["Authorization"] = "Bearer " + self.token
        body = None
        if data is not None:
            headers["Content-Type"] = "application/x-www-form-urlencoded" if form else "application/json"
            body = (urlencode(data) if form else json.dumps(data)).encode()
        try:
            with urlopen(Request(self.base + path, body, headers, method=method), timeout=10) as response:
                raw = response.read()
                return json.loads(raw) if raw else None
        except HTTPError as error:
            if error.code == 404 and allow_missing:
                return None
            raise RuntimeError(f"{method} {urlsplit(path).path}: HTTP {error.code}; configuration was not fully applied.") from None
        except (OSError, URLError, TimeoutError):
            raise RuntimeError("Local Keycloak is unavailable; start backend Compose first.") from None


def upsert_client(api, admin, desired):
    template = copy.deepcopy(desired)
    mappers = template.pop("protocolMappers", [])
    matches = api.request("GET", admin + "/clients?" + urlencode({"clientId": template["clientId"]}))
    matches = [client for client in matches if client.get("clientId") == template["clientId"]]
    if not matches:
        api.request("POST", admin + "/clients", template)
        matches = api.request("GET", admin + "/clients?" + urlencode({"clientId": template["clientId"]}))
    if len(matches) != 1:
        raise RuntimeError("A managed client could not be uniquely resolved.")
    client_id = matches[0]["id"]
    endpoint = admin + "/clients/" + quote(client_id, safe="")
    existing = api.request("GET", endpoint)
    existing.update(template)
    api.request("PUT", endpoint, existing)
    stored = api.request("GET", endpoint + "/protocol-mappers/models")
    for mapper in mappers:
        found = next((entry for entry in stored if entry["name"] == mapper["name"]), None)
        if found:
            update = dict(found)
            update.update(mapper)
            api.request("PUT", endpoint + "/protocol-mappers/models/" + quote(found["id"], safe=""), update)
        else:
            api.request("POST", endpoint + "/protocol-mappers/models", mapper)
    return client_id


def sync_profile(api, admin, realm):
    source = realm["components"]["org.keycloak.userprofile.UserProfileProvider"][0]
    desired = json.loads(source["config"]["kc.user.profile.config"][0])
    current = api.request("GET", admin + "/users/profile")
    attributes = {entry["name"]: entry for entry in current.get("attributes", [])}
    for attribute in desired["attributes"]:
        attributes[attribute["name"]] = attribute
    current["attributes"] = list(attributes.values())
    current["unmanagedAttributePolicy"] = desired["unmanagedAttributePolicy"]
    api.request("PUT", admin + "/users/profile", current)


def sync(base_url):
    settings = load_settings()
    source = BASE / "docker" / "keycloak" / "smart-football-realm-realm.json"
    realm = json.loads(source.read_text(encoding="utf-8"))
    wait_ready(base_url, realm["realm"])
    api = Keycloak(base_url, settings)
    admin = "/admin/realms/" + quote(realm["realm"], safe="")
    api.request("GET", admin)  # An existing realm is required; never replace it.
    api.request("PUT", admin, {"accessTokenLifespan": realm["accessTokenLifespan"]})
    for role in realm["roles"]["realm"]:
        path = admin + "/roles/" + quote(role["name"], safe="")
        if api.request("GET", path, allow_missing=True) is None:
            api.request("POST", admin + "/roles", role)
    managed = {}
    for desired in realm["clients"]:
        if desired["clientId"] in CLIENT_IDS:
            template = copy.deepcopy(desired)
            if template["clientId"] == "sfa-identity-admin":
                template["secret"] = settings["IDENTITY_ADMIN_CLIENT_SECRET"]
            managed[template["clientId"]] = upsert_client(api, admin, template)
    sync_profile(api, admin, realm)
    management = api.request("GET", admin + "/clients?" + urlencode({"clientId": "realm-management"}))
    management = next(client for client in management if client["clientId"] == "realm-management")
    account = api.request("GET", admin + "/clients/" + managed["sfa-identity-admin"] + "/service-account-user")
    role_base = admin + "/clients/" + management["id"] + "/roles/"
    grants = [api.request("GET", role_base + quote(role, safe="")) for role in SERVICE_ROLES]
    api.request("POST", admin + "/users/" + account["id"] + "/role-mappings/clients/" + management["id"], grants)
    print("Synced four managed clients, realm roles, private membership attributes and service-account permissions.")
    print("Existing users and unrelated clients preserved. Assignment changes require fresh access tokens; lifetime is 120 seconds.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--url", default="http://127.0.0.1:19090", help="Local Keycloak base URL")
    args = parser.parse_args()
    try:
        sync(args.url)
    except (RuntimeError, KeyError, StopIteration, json.JSONDecodeError) as error:
        # Never print response bodies, credentials or access tokens.
        message = str(error) if isinstance(error, RuntimeError) else "Unexpected local identity configuration response."
        raise SystemExit(message) from None
