"""Check local browser Authorization Code + PKCE login without a frontend server.

Creates one temporary COACH identity and removes only that identity afterwards.
Requires the local Compose stack and scripts/sync_identity.py configuration.
Tokens, passwords and login pages are never printed. Python standard library only.
"""
import base64
import hashlib
from html.parser import HTMLParser
from http.cookiejar import CookieJar, DefaultCookiePolicy
import json
import os
from pathlib import Path
import secrets
import sys
from urllib.error import HTTPError, URLError
from urllib.parse import parse_qs, quote, urlencode, urljoin, urlsplit
from urllib.request import HTTPCookieProcessor, HTTPRedirectHandler, Request, build_opener
import uuid

KC, ADMIN, API = "http://localhost:19090", "http://127.0.0.1:19090", "http://127.0.0.1:19080"
REALM = "smart-football-realm"
ISSUER = f"{KC}/realms/{REALM}"
USERS = f"{ADMIN}/admin/realms/{REALM}/users"


def check(condition, message):
    if not condition:
        raise RuntimeError(message)


def request(method, url, data=None, bearer=None, form=False, allowed=(200,), opener=None):
    headers, body = {}, None
    if bearer:
        headers["Authorization"] = "Bearer " + bearer
    if data is not None:
        headers["Content-Type"] = "application/x-www-form-urlencoded" if form else "application/json"
        body = (urlencode(data) if form else json.dumps(data)).encode()
    try:
        response = (opener or build_opener()).open(Request(url, body, headers, method=method), timeout=10)
    except HTTPError as error:
        response = error
    except (OSError, URLError, TimeoutError):
        raise RuntimeError("A local identity or gateway request failed") from None
    with response:
        status, raw, response_headers = response.status, response.read(), response.headers
    check(status in allowed, f"{method} {urlsplit(url).path}: unexpected HTTP {status}")
    return raw, response_headers


def document(*args, **kwargs):
    raw, headers = request(*args, **kwargs)
    try:
        return json.loads(raw) if raw else None, headers
    except (ValueError, UnicodeError):
        raise RuntimeError("A local endpoint returned an invalid JSON response") from None


class Callback(Exception):
    def __init__(self, url):
        self.url = url


class CaptureCallback(HTTPRedirectHandler):
    def __init__(self, redirect):
        self.redirect = urlsplit(redirect)

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        target = urlsplit(urljoin(req.full_url, newurl))
        if (target.scheme, target.netloc, target.path) == (
                self.redirect.scheme, self.redirect.netloc, self.redirect.path):
            fp.close()
            raise Callback(target.geturl())
        return super().redirect_request(req, fp, code, msg, headers, newurl)


class LocalhostCookies(DefaultCookiePolicy):
    def return_ok_secure(self, cookie, request):
        # Browsers allow Secure cookies on localhost HTTP; CookieJar otherwise drops them.
        target = urlsplit(request.get_full_url())
        if target.scheme == "http" and target.hostname == "localhost" and target.port == 19090:
            return True
        return super().return_ok_secure(cookie, request)


class LoginForm(HTMLParser):
    def __init__(self):
        super().__init__(convert_charrefs=True)
        self.action, self.hidden, self.active = None, {}, False

    def handle_starttag(self, tag, attrs):
        attrs = dict(attrs)
        if tag == "form":
            self.active = attrs.get("id") == "kc-form-login"
            if self.active:
                self.action = attrs.get("action")
        if tag == "input" and self.active and attrs.get("type") == "hidden" and attrs.get("name"):
            self.hidden[attrs["name"]] = attrs.get("value", "")

    def handle_endtag(self, tag):
        if tag == "form":
            self.active = False


def authorization_code(client, redirect, username, password, verifier):
    state = secrets.token_urlsafe(24)
    challenge = base64.urlsafe_b64encode(hashlib.sha256(verifier.encode()).digest()).decode().rstrip("=")
    params = {"client_id": client, "redirect_uri": redirect, "response_type": "code", "scope": "openid",
              "state": state, "code_challenge_method": "S256", "code_challenge": challenge}
    browser = build_opener(HTTPCookieProcessor(CookieJar(policy=LocalhostCookies())), CaptureCallback(redirect))
    page, _ = request("GET", ISSUER + "/protocol/openid-connect/auth?" + urlencode(params), opener=browser)
    login = LoginForm()
    login.feed(page.decode("utf-8"))
    check(login.action is not None, "Keycloak did not present its login form")
    action = urljoin(KC, login.action)
    check(urlsplit(action).netloc == urlsplit(KC).netloc and urlsplit(action).scheme == "http",
          "Login form action points outside local Keycloak")
    try:
        request("POST", action, dict(login.hidden, username=username, password=password), form=True, opener=browser)
    except Callback as callback:
        result = parse_qs(urlsplit(callback.url).query)
        check(result.get("state") == [state] and len(result.get("code", [])) == 1,
              "Authorization callback did not contain the expected state and code")
        return result["code"][0]
    raise RuntimeError("Browser login did not return an authorization code")


def main():
    path = Path(__file__).resolve().parents[1] / ".env"
    check(path.exists(), "Run python scripts/init_local.py before the login check")
    settings = dict(line.split("=", 1) for line in path.read_text(encoding="utf-8").splitlines()
                    if line.strip() and not line.lstrip().startswith("#") and "=" in line)
    settings.update(os.environ)

    def administrator():
        token, _ = document("POST", ADMIN + "/realms/master/protocol/openid-connect/token", {
            "grant_type": "password", "client_id": "admin-cli", "username": settings["KEYCLOAK_ADMIN"],
            "password": settings["KEYCLOAK_ADMIN_PASSWORD"]}, form=True)
        return token["access_token"]

    owned, created, username, password = None, False, "login-check-" + secrets.token_hex(8), secrets.token_urlsafe(24)
    try:
        admin = administrator()
        _, headers = document("POST", USERS, {"username": username, "enabled": True,
            "firstName": "Login", "lastName": "Fixture", "email": username + "@example.invalid", "emailVerified": True,
            "credentials": [{"type": "password", "value": password, "temporary": False}]}, admin, allowed=(201,))
        created = True
        owned = str(uuid.UUID(urlsplit(headers.get("Location", "")).path.rsplit("/", 1)[-1]))
        role, _ = document("GET", f"{ADMIN}/admin/realms/{REALM}/roles/COACH", bearer=admin)
        document("POST", USERS + "/" + owned + "/role-mappings/realm", [role], admin, allowed=(204,))
        for client, port in (("sfa-frontend", 4200), ("sfa-mobile", 8100)):
            redirect = f"http://localhost:{port}/callback"
            negative_state = secrets.token_urlsafe(24)
            params = {"client_id": client, "redirect_uri": redirect, "response_type": "code", "scope": "openid",
                      "state": negative_state, "code_challenge_method": "S256"}
            try:
                request("GET", ISSUER + "/protocol/openid-connect/auth?" + urlencode(params), allowed=range(400, 500),
                        opener=build_opener(HTTPCookieProcessor(CookieJar()), CaptureCallback(redirect)))
            except Callback as callback:
                rejection = parse_qs(urlsplit(callback.url).query)
                check(rejection.get("error") == ["invalid_request"] and not rejection.get("code")
                      and rejection.get("state") == [negative_state]
                      and "code_challenge" in rejection.get("error_description", [""])[0],
                      client + ": missing PKCE was not explicitly rejected")
            for wrong in (True, False):
                verifier = secrets.token_urlsafe(48)
                code = authorization_code(client, redirect, username, password, verifier)
                token, _ = document("POST", ISSUER + "/protocol/openid-connect/token", {
                    "grant_type": "authorization_code", "client_id": client, "redirect_uri": redirect,
                    "code": code, "code_verifier": secrets.token_urlsafe(48) if wrong else verifier},
                    form=True, allowed=(400,) if wrong else (200,))
                if wrong:
                    continue
                access = token["access_token"]
                payload = access.split(".")[1]
                claims = json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))
                audience = claims.get("aud", [])
                check(claims.get("sub") == owned and claims.get("iss") == ISSUER,
                      "Issued access token has an unexpected subject or issuer")
                check(isinstance(audience, (str, list)) and "sfa-backend" in (
                    [audience] if isinstance(audience, str) else audience), "Backend audience is missing")
                profile, _ = document("GET", API + "/api/v1/access/me", bearer=access)
                check(profile.get("subject") == owned, "Gateway did not resolve the logged-in subject")
    finally:
        if created:
            admin = administrator()
            if owned is None:
                matches, _ = document("GET", USERS + "?" + urlencode({"username": username, "exact": "true"}), bearer=admin)
                check(len(matches) == 1 and matches[0].get("username") == username,
                      "Temporary identity could not be uniquely resolved for cleanup")
                owned = str(uuid.UUID(matches[0]["id"]))
            identity, _ = document("GET", USERS + "/" + quote(owned, safe=""), bearer=admin)
            check(identity.get("username") == username, "Temporary identity ownership could not be confirmed for cleanup")
            document("DELETE", USERS + "/" + quote(owned, safe=""), bearer=admin, allowed=(204,))
    print("PASS: frontend and mobile login, required PKCE, wrong-verifier rejection and authenticated gateway access")


if __name__ == "__main__":
    try:
        main()
    except RuntimeError as error:
        sys.exit("Login check failed: " + str(error))
    except Callback:
        sys.exit("Login check failed: unexpected OAuth callback during authorization")
    except (KeyError, ValueError, IndexError, TypeError) as error:
        sys.exit("Login check failed: malformed local response or configuration (" + type(error).__name__ + ")")
