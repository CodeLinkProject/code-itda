import importlib.util
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
import json
from pathlib import Path
import tempfile
import threading
import unittest
from unittest.mock import patch
import zipfile

spec = importlib.util.spec_from_file_location("deploy_release", Path(__file__).parents[1] / "deploy-release.py")
deployer = importlib.util.module_from_spec(spec)
spec.loader.exec_module(deployer)
OLD = "1" * 40
NEW = "2" * 40


class DeploymentTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.previous = self.root / "releases" / OLD
        (self.previous / "database").mkdir(parents=True)
        (self.previous / "frontend").mkdir()
        (self.previous / "REVISION").write_text(OLD, encoding="ascii")
        (self.previous / "database/mycode.sql").write_bytes(b"SELECT 1;\r\n")
        (self.previous / "frontend/index.html").write_bytes(b"previous page")
        self.link = self.root / "current"
        self.link.symlink_to(self.previous, target_is_directory=True)

    def make_package(self, *, corrupt_manifest=False, sql=b"SELECT 1;\n", extra=None):
        package = self.root / "release.zip"
        files = {
            "REVISION": NEW.encode(),
            "backend.jar": b"jar",
            "frontend/index.html": b"new page",
            "frontend/sw.js": b"worker",
            "database/mycode.sql": sql,
        }
        if extra:
            files.update(extra)
        lines = []
        import hashlib
        for name, content in files.items():
            digest = "0" * 64 if corrupt_manifest else hashlib.sha256(content).hexdigest()
            lines.append(f"{digest}  {name}")
        with zipfile.ZipFile(package, "w") as z:
            for name, content in files.items():
                z.writestr(name.replace("/", "\\"), content)
            z.writestr("SHA256SUMS.txt", "\n".join(lines))
        return package

    def test_switches_and_checks_the_new_release(self):
        archive = self.make_package()
        calls = []
        deployer.deploy(
            self.root, archive, NEW, deployer.sha256(archive),
            restart_service=lambda: calls.append(("restart", (self.link / "REVISION").read_text())),
            health=lambda target: calls.append(("health", (target / "REVISION").read_text())),
        )
        self.assertEqual([("restart", NEW), ("health", NEW)], calls)
        self.assertEqual(NEW, (self.link / "REVISION").read_text())

    def test_http_failure_restores_prior_release_and_reports_failed_deployment(self):
        archive = self.make_package()
        link = self.link

        class HealthHandler(BaseHTTPRequestHandler):
            def do_GET(self):
                if self.path == "/api/v1/health":
                    status = "UP" if (link / "REVISION").read_text() == OLD else "DOWN"
                    body = json.dumps({"status": status}).encode()
                else:
                    body = (link / "frontend/index.html").read_bytes()
                self.send_response(200)
                self.end_headers()
                self.wfile.write(body)

            def log_message(self, *args):
                pass

        server = ThreadingHTTPServer(("127.0.0.1", 0), HealthHandler)
        thread = threading.Thread(target=server.serve_forever, daemon=True)
        thread.start()
        self.addCleanup(server.server_close)
        self.addCleanup(server.shutdown)
        real_fetch = deployer.fetch

        def local_fetch(url):
            path = url.split("/", 3)[3]
            return real_fetch(f"http://127.0.0.1:{server.server_port}/{path}")

        restarted = []
        with patch.object(deployer, "fetch", local_fetch), patch.object(deployer.time, "sleep"):
            with self.assertRaisesRegex(RuntimeError, "Failed backend health"):
                deployer.deploy(
                    self.root, archive, NEW, deployer.sha256(archive),
                    restart_service=lambda: restarted.append((link / "REVISION").read_text()),
                )
        self.assertEqual([NEW, OLD], restarted)
        self.assertEqual(self.previous, self.link.resolve())

    def test_rejects_changed_schema_before_restart(self):
        archive = self.make_package(sql=b"SELECT 2;\n")
        with self.assertRaisesRegex(ValueError, "Database SQL changed"):
            deployer.deploy(self.root, archive, NEW, deployer.sha256(archive), restart_service=self.fail)
        self.assertEqual(self.previous, self.link.resolve())

    def test_rejects_tampered_manifest_before_switch(self):
        archive = self.make_package(corrupt_manifest=True)
        with self.assertRaisesRegex(ValueError, "checksum mismatch"):
            deployer.deploy(self.root, archive, NEW, deployer.sha256(archive), restart_service=self.fail)
        self.assertEqual(self.previous, self.link.resolve())

    def test_rejects_unsafe_zip_path_before_switch(self):
        archive = self.make_package(extra={"../escape": b"outside"})
        with self.assertRaisesRegex(ValueError, "Unsafe or duplicate"):
            deployer.deploy(self.root, archive, NEW, deployer.sha256(archive), restart_service=self.fail)
        self.assertEqual(self.previous, self.link.resolve())
