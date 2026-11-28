"""Sauvegarde chiffrée (zip AES-256) de la clé de signature Android.

Usage : BACKUP_PASSPHRASE=... python backup_keystore.py sortie.zip fichier1 fichier2 ...
Le zip s'ouvre avec 7-Zip (PC) ou ZArchiver (Android) et la phrase de passe.
"""

import os
import sys

import pyzipper

passphrase = os.environ["BACKUP_PASSPHRASE"].encode("utf-8")
if len(passphrase) < 12:
    sys.exit("KEYSTORE_BACKUP_PASSPHRASE trop courte (12 caractères minimum)")

with pyzipper.AESZipFile(sys.argv[1], "w", compression=pyzipper.ZIP_DEFLATED,
                         encryption=pyzipper.WZ_AES) as archive:
    archive.setpassword(passphrase)
    archive.setencryption(pyzipper.WZ_AES, nbits=256)
    for path in sys.argv[2:]:
        archive.write(path, os.path.basename(path))
