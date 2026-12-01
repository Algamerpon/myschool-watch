"""Сообщает установщику SDK, что лицензии приняты, без интерактивного stdin.

В этой среде shell-процессы не могут открывать именованные каналы, поэтому
`y | sdkmanager` не работает: Java падает при чтении stdin. Лицензии — это
обычные текстовые файлы в <sdk>/licenses/.
"""
import os
import sys

SDK = os.path.join(os.environ["TEMP"], "myschool-build", "sdk")
LIC = os.path.join(SDK, "licenses")
os.makedirs(LIC, exist_ok=True)

HASHES = {
    "android-sdk-license": [
        "24333f8a63b6825ea9c5514f83c2829b004d1fee",
        "d56f5187479451eabf01fb78af6dfcb131a6481e",
    ],
    "android-sdk-preview-license": ["84831b9409646a918e30573bab4c9c91346d8abd"],
    "android-googletv-license": ["601085b94cd77f0b54ff86406957099ebe79c4d6"],
    "android-sdk-arm-dbt-license": ["859f317696f67ef3d7f30a50a5560e7834b43903"],
    "google-gdk-license": ["33b6a2b64607f11b759f320ef9dff4ae5c47d97a"],
    "intel-android-extra-license": ["d975f751698a77b662f1254ddbeed3901e976f5a"],
    "mips-android-sysimage-license": ["e02309f2550fa5a1bd53e9d68ab0e716547c9c62"],
    "android-sdk-preview-license": ["84831b9409646a918e30573bab4c9c91346d8abd"],
}

for name, hashes in HASHES.items():
    path = os.path.join(LIC, name)
    with open(path, "w", encoding="utf-8", newline="\n") as f:
        for h in hashes:
            f.write(h + "\n")
    print("written", path)

# заодно готовим repositories.cfg, чтобы sdkmanager не пытался создавать его сам
cfg = os.path.join(os.environ["USERPROFILE"], ".android", "repositories.cfg")
os.makedirs(os.path.dirname(cfg), exist_ok=True)
if not os.path.exists(cfg):
    open(cfg, "w", encoding="utf-8").close()
print("repositories.cfg:", cfg)
sys.exit(0)
