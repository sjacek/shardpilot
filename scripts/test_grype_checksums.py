"""Installed scanner bytes must match a reviewed platform before any executable is invoked."""
import contextlib
import copy
import hashlib
import io
import json
from pathlib import Path
import sys
import tempfile
import unittest
from unittest.mock import patch

import security_reports as reports


class GrypeChecksumTest(unittest.TestCase):
    def setUp(self):
        temporary = tempfile.TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.addCleanup(patch.stopall)
        patch.object(reports, 'ROOT', self.root).start()
        self.version = '0.122.1'
        self.binary = self.root / 'grype'
        self.binary.write_bytes(b'harmless scanner fixture, never executed')
        self.digest = hashlib.sha256(self.binary.read_bytes()).hexdigest()
        self.policy = {'schemaVersion': 1, 'scannerVersion': self.version, 'severityCutoff': 'high',
                       'databaseMaxAgeHours': 120, 'includeUnfixed': True}
        self.pins = {'schemaVersion': 1, 'version': self.version,
                     'checksums': {'url': self.url('checksums.txt'), 'sha256': 'a' * 64}, 'platforms': {}}
        for name, suffix in [('linux-amd64', 'linux_amd64.tar.gz'), ('windows-amd64', 'windows_amd64.zip')]:
            self.pins['platforms'][name] = {'url': self.url(suffix), 'archiveSha256': 'b' * 64, 'binarySha256': self.digest}
        reports.write_json(self.root / 'security/scan-policy.json', self.policy)
        self.save()

    def url(self, filename):
        return f'https://github.com/anchore/grype/releases/download/v{self.version}/grype_{self.version}_{filename}'

    def save(self):
        reports.write_json(self.root / 'security/grype-checksums.json', self.pins)

    def test_supported_platforms_validate_bytes_without_executing_them(self):
        with patch.object(reports.subprocess, 'run') as execute:
            for system, machine in [('Linux', 'x86_64'), ('Windows', 'AMD64')]:
                with self.subTest(system=system):
                    result = reports.verify_scanner(self.binary, system, machine)
                    self.assertTrue(result['passed'])
                    self.assertEqual(self.digest, result['binarySha256'])
                    self.assertEqual(self.version, result['version'])
            execute.assert_not_called()

    def test_changed_binary_is_rejected(self):
        self.binary.write_bytes(b'changed')
        with self.assertRaisesRegex(ValueError, 'SHA-256 differs'):
            reports.verify_scanner(self.binary, 'Linux', 'x86_64')

    def test_missing_binary_and_directory_are_rejected(self):
        for target in [self.root / 'missing', self.root]:
            with self.subTest(target=target), self.assertRaisesRegex(ValueError, 'regular file'):
                reports.verify_scanner(target, 'Linux', 'x86_64')

    def test_policy_version_cannot_change_without_reviewing_new_checksums(self):
        reports.write_json(self.root / 'security/scan-policy.json', {**self.policy, 'scannerVersion': '0.122.2'})
        with self.assertRaisesRegex(ValueError, 'stale reviewed'):
            reports.verify_scanner(self.binary, 'Linux', 'x86_64')

    def test_unknown_platform_and_architecture_fail_closed(self):
        for system, machine in [('Darwin', 'arm64'), ('Linux', 'arm64'), ('Windows', 'unknown')]:
            with self.subTest(system=system, machine=machine), self.assertRaisesRegex(ValueError, 'no reviewed'):
                reports.verify_scanner(self.binary, system, machine)

    def test_manifest_and_platform_coordinates_and_hashes_are_not_mutable(self):
        original = copy.deepcopy(self.pins)
        for target, key, value in [('checksums', 'url', 'https://example.invalid/checksums'),
                                   ('checksums', 'sha256', 'not-a-digest'),
                                   ('linux-amd64', 'url', 'https://example.invalid/grype'),
                                   ('linux-amd64', 'archiveSha256', 'not-a-digest')]:
            with self.subTest(target=target, key=key):
                self.pins = copy.deepcopy(original)
                node = self.pins['checksums'] if target == 'checksums' else self.pins['platforms'][target]
                node[key] = value
                self.save()
                with self.assertRaises(ValueError):
                    reports.verify_scanner(self.binary, 'Linux', 'x86_64')

    def test_cli_writes_checksum_evidence_before_a_caller_can_execute_the_scanner(self):
        output = io.StringIO()
        with patch.object(sys, 'argv', ['security_reports.py', 'verify-scanner', '--binary', str(self.binary)]), \
                patch.object(reports.platform, 'system', return_value='Linux'), \
                patch.object(reports.platform, 'machine', return_value='x86_64'), contextlib.redirect_stdout(output):
            self.assertEqual(0, reports.main())
        self.assertEqual(self.digest, json.loads(output.getvalue())['binarySha256'])

    def test_cli_requires_explicit_executable(self):
        with patch.object(sys, 'argv', ['security_reports.py', 'verify-scanner']), contextlib.redirect_stderr(io.StringIO()):
            with self.assertRaises(SystemExit) as failure:
                reports.main()
        self.assertEqual(2, failure.exception.code)


if __name__ == '__main__':
    unittest.main()
