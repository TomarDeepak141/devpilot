import hmac
import difflib
import io
import os
import tarfile
import tempfile
import time
import threading
from pathlib import Path
from urllib.parse import quote
from typing import Any
from uuid import UUID

import docker
import httpx
from fastapi import FastAPI, Header, HTTPException
from pydantic import BaseModel, Field

app = FastAPI(title="DevPilot Isolated Execution Worker", docs_url=None, redoc_url=None)
RUNNER_TOKEN = os.environ.get("DEVPILOT_RUNNER_TOKEN", "")
MAX_ARCHIVE_BYTES = 250 * 1024 * 1024
MAX_EXTRACTED_BYTES = 1024 * 1024 * 1024
MAX_OUTPUT_CHARS = 180_000
COMMAND_TIMEOUT_SECONDS = 900
ACTIVE_CONTAINERS: dict[str, set[str]] = {}
CANCELLED_EXECUTIONS: set[str] = set()
EXECUTION_LOCK = threading.Lock()
ALLOWED_COMMANDS = {
    "mvn -DskipTests package", "mvn test", "gradle build", "gradle test",
    "npm run build", "npm run test",
    "pytest", "go build ./...", "go test ./...", "cargo build", "cargo test",
}
IMAGES = {
    "mvn": "maven:3.9-eclipse-temurin-21",
    "./mvnw": "maven:3.9-eclipse-temurin-21",
    "gradle": "gradle:8.12-jdk21",
    "./gradlew": "gradle:8.12-jdk21",
    "npm": "node:22-bookworm",
    "pytest": "python:3.12-slim",
    "go": "golang:1.24",
    "cargo": "rust:1.85",
}


class PatchFile(BaseModel):
    path: str = Field(min_length=1, max_length=500)
    content: str = Field(max_length=100_000)


class ExecutionRequest(BaseModel):
    executionId: UUID
    taskId: UUID
    repositoryFullName: str = Field(pattern=r"^[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+$")
    defaultBranch: str = Field(min_length=1, max_length=200)
    baseCommitSha: str = Field(pattern=r"^[0-9a-fA-F]{40,64}$")
    taskTitle: str = Field(max_length=200)
    taskDescription: str = Field(max_length=12000)
    planJson: str | None = None
    buildCommands: list[str] = Field(default_factory=list, max_length=10)
    testCommands: list[str] = Field(default_factory=list, max_length=10)
    timeoutSeconds: int = Field(default=900, ge=30, le=900)
    memoryLimitMb: int = Field(default=1024, ge=256, le=4096)
    cpuLimit: int = Field(default=1, ge=1, le=2)
    patchFiles: list[PatchFile] = Field(default_factory=list, max_length=30)



def apply_patch_files(source: Path, patch_files: list[PatchFile]) -> str:
    total_bytes = sum(len(item.content.encode("utf-8")) for item in patch_files)
    if total_bytes > 1_000_000:
        raise ValueError("Generated patch exceeds the 1 MB worker limit")
    diff_lines: list[str] = []
    root = source.resolve()
    for item in patch_files:
        relative = Path(item.path)
        if relative.is_absolute() or "\\" in item.path or any(part in ("", ".", "..") for part in relative.parts):
            raise ValueError("Generated patch contains an unsafe file path")
        lexical_target = root / relative
        cursor = lexical_target
        while cursor != root:
            if cursor.is_symlink():
                raise ValueError("Generated patch path traverses a symlink")
            cursor = cursor.parent
        target = lexical_target.resolve()
        if root not in target.parents:
            raise ValueError("Generated patch path escapes the repository")
        if target.exists() and not target.is_file():
            raise ValueError("Generated patch cannot replace a special file")
        parent = target.parent
        parent.mkdir(parents=True, exist_ok=True)
        before = target.read_text(encoding="utf-8").splitlines(keepends=True) if target.exists() else []
        after_text = item.content
        if after_text and not after_text.endswith("\n"):
            after_text += "\n"
        after = after_text.splitlines(keepends=True)
        diff_lines.extend(difflib.unified_diff(before, after, fromfile="a/" + item.path,
                                               tofile="b/" + item.path))
        target.write_text(after_text, encoding="utf-8")
    return "".join(diff_lines)


@app.get("/health")
def health() -> dict[str, str]:
    return {"status": "ok"}


def require_runner_token(authorization: str | None) -> None:
    if not RUNNER_TOKEN:
        raise HTTPException(status_code=503, detail="Worker authentication is not configured")
    expected = f"Bearer {RUNNER_TOKEN}"
    if not authorization or not hmac.compare_digest(authorization, expected):
        raise HTTPException(status_code=401, detail="Unauthorized")


def safe_extract(archive: bytes, destination: Path) -> Path:
    """Extract only regular files and directories without trusting tar paths."""
    with tarfile.open(fileobj=io.BytesIO(archive), mode="r:gz") as tar:
        members = tar.getmembers()
        if len(members) > 100_000:
            raise ValueError("Repository archive contains too many entries")
        if sum(member.size for member in members if member.isfile()) > MAX_EXTRACTED_BYTES:
            raise ValueError("Repository archive expands beyond the 1 GiB worker limit")

        root = destination.resolve()
        seen: set[str] = set()
        for member in members:
            name = member.name
            relative = Path(name)
            if (not name or "\\" in name or relative.is_absolute()
                    or any(part in ("", ".", "..") for part in relative.parts)):
                raise ValueError("Archive path traversal detected")
            normalized = relative.as_posix().rstrip("/")
            if normalized in seen:
                raise ValueError("Archive contains duplicate paths")
            seen.add(normalized)
            target = (root / relative).resolve()
            if target != root and root not in target.parents:
                raise ValueError("Archive path traversal detected")
            if not (member.isdir() or member.isfile()) or member.issym() or member.islnk():
                raise ValueError("Unsupported special file in repository archive")
            if getattr(member, "sparse", None):
                raise ValueError("Sparse files are not supported in repository archives")

            if member.isdir():
                target.mkdir(parents=True, exist_ok=True)
                continue

            target.parent.mkdir(parents=True, exist_ok=True)
            source = tar.extractfile(member)
            if source is None:
                raise ValueError("Could not read repository archive entry")
            with source, target.open("xb") as output:
                remaining = member.size
                while remaining:
                    chunk = source.read(min(1024 * 1024, remaining))
                    if not chunk:
                        raise ValueError("Truncated repository archive entry")
                    output.write(chunk)
                    remaining -= len(chunk)

    children = [p for p in root.iterdir() if p.is_dir()]
    if len(children) != 1:
        raise ValueError("Unexpected GitHub archive layout")
    return children[0]


def image_for(command: str) -> str:
    first = command.split(maxsplit=1)[0]
    if first not in IMAGES:
        raise ValueError("Command is not in the worker allowlist")
    return IMAGES[first]


def run_command(client: Any, source: Path, command: str, memory_mb: int, cpu_count: int,
                timeout_seconds: int, execution_id: str) -> tuple[int, str, str, bool]:
    if command not in ALLOWED_COMMANDS:
        raise ValueError("Command is not in the worker allowlist")
    image = image_for(command)
    source.chmod(0o777)
    for child in source.rglob("*"):
        if child.is_dir():
            child.chmod(0o777)
    with EXECUTION_LOCK:
        if execution_id in CANCELLED_EXECUTIONS:
            return 130, "", "Execution cancelled before container start.", False
    container = client.containers.run(
        image=image,
        command=["sh", "-lc", command],
        detach=True,
        working_dir="/workspace",
        user="10001:10001",
        volumes={str(source): {"bind": "/workspace", "mode": "rw"}},
        network_disabled=True,
        read_only=True,
        cap_drop=["ALL"],
        security_opt=["no-new-privileges:true"],
        mem_limit=f"{memory_mb}m",
        nano_cpus=cpu_count * 1_000_000_000,
        pids_limit=256,
        tmpfs={"/tmp": "rw,noexec,nosuid,size=128m"},
        environment={"CI": "true", "HOME": "/tmp"},
        labels={"com.devpilot.execution": "true"},
    )
    with EXECUTION_LOCK:
        ACTIVE_CONTAINERS.setdefault(execution_id, set()).add(container.id)
        cancelled_during_start = execution_id in CANCELLED_EXECUTIONS
    timed_out = False
    try:
        if cancelled_during_start:
            container.kill()
            return 130, "", "Execution cancelled.", False
        try:
            result = container.wait(timeout=timeout_seconds)
            exit_code = int(result.get("StatusCode", 1))
        except Exception as exc:
            if "timeout" not in str(exc).lower():
                raise
            timed_out = True
            container.kill()
            exit_code = 124
        stdout = container.logs(stdout=True, stderr=False).decode("utf-8", errors="replace")
        stderr = container.logs(stdout=False, stderr=True).decode("utf-8", errors="replace")
        return exit_code, stdout[-MAX_OUTPUT_CHARS:], stderr[-MAX_OUTPUT_CHARS:], timed_out
    finally:
        try:
            container.remove(force=True)
        except Exception:
            pass
        with EXECUTION_LOCK:
            ACTIVE_CONTAINERS.get(execution_id, set()).discard(container.id)


@app.delete("/v1/executions/{execution_id}")
def cancel_execution(execution_id: UUID, authorization: str | None = Header(default=None)) -> dict[str, str]:
    require_runner_token(authorization)
    key = str(execution_id)
    with EXECUTION_LOCK:
        CANCELLED_EXECUTIONS.add(key)
        container_ids = list(ACTIVE_CONTAINERS.get(key, set()))
    try:
        client = docker.from_env()
        for container_id in container_ids:
            try:
                client.containers.get(container_id).kill()
            except docker.errors.NotFound:
                pass
    except Exception:
        pass
    return {"status": "cancellation_requested"}


@app.post("/v1/executions")
def execute(
    request: ExecutionRequest,
    authorization: str | None = Header(default=None),
    x_github_access_token: str | None = Header(default=None),
) -> dict[str, Any]:
    require_runner_token(authorization)
    if not x_github_access_token or len(x_github_access_token) > 500:
        raise HTTPException(status_code=401, detail="GitHub checkout credential is missing")
    if not RUNNER_TOKEN or not os.path.exists("/var/run/docker.sock"):
        raise HTTPException(status_code=503, detail="Docker sandbox is unavailable")

    started = time.monotonic()
    with EXECUTION_LOCK:
        if str(request.executionId) in CANCELLED_EXECUTIONS:
            CANCELLED_EXECUTIONS.discard(str(request.executionId))
            return {"runnerReference": str(request.executionId), "exitCode": 130,
                    "timedOut": False, "durationMs": 0, "stdout": "",
                    "stderr": "Execution cancelled before worker start.", "failureReason": "Cancelled"}
    stdout_parts: list[str] = []
    stderr_parts: list[str] = []
    exit_code = 0
    timed_out = False
    failure_reason = None

    try:
        owner, name = request.repositoryFullName.split("/", 1)
        url = f"https://api.github.com/repos/{owner}/{name}/tarball/{quote(request.baseCommitSha, safe='')}"
        with httpx.Client(timeout=60, follow_redirects=True) as http:
            with http.stream("GET", url, headers={
                "Authorization": f"Bearer {x_github_access_token}",
                "Accept": "application/vnd.github+json",
                "X-GitHub-Api-Version": "2022-11-28",
            }) as response:
                response.raise_for_status()
                archive = bytearray()
                for chunk in response.iter_bytes():
                    archive.extend(chunk)
                    if len(archive) > MAX_ARCHIVE_BYTES:
                        raise ValueError("Repository archive exceeds 250 MB worker limit")

        client = docker.from_env()
        with tempfile.TemporaryDirectory(prefix="devpilot-") as temporary:
            source = safe_extract(bytes(archive), Path(temporary))
            patch_diff = apply_patch_files(source, request.patchFiles)
            commands = request.buildCommands + request.testCommands
            if not commands:
                stdout_parts.append("No supported build or test commands were detected. No validation was run.")
                failure_reason = "No supported build or test commands were detected; validation was skipped."
            for command in commands:
                remaining = request.timeoutSeconds - int(time.monotonic() - started)
                if remaining <= 0:
                    timed_out = True
                    exit_code = 124
                    break
                code, out, err, command_timed_out = run_command(
                    client, source, command, request.memoryLimitMb,
                    request.cpuLimit, remaining, str(request.executionId)
                )
                stdout_parts.append(f"$ {command}\n{out}")
                if err:
                    stderr_parts.append(f"$ {command}\n{err}")
                exit_code = code
                timed_out = command_timed_out
                if code != 0 or command_timed_out:
                    break
    except Exception as exc:
        exit_code = 1
        failure_reason = f"{type(exc).__name__}: {str(exc)[:1000]}"
        stderr_parts.append(failure_reason)

    with EXECUTION_LOCK:
        CANCELLED_EXECUTIONS.discard(str(request.executionId))
        ACTIVE_CONTAINERS.pop(str(request.executionId), None)
    return {
        "runnerReference": str(request.executionId),
        "exitCode": exit_code,
        "timedOut": timed_out,
        "durationMs": int((time.monotonic() - started) * 1000),
        "stdout": "\n".join(stdout_parts)[-MAX_OUTPUT_CHARS:],
        "stderr": "\n".join(stderr_parts)[-MAX_OUTPUT_CHARS:],
        "failureReason": failure_reason,
        "patchDiff": patch_diff if "patch_diff" in locals() else "",
    }
