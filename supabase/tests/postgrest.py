"""Disposable local-only Postgres/PostgREST integration checks for FreshApi.kt."""

import subprocess as sp
import json
import base64
import hashlib
import hmac
import time
import io
import http.client
import secrets
import uuid
from pathlib import Path


def docker(*args, data=None, timeout=120):
    return sp.check_output(["docker", *args], input=data, timeout=timeout)


def uid():
    return str(uuid.uuid4())


if not __debug__:
    raise RuntimeError("Assertions must be enabled")
secret = secrets.token_hex(32)
org, other, manager, agent, outsider, lead, task, report, revision, prop = [
    uid() for _ in range(10)
]


def b64(data):
    return base64.urlsafe_b64encode(data).rstrip(b"=")


def jwt(user, expired=False):
    claims = {
        "sub": user,
        "role": "authenticated",
        "session_id": user,
        "exp": int(time.time()) + (-180 if expired else 600),
    }
    payload = (
        b64(b'{"alg":"HS256","typ":"JWT"}') + b"." + b64(json.dumps(claims).encode())
    )
    return (
        payload
        + b"."
        + b64(hmac.new(secret.encode(), payload, hashlib.sha256).digest())
    ).decode()


def sql(text):
    docker(
        "exec",
        "-i",
        pg,
        "psql",
        "-X",
        "-q",
        "-U",
        "postgres",
        "-v",
        "ON_ERROR_STOP=1",
        data=text.encode(),
    )


class Sock:
    def __init__(self, raw):
        self.raw = raw

    def makefile(self, *args):
        return io.BytesIO(self.raw)


def request(user, path, body=None, expected=200, expired=False):
    method = "POST" if body else "GET"
    content = json.dumps(body) if body else ""
    q = f"{method} /{path} HTTP/1.1\r\nHost: 127.0.0.1\r\nAccept: application/json\r\nConnection: close\r\nContent-Type: application/json\r\nContent-Length: {len(content)}\r\nAuthorization: Bearer {jwt(user, expired)}\r\n\r\n{content}"
    raw = docker(
        "exec",
        "-i",
        pg,
        "bash",
        "-ec",
        "exec 3<>/dev/tcp/127.0.0.1/3000; cat >&3; cat <&3",
        data=q.encode(),
        timeout=8,
    )
    response = http.client.HTTPResponse(Sock(raw))
    response.begin()
    data = response.read().decode().strip()
    print(method, path.split("?")[0], response.status, flush=True)
    assert response.status == expected, (path, response.status, data)
    return data


def rpc(user, rpc_name, expect, **kwargs):
    body = {"p_org": org, **{"p_" + k: v for k, v in kwargs.items()}}
    received = request(user, "rpc/wf_" + rpc_name, body)
    assert received == json.dumps(expect), (rpc_name, expect, received)


def get(user, path):
    return json.loads(request(user, path))


rest = None
pg = (
    docker(
        "run",
        "--rm",
        "-d",
        "--network",
        "none",
        "-e",
        "POSTGRES_HOST_AUTH_METHOD=trust",
        "postgres:17-alpine",
    )
    .decode()
    .strip()
)
try:
    for i in range(40):
        if not sp.call(
            ["docker", "exec", pg, "pg_isready", "-h", "127.0.0.1", "-U", "postgres"],
            stdout=sp.DEVNULL,
        ):
            break
        time.sleep(0.25)
    root = Path(__file__).resolve().parents[1]
    sql(
        (root / "tests/local_fixture.sql").read_text()
        + "\n"
        + "\n".join(p.read_text() for p in sorted((root / "migrations").glob("*.sql")))
    )
    sql(f"""
      insert into auth.users(id) values('{manager}'),('{agent}'),('{outsider}');
      insert into auth.sessions(id,user_id) select id,id from auth.users;
      insert into wf_organizations(id,name) values('{org}','Test org'),('{other}','Other org');
      insert into wf_members(org_id,user_id,role) values('{org}','{manager}','manager'),('{org}','{agent}','agent'),('{other}','{outsider}','manager');
    """)
    rest = (
        docker(
            "run",
            "--rm",
            "-d",
            "--network",
            "container:" + pg,
            "-e",
            "PGRST_DB_URI=postgres://postgres@127.0.0.1:5432/postgres",
            "-e",
            "PGRST_DB_ANON_ROLE=anon",
            "-e",
            "PGRST_JWT_SECRET=" + secret,
            "postgrest/postgrest:v13.0.4",
        )
        .decode()
        .strip()
    )
    for i in range(40):
        if b"Schema cache loaded" in sp.check_output(
            ["docker", "logs", rest], stderr=sp.STDOUT
        ):
            break
        time.sleep(0.25)
    assert get(
        manager,
        f"wf_members?select=org_id,role&user_id=eq.{manager}&active=eq.true&limit=100",
    ) == [{"org_id": org, "role": "manager"}]
    assert (
        json.loads(request(manager, "rpc/wf_team", {"p_org": org}))[0]["user_id"]
        == agent
    )
    for user in (outsider, agent):
        request(user, "rpc/wf_team", {"p_org": org}, 403)
    request(manager, "wf_members", expected=401, expired=True)
    rpc(
        manager,
        "create_lead",
        lead,
        id=lead,
        name="Lead",
        phone="+12025550101",
        source="Sign up",
        contact_permitted=True,
    )
    assert get(outsider, "wf_leads") == []
    rpc(
        manager,
        "assign_task",
        task,
        lead=lead,
        task=task,
        owner=agent,
        kind="contact",
        due="2038-03-21T01:10:00Z",
        version=0,
    )
    rpc(agent, "transition_task", 1, task=task, status="accepted", version=0)
    rpc(
        agent,
        "submit_report",
        report,
        task=task,
        report=report,
        note="Draft reviewed",
        outcome="connected",
        next=None,
        version=1,
    )
    rpc(manager, "transition_task", 3, task=task, status="revision", version=2)
    rpc(agent, "transition_task", 4, task=task, status="accepted", version=3)
    rpc(
        agent,
        "submit_report",
        revision,
        task=task,
        report=revision,
        note="Revised",
        outcome="follow_up",
        next="2038-03-22T01:10:00Z",
        version=4,
    )
    queue = f"wf_tasks?org_id=eq.{org}&status=eq.submitted&order=due_at.asc,id.asc&select=*,wf_reports!wf_reports_org_id_task_id_fkey(*)&wf_reports.order=created_at.desc,id.desc&wf_reports.limit=1&limit=100"
    record = get(manager, queue)[0]
    assert (
        len(record["wf_reports"]) == 1
        and record["wf_reports"][0]["id"] == record["latest_report_id"] == revision
    )
    rpc(manager, "transition_task", 6, task=task, status="completed", version=5)
    pending = get(
        manager,
        f"wf_tasks?org_id=eq.{org}&select=*&status=not.in.(completed,submitted)&order=due_at.asc,id.asc&limit=100",
    )
    assert len(pending) == 1 and pending[0]["kind"] == "follow_up"
    rpc(manager, "advance_lead", 3, lead=lead, version=2, stage="contacted")
    rpc(
        manager,
        "create_property",
        prop,
        id=prop,
        title="Test",
        area="Zone 1",
        kind="plot",
        size_sqft="250.25",
        asking_bdt="2500100.02",
    )
    assert get(agent, "wf_properties")[0]["asking_bdt"] == 2500100.02
    assert get(agent, "wf_audit_events") == []
    assert get(outsider, "wf_reports") == []
    request(
        agent,
        "rpc/wf_advance_lead",
        {"p_org": org, "p_lead": lead, "p_version": 3, "p_stage": "qualified"},
        403,
    )
    print("PASS local synthetic PostgREST checks", flush=True)
finally:
    if rest:
        sp.call(["docker", "stop", "-t", "1", rest], stdout=sp.DEVNULL)
    sp.call(["docker", "stop", "-t", "1", pg], stdout=sp.DEVNULL)
