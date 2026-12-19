"""iOS 빌드 모드·번들 ID와 로컬 Firebase plist의 일치 검증."""

import base64
import json
import os
from pathlib import Path
import plistlib
import sys
from xml.parsers.expat import ExpatError


def validate_configuration(root, configuration, dart_defines, bundle_id):
    """원문 설정 값을 출력하지 않고 해당 빌드의 plist 경로 반환."""
    configurations = json.loads((root / "firebase.json").read_text())["flutter"]["platforms"]["ios"]["buildConfigurations"]
    selected = configurations[configuration]
    defines = [base64.b64decode(value, validate=True).decode() for value in dart_defines.split(",") if value]
    development = configuration.startswith("Debug") or "ENABLE_CRASHLYTICS_TEST=true" in defines
    expected = configurations["Debug" if development else "Release"]
    if any(selected[key] != expected[key] for key in ["projectId", "appId"]):
        raise ValueError("iOS Firebase build mode and configuration do not match")
    source = root / selected["fileOutput"]
    values = plistlib.loads(source.read_bytes())
    if not isinstance(values.get("API_KEY"), str) or not values["API_KEY"] or \
            values.get("BUNDLE_ID") != bundle_id or \
            values.get("PROJECT_ID") != selected["projectId"] or \
            values.get("GOOGLE_APP_ID") != selected["appId"]:
        raise ValueError("iOS Firebase plist does not match the build configuration")
    return source


def main():
    """Xcode 환경에서 검증하고 누락·혼용 시 복사 단계 이전에 빌드 중단."""
    try:
        validate_configuration(
            Path(os.environ["SRCROOT"]).parent,
            os.environ["CONFIGURATION"],
            os.environ.get("DART_DEFINES", ""),
            os.environ["PRODUCT_BUNDLE_IDENTIFIER"],
        )
    except (OSError, ValueError, TypeError, KeyError, plistlib.InvalidFileException, ExpatError):
        print("iOS Firebase configuration invalid: check local plist, build mode and bundle ID.", file=sys.stderr)
        return 1
    print("iOS Firebase native configuration verified")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
